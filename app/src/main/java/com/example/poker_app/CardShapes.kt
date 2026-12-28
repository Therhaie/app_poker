package com.example.poker_app

import android.graphics.*
import kotlin.math.*

// Small isolated ranks are often skipped by line OCR. Compare ink on a light face
// with glyphs rendered locally, without assuming that a red suit is always a heart.
internal object CardShapes {
    private const val side = 24
    private data class Glyph(val pixels: BooleanArray, val aspect: Float)

    private fun normalize(mask: BooleanArray, width: Int, top: Int, end: Int): Glyph? {
        var left = width
        var right = 0
        for (y in top until end) for (x in 0 until width) {
            if (mask[y * width + x]) {
                left = min(left, x)
                right = max(right, x + 1)
            }
        }
        val w = right - left
        val h = end - top
        if (w < 4 || h < 6) return null
        val pixels = BooleanArray(side * side) { i ->
            val x = left + ((i % side + .5f) * w / side).toInt()
            val y = top + ((i / side + .5f) * h / side).toInt()
            mask[y * width + x]
        }
        return Glyph(pixels, w.toFloat() / h)
    }

    private val templates by lazy {
        val image = Bitmap.createBitmap(160, 120, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 86f
            textAlign = Paint.Align.CENTER
        }
        val result = mutableListOf<Pair<Char, Glyph>>()
        for (face in listOf(Typeface.DEFAULT_BOLD, Typeface.DEFAULT, Typeface.create(Typeface.SERIF, Typeface.BOLD))) {
            paint.typeface = face
            for (ch in ranks + "♠♥♦♣") {
                canvas.drawColor(Color.WHITE)
                canvas.drawText(ch.toString(), 80f, 90f, paint)
                val mask = BooleanArray(160 * 120) { i -> Color.red(image.getPixel(i % 160, i / 160)) < 150 }
                val top = mask.indexOfFirst { it } / 160
                val end = mask.indexOfLast { it } / 160 + 1
                normalize(mask, 160, top, end)?.let { result.add(ch to it) }
            }
        }
        image.recycle()
        result
    }

    private fun identify(glyph: Glyph, available: String): Char? {
        val scores = mutableMapOf<Char, Float>()
        for ((ch, expected) in templates) {
            if (ch !in available) continue
            val diff = glyph.pixels.indices.count { glyph.pixels[it] != expected.pixels[it] }
            val score = diff.toFloat() / glyph.pixels.size + .10f * abs(glyph.aspect - expected.aspect)
            scores[ch] = min(scores[ch] ?: 1f, score)
        }
        val ranked = scores.entries.sortedBy { it.value }
        val best = ranked.firstOrNull() ?: return null
        if (best.value > .19f || (ranked.getOrNull(1)?.value ?: 1f) - best.value < .022f) return null
        return best.key
    }

    fun read(sheet: Bitmap, row: Int, split: Int, height: Int, fourColors: Boolean): String? {
        val width = sheet.width - split
        val pixels = IntArray(width * height)
        sheet.getPixels(pixels, 0, width, split, row * height, width, height)
        val ink = BooleanArray(pixels.size)
        val bands = mutableListOf<IntRange>()
        var start = -1
        fun white(i: Int): Boolean {
            val p = pixels[i]
            return minOf(Color.red(p), Color.green(p), Color.blue(p)) > 180
        }
        for (y in 0 until height) {
            val offset = y * width
            var l = offset
            var r = offset + width - 1
            while (l < r && !white(l)) l++
            while (r > l && !white(r)) r--
            var count = 0
            if (r - l > 12) for (i in l + 1 until r) {
                val p = pixels[i]
                if (minOf(Color.red(p), Color.green(p), Color.blue(p)) < 130) {
                    ink[i] = true
                    count++
                }
            }
            if (count >= 2 && start < 0) start = y
            if (count < 2 && start >= 0) {
                if (y - start >= 7) bands += start until y
                start = -1
            }
        }
        val first = bands.firstOrNull() ?: return null
        val rank = normalize(ink, width, first.first, first.last + 1)?.let { identify(it, ranks) } ?: return null
        val counts = IntArray(4)
        for (y in first) for (x in 0 until width) {
            val i = y * width + x
            if (!ink[i]) continue
            val pixel = pixels[i]
            val r = Color.red(pixel)
            val g = Color.green(pixel)
            val b = Color.blue(pixel)
            when {
                r > max(g, b) + 35 -> counts[0]++
                b > max(r, g) + 35 -> counts[1]++
                g > max(r, b) + 35 -> counts[2]++
                maxOf(r, g, b) < 95 -> counts[3]++
            }
        }
        val best = counts.indices.maxByOrNull { counts[it] } ?: return rank.toString()
        val clear = counts[best] > 15 && counts[best] >= counts.sum() * .8f
        if (fourColors && clear) return "$rank" + "hdcs"[best]
        val candidates = when {
            clear && best == 0 -> "♥♦"
            clear && best == 3 -> "♠♣"
            else -> "♠♥♦♣"
        }
        val second = bands.getOrNull(1) ?: return rank.toString()
        val suit = normalize(ink, width, second.first, second.last + 1)?.let { identify(it, candidates) }
        return if (suit == null) rank.toString() else cardCode("$rank$suit")
    }
}
