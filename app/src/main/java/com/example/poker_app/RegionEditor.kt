package com.example.poker_app

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import kotlin.math.*

class RegionEditor(context: Context, private val frame: Bitmap, regions: Regions,
                   private val onChange: (Regions) -> Unit) : View(context) {
    var regions = regions
        set(value) { field = value; invalidate() }
    // A null selection lets the user outline the whole table in a larger screenshot.
    var selected: Slot? = Slot.POT
        set(value) { field = value; invalidate() }
    private val bounds = RectF()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private var startX = 0f
    private var startY = 0f
    private var before = regions

    init {
        contentDescription = "Table regions. Drag between two corners to set the selected area."
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val scale = min(w.toFloat() / frame.width, h.toFloat() / frame.height)
        val dx = (w - frame.width * scale) / 2
        val dy = (h - frame.height * scale) / 2
        bounds.set(dx, dy, w - dx, h - dy)
    }

    override fun onDraw(canvas: Canvas) {
        paint.color = white
        canvas.drawBitmap(frame, null, bounds, paint)
        for ((slot, b) in regions) {
            val x = bounds.left + b.left * bounds.width()
            val y = bounds.top + b.top * bounds.height()
            val rect = RectF(x, y, x + b.w * bounds.width(), y + b.h * bounds.height())
            val active = slot == selected
            paint.color = if (active) gold else mint
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = context.dp(if (active) 3 else 1).toFloat()
            canvas.drawRect(rect, paint)
            paint.style = Paint.Style.FILL
            if (active) {
                paint.textSize = context.dp(12).toFloat()
                paint.setShadowLayer(4f, 1f, 1f, Color.BLACK)
                canvas.drawText(slot.label, x, max(y - 3, bounds.top + paint.textSize), paint)
                paint.clearShadowLayer()
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = ((event.x - bounds.left) / bounds.width()).coerceIn(0f, 1f)
        val y = ((event.y - bounds.top) / bounds.height()).coerceIn(0f, 1f)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!bounds.contains(event.x, event.y)) return false
                parent.requestDisallowInterceptTouchEvent(true)
                startX = x
                startY = y
                before = regions
            }
            MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP -> {
                val slot = selected
                val box = Box((startX + x) / 2, (startY + y) / 2, abs(x - startX), abs(y - startY))
                if (box.w >= .012f && box.h >= .012f) {
                    regions = if (slot == null) slots.associateWith { it.initial.inside(box) }
                    else before + (slot to box)
                } else if (slot != null && event.actionMasked == MotionEvent.ACTION_UP) {
                    regions = before + (slot to before.getValue(slot).copy(x = x, y = y).fit())
                }
                if (event.actionMasked == MotionEvent.ACTION_UP) {
                    parent.requestDisallowInterceptTouchEvent(false)
                    onChange(regions)
                    performClick()
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                regions = before
                parent.requestDisallowInterceptTouchEvent(false)
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
