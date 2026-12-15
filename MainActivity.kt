package com.mike.studio

import android.Manifest
import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.provider.Settings
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.view.animation.AlphaAnimation
import android.view.animation.Animation
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.SurfaceHolder
import android.view.View
import android.view.WindowManager
import android.widget.*
import com.pedro.common.ConnectChecker
import com.pedro.encoder.utils.gl.AspectRatioMode
import com.pedro.encoder.input.video.CameraHelper
import com.pedro.library.rtmp.RtmpCamera2
import com.pedro.library.view.OpenGlView

class MainActivity : Activity(), ConnectChecker, SurfaceHolder.Callback {
    private val platforms = listOf("YouTube", "Facebook", "TikTok", "Otra")
    private val servers = listOf("rtmps://a.rtmps.youtube.com:443/live2", "rtmps://live-api-s.facebook.com:443/rtmp", "", "")
    private val permissions = arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
    private val handler = Handler(Looper.getMainLooper())

    private lateinit var report: Report
    private lateinit var camera: RtmpCamera2
    private lateinit var effects: Effects
    private lateinit var status: TextView
    private lateinit var timer: Chronometer
    private lateinit var platform: Spinner
    private lateinit var quality: Spinner
    private lateinit var name: EditText
    private lateinit var server: EditText
    private lateinit var key: EditText
    private lateinit var noise: Switch
    private lateinit var start: Button
    private lateinit var record: Button
    private lateinit var listening: Switch
    private lateinit var music: MusicPanel
    private lateinit var meter: Meter
    private val voice = VOICE
    private val monitor = Monitor()
    private lateinit var chosenInput: () -> AudioDeviceInfo?
    private lateinit var chosenOutput: () -> AudioDeviceInfo?
    private var recording: ParcelFileDescriptor? = null

    private var scanDone = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        showScan()
    }

    override fun onDestroy() {
        Music.release()
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun showScan() {
        report = DeviceScan.run(this)
        scanScreen(report.lines, handler) {
            scanDone = true
            askPermissions()
        }
    }

    private fun granted() = permissions.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    private fun askPermissions() {
        if (granted()) showStudio() else requestPermissions(permissions, 1)
    }

    override fun onRequestPermissionsResult(requestCode: Int, asked: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(requestCode, asked, results)
        if (requestCode == 4) {
            music.refresh()
            return
        }
        if (granted()) showStudio() else {
            val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setBackgroundColor(BACKGROUND) }
            box.add(button("Permitir cámara y micrófono en Ajustes", ACCENT) {
                startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:$packageName")))
            })
            setContentView(box)
        }
    }

    override fun onRestart() {
        super.onRestart()
        if (scanDone && !::camera.isInitialized && granted()) showStudio()
    }

    private fun showStudio() {
        val view = OpenGlView(this, null)
        camera = RtmpCamera2(view, this)
        view.setAspectRatioMode(AspectRatioMode.Adjust)
        view.holder.addCallback(this)
        camera.setCustomAudioEffect(voice)
        Cam.load(this)
        effects = Effects(this, camera)
        effects.interval = when { report.qualities.size >= 3 -> 50L; report.qualities.size == 2 -> 80L; else -> 150L }

        val dot = View(this).apply { background = rounded(LIVE) }
        dot.startAnimation(AlphaAnimation(1f, 0.2f).apply { duration = 700; repeatMode = Animation.REVERSE; repeatCount = Animation.INFINITE })
        status = TextView(this).apply { text = "Sin transmitir"; setTextColor(Color.WHITE); textSize = 15f }
        timer = Chronometer(this).apply { setTextColor(Color.WHITE) }
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(14), dp(10), dp(14), dp(10)); background = rounded(SURFACE) }
        top.addView(dot, LinearLayout.LayoutParams(dp(12), dp(12)).apply { marginEnd = dp(8) })
        top.addView(status, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(timer)
        meter = Meter(this)

        name = input("Nombre de la plataforma")
        server = input("Servidor (rtmp:// o rtmps://)")
        key = input("Stream key", true)
        platform = spinner(platforms)
        quality = spinner(report.qualities)
        quality.setSelection(report.qualities.lastIndex.coerceAtMost(1))
        noise = Switch(this).apply { text = "Reducción de ruido (antes de iniciar)"; isChecked = true; setTextColor(Color.WHITE) }

        val connection = column(platform, name, server, key)
        val video = column(
            quality,
            button("Girar cámara", SURFACE) { camera.switchCamera() },
            button("Linterna (cámara trasera)", SURFACE) {
                try {
                    if (camera.isLanternEnabled) camera.disableLantern() else camera.enableLantern()
                } catch (e: Exception) {
                    status.text = "Linterna no disponible"
                }
            },
            slider("Zoom", 100, 0) {
                val range = camera.zoomRange
                camera.zoom = range.lower + (range.upper - range.lower) * it / 100f
            },
            effects.videoView(),
            cameraTools(camera, effects)
        )
        val audio = column(AudioPanel(this, noise).view(), noise, listenView())
        music = MusicPanel(this)
        val prompter = Teleprompter(this, handler)
        val songs = music.view()
        songs.add(prompter.controls())
        val pages = listOf(connection, video, audio, songs, effects.overlayView())

        val titles = listOf(
            "Conexión: elige la plataforma y pega tu stream key.",
            "Cámara: calidad según tu equipo, zoom, linterna, suavizado y color.",
            "Audio: elige un modo de voz, tus audífonos y escúchate.",
            "Música: carga una pista y mézclala con tu voz en la cámara.",
            "Overlays: marcos, temporadas, textos y pantallas. Se ven en tu directo de cámara.")
        pages.forEachIndexed { i, page -> (page as LinearLayout).addView(note(titles[i], 15f), 0) }
        val panel = FrameLayout(this).apply { setPadding(dp(4), 0, dp(4), dp(8)) }
        pages.forEach { panel.addView(it) }
        val tabs = LinearLayout(this)
        val icons = listOf(R.drawable.ic_stream, R.drawable.ic_video, R.drawable.ic_audio, R.drawable.ic_music, R.drawable.ic_overlay)
        val colors = listOf("#6F8FE0", "#4FA99A", "#9C7BD0", "#5A9BC4", "#C98F5C").map { Color.parseColor(it) }
        fun show(index: Int) {
            pages.forEachIndexed { i, page -> page.visibility = if (i == index) View.VISIBLE else View.GONE }
            for (n in 0 until tabs.childCount) paintTab(tabs.getChildAt(n) as LinearLayout, colors[n], n == index)
            pages[index].background = rounded(CARD).apply { setStroke(dp(2), colors[index]) }
            panel.alpha = 0f
            panel.translationY = dp(18).toFloat()
            panel.animate().alpha(1f).translationY(0f).setDuration(280).start()
        }
        listOf("Stream", "Video", "Audio", "Música", "Overlay").forEachIndexed { i, label ->
            tabs.addView(tabItem(icons[i], label) { show(i) }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(4) })
        }
        pages.forEach {
            it.background = rounded(CARD)
            it.setPadding(dp(12), dp(8), dp(12), dp(16))
        }
        show(0)

        var muted = false
        lateinit var mute: Button
        mute = button("Silenciar", SURFACE) {
            muted = !muted
            voice.muted = muted
            mute.text = if (muted) "Activar mic" else "Silenciar"
        }
        record = button("Grabar", SURFACE) { toggleRecord() }
        start = button("Iniciar", LIVE) { toggleStream() }
        val actions = LinearLayout(this)
        mute.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_audio, 0, 0, 0)
        record.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_rec, 0, 0, 0)
        start.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_stream, 0, 0, 0)
        listOf(mute, record, start).forEach {
            it.setPadding(dp(14), 0, dp(10), 0)
            actions.addView(it, LinearLayout.LayoutParams(0, dp(52), 1f).apply { marginEnd = dp(4) })
        }

        platform.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, v: View?, position: Int, id: Long) {
                val saved = getPreferences(MODE_PRIVATE)
                name.visibility = if (position == 3) View.VISIBLE else View.GONE
                name.setText(saved.getString("name", ""))
                server.setText(saved.getString("server$position", servers[position]))
                key.setText(saved.getString("key$position", ""))
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = softBackground(); setPadding(dp(8), dp(8), dp(8), dp(8)) }
        root.add(top, 0)
        root.add(liveInfo(handler), 4)
        val stage = glowFrame(view)
        stage.addView(prompter.screen, prompter.place())
        root.addView(stage, LinearLayout.LayoutParams(-1, 0, 1.4f).apply { topMargin = dp(6) })
        root.addView(meter, LinearLayout.LayoutParams(-1, dp(14)).apply { topMargin = dp(6) })
        root.add(tabs, 4)
        val scroll = ScrollView(this).apply {
            background = rounded(CARD)
            clipToOutline = true
            addView(panel)
        }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(8) })
        root.add(actions, 4)
        setContentView(root)
        animateIn(root)
        pulse(start)
        handler.post(object : Runnable {
            override fun run() {
                meter.level = if (camera.isStreaming || camera.isRecording || listening.isChecked) voice.level else 0
                handler.postDelayed(this, 100)
            }
        })
    }

    private fun listenView(): View {
        val audio = getSystemService(AudioManager::class.java)
        val inputs = audio.getDevices(AudioManager.GET_DEVICES_INPUTS).toList()
        val outputs = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
        fun names(list: List<AudioDeviceInfo>) = list.map {
            val kind = when (it.type) {
                AudioDeviceInfo.TYPE_BUILTIN_MIC -> "Micrófono interno"
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Bocina"
                AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "Auricular"
                AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "3.5 mm"
                AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET -> "USB"
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth"
                else -> "Otro"
            }
            "$kind (${it.productName})"
        }
        val input = spinner(names(inputs))
        val output = spinner(names(outputs))
        chosenInput = { if (monitor.call) null else inputs.getOrNull(input.selectedItemPosition) }
        chosenOutput = { if (monitor.call) null else outputs.getOrNull(output.selectedItemPosition) }
        val listen = Switch(this).apply {
            text = "Escucharme (usa audífonos)"
            setTextColor(Color.WHITE)
            setOnCheckedChangeListener { _, _ -> updateListen() }
        }
        listening = listen
        val bluetooth = Switch(this).apply {
            text = "Usar micrófono Bluetooth (antes de iniciar)"
            setTextColor(Color.WHITE)
            setOnCheckedChangeListener { toggle, on ->
                val device = audio.availableCommunicationDevices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                }
                if (on && device != null && audio.setCommunicationDevice(device)) {
                    audio.mode = AudioManager.MODE_IN_COMMUNICATION
                    monitor.call = true
                } else {
                    audio.clearCommunicationDevice()
                    audio.mode = AudioManager.MODE_NORMAL
                    monitor.call = false
                    if (on) {
                        status.text = "No encontré audífonos Bluetooth con micrófono"
                        toggle.isChecked = false
                    }
                }
                updateListen()
            }
        }
        return column(input, output, bluetooth, listen)
    }

    private fun updateListen() {
        monitor.stop()
        voice.listenLive(false, monitor.call)
        if (!listening.isChecked) return
        if (camera.isStreaming || camera.isRecording) voice.listenLive(true, monitor.call)
        else monitor.start(chosenInput(), chosenOutput())
    }

    private fun column(vararg views: View) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        views.forEach { add(it) }
    }

    private fun slider(label: String, maximum: Int, initial: Int, change: (Int) -> Unit) = column(
        TextView(this).apply { text = label; setTextColor(Color.WHITE) },
        SeekBar(this).apply {
            max = maximum
            progress = initial
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, value: Int, fromUser: Boolean) {
                    if (fromUser) change(value)
                }
                override fun onStartTrackingTouch(bar: SeekBar?) {}
                override fun onStopTrackingTouch(bar: SeekBar?) {}
            })
        }
    )

    private fun prepare(): Boolean {
        monitor.stop()
        if (camera.isStreaming || camera.isRecording) return true
        val q = quality.selectedItem as Quality
        Cam.pick(q.height)
        return camera.prepareVideo(Cam.width, Cam.height, q.fps, q.bitrate, 2, CameraHelper.getCameraOrientation(this)) &&
            camera.prepareAudio(128_000, 44100, true, true, noise.isChecked)
    }

    private fun toggleRecord() {
        try {
            if (camera.isRecording) {
                stopRecording()
            } else if (prepare()) {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, "MiStudio_${System.currentTimeMillis()}.mp4")
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/MiStudio")
                }
                val uri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)!!
                val file = contentResolver.openFileDescriptor(uri, "rw")!!
                recording = file
                camera.startRecord(file.fileDescriptor)
                updateListen()
                effects.apply()
                record.text = "Detener grab."
                lockSettings()
            }
        } catch (e: Exception) {
            status.text = "No se pudo grabar: ${e.message}"
        }
    }

    private fun stopRecording() {
        if (camera.isRecording) camera.stopRecord()
        recording?.close()
        recording = null
        record.text = "Grabar"
        lockSettings()
        updateListen()
    }

    private fun <T> spinner(items: List<T>) = Spinner(this).apply {
        adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, items)
        minimumHeight = dp(48)
    }

    private fun toggleStream() {
        if (camera.isStreaming) {
            stop("Transmisión detenida")
            return
        }
        val address = server.text.toString().trim().trimEnd('/')
        val secret = key.text.toString().trim()
        if (!(address.startsWith("rtmp://") || address.startsWith("rtmps://")) || secret.isEmpty()) {
            status.text = "Falta el servidor o la stream key"
            return
        }
        val i = platform.selectedItemPosition
        getPreferences(MODE_PRIVATE).edit().putString("name", name.text.toString())
            .putString("server$i", address).putString("key$i", secret).apply()
        try {
            if (prepare()) {
                camera.getStreamClient().setReTries(5)
                camera.startStream("$address/$secret")
                effects.apply()
                updateListen()
                start.text = "Detener"
                lockSettings()
            } else status.text = "Tu teléfono no admite esta calidad"
        } catch (e: Exception) {
            stop("Error: ${e.message}")
        }
    }

    private fun lockSettings() {
        val free = !camera.isStreaming && !camera.isRecording
        listOf<View>(platform, quality, server, key, name, noise).forEach { it.isEnabled = free }
    }

    private fun stop(message: String) {
        if (camera.isStreaming) camera.stopStream()
        timer.stop()
        status.text = message
        start.text = "Iniciar"
        lockSettings()
        updateListen()
    }

    private fun platformName() =
        if (platform.selectedItemPosition == 3) name.text.toString().ifBlank { "Otra" } else platforms[platform.selectedItemPosition]

    override fun surfaceCreated(holder: SurfaceHolder) {}

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        if (!camera.isOnPreview) {
            camera.startPreview(CameraHelper.Facing.FRONT, Cam.width, Cam.height, CameraHelper.getCameraOrientation(this))
        }
        effects.apply()
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        if (camera.isStreaming) stop("Se detuvo al salir de la app")
        if (camera.isRecording) stopRecording()
        listening.isChecked = false
        if (camera.isOnPreview) camera.stopPreview()
    }

    override fun onConnectionStarted(url: String) = runOnUiThread { status.text = "Conectando con ${platformName()}…" }

    override fun onConnectionSuccess() = runOnUiThread {
        status.text = "EN VIVO · ${platformName()}"
        timer.base = SystemClock.elapsedRealtime()
        timer.start()
    }

    override fun onNewBitrate(bitrate: Long) = runOnUiThread {
        if (camera.isStreaming) status.text = "EN VIVO · ${platformName()} · ${bitrate / 1000} kbps"
    }

    override fun onConnectionFailed(reason: String) = runOnUiThread {
        if (camera.getStreamClient().reTry(5000, reason, null)) status.text = "Reconectando…"
        else stop("Falló la conexión: $reason")
    }

    override fun onDisconnect() = runOnUiThread { if (!camera.isStreaming) status.text = "Desconectado" }

    override fun onAuthError() = runOnUiThread { stop("Clave rechazada") }

    override fun onAuthSuccess() {}
}
