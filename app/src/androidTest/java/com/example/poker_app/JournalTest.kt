package com.example.poker_app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class JournalTest {
    @Test fun reloadProfileAndReplayAfterSavingCorrections() {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        val context = object : android.content.ContextWrapper(target) {
            override fun getNoBackupFilesDir() = File(cacheDir, "test-replays").apply { mkdirs() }
        }
        val file = File.createTempFile("test", ".mp4", context.noBackupFilesDir)
        val source = Source(file, 10000)
        val initial = Profile(file.name, fourColors = true)
        val profile = initial.copy(regions = initial.regions + (Slot.LEFT_BET to Box(.2f, .4f, .1f, .08f)))
        val hand = Hand(4000L, "Qs Th", "Raise", "BTN")
        val session = Session(source, profile, listOf(Snapshot(0L, emptyMap()),
            Snapshot(4000L, mapOf(Slot.POT to "5 BB", Slot.FIRST to "Qs", Slot.SECOND to "Th"))), listOf(hand))
        val journal = Journal(context)
        try {
            journal.saveProfile(initial)
            journal.saveProfile(profile)
            journal.save(session)
            val reopened = Journal(context)
            assertEquals(profile, reopened.profiles().single { it.name == profile.name })
            assertEquals(session, reopened.sessions().single { it.source == source })
        } finally {
            journal.delete(source)
        }
        assertFalse(file.exists())
        assertFalse(journal.sessions().any { it.source == source })
    }
}
