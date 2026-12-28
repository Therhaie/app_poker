package com.example.poker_app

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.*
import kotlinx.coroutines.*
import java.io.File

enum class Page { LOADING, HOME, CALIBRATE, REVIEW, PLAYER, RANGE }

class ReplayModel(application: Application) : AndroidViewModel(application) {
    private val app = application
    private val journal = Journal(app)
    private val prefs = app.getSharedPreferences("spin", 0)
    val page = MutableLiveData(Page.HOME)
    val progress = MutableLiveData<String>()
    var message: String? = null
    var folder: Uri? = prefs.getString("folder", null)?.let(Uri::parse)
        private set
    var selectedName = prefs.getString("profile", null)
    var profiles = emptyList<Profile>()
    var sessions = emptyList<Session>()
    var video = false
    lateinit var source: Source
    lateinit var layout: Profile
    var picture: Bitmap? = null
    var calibrationTime = 0L
    var regionIndex = 0
    lateinit var session: Session
    var current = 0
    var playTime = 0L
    val edits = mutableMapOf<Slot, String>()
    var action = "Unknown"
    var position = "Unknown"
    var actionFilter = "All"
    var seatFilter = "All"
    private var task: Job? = null

    init {
        work("Opening journal") {
            profiles = journal.profiles()
            sessions = journal.sessions()
            Page.HOME
        }
    }

    private fun work(title: String, block: suspend () -> Page) {
        val previous = page.value ?: Page.HOME
        if (previous == Page.LOADING) return
        progress.value = title
        page.value = Page.LOADING
        task = viewModelScope.launch {
            val next = try {
                withContext(Dispatchers.IO) { block() }
            } catch (e: CancellationException) {
                previous
            } catch (e: Exception) {
                message = "Could not finish. " + (e.localizedMessage?.take(140) ?: "Check the media or folder.")
                previous
            }
            page.value = next
        }
    }

    fun setFolder(uri: Uri?) {
        folder = uri
        prefs.edit().putString("folder", uri?.toString()).apply()
        page.value = Page.HOME
    }

    fun importProfile(uri: Uri) = work("Reading profile") {
        selectedName = journal.loadProfile(uri).name
        profiles = journal.profiles()
        Page.HOME
    }

    fun sample() = work("Drawing sample table") {
        val image = sampleTable()
        val file = File.createTempFile("sample", ".jpg", app.noBackupFilesDir)
        file.outputStream().use { check(image.compress(Bitmap.CompressFormat.JPEG, 98, it)) }
        layout = Profile("Sample", fourColors = true)
        source = Source(file, 0)
        picture = image
        calibrationTime = 0
        regionIndex = 0
        suggest()
        Page.CALIBRATE
    }

    fun open(uri: Uri, isVideo: Boolean, temp: File? = null) = work("Preparing table") {
        val input = try { app.importTable(uri, isVideo) } finally { temp?.delete() }
        try {
            val frame = Frames(input.file).use { it.at(0) }
            val saved = profiles.find { it.name == selectedName }
            layout = saved ?: Profile("Spin " + (profiles.size + 1))
            source = input
            picture = frame
            calibrationTime = 0
            regionIndex = 0
            if (saved == null) suggest()
            Page.CALIBRATE
        } catch (e: Exception) {
            input.file.delete()
            throw e
        }
    }

    private fun suggest() {
        val previous = layout.regions
        val regions = runCatching { TableReader().use { it.suggest(requireNotNull(picture), previous) } }
            .getOrElse {
                message = "Auto placement unavailable. Draw the regions manually."
                return
            }
        val count = slots.count { regions[it] != previous[it] }
        message = if (count == 0) "No clear anchors found. Adjust the boxes manually."
            else "Adjusted $count regions. Check the highlighted areas."
        layout = layout.copy(regions = regions)
    }

    fun realign() = work("Finding cards and amounts") { suggest(); Page.CALIBRATE }

    fun changeReference(ms: Long) = work("Loading reference") {
        picture = Frames(source.file).use { it.at(ms) }
        calibrationTime = ms
        Page.CALIBRATE
    }

    fun discard() = work("Discarding local copy") {
        journal.delete(source)
        picture = null
        Page.HOME
    }

    fun analyze() = work("Saving layout") {
        val profile = layout.copy(name = layout.name.trim())
        val changed = profiles.none { it == profile }
        journal.saveProfile(profile)
        if (!source.file.name.startsWith("sample")) {
            selectedName = profile.name
            prefs.edit().putString("profile", selectedName).apply()
        }
        profiles = journal.profiles()
        if (changed) folder?.let { dir ->
            runCatching { journal.export(profile, dir) }.onFailure {
                message = "Profile saved locally. Could not write to the selected folder."
            }
        }
        val times = sampleTimes(source.duration)
        val results = mutableListOf<Snapshot>()
        var failures = 0
        Frames(source.file).use { media ->
            TableReader().use { reader ->
                for ((i, ms) in times.withIndex()) {
                    currentCoroutineContext().ensureActive()
                    progress.postValue("Scanning " + (i + 1) + " of " + times.size + "   •   " + clock(ms))
                    val image = if (ms == calibrationTime) picture else runCatching { media.at(ms) }.getOrNull()
                    if (image == null) { failures++; continue }
                    val values = runCatching { reader.read(image, profile) }.getOrElse {
                        failures++
                        emptyMap()
                    }
                    results += Snapshot(ms, values)
                    if (image !== picture) image.recycle()
                }
            }
        }
        if (results.isEmpty()) error("No readable frames.")
        if (failures > 0) message = listOfNotNull(message, "Scan failed on $failures frame(s). Check the source.").joinToString(" ")
        val record = Session(source, profile, results)
        val preview = Frames(source.file).use { it.at(results.first().ms) }
        persist(record)
        display(record, 0, preview)
    }

    private fun persist(record: Session) {
        journal.save(record)
        sessions = (sessions.filterNot { it.source.id == record.source.id } + record).sortedByDescending { it.created }
        session = record
    }

    private fun display(record: Session, index: Int, frame: Bitmap): Page {
        session = record
        current = index
        picture = frame
        val sample = record.frames[index]
        edits.clear()
        edits.putAll(sample.values)
        val hand = record.hands.find { it.ms == sample.ms }
        action = hand?.action ?: "Unknown"
        position = hand?.position ?: "Unknown"
        return Page.REVIEW
    }

    fun review(record: Session, index: Int) = work("Loading snapshot") {
        display(record, index, Frames(record.source.file).use { it.at(record.frames[index].ms) })
    }

    fun scanMoment(ms: Long) = work("Reading this moment") {
        val image = Frames(session.source.file).use { it.at(ms) }
        val saved = session.frames.find { it.ms == ms }
        val frame = saved ?: Snapshot(ms, TableReader().use { it.read(image, session.profile) })
        if (saved == null) persist(session.copy(frames = (session.frames + frame).sortedBy { it.ms }))
        display(session, session.frames.indexOf(frame), image)
    }

    fun values() = edits.mapValues { (slot, text) ->
        if (slot.card) cardCode(text) ?: text.trim() else text.trim()
    }.filterValues { it.isNotBlank() }

    fun cards() = listOf(Slot.FIRST, Slot.SECOND).joinToString(" ") { values()[it].orEmpty() }
    fun marked() = session.hands.find { it.ms == session.frames[current].ms }

    fun saveFrame(mark: Boolean) = work("Saving snapshot") {
        val frames = session.frames.toMutableList()
        val ms = frames[current].ms
        frames[current] = Snapshot(ms, values())
        val hands = session.hands.filterNot { it.ms == ms }.toMutableList()
        if (mark) hands += Hand(ms, cards(), action, position)
        persist(session.copy(frames = frames, hands = hands.sortedBy { it.ms }))
        message = if (mark) "Hand saved to range." else "Snapshot saved."
        display(session, current, requireNotNull(picture))
    }

    fun remove() = work("Deleting replay") {
        journal.delete(session.source)
        sessions = sessions.filterNot { it.source == session.source }
        homePage()
    }

    private fun homePage(): Page {
        picture = null
        return Page.HOME
    }

    fun home() { page.value = homePage() }
}
