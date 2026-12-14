package com.mike.studio

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout

val BACKGROUND = Color.parseColor("#141A2A")
val SURFACE = Color.parseColor("#2A3450")
val ACCENT = Color.parseColor("#5C78C9")
val LIVE = Color.parseColor("#C9586E")

fun Context.dp(value: Int) = (value * resources.displayMetrics.density).toInt()

val CARD = Color.parseColor("#1D2539")

fun Context.rounded(color: Int) = GradientDrawable(GradientDrawable.Orientation.TL_BR,
    intArrayOf(ColorUtil.lighten(color), color)).apply {
    cornerRadius = dp(16).toFloat()
    setStroke(dp(1), Color.argb(36, 255, 255, 255))
}

object ColorUtil {
    fun lighten(c: Int) = Color.rgb(minOf(255, Color.red(c) + 18), minOf(255, Color.green(c) + 18), minOf(255, Color.blue(c) + 18))
}

fun Context.button(label: String, color: Int, action: () -> Unit) = Button(this).apply {
    text = label
    isAllCaps = false
    setTextColor(Color.WHITE)
    background = rounded(color)
    elevation = dp(6).toFloat()
    setOnTouchListener { v, event ->
        val size = if (event.action == android.view.MotionEvent.ACTION_DOWN) 0.95f else 1f
        if (event.action != android.view.MotionEvent.ACTION_MOVE) v.animate().scaleX(size).scaleY(size).setDuration(90).start()
        false
    }
    setOnClickListener { action() }
}

fun Context.input(label: String, secret: Boolean = false) = EditText(this).apply {
    hint = label
    setSingleLine()
    setTextColor(Color.WHITE)
    setHintTextColor(Color.LTGRAY)
    inputType = InputType.TYPE_CLASS_TEXT or
        if (secret) InputType.TYPE_TEXT_VARIATION_PASSWORD else InputType.TYPE_TEXT_VARIATION_URI
}

fun LinearLayout.add(view: android.view.View, top: Int = 8) {
    addView(view, LinearLayout.LayoutParams(-1, -2).apply { topMargin = context.dp(top) })
}
