package com.example.poker_app

import kotlin.math.*

data class Box(val x: Float, val y: Float, val w: Float, val h: Float) {
    val left get() = x - w / 2
    val top get() = y - h / 2

    fun fit(): Box {
        val width = w.coerceIn(.012f, 1f)
        val height = h.coerceIn(.012f, 1f)
        return Box(x.coerceIn(width / 2, 1 - width / 2),
            y.coerceIn(height / 2, 1 - height / 2), width, height)
    }

    fun inside(area: Box) = Box(area.left + x * area.w, area.top + y * area.h,
        w * area.w, h * area.h).fit()
}

enum class Slot(val label: String, val initial: Box) {
    POT("Pot", Box(.50f, .35f, .18f, .065f)),
    HERO("My stack", Box(.50f, .89f, .16f, .06f)),
    HERO_BET("My bet", Box(.50f, .66f, .13f, .055f)),
    LEFT("Left stack", Box(.18f, .25f, .16f, .06f)),
    LEFT_BET("Left bet", Box(.29f, .37f, .12f, .055f)),
    RIGHT("Right stack", Box(.82f, .25f, .16f, .06f)),
    RIGHT_BET("Right bet", Box(.71f, .37f, .12f, .055f)),
    FIRST("My card 1", Box(.463f, .76f, .068f, .12f)),
    SECOND("My card 2", Box(.537f, .76f, .068f, .12f)),
    FLOP1("Flop 1", Box(.342f, .50f, .074f, .14f)),
    FLOP2("Flop 2", Box(.421f, .50f, .074f, .14f)),
    FLOP3("Flop 3", Box(.500f, .50f, .074f, .14f)),
    TURN("Turn", Box(.579f, .50f, .074f, .14f)),
    RIVER("River", Box(.658f, .50f, .074f, .14f));

    val card get() = ordinal >= FIRST.ordinal
}

val slots = Slot.values().toList()
val board = slots.drop(Slot.FLOP1.ordinal)
typealias Regions = Map<Slot, Box>
typealias Readings = Map<Slot, String>
data class Profile(val name: String, val regions: Regions = slots.associateWith { it.initial },
                   val fourColors: Boolean = false)
data class Word(val text: String, val box: Box)
data class Snapshot(val ms: Long, val values: Readings)
data class Hand(val ms: Long, val cards: String, val action: String, val position: String)
data class Session(val source: Source, val profile: Profile, val frames: List<Snapshot>,
                   val hands: List<Hand> = emptyList(), val created: Long = System.currentTimeMillis())

private val number = Regex("""(?i)(?<![\w.])(?:\d{1,3}(?:[.,]\d{3})+|\d+)(?:[.,]\d+)?(?:\s*(?:bb|[km]))?(?![\w.,])""")
fun amount(text: String): String? = number.find(text)?.value?.trim()

fun cardCode(value: String): String? {
    val code = value.trim().uppercase().replace("10", "T").replace("♠", "S")
        .replace("♥", "H").replace("♦", "D").replace("♣", "C")
    if (!code.matches(Regex("[2-9TJQKA][SHDC]?"))) return null
    return code.take(1) + code.drop(1).lowercase()
}

const val ranks = "AKQJT98765432"

fun rangeKey(cards: String): String? {
    val pair = cards.trim().split(Regex("\\s+")).map { cardCode(it) ?: return null }
    if (pair.size != 2 || pair.any { it.length != 2 } || pair[0] == pair[1]) return null
    val (a, b) = pair.sortedBy { ranks.indexOf(it.first()) }
    return "" + a[0] + b[0] + when {
        a[0] == b[0] -> ""
        a[1] == b[1] -> "s"
        else -> "o"
    }
}

// Use each observation at most once. Leave unmatched slots at their previous locations.
fun calibrate(regions: Regions, words: List<Word>): Regions {
    data class Match(val slot: Slot, val word: Word, val score: Float)
    val potLabel = words.firstOrNull { it.text.contains("pot", true) }
    val matches = regions.flatMap { (slot, anchor) ->
        words.mapNotNull { word ->
            val box = word.box
            if (slot.card) {
                if (cardCode(word.text) == null) return@mapNotNull null
            } else if (amount(word.text) == null) return@mapNotNull null
            val distance = hypot((box.x - anchor.x) / anchor.w, (box.y - anchor.y) / anchor.h)
            val nearPot = slot == Slot.POT && potLabel != null &&
                abs(box.y - potLabel.box.y) < anchor.h && abs(box.x - potLabel.box.x) < anchor.w
            if (distance > (if (slot.card) .85f else 2f) && !nearPot) null
            else Match(slot, word, if (nearPot) -1f else distance)
        }
    }
    val used = mutableSetOf<Word>()
    val changed = mutableMapOf<Slot, Box>()
    for ((slot, word) in matches.sortedBy { it.score }) {
        if (slot in changed || !used.add(word)) continue
        val b = word.box
        val old = regions.getValue(slot)
        changed[slot] = if (slot.card) {
            // Rank text is usually in the upper half of the face.
            old.copy(x = b.x, y = b.y + old.h * .19f)
        } else Box(b.x, b.y, max(old.w * .8f, b.w * 1.4f), max(old.h, b.h * 1.55f))
        changed[slot] = changed.getValue(slot).fit()
    }
    return regions + changed
}
