package com.mike.studio

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.os.Handler
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

private class Line(val time: Float?, val text: String)

class Teleprompter(private val activity: Activity, private val handler: Handler) {
    private val words = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
    val screen = ScrollView(activity).apply {
        addView(words)
        setBackgroundColor(Color.argb(150, 0, 0, 0))
        setPadding(activity.dp(8), activity.dp(8), activity.dp(8), activity.dp(8))
        visibility = View.GONE
    }
    private var lines = listOf<Line>()
    private var views = listOf<TextView>()
    private var current = -1
    private var size = 18f
    private var offset = 0f
    private var pace = 4f
    private var manual = false
    private var clock = 0f
    private var track: String? = null
    private var side = 0
    private lateinit var status: TextView
    private lateinit var search: android.widget.EditText
    private lateinit var results: LinearLayout
    private val store get() = activity.getSharedPreferences("lyrics", Context.MODE_PRIVATE)

    fun place(): FrameLayout.LayoutParams {
        val wide = activity.resources.displayMetrics.widthPixels
        return when (side) {
            0 -> FrameLayout.LayoutParams(wide * 29 / 100, -1, Gravity.END)
            1 -> FrameLayout.LayoutParams(wide * 29 / 100, -1, Gravity.START)
            else -> FrameLayout.LayoutParams(-1, activity.dp(130), Gravity.TOP)
        }
    }

    fun controls(): LinearLayout {
        val box = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        box.add(activity.note("Teleprompter (solo lo ves tú)", 17f))
        status = activity.note("Elige una pista o busca la letra.")
        box.add(status)
        search = activity.input("Artista y nombre de la canción").apply { inputType = InputType.TYPE_CLASS_TEXT }
        box.add(search)
        box.add(activity.button("Buscar letra en internet", ACCENT) { find(search.text.toString()) })
        results = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        box.add(results)
        box.add(activity.button("Mostrar u ocultar letra", SURFACE) {
            screen.visibility = if (screen.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        })
        box.add(activity.button("Cambiar de lugar: derecha, izquierda, arriba", SURFACE) {
            side = (side + 1) % 3
            screen.layoutParams = place()
        })
        fun pair(first: String, one: () -> Unit, second: String, two: () -> Unit) {
            val row = LinearLayout(activity)
            row.addView(activity.button(first, SURFACE, one), LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(activity.button(second, SURFACE, two), LinearLayout.LayoutParams(0, -2, 1f))
            box.add(row, 4)
        }
        pair("Letra más chica", { size = maxOf(12f, size - 2); draw() }, "Letra más grande", { size = minOf(36f, size + 2); draw() })
        pair("Letra va tarde: +0.5 s", { offset += 0.5f; saveOffset() }, "Letra va antes: -0.5 s", { offset -= 0.5f; saveOffset() })
        box.add(activity.button("Correr letra sin pista (sí / no)", SURFACE) {
            manual = !manual
            clock = 0f
            current = -1
        })
        box.add(activity.note("Velocidad para letras sin tiempos"))
        box.add(SeekBar(activity).apply {
            max = 8
            progress = 4
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seek: SeekBar?, value: Int, fromUser: Boolean) { pace = 8f - value * 0.8f }
                override fun onStartTrackingTouch(seek: SeekBar?) {}
                override fun onStopTrackingTouch(seek: SeekBar?) {}
            })
        })
        val own = activity.input("O pega aquí tu letra").apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            setSingleLine(false)
            maxLines = 6
        }
        box.add(own)
        box.add(activity.button("Usar y guardar esta letra", ACCENT) { use(own.text.toString()) })
        tick()
        return box
    }

    private fun saveOffset() {
        track?.let { store.edit().putFloat("offset:$it", offset).apply() }
        status.text = "Ajuste de la letra: $offset s"
    }

    private fun clean(name: String) = name.substringBeforeLast('.')
        .replace(Regex("\\(.*?\\)|\\[.*?]"), " ")
        .replace(Regex("(?i)karaoke|instrumental|pista|official|video oficial|lyrics"), " ")
        .replace(Regex("^\\s*\\d+[ ._-]+|[_-]+"), " ")
        .replace(Regex("\\s+"), " ").trim()

    private fun find(query: String) {
        if (query.isBlank()) return
        status.text = "Buscando letra…"
        results.removeAllViews()
        val asked = track
        Thread {
            try {
                val link = URL("https://lrclib.net/api/search?q=" + Uri.encode(query)).openConnection() as HttpURLConnection
                link.setRequestProperty("User-Agent", "MiStudio/6.0")
                link.connectTimeout = 10000
                link.readTimeout = 15000
                val found = JSONArray(link.inputStream.bufferedReader().use { it.readText() })
                val options = (0 until found.length()).map { found.getJSONObject(it) }.mapNotNull {
                    val synced = if (it.isNull("syncedLyrics")) "" else it.optString("syncedLyrics")
                    val plain = if (it.isNull("plainLyrics")) "" else it.optString("plainLyrics")
                    val lyrics = synced.ifBlank { plain }
                    if (lyrics.isBlank()) null else {
                        val kind = if (synced.isBlank()) "sin tiempos" else "sincronizada"
                        "${it.optString("trackName")} - ${it.optString("artistName")} ($kind)" to lyrics
                    }
                }.sortedByDescending { it.first.endsWith("(sincronizada)") }.take(5)
                activity.runOnUiThread {
                    if (asked == track) {
                        status.text = if (options.isEmpty()) "No encontré la letra. Corrige el nombre o pégala." else "Toca la versión correcta:"
                        options.forEach { (name, lyrics) -> results.add(activity.button(name, SURFACE) { use(lyrics) }, 4) }
                    }
                }
            } catch (e: Exception) {
                activity.runOnUiThread { status.text = "No pude conectar para buscar la letra" }
            }
        }.start()
    }

    private fun use(lyrics: String) {
        if (lyrics.isBlank()) return
        track?.let { store.edit().putString("text:$it", lyrics).apply() }
        show(lyrics)
        results.removeAllViews()
    }

    private fun show(lyrics: String) {
        val stamp = Regex("^\\[(\\d+):(\\d+(?:\\.\\d+)?)](.*)")
        lines = lyrics.lines().mapNotNull { raw ->
            val match = stamp.find(raw.trim())
            if (match != null) {
                val (minutes, seconds, text) = match.destructured
                Line(minutes.toInt() * 60 + seconds.toFloat(), text.trim().ifBlank { "♪" })
            } else if (raw.isBlank() || raw.startsWith("[")) null else Line(null, raw.trim())
        }
        current = -1
        clock = 0f
        draw()
        screen.scrollTo(0, 0)
        screen.visibility = View.VISIBLE
        status.text = if (lines.any { it.time != null }) "Letra sincronizada lista" else "Letra sin tiempos: ajusta la velocidad"
    }

    private fun draw() {
        words.removeAllViews()
        views = lines.map { line ->
            TextView(activity).apply {
                text = line.text
                textSize = size
                gravity = Gravity.CENTER
                setTextColor(Color.LTGRAY)
                setPadding(0, activity.dp(6), 0, activity.dp(6))
                words.addView(this)
            }
        }
        current = -1
    }

    private fun tick() {
        handler.post(object : Runnable {
            override fun run() {
                val playing = Music.title()
                if (playing != null && playing != track) {
                    track = playing
                    offset = store.getFloat("offset:$playing", 0f)
                    search.setText(clean(playing))
                    val saved = store.getString("text:$playing", null)
                    lines = listOf()
                    draw()
                    if (saved != null) show(saved) else find(clean(playing))
                }
                if (manual) clock += 0.2f
                val time = (if (manual) clock else Music.seconds()) + offset
                val index = if (lines.any { it.time != null }) lines.indexOfLast { (it.time ?: 0f) <= time }
                    else if (lines.isEmpty() || time <= 0f) -1 else minOf(lines.size - 1, (time / pace).toInt())
                if (index != current && index < views.size) {
                    views.getOrNull(current)?.apply { setTextColor(Color.LTGRAY); textSize = size }
                    current = index
                    views.getOrNull(index)?.let {
                        it.setTextColor(Color.parseColor("#FFD166"))
                        it.textSize = size + 4
                        screen.smoothScrollTo(0, it.top - screen.height / 3)
                    }
                }
                handler.postDelayed(this, 200)
            }
        })
    }
}
