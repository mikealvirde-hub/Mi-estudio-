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
    box.add(note("Cámara en su proporción original: ${Cam.info}"))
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

object Cam {
    private var sizes = listOf(1280 to 720)
    var width = 1280
    var height = 720
    val info get() = "$width × $height"

    fun load(activity: Activity) {
        try {
            val manager = activity.getSystemService(android.hardware.camera2.CameraManager::class.java)
            val front = manager.cameraIdList.first {
                manager.getCameraCharacteristics(it).get(android.hardware.camera2.CameraCharacteristics.LENS_FACING) ==
                    android.hardware.camera2.CameraCharacteristics.LENS_FACING_FRONT
            }
            val data = manager.getCameraCharacteristics(front)
            val sensor = data.get(android.hardware.camera2.CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)!!
            val native = sensor.width().toFloat() / sensor.height()
            val all = data.get(android.hardware.camera2.CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)!!
                .getOutputSizes(android.graphics.SurfaceTexture::class.java)
                .filter { it.height <= 1080 && it.width % 2 == 0 && it.height % 2 == 0 }
            val same = all.filter { kotlin.math.abs(it.width.toFloat() / it.height - native) < 0.03f }
            if (same.isNotEmpty()) sizes = same.map { it.width to it.height }
        } catch (e: Exception) {
            sizes = listOf(1280 to 720)
        }
        pick(720)
    }

    fun pick(target: Int) {
        val best = sizes.minByOrNull { kotlin.math.abs(it.second - target) } ?: return
        width = best.first
        height = best.second
    }
}
