package com.mike.studio

import android.media.*

class Monitor {
    @Volatile private var running = false
    private var thread: Thread? = null
    var call = false

    @Suppress("MissingPermission")
    fun start(input: AudioDeviceInfo?, output: AudioDeviceInfo?) {
        stop()
        running = true
        thread = Thread {
            val rate = 44100
            val inSize = maxOf(AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), 1024)
            val record = AudioRecord(if (call) MediaRecorder.AudioSource.VOICE_COMMUNICATION else MediaRecorder.AudioSource.VOICE_PERFORMANCE, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, inSize)
            val track = AudioTrack.Builder()
                .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setAudioAttributes(AudioAttributes.Builder()
                    .setUsage(if (call) AudioAttributes.USAGE_VOICE_COMMUNICATION else AudioAttributes.USAGE_MEDIA).build())
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                .build()
            try {
                record.setPreferredDevice(input)
                track.setPreferredDevice(output)
                record.startRecording()
                track.play()
                val buffer = ByteArray(512)
                while (running) {
                    if (record.read(buffer, 0, buffer.size) == buffer.size) {
                        VOICE.apply(buffer, 1)
                        track.write(buffer, 0, buffer.size)
                    }
                }
            } catch (e: Exception) {
                running = false
            } finally {
                record.release()
                track.release()
            }
        }.also { it.start() }
    }

    fun stop() {
        running = false
        thread?.join(500)
        thread = null
    }
}
