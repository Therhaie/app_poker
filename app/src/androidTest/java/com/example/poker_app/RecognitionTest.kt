package com.example.poker_app

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RecognitionTest {
    @Test fun scanSample() {
        val dir = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val file = java.io.File.createTempFile("table", ".jpg", dir)
        val image = try {
            file.outputStream().use { sampleTable().compress(android.graphics.Bitmap.CompressFormat.JPEG, 98, it) }
            Frames(file).use { it.at(0) }
        } finally {
            file.delete()
        }
        val initial = Profile("Sample", fourColors = true)
        TableReader().use { reader ->
            val regions = reader.suggest(image, initial.regions)
            val values = reader.read(image, initial.copy(regions = regions))
            Log.i("SpinTest", values.toString())
            assertEquals("Pot in $values", "120", values[Slot.POT])
            assertEquals("Stack in $values", "460", values[Slot.HERO])
            assertEquals("Bet in $values", "40", values[Slot.RIGHT_BET])
            assertEquals("First card in $values", "Ah", values[Slot.FIRST])
            assertEquals("Second card in $values", "Kd", values[Slot.SECOND])
            assertEquals(listOf("8c", "Qs", "3d", "6h", "Jc"), board.map { values[it] })
            assertEquals("350", values[Slot.LEFT])
            assertEquals("570", values[Slot.RIGHT])
            assertEquals("40", values[Slot.LEFT_BET])
            assertEquals("40", values[Slot.HERO_BET])
        }
    }
}
