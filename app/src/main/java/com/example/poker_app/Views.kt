package com.example.poker_app

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.button.MaterialButton

val ink = Color.rgb(11, 21, 26)
val surface = Color.rgb(24, 41, 47)
val mint = Color.rgb(128, 231, 190)
val muted = Color.rgb(167, 189, 195)
val white = Color.rgb(244, 249, 249)
val gold = Color.rgb(255, 202, 125)
const val MATCH = -1
const val WRAP = -2

fun Context.dp(value: Int) = (value * resources.displayMetrics.density).toInt()
fun Context.toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

fun AppCompatActivity.install(content: View) {
    WindowCompat.setDecorFitsSystemWindows(window, false)
    val root = FrameLayout(this)
    root.setBackgroundColor(ink)
    root.addView(content, MATCH, MATCH)
    ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
        val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or
            WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime())
        view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
        insets
    }
    setContentView(root)
    ViewCompat.requestApplyInsets(root)
}

fun Context.column(pad: Int = 0) = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    val p = dp(pad)
    setPadding(p, p, p, p)
}

fun LinearLayout.add(child: View, weight: Float = 0f, height: Int = WRAP, gap: Int = 0) {
    val width = if (orientation == LinearLayout.VERTICAL) MATCH else if (weight > 0) 0 else WRAP
    val params = LinearLayout.LayoutParams(width, height, weight)
    if (orientation == LinearLayout.VERTICAL) params.topMargin = context.dp(gap)
    else params.marginStart = context.dp(gap)
    addView(child, params)
}

fun LinearLayout.row(gap: Int = 0, build: LinearLayout.() -> Unit) =
    LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        this@row.add(this, gap = gap)
        build()
    }

fun LinearLayout.panel(build: LinearLayout.() -> Unit) =
    context.column(16).apply {
        background = GradientDrawable().apply {
            setColor(surface)
            cornerRadius = context.dp(18).toFloat()
        }
        this@panel.add(this, gap = 14)
        build()
    }

fun LinearLayout.label(value: String, size: Int = 15, color: Int = white,
                       bold: Boolean = false, gap: Int = 5, weight: Float = 0f) =
    TextView(context).apply {
        text = value
        textSize = size.toFloat()
        setTextColor(color)
        if (bold) setTypeface(Typeface.DEFAULT, Typeface.BOLD)
        this@label.add(this, weight, gap = gap)
    }

fun LinearLayout.button(title: String, primary: Boolean = false, gap: Int = 0,
                        click: () -> Unit) = MaterialButton(context).apply {
    text = title
    textSize = 14f
    isAllCaps = false
    minWidth = 0
    minimumWidth = 0
    minimumHeight = context.dp(52)
    setPadding(context.dp(8), context.dp(8), context.dp(8), context.dp(8))
    cornerRadius = context.dp(13)
    backgroundTintList = ColorStateList.valueOf(if (primary) mint else Color.rgb(42, 65, 73))
    setTextColor(if (primary) ink else white)
    setOnClickListener { click() }
    this@button.add(this, if (this@button.orientation == LinearLayout.HORIZONTAL) 1f else 0f, gap = gap)
}

fun LinearLayout.field(title: String, value: String = "") = EditText(context).apply {
    hint = title
    setText(value)
    setTextColor(white)
    setHintTextColor(muted)
    textSize = 16f
    isSingleLine = true
    this@field.add(this, if (this@field.orientation == LinearLayout.HORIZONTAL) 1f else 0f)
}
