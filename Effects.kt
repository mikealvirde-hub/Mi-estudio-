package com.mike.studio

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.InputType
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.SeekBar
import android.widget.TextView
import com.pedro.encoder.input.gl.render.filters.BeautyFilterRender
import com.pedro.encoder.input.gl.render.filters.CartoonFilterRender
import com.pedro.encoder.input.gl.render.filters.DuotoneFilterRender
import com.pedro.encoder.input.gl.render.filters.EarlyBirdFilterRender
import com.pedro.encoder.input.gl.render.filters.Image70sFilterRender
import com.pedro.encoder.input.gl.render.filters.GreyScaleFilterRender
import com.pedro.encoder.input.gl.render.filters.SepiaFilterRender
import com.pedro.encoder.input.gl.render.filters.`object`.ImageObjectFilterRender
import com.pedro.library.rtmp.RtmpCamera2

class Effects(private val activity: Activity, private val camera: RtmpCamera2) {
    private val frames = listOf("Sin marco" to 0, "Marco azul" to "#5B8CFF", "Marco rojo" to "#FF3B57",
        "Marco verde" to "#22C55E", "Marco oro" to "#FFC24B", "Marco violeta" to "#A855F7", "Marco rosa" to "#FF5CA8")
        .map { it.first to ((it.second as? String)?.let { hex -> Color.parseColor(hex) } ?: 0) }
    private val seasons = listOf("Sin temporada", "Navidad", "Día de Muertos", "Mes patrio", "Verano", "Amor y amistad", "Reyes Magos")
    private val scenes = listOf("Bienvenida" to listOf("¡Bienvenidos!", "Estamos por comenzar"),
        "Pausa" to listOf("Ahora vuelvo", "No te vayas"),
        "Gracias" to listOf("¡Gracias por acompañarme!", "Nos vemos pronto"))
    private var scene = -1
    private val handler = Handler(Looper.getMainLooper())
    private var layer: ImageObjectFilterRender? = null

    var interval = 100L
    private var beauty = 0
    private var color = 0
    private var frame = 0
    private var season = 0
    private var caption = ""

    fun videoView(): View {
        val box = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        val label = TextView(activity).apply { text = "Suavizado de piel: apagado"; setTextColor(Color.WHITE) }
        box.add(label)
        box.add(SeekBar(activity).apply {
            max = 3
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, value: Int, fromUser: Boolean) {
                    beauty = value
                    label.text = "Suavizado de piel: " + listOf("apagado", "suave", "medio", "fuerte")[value]
                    apply()
                }
                override fun onStartTrackingTouch(bar: SeekBar?) {}
                override fun onStopTrackingTouch(bar: SeekBar?) {}
            })
        })
        box.add(choice(listOf("Color normal", "Blanco y negro", "Sepia", "Caricatura", "Años 70", "Duotono", "Retro cálido")) { color = it })
        return box
    }

    fun overlayView(): View {
        val box = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        box.add(choice(frames.map { it.first }) { frame = it })
        box.add(choice(seasons) { season = it })
        val text = activity.input("Texto en vivo").apply { inputType = InputType.TYPE_CLASS_TEXT }
        box.add(text)
        box.add(activity.button("Mostrar u ocultar texto", SURFACE) {
            val typed = text.text.toString().trim()
            caption = if (caption == typed) "" else typed
            apply()
        })
        val saved = activity.getPreferences(Activity.MODE_PRIVATE)
        scenes.forEachIndexed { i, (name, defaults) ->
            val fields = defaults.mapIndexed { n, value ->
                activity.input("$name, línea ${n + 1}").apply {
                    inputType = InputType.TYPE_CLASS_TEXT
                    setText(saved.getString("scene$i$n", value))
                }
            }
            fields.forEach { box.add(it) }
            box.add(activity.button("Mostrar u ocultar: $name", ACCENT) {
                saved.edit().putString("scene${i}0", fields[0].text.toString())
                    .putString("scene${i}1", fields[1].text.toString()).apply()
                scene = if (scene == i) -1 else i
                apply()
            })
        }
        return box
    }

    private fun choice(items: List<String>, pick: (Int) -> Unit) = Spinner(activity).apply {
        adapter = ArrayAdapter(activity, android.R.layout.simple_spinner_dropdown_item, items)
        minimumHeight = activity.dp(48)
        onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, v: View?, position: Int, id: Long) {
                pick(position)
                apply()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }

    fun apply() {
        handler.removeCallbacksAndMessages(null)
        layer = null
        if (!camera.isOnPreview && !camera.isStreaming) return
        val gl = camera.getGlInterface()
        gl.clearFilters()
        repeat(beauty) { gl.addFilter(BeautyFilterRender()) }
        if (Sharp.on) Sharp.create()?.let { gl.addFilter(it) }
        if (color == 1) gl.addFilter(GreyScaleFilterRender())
        if (color == 2) gl.addFilter(SepiaFilterRender())
        if (color == 3) gl.addFilter(CartoonFilterRender())
        if (color == 4) gl.addFilter(Image70sFilterRender())
        if (color == 5) gl.addFilter(DuotoneFilterRender())
        if (color == 6) gl.addFilter(EarlyBirdFilterRender())
        if (frame == 0 && season == 0 && caption.isEmpty() && scene < 0) return
        val image = ImageObjectFilterRender()
        gl.addFilter(image)
        image.setImage(draw())
        image.setScale(100f, 100f)
        image.setPosition(0f, 0f)
        layer = image
        if (season > 0 || scene >= 0) handler.postDelayed(::tick, interval)
    }

    private fun tick() {
        val image = layer ?: return
        if (!camera.isOnPreview && !camera.isStreaming) return
        image.setImage(draw())
        handler.postDelayed(::tick, interval)
    }

    private fun draw(): Bitmap {
        val tall = 720f * Cam.width / Cam.height
        val bitmap = Bitmap.createBitmap(540, (tall * 0.75f).toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(0.75f, 0.75f)
        val time = (SystemClock.uptimeMillis() % 600_000) / 1000f
        if (scene >= 0) {
            val saved = activity.getPreferences(Activity.MODE_PRIVATE)
            val defaults = scenes[scene].second
            canvas.translate(0f, (tall - 1280f) / 2)
            Art.scene(canvas, scene, saved.getString("scene${scene}0", defaults[0]).orEmpty(),
                saved.getString("scene${scene}1", defaults[1]).orEmpty(), time)
            return bitmap
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        if (frame > 0) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 14f
            paint.color = frames[frame].second
            paint.setShadowLayer(22f, 0f, 0f, frames[frame].second)
            canvas.drawRoundRect(RectF(9f, 9f, 711f, tall - 9f), 36f, 36f, paint)
            paint.clearShadowLayer()
            paint.style = Paint.Style.FILL
        }
        if (season > 0) Art.season(canvas, season, time)
        if (caption.isNotEmpty()) {
            canvas.translate(0f, tall - 1280f)
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = 44f
            val width = paint.measureText(caption)
            if (width > 560f) paint.textSize = 44f * 560f / width
            paint.color = Color.parseColor("#E63455B8")
            paint.setShadowLayer(18f, 0f, 8f, Color.BLACK)
            canvas.drawRoundRect(RectF(60f, 1080f, 660f, 1180f), 28f, 28f, paint)
            paint.color = Color.WHITE
            canvas.drawText(caption, 360f, 1145f, paint)
        }
        return bitmap
    }
}
