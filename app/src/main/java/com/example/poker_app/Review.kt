package com.example.poker_app

import android.net.Uri
import android.view.Gravity
import android.widget.*
import androidx.core.widget.doAfterTextChanged

private val actions = listOf("Unknown", "Fold", "Check", "Call", "Raise", "All-in")
private val seats = listOf("Unknown", "BTN", "SB", "BB")

fun MainActivity.leaveReview(next: () -> Unit) {
    val hand = model.marked()
    if (model.values() != model.session.frames[model.current].values ||
        model.action != (hand?.action ?: "Unknown") || model.position != (hand?.position ?: "Unknown"))
        confirm("Leave without saving?", "This will discard changes to the current snapshot.", "Discard", next)
    else next()
}

private fun MainActivity.save(mark: Boolean) {
    val values = model.values()
    val cards = values.filterKeys { it.card }.values
    if (cards.any { cardCode(it) == null }) {
        toast("Use ranks 2–9, T, J, Q, K, A with optional s, h, d or c.")
        return
    }
    val complete = cards.filter { it.length == 2 }
    if (complete.distinct().size != complete.size) {
        toast("The same card appears twice. Check the suits.")
        return
    }
    if (mark && rangeKey(model.cards()) == null) {
        toast("Enter both hole cards with suits, for example As and Kh.")
        return
    }
    model.saveFrame(mark)
}

fun MainActivity.reviewPage() {
    val record = model.session
    val index = model.current
    val frame = record.frames[index]
    val marked = model.marked() != null
    fun jump(i: Int) = leaveReview { model.review(record, i) }
    page(record.profile.name, "Snapshot " + (index + 1) + " of " + record.frames.size +
        if (record.source.video) "   •   " + clock(frame.ms) else "   •   Photo") {
        add(ImageView(this@reviewPage).apply {
            setImageBitmap(model.picture)
            adjustViewBounds = true
            maxHeight = dp(380)
            contentDescription = "Source snapshot. Tap for a larger view."
            setOnClickListener {
                val image = ImageView(this@reviewPage).apply {
                    setImageBitmap(model.picture)
                    adjustViewBounds = true
                }
                android.app.Dialog(this@reviewPage, android.R.style.Theme_Black_NoTitleBar_Fullscreen).apply {
                    setContentView(image)
                    image.setOnClickListener { dismiss() }
                    show()
                }
            }
        }, gap = 12)
        if (record.source.video) {
            row(6) {
                button("Previous") { jump(index - 1) }.isEnabled = index > 0
                button("Play", true, 6) {
                    model.playTime = frame.ms
                    model.page.value = Page.PLAYER
                }
                button("Next", gap = 6) { jump(index + 1) }.isEnabled = index < record.frames.lastIndex
            }
            button("Jump to snapshot  ▾") {
                choose("Timeline", record.frames.map { sample ->
                    val cards = listOf(Slot.FIRST, Slot.SECOND).joinToString(" ") { sample.values[it] ?: "–" }
                    clock(sample.ms) + "   •   " + cards + "   •   Pot " + (sample.values[Slot.POT] ?: "–") +
                        if (record.hands.any { it.ms == sample.ms }) "   ★" else ""
                }) { jump(it) }
            }
        }
        label("Check the readings against the image. Blank fields mean no value was detected.", 14, gold)
        fun LinearLayout.input(slot: Slot, hint: String) {
            field(hint, model.edits[slot].orEmpty()).apply {
                contentDescription = slot.label
                doAfterTextChanged { model.edits[slot] = it.toString() }
            }
        }
        panel {
            label("MY CARDS", 12, mint, true)
            row {
                input(Slot.FIRST, "Card 1")
                input(Slot.SECOND, "Card 2")
            }
            label("Use s ♠, h ♥, d ♦, c ♣ (for example As). Add missing suits before saving a hand.", 13, muted)
            label("BOARD", 12, mint, true, 12)
            row {
                board.forEachIndexed { i, slot -> input(slot, listOf("F1", "F2", "F3", "T", "R")[i]) }
            }
        }
        panel {
            row {
                label("POT", 12, mint, true, weight = 1f)
                input(Slot.POT, "Amount")
            }
            row {
                listOf("SEAT", "STACK", "BET").forEach { label(it, 12, mint, true, weight = 1f) }
            }
            fun seat(name: String, stack: Slot, bet: Slot) {
                row {
                    label(name, 15, white, true, weight = 1f)
                    input(stack, "–")
                    input(bet, "–")
                }
            }
            seat("Me", Slot.HERO, Slot.HERO_BET)
            seat("Left", Slot.LEFT, Slot.LEFT_BET)
            seat("Right", Slot.RIGHT, Slot.RIGHT_BET)
            button("Save corrections", gap = 8) { save(marked) }
        }
        panel {
            label(if (marked) "★   SAVED HAND" else "RANGE REVIEW", 12, mint, true)
            label("Mark one snapshot per deal. Select your position and first preflop action.", 14, muted)
            row(8) {
                val seat = button("Seat • " + model.position) {}
                seat.setOnClickListener {
                    choose("My position", seats) {
                        model.position = seats[it]
                        seat.text = "Seat • " + model.position
                    }
                }
                val move = button("Action • " + model.action, gap = 8) {}
                move.setOnClickListener {
                    choose("Preflop action", actions) {
                        model.action = actions[it]
                        move.text = "Action • " + model.action
                    }
                }
            }
            button(if (marked) "Update hand" else "Add hand to range", true) { save(true) }
            if (marked) button("Remove from range") { save(false) }
        }
        row(14) {
            button("Journal") { leaveReview { model.home() } }
            button("Delete replay", gap = 8) {
                confirm("Delete replay?", "Deletes the app’s media copy, snapshots and range entries for this replay.",
                    "Delete") { model.remove() }
            }
        }
    }
}

fun MainActivity.playPage() {
    val body = column(12)
    val view = VideoView(this)
    player = view
    val holder = FrameLayout(this)
    holder.addView(view, FrameLayout.LayoutParams(MATCH, MATCH, Gravity.CENTER))
    body.add(holder, 1f, 0)
    body.label("Tap video to seek. Pause to scan a specific moment.", 14, muted)
    body.row {
        button("Return") { model.page.value = Page.REVIEW }
        button("Scan moment", true, 8) {
            if (view.duration > 0) {
                view.pause()
                model.playTime = view.currentPosition.toLong()
                leaveReview { model.scanMoment(model.playTime) }
            }
        }
    }
    install(body)
    view.setMediaController(MediaController(this).apply { setAnchorView(view) })
    view.setOnErrorListener { _, _, _ ->
        toast("Playback unavailable for this format.")
        model.page.value = Page.REVIEW
        true
    }
    view.setOnPreparedListener {
        view.seekTo(model.playTime.toInt())
        view.start()
    }
    view.setVideoURI(Uri.fromFile(model.session.source.file))
}

fun MainActivity.rangePage() {
    val entries = model.sessions.flatMap { record -> record.hands.map { record to it } }
        .filter { (_, h) -> (model.actionFilter == "All" || h.action == model.actionFilter) &&
            (model.seatFilter == "All" || h.position == model.seatFilter) }
    val counts = entries.groupingBy { rangeKey(it.second.cards) }.eachCount()
    val peak = counts.values.maxOrNull() ?: 1
    page("My range", entries.size.toString() + " marked hands   /   " + counts.size + " starting combinations") {
        row(10) {
            button("Seat • " + model.seatFilter) {
                val options = listOf("All") + seats
                choose("Position", options) { model.seatFilter = options[it]; rangePage() }
            }
            button("Action • " + model.actionFilter, gap = 8) {
                val options = listOf("All") + actions
                choose("Action", options) { model.actionFilter = options[it]; rangePage() }
            }
        }
        label("Pairs on the diagonal, suited above, offsuit below. Brighter cells mean more recorded hands.", 14, muted)
        val grid = column()
        val cell = maxOf(dp(36), (resources.displayMetrics.widthPixels - dp(36)) / 13)
        for ((i, a) in ranks.withIndex()) grid.row {
            for ((j, b) in ranks.withIndex()) {
                val code = when {
                    i == j -> "$a$b"
                    i < j -> "$a${b}s"
                    else -> "$b${a}o"
                }
                val count = counts[code] ?: 0
                val tile = TextView(this@rangePage).apply {
                    text = code
                    gravity = Gravity.CENTER
                    textSize = 12f
                    contentDescription = "$code, $count hands"
                    setTextColor(if (count > 0) ink else if (i == j) white else muted)
                    setBackgroundColor(if (count > 0)
                        androidx.core.graphics.ColorUtils.blendARGB(surface, mint, .48f + .52f * count / peak)
                        else if (i == j) android.graphics.Color.rgb(50, 72, 81) else surface)
                    setOnClickListener {
                        val matches = entries.filter { rangeKey(it.second.cards) == code }
                        if (matches.isEmpty()) toast("No marked hands for $code")
                        else choose("$code  •  $count hands", matches.map { (session, hand) ->
                            session.profile.name + "   " + clock(hand.ms) + "   " + hand.cards + "   " + hand.position + "   " + hand.action
                        }) {
                            val (record, hand) = matches[it]
                            model.review(record, record.frames.indexOfFirst { item -> item.ms == hand.ms })
                        }
                    }
                }
                addView(tile, LinearLayout.LayoutParams(cell - dp(1), cell - dp(1)).apply {
                    marginEnd = dp(1)
                    bottomMargin = dp(1)
                })
            }
        }
        add(HorizontalScrollView(this@rangePage).apply { addView(grid) }, gap = 14)
        label(if (entries.isEmpty()) "Open a replay and add one hand per deal to populate this chart."
            else "Tap a cell to open its hands. Swipe sideways for all ranks.", 14, muted, gap = 12)
        button("Back to journal", gap = 16) { model.home() }
    }
}
