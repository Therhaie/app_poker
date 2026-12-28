package com.example.poker_app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.*
import androidx.activity.addCallback
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.io.File
import java.text.DateFormat
import java.util.Date

class MainActivity : AppCompatActivity() {
    val model: ReplayModel by viewModels()
    private var status: TextView? = null
    var player: VideoView? = null

    private val camera = registerForActivityResult(StartActivityForResult()) { result ->
        val data = result.data
        val name = data?.getStringExtra("file")
        if (result.resultCode == RESULT_OK && name != null) {
            val file = File(cacheDir, name)
            model.open(Uri.fromFile(file), data.getBooleanExtra("video", false), file)
        }
    }
    private val photo = registerForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) model.open(uri, false)
    }
    private val video = registerForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) model.open(uri, true)
    }
    private val json = registerForActivityResult(OpenDocument()) { uri ->
        if (uri != null) model.importProfile(uri)
    }
    private val folder = registerForActivityResult(OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                model.setFolder(uri)
            }.onFailure { toast("Choose a folder with write access.") }
        }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        onBackPressedDispatcher.addCallback(this) {
            when (model.page.value) {
                Page.CALIBRATE -> confirm("Discard this import?", "Your original media will stay intact.", "Discard") {
                    model.discard()
                }
                Page.REVIEW -> leaveReview { model.home() }
                Page.RANGE -> model.home()
                Page.PLAYER -> model.page.value = Page.REVIEW
                Page.LOADING -> toast("Please wait for processing to finish.")
                else -> finish()
            }
        }
        model.progress.observe(this) { status?.text = it }
        model.page.observe(this) { page ->
            player?.stopPlayback()
            player = null
            status = null
            when (page) {
                Page.HOME -> library()
                Page.CALIBRATE -> calibration()
                Page.REVIEW -> reviewPage()
                Page.PLAYER -> playPage()
                Page.RANGE -> rangePage()
                Page.LOADING -> {
                    val body = column(24)
                    body.gravity = Gravity.CENTER
                    body.add(ProgressBar(this))
                    status = body.label(model.progress.value.orEmpty(), 17, mint, true, 16)
                    status?.gravity = Gravity.CENTER
                    install(body)
                }
            }
            model.message?.let { toast(it); model.message = null }
        }
    }

    override fun onPause() {
        player?.let {
            if (it.duration > 0) model.playTime = it.currentPosition.toLong()
            it.pause()
        }
        super.onPause()
    }

    fun page(title: String, subtitle: String, build: LinearLayout.() -> Unit) {
        val body = column(18)
        body.label("SPIN   /   REPLAY", 12, mint, true)
        body.label(title, 30, white, true, 10)
        body.label(subtitle, 14, muted)
        body.build()
        val scroll = ScrollView(this).apply { addView(body, MATCH, WRAP) }
        install(scroll)
    }

    fun choose(title: String, options: List<String>, select: (Int) -> Unit) {
        MaterialAlertDialogBuilder(this).setTitle(title).setItems(options.toTypedArray()) { _, i ->
            select(i)
        }.show()
    }

    fun confirm(title: String, detail: String, accept: String, action: () -> Unit) {
        MaterialAlertDialogBuilder(this).setTitle(title).setMessage(detail).setNegativeButton("Cancel", null)
            .setPositiveButton(accept) { _, _ -> action() }.show()
    }

    private fun library(): Unit = page("Hand journal", "3-player Spin   /   Texas Hold’em") {
        val profile = model.profiles.find { it.name == model.selectedName }
        panel {
            label("NEW REPLAY", 12, mint, true)
            row(10) {
                button("Photo", !model.video) { model.video = false; library() }
                button("Video", model.video, 8) { model.video = true; library() }
            }
            label(if (model.video) "Record silently or import a clip for a timeline of table snapshots."
                else "Capture one table state or select a screenshot.", 15, muted)
            button("Layout  •  " + (profile?.name ?: "Auto-calibrate"), gap = 12) {
                choose("Table layout", listOf("New • Auto-calibrate") + model.profiles.map { it.name }) {
                    model.selectedName = model.profiles.getOrNull(it - 1)?.name
                    library()
                }
            }
            row {
                button(if (model.video) "Record" else "Take photo", true) {
                    camera.launch(Intent(this@MainActivity, CaptureActivity::class.java).putExtra("video", model.video))
                }
                button("Gallery", gap = 8) {
                    if (model.video) video.launch(PickVisualMediaRequest(PickVisualMedia.VideoOnly))
                    else photo.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
                }
            }
            label("Media stays in this app. Keep the table in the same position throughout a clip.", 13, muted)
        }
        if (!model.video) button("Try a sample table", gap = 8) { model.sample() }
        val count = model.sessions.sumOf { it.hands.size }
        button("My range   •   $count saved hands", gap = 14) { model.page.value = Page.RANGE }
        panel {
            label("TABLE PROFILES", 12, mint, true)
            label(model.folder?.let { "Copy new and changed profiles to " + it.lastPathSegment?.substringAfter(':') }
                ?: "Saved on this device. Choose a folder for JSON copies.", 14, muted)
            row(6) {
                button("Choose folder") { folder.launch(model.folder) }
                button("Import JSON", gap = 8) { json.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
            }
            if (model.folder != null) button("Stop folder copies") { model.setFolder(null) }
        }
        label("Replays", 22, white, true, 22)
        if (model.sessions.isEmpty()) label("Your photos and video timelines will appear here.", 15, muted)
        for (record in model.sessions) {
            panel {
                label(record.profile.name, 18, white, true)
                label(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                    .format(Date(record.created)), 14, muted)
                val kind = if (record.source.video) "Video  " + clock(record.source.duration) else "Photo"
                label(kind + "    •    " + record.frames.size + " snapshots    •    " + record.hands.size + " hands", 13, mint)
                button("Open replay", gap = 6) { model.review(record, 0) }
            }
        }
    }

    private fun calibration() = page("Table layout", "Gold shows the selected region. Tap to move it or drag from corner to corner to resize it.") {
        val editor = RegionEditor(this@MainActivity, requireNotNull(model.picture), model.layout.regions) {
            model.layout = model.layout.copy(regions = it)
        }
        val names = listOf("Whole table") + slots.map { it.label }
        editor.selected = slots.getOrNull(model.regionIndex - 1)
        val picker = button(names[model.regionIndex] + "  ▾", gap = 10) {}
        picker.setOnClickListener {
            choose("Select a region", names) {
                model.regionIndex = it
                picker.text = names[it] + "  ▾"
                editor.selected = slots.getOrNull(it - 1)
            }
        }
        val aspect = requireNotNull(model.picture).run { height.toFloat() / width }
        val display = resources.displayMetrics
        add(editor, height = ((display.widthPixels - dp(36)) * aspect).toInt()
            .coerceIn(dp(175), maxOf(dp(200), (display.heightPixels * .64f).toInt())))
        row {
            button("Auto-align") { model.realign() }
            button("Reset boxes", gap = 8) {
                model.layout = model.layout.copy(regions = Profile("").regions)
                editor.regions = model.layout.regions
            }
        }
        if (model.source.video) {
            val time = label("Reference frame   " + clock(model.calibrationTime), 14, mint)
            add(SeekBar(this@MainActivity).apply {
                max = 1000
                progress = (model.calibrationTime * max / model.source.duration).toInt()
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(bar: SeekBar, p: Int, user: Boolean) {
                        time.text = "Reference frame   " + clock(model.source.duration * p / bar.max)
                    }
                    override fun onStartTrackingTouch(bar: SeekBar) {}
                    override fun onStopTrackingTouch(bar: SeekBar) {
                        model.changeReference(model.source.duration * bar.progress / bar.max)
                    }
                })
            })
        }
        label("Outline the whole table first if it fills only part of the picture. Keep one amount or card per box. Auto-align uses visible text.", 14, muted)
        panel {
            label("PROFILE NAME", 12, mint, true)
            field("Name this table", model.layout.name).doAfterTextChanged {
                model.layout = model.layout.copy(name = it.toString())
            }
            add(CheckBox(this@MainActivity).apply {
                text = "Four-color deck (blue ♦, green ♣)"
                isChecked = model.layout.fourColors
                setOnCheckedChangeListener { _, checked -> model.layout = model.layout.copy(fourColors = checked) }
            })
            label("Reuse the name to update a layout, or rename it to keep both.", 13, muted)
            button("Save layout & scan", true, 8) {
                if (model.layout.name.trim().length !in 1..60) toast("Enter a name of 1–60 characters.")
                else model.analyze()
            }
        }
    }
}
