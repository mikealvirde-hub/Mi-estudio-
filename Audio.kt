package com.mike.studio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.pedro.encoder.input.audio.CustomAudioEffect
import kotlin.math.abs
import kotlin.math.tanh

private class Comb(size: Int) {
    private val data = FloatArray(size)
    private var i = 0
    private var low = 0f
    fun run(x: Float): Float {
        val out = data[i]
        low = out * 0.6f + low * 0.4f
        data[i] = x + low * 0.78f
        i = (i + 1) % data.size
        return out
    }
}

private class AllPass(size: Int) {
    private val data = FloatArray(size)
    private var i = 0
    fun run(x: Float): Float {
        val old = data[i]
        data[i] = x + old * 0.5f
        i = (i + 1) % data.size
        return old - x
    }
}

class VoiceEffect : CustomAudioEffect() {
    @Volatile var gain = 1f
    @Volatile var gate = 0
    @Volatile var reverb = 0f
    @Volatile var compress = false
    @Volatile var lowCut = false
    @Volatile var presence = 0f
    @Volatile var level = 0
    @Volatile var muted = false
    @Volatile var bass = 0f
    @Volatile var treble = 0f
    @Volatile var echo = 0f
    private var deep = 0f
    private var bright = 0f
    private val repeats = FloatArray(13230)
    private var spot = 0
    @Volatile var withMusic = true
    private val track = FloatArray(2)
    private val late = FloatArray(88200)
    private var head = 0
    private var mirror = ByteArray(0)
    @Volatile private var tap: AudioTrack? = null
    private val combs = listOf(Comb(1557), Comb(1617), Comb(1491), Comb(1422))
    private val passes = listOf(AllPass(556), AllPass(441))
    private var lastIn = 0f
    private var lastHigh = 0f
    private var low = 0f
    private var envelope = 0f
    private var open = 1f

    fun listenLive(on: Boolean, call: Boolean) {
        val old = tap
        tap = null
        old?.release()
        if (!on) return
        val usage = if (call) AudioAttributes.USAGE_VOICE_COMMUNICATION else AudioAttributes.USAGE_MEDIA
        tap = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(usage).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(44100).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            .build().also { it.play() }
    }

    override fun process(pcmBuffer: ByteArray): ByteArray {
        if (mirror.size != pcmBuffer.size) mirror = ByteArray(pcmBuffer.size)
        apply(pcmBuffer, 2)
        try {
            tap?.write(mirror, 0, mirror.size, AudioTrack.WRITE_NON_BLOCKING)
        } catch (e: IllegalStateException) {
            tap = null
        }
        return pcmBuffer
    }

    @Synchronized
    fun apply(pcm: ByteArray, channels: Int) {
        val frame = 2 * channels
        var peak = 0f
        for (start in 0..pcm.size - frame step frame) {
            var x = 0f
            for (c in 0 until channels) {
                val i = start + c * 2
                x += ((pcm[i + 1].toInt() shl 8) or (pcm[i].toInt() and 255)).toFloat()
            }
            x /= channels
            if (lowCut) {
                lastHigh = 0.987f * (lastHigh + x - lastIn)
                lastIn = x
                x = lastHigh
            }
            low += 0.35f * (x - low)
            x += presence * (x - low)
            deep += 0.03f * (x - deep)
            bright += 0.5f * (x - bright)
            x += bass * deep + treble * (x - bright)
            val size = abs(x)
            envelope += (size - envelope) * if (size > envelope) 0.01f else 0.0004f
            val target = if (envelope < gate * 40) 0.08f else 1f
            open += (target - open) * if (target > open) 0.01f else 0.0005f
            var y = x * open
            if (compress && envelope > 6000f) y *= (6000f + (envelope - 6000f) / 3f) / envelope
            y *= gain * if (compress) 1.3f else 1f
            if (reverb > 0f) {
                var wet = 0f
                for (comb in combs) wet += comb.run(y * 0.25f)
                for (pass in passes) wet = pass.run(wet)
                y += wet * reverb
            }
            val past = repeats[spot]
            repeats[spot] = y + past * 0.35f
            spot = (spot + 1) % repeats.size
            y += past * echo
            if (abs(y) > 28000f) {
                val over = 28000f + 4700f * tanh((abs(y) - 28000f) / 4700f)
                y = if (y < 0) -over else over
            }
            if (muted) y = 0f
            if (withMusic) Music.frame(track) else track.fill(0f)
            val back = (Music.delayMs.coerceIn(0, 500) * 441 / 10) * 2
            for (c in 0 until channels) {
                var music = if (channels == 1) (track[0] + track[1]) / 2 else track[c]
                val heard = (y + music).coerceIn(-32768f, 32767f).toInt()
                if (channels == 2) {
                    late[head] = music
                    music = late[(head - back + late.size) % late.size]
                    head = (head + 1) % late.size
                    if (mirror.size == pcm.size) {
                        mirror[start + c * 2] = heard.toByte()
                        mirror[start + c * 2 + 1] = (heard shr 8).toByte()
                    }
                }
                val value = (y + music).coerceIn(-32768f, 32767f).toInt()
                peak = maxOf(peak, abs(value.toFloat()))
                pcm[start + c * 2] = value.toByte()
                pcm[start + c * 2 + 1] = (value shr 8).toByte()
            }
        }
        level = (peak * 100 / 32768).toInt()
    }
}

val VOICE = VoiceEffect()
