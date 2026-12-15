package com.mike.studio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteOrder
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit

class Track(val name: String, val uri: Uri)

object Music {
    @Volatile var volume = 0.6f
    @Volatile var playing = false
    @Volatile var loop = false
    @Volatile var delayMs = 0
    @Volatile var failed = false
    @Volatile private var generation = 0
    private val queue = ArrayBlockingQueue<ShortArray>(8)
    private var chunk = ShortArray(0)
    private var offset = 0
    @Volatile private var played = 0L

    fun seconds() = played / 44100f

    fun title() = current?.name

    var tracks = listOf<Track>()
    private var current: Track? = null

    fun name() = current?.let { "Pista: ${it.name}" } ?: "Ninguna pista elegida"

    fun select(context: Context, index: Int) {
        val track = tracks.getOrNull(index) ?: return
        current = track
        load(context, track.uri)
        playing = true
    }

    fun next(context: Context) {
        if (tracks.isNotEmpty()) select(context, (tracks.indexOfFirst { it.uri == current?.uri } + 1) % tracks.size)
    }

    private fun load(context: Context, uri: Uri) {
        release()
        val id = generation
        val app = context.applicationContext
        Thread {
            try {
                do { decode(app, uri, id) } while (id == generation && loop)
            } catch (e: Exception) {
                failed = true
            }
        }.start()
    }

    fun release() {
        generation++
        playing = false
        failed = false
        played = 0
        queue.clear()
    }

    fun frame(out: FloatArray) {
        out[0] = 0f
        out[1] = 0f
        if (!playing) return
        if (offset >= chunk.size) {
            chunk = queue.poll() ?: return
            offset = 0
        }
        out[0] = chunk[offset] * volume
        out[1] = chunk[offset + 1] * volume
        offset += 2
        played++
    }

    private fun decode(context: Context, uri: Uri, id: Int) {
        val extractor = MediaExtractor()
        extractor.setDataSource(context, uri, null)
        val track = (0 until extractor.trackCount).first {
            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith("audio/")
        }
        val format = extractor.getTrackFormat(track)
        extractor.selectTrack(track)
        var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
        codec.configure(format, null, null, 0)
        codec.start()
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var position = 0.0
        try {
            while (id == generation) {
                if (!inputDone) {
                    val input = codec.dequeueInputBuffer(5000)
                    if (input >= 0) {
                        val size = extractor.readSampleData(codec.getInputBuffer(input)!!, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(input, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(input, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val output = codec.dequeueOutputBuffer(info, 5000)
                if (output == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    rate = codec.outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = codec.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                } else if (output >= 0) {
                    val buffer = codec.getOutputBuffer(output)!!
                    buffer.position(info.offset)
                    buffer.limit(info.offset + info.size)
                    val data = buffer.order(ByteOrder.nativeOrder()).asShortBuffer()
                    val frames = data.remaining() / channels
                    val step = rate / 44100.0
                    val result = ShortArray(((frames - position) / step + 2).toInt().coerceAtLeast(0) * 2)
                    var n = 0
                    while (position < frames) {
                        val at = position.toInt() * channels
                        result[n++] = data.get(at)
                        result[n++] = data.get(if (channels > 1) at + 1 else at)
                        position += step
                    }
                    position -= frames
                    codec.releaseOutputBuffer(output, false)
                    val block = result.copyOf(n)
                    while (n > 0 && id == generation && !queue.offer(block, 100, TimeUnit.MILLISECONDS)) {}
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
        } finally {
            codec.release()
            extractor.release()
        }
    }
}
