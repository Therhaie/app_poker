package com.example.poker_app

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private fun Profile.json() = JSONObject().apply {
    put("version", 1)
    put("name", name)
    put("fourColors", fourColors)
    put("regions", JSONObject().apply {
        regions.forEach { (slot, b) ->
            put(slot.name, JSONArray(listOf(b.x, b.y, b.w, b.h)))
        }
    })
}

private fun readProfile(json: JSONObject): Profile {
    require(json.getInt("version") == 1)
    val name = json.getString("name").trim()
    require(name.length in 1..60)
    val regions = json.getJSONObject("regions")
    return Profile(name, slots.associateWith {
        val array = regions.getJSONArray(it.name)
        val (x, y, w, h) = List(4) { i -> array.getDouble(i).toFloat().also { n -> require(n in 0f..1f) } }
        require(w > 0 && h > 0)
        Box(x, y, w, h).fit()
    }, json.getBoolean("fourColors"))
}

private fun File.save(json: JSONObject) {
    val atomic = AtomicFile(this)
    val stream = atomic.startWrite()
    try {
        stream.write(json.toString().toByteArray())
        atomic.finishWrite(stream)
    } catch (e: Exception) {
        atomic.failWrite(stream)
        throw e
    }
}

class Journal(private val context: Context) {
    private val dir = context.noBackupFilesDir
    private val resolver = context.contentResolver
    private val layouts = File(dir, "layouts").apply { mkdirs() }

    fun profiles() = layouts.listFiles().orEmpty().filter { it.extension == "json" }
        .mapNotNull { runCatching { readProfile(JSONObject(it.readText())) }.getOrNull() }
        .sortedBy { it.name }

    fun saveProfile(profile: Profile) {
        val filename = Uri.encode(profile.name).take(180) + "-" + profile.name.hashCode() + ".json"
        File(layouts, filename).save(profile.json())
    }

    fun loadProfile(uri: Uri): Profile {
        val text = requireNotNull(resolver.openInputStream(uri)).bufferedReader().use { reader ->
            val buffer = CharArray(65536)
            var size = 0
            while (size < buffer.size) {
                val n = reader.read(buffer, size, buffer.size - size)
                if (n < 0) break
                size += n
            }
            require(size < buffer.size)
            String(buffer, 0, size)
        }
        return readProfile(JSONObject(text)).also { saveProfile(it) }
    }

    // Create a separate revision. Never replace another document in the selected tree.
    fun export(profile: Profile, folder: Uri) {
        val parent = DocumentsContract.buildDocumentUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
        val name = profile.name.replace(Regex("[^A-Za-z0-9 _-]"), "_") + "-" + System.currentTimeMillis() + ".json"
        val file = requireNotNull(DocumentsContract.createDocument(resolver, parent, "application/json", name))
        requireNotNull(resolver.openOutputStream(file)).bufferedWriter().use { it.write(profile.json().toString(2)) }
    }

    fun save(session: Session) {
        val json = JSONObject().apply {
            put("created", session.created)
            put("source", session.source.file.name)
            put("duration", session.source.duration)
            put("profile", session.profile.json())
            put("frames", JSONArray(session.frames.map { frame ->
                JSONObject().put("ms", frame.ms).put("values",
                    JSONObject(frame.values.mapKeys { it.key.name }))
            }))
            put("hands", JSONArray(session.hands.map {
                JSONObject().put("ms", it.ms).put("cards", it.cards)
                    .put("action", it.action).put("position", it.position)
            }))
        }
        File(dir, session.source.id + ".json").save(json)
    }

    fun sessions(): List<Session> = dir.listFiles().orEmpty().filter { it.extension == "json" }
        .mapNotNull { file ->
            runCatching {
                val json = JSONObject(String(AtomicFile(file).readFully()))
                val source = Source(File(dir, json.getString("source")), json.getLong("duration"))
                require(source.file.isFile)
                val frames = json.getJSONArray("frames")
                val hands = json.getJSONArray("hands")
                Session(source, readProfile(json.getJSONObject("profile")), List(frames.length()) { i ->
                    val frame = frames.getJSONObject(i)
                    val data = frame.getJSONObject("values")
                    Snapshot(frame.getLong("ms"), slots.filter { data.has(it.name) }
                        .associateWith { data.getString(it.name) })
                }, List(hands.length()) { i ->
                    val hand = hands.getJSONObject(i)
                    Hand(hand.getLong("ms"), hand.getString("cards"), hand.getString("action"), hand.getString("position"))
                }, json.getLong("created"))
            }.getOrNull()
        }.sortedByDescending { it.created }

    fun delete(source: Source) {
        check(!source.file.exists() || source.file.delete())
        AtomicFile(File(dir, source.id + ".json")).delete()
    }
}
