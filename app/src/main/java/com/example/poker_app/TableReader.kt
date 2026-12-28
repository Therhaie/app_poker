package com.example.poker_app

import android.graphics.*
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.Closeable
import kotlin.math.*

// All recognition and bitmap preparation run on the worker dispatcher.
class TableReader : Closeable {
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    private fun words(image: Bitmap): List<Word> {
        val text = Tasks.await(recognizer.process(InputImage.fromBitmap(image, 0)))
        val w = image.width.toFloat()
        val h = image.height.toFloat()
        return text.textBlocks.flatMap { it.lines }.flatMap { it.elements }.mapNotNull { element ->
            val rect = element.boundingBox ?: return@mapNotNull null
            Word(element.text, Box(rect.exactCenterX() / w, rect.exactCenterY() / h,
                rect.width() / w, rect.height() / h))
        }
    }

    fun suggest(image: Bitmap, regions: Regions) = calibrate(regions, words(image))

    // One OCR request per frame. Each row pairs an amount crop with a card crop.
    private val height = 152
    private val split = 440
    private val width = 640
    private val sheet = Bitmap.createBitmap(width, height * 7, Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(sheet)
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)

    fun read(image: Bitmap, profile: Profile): Readings {
        canvas.drawColor(Color.DKGRAY)
        for ((slot, b) in profile.regions) {
            val left = (b.left * image.width).toInt().coerceIn(0, image.width - 1)
            val top = (b.top * image.height).toInt().coerceIn(0, image.height - 1)
            val crop = Rect(left, top, ((b.left + b.w) * image.width).roundToInt().coerceIn(left + 1, image.width),
                ((b.top + b.h) * image.height).roundToInt().coerceIn(top + 1, image.height))
            val centerX = if (slot.card) (split + width) / 2f else split / 2f
            val centerY = (slot.ordinal % 7 + .5f) * height
            val maxWidth = if (slot.card) width - split else split
            val scale = min((maxWidth - 32f) / crop.width(), (height - 28f) / crop.height())
            val dx = crop.width() * scale / 2
            val dy = crop.height() * scale / 2
            canvas.drawBitmap(image, crop, RectF(centerX - dx, centerY - dy, centerX + dx, centerY + dy), paint)
        }
        val grouped = words(sheet).groupBy {
            val row = (it.box.y * 7).toInt().coerceIn(0, 6)
            slots[row + if (it.box.x * width < split) 0 else 7]
        }
        return buildMap {
            for (slot in slots.filter { it.card }) {
                CardShapes.read(sheet, slot.ordinal % 7, split, height, profile.fourColors)?.let { put(slot, it) }
            }
            for ((slot, group) in grouped) {
                val shape = get(slot)
                if (shape?.length == 2) continue
                val ordered = group.sortedBy { it.box.x }
                if (!slot.card) {
                    val text = ordered.joinToString(" ") { it.text }
                    amount(text)?.let { put(slot, it) }
                    continue
                }
                val rank = ordered.firstOrNull { cardCode(it.text) != null } ?: continue
                val code = cardCode(rank.text) ?: continue
                val suit = ordered.firstNotNullOfOrNull { word ->
                    if (word.text in listOf("♠", "♥", "♦", "♣")) cardCode("A" + word.text)?.last() else null
                } ?: if (profile.fourColors) suitColor(rank.box) else null
                if (shape == null || shape == code.take(1)) {
                    put(slot, if (code.length == 1 && suit != null) code + suit else code)
                }
            }
        }
    }

    // Standard four-colour faces use a red heart, blue diamond, green club and black spade.
    private fun suitColor(box: Box): Char? {
        val counts = IntArray(4)
        val hsv = FloatArray(3)
        val x0 = (box.left * width).roundToInt().coerceAtLeast(0)
        val y0 = (box.top * sheet.height).roundToInt().coerceAtLeast(0)
        val x1 = ((box.left + box.w) * width).roundToInt().coerceAtMost(width)
        val y1 = ((box.top + box.h) * sheet.height).roundToInt().coerceAtMost(sheet.height)
        var whites = 0
        for (x in x0 until x1) for (y in y0 until y1) {
            Color.colorToHSV(sheet.getPixel(x, y), hsv)
            when {
                hsv[2] < .26f && hsv[1] < .45f -> counts[3]++
                hsv[1] < .25f && hsv[2] > .8f -> whites++
                hsv[1] < .4f || hsv[2] < .28f -> continue
                hsv[0] < 20 || hsv[0] > 335 -> counts[0]++
                hsv[0] in 185f..255f -> counts[1]++
                hsv[0] in 80f..165f -> counts[2]++
            }
        }
        val area = (x1 - x0) * (y1 - y0)
        val best = counts.indices.maxByOrNull { counts[it] } ?: return null
        if (whites < area * .08 || counts[best] < max(10.0, area * .08) ||
            counts[best] < counts.sum() * .70) return null
        return "hdcs"[best]
    }

    override fun close() {
        recognizer.close()
        sheet.recycle()
    }
}

// Bound the initial pass for long recordings. The reviewer can scan any additional time.
fun sampleTimes(duration: Long): List<Long> {
    if (duration <= 0) return listOf(0L)
    val interval = max(2000L, (duration + 239) / 240)
    return (0L until duration step interval).toList()
}
