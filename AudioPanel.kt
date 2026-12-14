package com.mike.studio

import android.app.Activity
import android.graphics.Color
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView

private data class Mode(val name: String, val help: String, val gain: Int, val gate: Int, val reverb: Int,
    val compress: Boolean, val lowCut: Boolean, val presence: Int, val noise: Boolean)

fun Activity.note(message: String, size: Float = 13f) = TextView(this).apply {
    text = message
    textSize = size
    setTextColor(if (size > 14f) Color.WHITE else Color.LTGRAY)
    setPadding(dp(4), dp(6), dp(4), dp(2))
}

class AudioPanel(private val activity: Activity, private val noise: Switch) {
    private val modes = listOf(
        Mode("Natural", "Tu voz sin efectos.", 100, 0, 0, false, false, 0, false),
        Mode("Podcast", "Para hablar: voz clara y pareja, con menos ruido de fondo.", 110, 25, 0, true, true, 30, true),
        Mode("Cantar", "Para cantar: quita graves molestos, empareja la voz y da un ambiente ligero.", 100, 10, 18, true, true, 20, false),
        Mode("Escenario", "Para cantar con más ambiente, como en una sala grande.", 100, 10, 40, true, true, 15, false),
        Mode("Calle o ruido", "Para lugares ruidosos. Habla cerca del micrófono.", 120, 45, 0, true, true, 25, true))

    fun view(): LinearLayout {
        val box = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        val help = activity.note("Elige un modo. Después puedes afinarlo abajo.")
        fun slider(title: String, about: String, maximum: Int, change: (Int) -> Unit): SeekBar {
            box.add(activity.note(title, 15f))
            box.add(activity.note(about), 0)
            val bar = SeekBar(activity).apply { max = maximum }
            bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seek: SeekBar?, value: Int, fromUser: Boolean) { change(value) }
                override fun onStartTrackingTouch(seek: SeekBar?) {}
                override fun onStopTrackingTouch(seek: SeekBar?) {}
            })
            box.add(bar, 4)
            return bar
        }
        box.add(activity.note("Modo de voz", 17f))
        val buttons = modes.map { activity.button(it.name, SURFACE) {} }
        buttons.forEach { box.add(it, 4) }
        box.add(help, 4)
        box.add(activity.note("Ajustes finos", 17f))
        val volume = slider("Volumen", "Qué tan fuerte sale tu voz.", 200) { VOICE.gain = it / 100f }
        val gate = slider("Puerta de ruido", "Baja el ruido cuando no hablas. Si corta palabras, redúcela.", 100) { VOICE.gate = it }
        val reverb = slider("Reverberación", "Ambiente de sala. En 0 se apaga.", 60) { VOICE.reverb = it / 100f }
        val presence = slider("Claridad", "Resalta los agudos para que se entienda mejor.", 80) { VOICE.presence = it / 100f }
        val bass = slider("Graves", "Más cuerpo a la voz.", 100) { VOICE.bass = it / 100f }
        val treble = slider("Agudos", "Más brillo. Si suena a siseo, bájalo.", 100) { VOICE.treble = it / 100f }
        val echo = slider("Eco", "Repite la voz, ideal para cantar. En 0 se apaga.", 60) { VOICE.echo = it / 100f }
        fun toggle(title: String, change: (Boolean) -> Unit) = Switch(activity).apply {
            text = title
            setTextColor(Color.WHITE)
            setOnCheckedChangeListener { _, on -> change(on) }
            box.add(this)
        }
        val compress = toggle("Compresor: empareja voz baja y fuerte") { VOICE.compress = it }
        val lowCut = toggle("Filtro de graves: quita zumbidos y golpes") { VOICE.lowCut = it }
        volume.progress = 100
        modes.forEachIndexed { i, mode ->
            buttons[i].setOnClickListener {
                volume.progress = mode.gain
                gate.progress = mode.gate
                reverb.progress = mode.reverb
                presence.progress = mode.presence
                bass.progress = 0
                treble.progress = 0
                echo.progress = 0
                compress.isChecked = mode.compress
                lowCut.isChecked = mode.lowCut
                if (noise.isEnabled) noise.isChecked = mode.noise
                help.text = "${mode.name}: ${mode.help}"
                buttons.forEachIndexed { n, button -> button.background = activity.rounded(if (n == i) ACCENT else SURFACE) }
            }
        }
        return box
    }
}
