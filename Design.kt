package com.mike.studio

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Handler
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

fun softBackground() = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
    intArrayOf(Color.parseColor("#232C4A"), Color.parseColor("#141A2A"), Color.parseColor("#1B1830")))

private class Halo(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(canvas: Canvas) {
        val time = SystemClock.uptimeMillis() / 1000f
        val x = width / 2f
        val y = height / 2f
        paint.style = Paint.Style.FILL
        for (i in 0..2) {
            val phase = (time * 0.6f + i / 3f) % 1f
            paint.color = Color.argb(((1 - phase) * 70).toInt(), 124, 156, 245)
            canvas.drawCircle(x, y, x * (0.45f + phase * 0.5f), paint)
        }
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = width * 0.035f
        listOf("#7C9CF5", "#5FBFAD", "#E8A66A").forEachIndexed { i, hex ->
            paint.color = Color.parseColor(hex)
            val r = x * 0.78f
            canvas.drawArc(x - r, y - r, x + r, y + r, time * 150 + i * 120, 65f, false, paint)
        }
        postInvalidateOnAnimation()
    }
}

private fun Context.icon(resource: Int, tint: Int, size: Int) = ImageView(this).apply {
    setImageResource(resource)
    setColorFilter(tint)
    layoutParams = LinearLayout.LayoutParams(dp(size), dp(size))
}

fun Activity.scanScreen(lines: List<String>, handler: Handler, done: () -> Unit) {
    fun label(value: String, size: Float) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
    }
    val ring = FrameLayout(this)
    ring.addView(Halo(this))
    ring.addView(icon(R.drawable.ic_audio, Color.WHITE, 72), FrameLayout.LayoutParams(dp(72), dp(72), Gravity.CENTER))
    val percent = label("0 %", 18f)
    val box = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setPadding(dp(24), dp(24), dp(24), dp(24))
        background = softBackground()
    }
    box.addView(ring, LinearLayout.LayoutParams(dp(210), dp(210)))
    box.add(label("Mi Studio", 30f), 8)
    box.add(percent, 4)
    val icons = listOf(R.drawable.ic_stream, R.drawable.ic_overlay, R.drawable.ic_video, R.drawable.ic_audio, R.drawable.ic_rec)
    val rows = lines.mapIndexed { i, line ->
        val row = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = rounded(CARD)
            alpha = 0.25f
        }
        row.addView(icon(icons[i % icons.size], Color.parseColor("#9DB4F7"), 22))
        row.addView(TextView(this).apply { text = line; setTextColor(Color.WHITE); setPadding(dp(12), 0, 0, 0) })
        box.add(row, 8)
        row
    }
    setContentView(box)
    var step = 0
    handler.post(object : Runnable {
        override fun run() {
            step++
            percent.text = "${step * 2} %"
            if (step % 9 == 0) rows.getOrNull(step / 9 - 1)?.animate()?.alpha(1f)?.setDuration(400)?.start()
            if (step < 50) handler.postDelayed(this, 100) else done()
        }
    })
}

fun Context.glowFrame(content: View): FrameLayout {
    val border = GradientDrawable().apply { cornerRadius = dp(18).toFloat(); setColor(Color.BLACK) }
    android.animation.ValueAnimator.ofArgb(Color.parseColor("#7C9CF5"), Color.parseColor("#B18CE6"),
        Color.parseColor("#5FBFAD")).apply {
        duration = 4000
        repeatCount = android.animation.ValueAnimator.INFINITE
        repeatMode = android.animation.ValueAnimator.REVERSE
        addUpdateListener { border.setStroke(dp(3), it.animatedValue as Int) }
        start()
    }
    return FrameLayout(this).apply {
        background = border
        elevation = dp(10).toFloat()
        setPadding(dp(4), dp(4), dp(4), dp(4))
        addView(content, FrameLayout.LayoutParams(-1, -1))
    }
}

fun Context.animateIn(root: LinearLayout) {
    for (i in 0 until root.childCount) root.getChildAt(i).apply {
        alpha = 0f
        translationY = dp(30).toFloat()
        animate().alpha(1f).translationY(0f).setStartDelay(i * 80L).setDuration(450).start()
    }
}

fun pulse(view: View) {
    android.animation.ObjectAnimator.ofFloat(view, View.ALPHA, 1f, 0.78f).apply {
        duration = 900
        startDelay = 1200
        repeatCount = android.animation.ValueAnimator.INFINITE
        repeatMode = android.animation.ValueAnimator.REVERSE
        start()
    }
}

fun Context.tabItem(resource: Int, label: String, action: () -> Unit) = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    gravity = Gravity.CENTER
    setPadding(0, dp(8), 0, dp(8))
    addView(icon(resource, Color.WHITE, 24))
    addView(TextView(context).apply { text = label; textSize = 11f; setTextColor(Color.WHITE); gravity = Gravity.CENTER })
    setOnClickListener { action() }
}

fun Context.paintTab(tab: LinearLayout, color: Int, selected: Boolean) {
    tab.background = rounded(if (selected) color else Color.argb(70, Color.red(color), Color.green(color), Color.blue(color)))
    tab.elevation = if (selected) dp(6).toFloat() else 0f
    (tab.getChildAt(0) as ImageView).setColorFilter(Color.WHITE)
}

fun Activity.liveInfo(handler: Handler): LinearLayout {
    val row = LinearLayout(this)
    fun chip(resource: Int, tint: String): TextView {
        val box = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(5), dp(6), dp(5))
            background = rounded(CARD)
        }
        box.addView(icon(resource, Color.parseColor(tint), 16))
        val text = TextView(this).apply { textSize = 12f; setTextColor(Color.WHITE); setPadding(dp(6), 0, 0, 0) }
        box.addView(text)
        row.addView(box, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(4) })
        return text
    }
    val network = chip(R.drawable.ic_stream, "#7FD1B9")
    val battery = chip(R.drawable.ic_rec, "#E8C07A")
    val heat = chip(R.drawable.ic_overlay, "#E8959F")
    handler.post(object : Runnable {
        override fun run() {
            val manager = getSystemService(ConnectivityManager::class.java)
            val net = manager.getNetworkCapabilities(manager.activeNetwork)
            network.text = when {
                net == null -> "Sin internet"
                net.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                net.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Datos"
                else -> "Conectado"
            }
            val level = getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            battery.text = "Batería $level %"
            val state = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            heat.text = "${(state?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10} °C"
            handler.postDelayed(this, 3000)
        }
    })
    return row
}
