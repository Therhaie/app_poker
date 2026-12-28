package com.example.poker_app

import android.graphics.*

/** A fictional three-handed deal for exploring the scanner without a recording. */
fun sampleTable(): Bitmap {
    val bitmap = Bitmap.createBitmap(1600, 1000, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }
    canvas.drawColor(ink)
    paint.color = Color.rgb(53, 105, 94)
    canvas.drawOval(62f, 104f, 1538f, 912f, paint)
    paint.color = Color.rgb(15, 75, 65)
    canvas.drawOval(80f, 122f, 1520f, 894f, paint)
    fun text(value: String, x: Float, y: Float, color: Int, size: Float) {
        paint.color = color
        paint.textSize = size
        canvas.drawText(value, x, y - (paint.ascent() + paint.descent()) / 2, paint)
    }
    text("SPIN    /    SAMPLE", 800f, 68f, mint, 32f)
    val amounts = listOf("120", "460", "40", "350", "40", "570", "40")
    for ((i, amount) in amounts.withIndex()) {
        val slot = slots[i]
        val x = slot.initial.x * bitmap.width
        val y = slot.initial.y * bitmap.height
        paint.color = ink
        canvas.drawRoundRect(x - 100, y - 32, x + 100, y + 32, 24f, 24f, paint)
        text(amount, x, y, white, 40f)
        if (slot == Slot.POT) text("POT", x, y - 59, mint, 26f)
    }
    for ((slot, value) in listOf(Slot.FIRST to "A♥", Slot.SECOND to "K♦", Slot.FLOP1 to "8♣",
        Slot.FLOP2 to "Q♠", Slot.FLOP3 to "3♦", Slot.TURN to "6♥", Slot.RIVER to "J♣")) {
        val color = when (value.last()) {
            '♥' -> Color.rgb(204, 34, 54)
            '♦' -> Color.rgb(28, 89, 190)
            '♣' -> Color.rgb(16, 134, 74)
            else -> Color.BLACK
        }
        val x = slot.initial.x * bitmap.width
        val y = slot.initial.y * bitmap.height
        paint.color = Color.WHITE
        canvas.drawRoundRect(x - 49, y - 58, x + 49, y + 58, 10f, 10f, paint)
        text(value.take(1), x, y - 21, color, 61f)
        text(value.drop(1), x, y + 29, color, 36f)
    }
    return bitmap
}
