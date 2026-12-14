package com.mike.studio

import android.Manifest
import android.app.Activity
import android.content.ContentUris
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView

class MusicPanel(private val activity: Activity) {
    private lateinit var title: TextView
    private lateinit var list: LinearLayout
    private var filter = ""
    private val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE

    fun view(): LinearLayout {
        val box = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        title = activity.note(Music.name(), 16f)
        box.add(title)
        box.add(activity.button("Reproducir / Pausa", ACCENT) { Music.playing = !Music.playing })
        box.add(activity.button("Detener pista", SURFACE) { Music.release(); title.text = "Pista detenida" })
        box.add(activity.button("Siguiente pista", SURFACE) { Music.next(activity); title.text = Music.name() })
        fun slider(label: String, maximum: Int, initial: Int, change: (Int) -> Unit) {
            box.add(activity.note(label, 15f))
            val bar = SeekBar(activity).apply { max = maximum; progress = initial }
            bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seek: SeekBar?, value: Int, fromUser: Boolean) { change(value) }
                override fun onStartTrackingTouch(seek: SeekBar?) {}
                override fun onStopTrackingTouch(seek: SeekBar?) {}
            })
            box.add(bar, 4)
        }
        slider("Volumen de la pista", 100, (Music.volume * 100).toInt()) { Music.volume = it / 100f }
        slider("Sincronía voz y pista (solo cámara)", 500, Music.delayMs) { Music.delayMs = it }
        val search = activity.input("Buscar pista").apply { inputType = InputType.TYPE_CLASS_TEXT }
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) { filter = s.toString(); refresh() }
        })
        box.add(search)
        box.add(activity.button("Mostrar mis pistas", ACCENT) {
            if (activity.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) refresh()
            else activity.requestPermissions(arrayOf(permission), 4)
        })
        list = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        box.add(list)
        return box
    }

    fun refresh() {
        if (activity.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) return
        val found = mutableListOf<Track>()
        activity.contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DISPLAY_NAME), null, null,
            MediaStore.Audio.Media.DISPLAY_NAME)?.use {
            while (it.moveToNext()) {
                val name = it.getString(1) ?: continue
                found.add(Track(name, ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, it.getLong(0))))
            }
        }
        val shown = found.filter { it.name.contains(filter, true) }.take(60)
        Music.tracks = shown
        list.removeAllViews()
        if (shown.isEmpty()) list.add(activity.note("No encontré pistas."))
        shown.forEachIndexed { i, track ->
            list.add(activity.button(track.name, SURFACE) {
                Music.select(activity, i)
                title.text = Music.name()
            }, 4)
        }
    }
}
