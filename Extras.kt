package com.mike.studio

import android.app.Activity
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch
import com.pedro.encoder.input.gl.render.filters.BaseFilterRender
import com.pedro.library.rtmp.RtmpCamera2

object Sharp {
    var on = false
    fun create(): BaseFilterRender? = try {
        Class.forName("com.pedro.encoder.input.gl.render.filters.SharpnessFilterRender")
            .getDeclaredConstructor().newInstance() as BaseFilterRender
    } catch (e: Exception) {
        null
    }
}

private fun call(target: Any, name: String, vararg args: Any): Any? = try {
    val method = target.javaClass.methods.first { it.name == name && it.parameterTypes.size == args.size }
    method.invoke(target, *args) ?: true
} catch (e: Exception) {
    null
}

fun Activity.cameraTools(camera: RtmpCamera2, effects: Effects): LinearLayout {
    val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    val result = note("Mejoras de imagen", 17f)
    box.add(result)
    fun toggle(label: String, change: (Boolean) -> Any?) {
        box.add(Switch(this).apply {
            text = label
            setTextColor(Color.WHITE)
            setOnCheckedChangeListener { _, on ->
                val answer = change(on)
                result.text = if (answer == null || answer == false) "$label: tu cámara no lo permite"
                    else "$label: ${if (on) "activado" else "apagado"}"
            }
        })
    }
    Shape.load(this)
    val shapeLabel = note("Proporción de la cara: ${Shape.width} %", 15f)
    box.add(shapeLabel)
    box.add(note("Si te ves alargado, súbela. Si te ves ancho, bájala."))
    box.add(SeekBar(this).apply {
        max = 65
        progress = Shape.width - 75
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seek: SeekBar?, value: Int, fromUser: Boolean) {
                if (!fromUser) return
                Shape.width = value + 75
                shapeLabel.text = "Proporción de la cara: ${Shape.width} %"
                if (Shape.width != 100 && Shape.create() == null) result.text = "Este ajuste no está disponible"
            }
            override fun onStartTrackingTouch(seek: SeekBar?) {}
            override fun onStopTrackingTouch(seek: SeekBar?) {
                getPreferences(Activity.MODE_PRIVATE).edit().putInt("shape", Shape.width).apply()
                effects.apply()
            }
        })
    })
    toggle("Nitidez") { Sharp.on = it; effects.apply(); Sharp.create() != null }
    toggle("Estabilizador de video") { call(camera, if (it) "enableVideoStabilization" else "disableVideoStabilization") }
    toggle("Estabilizador óptico") { call(camera, if (it) "enableOpticalVideoStabilization" else "disableOpticalVideoStabilization") }
    box.add(note("Luz de la cámara (exposición)", 15f))
    box.add(SeekBar(this).apply {
        max = 20
        progress = 10
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seek: SeekBar?, value: Int, fromUser: Boolean) {
                val low = call(camera, "getMinExposure") as? Int
                val high = call(camera, "getMaxExposure") as? Int
                if (low == null || high == null) {
                    result.text = "Exposición: tu cámara no lo permite"
                    return
                }
                val amount = if (value < 10) low * (10 - value) / 10 else high * (value - 10) / 10
                call(camera, "setExposure", amount)
            }
            override fun onStartTrackingTouch(seek: SeekBar?) {}
            override fun onStopTrackingTouch(seek: SeekBar?) {}
        })
    })
    return box
}

class Meter(context: android.content.Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var shown = 0f
    private var peak = 0f
    var level = 0
        set(value) {
            field = value
            shown = maxOf(value.toFloat(), shown * 0.8f)
            peak = maxOf(shown, peak - 2f)
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        val part = width / 30f
        for (i in 0 until 30) {
            val on = i * 100 / 30 < shown || (peak > 3 && i == (peak * 29 / 100).toInt())
            paint.color = Color.parseColor(if (!on) "#2A3450" else if (i < 20) "#5FBFAD" else if (i < 26) "#E8C07A" else "#E07A95")
            canvas.drawRoundRect(i * part + 2, 0f, (i + 1) * part - 2, height.toFloat(), 8f, 8f, paint)
        }
    }
}

object Shape {
    var width = 100

    fun load(activity: Activity) {
        val automatic = try {
            val manager = activity.getSystemService(android.hardware.camera2.CameraManager::class.java)
            val front = manager.cameraIdList.first {
                manager.getCameraCharacteristics(it).get(android.hardware.camera2.CameraCharacteristics.LENS_FACING) ==
                    android.hardware.camera2.CameraCharacteristics.LENS_FACING_FRONT
            }
            val map = manager.getCameraCharacteristics(front)
                .get(android.hardware.camera2.CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            val sizes = map?.getOutputSizes(android.graphics.SurfaceTexture::class.java)
            if (sizes != null && sizes.none { it.width == 1280 && it.height == 720 }) 133 else 100
        } catch (e: Exception) {
            100
        }
        width = activity.getPreferences(Activity.MODE_PRIVATE).getInt("shape", automatic)
    }

    fun create(): BaseFilterRender? {
        if (width == 100) return null
        return try {
            val filter = Class.forName("com.pedro.encoder.input.gl.render.filters.CropFilterRender")
                .getDeclaredConstructor().newInstance() as BaseFilterRender
            val wide = if (width > 100) 10000f / width else 100f
            val tall = if (width < 100) width.toFloat() else 100f
            if (call(filter, "setCropArea", (100f - wide) / 2f, (100f - tall) / 2f, wide, tall) == null) null else filter
        } catch (e: Exception) {
            null
        }
    }
}
