package com.mike.studio

import android.app.ActivityManager
import android.content.Context
import android.media.MediaCodecList
import android.os.Build

data class Quality(val name: String, val width: Int, val height: Int, val bitrate: Int, val fps: Int = 30) {
    override fun toString() = name
}

data class Report(val lines: List<String>, val qualities: List<Quality>)

object DeviceScan {
    fun run(context: Context): Report {
        val memory = ActivityManager.MemoryInfo()
        context.getSystemService(ActivityManager::class.java).getMemoryInfo(memory)
        val gb = memory.totalMem / 1_073_741_824.0
        val cores = Runtime.getRuntime().availableProcessors()
        val encoders = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter { it.isEncoder }
        fun of(mime: String) = encoders.filter { c -> c.supportedTypes.any { it.equals(mime, true) } }
        fun h264(w: Int, h: Int) = of("video/avc").any {
            it.getCapabilitiesForType("video/avc").videoCapabilities?.areSizeAndRateSupported(w, h, 30.0) == true
        }
        val qualities = mutableListOf(Quality("Baja 480p", 854, 480, 1_500_000))
        if (gb >= 3.5 && h264(1280, 720)) qualities.add(Quality("Media 720p", 1280, 720, 3_000_000))
        if (gb >= 5.5 && cores >= 8 && h264(1920, 1080)) qualities.add(Quality("Alta 1080p", 1920, 1080, 5_000_000))
        if (gb >= 7.0 && cores >= 8 && of("video/avc").any {
                it.getCapabilitiesForType("video/avc").videoCapabilities?.areSizeAndRateSupported(1920, 1080, 60.0) == true
            }) qualities.add(Quality("Máxima 1080p 60 fps", 1920, 1080, 6_000_000, 60))
        val codecs = listOf("H.264" to "video/avc", "H.265" to "video/hevc", "AV1" to "video/av01")
            .filter { of(it.second).isNotEmpty() }.joinToString { it.first }
        return Report(
            listOf(
                "Procesador: ${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL} ($cores núcleos)",
                "Memoria RAM: %.1f GB".format(gb),
                "Codificadores: $codecs",
                "Android: ${Build.VERSION.RELEASE}",
                "Calidad: ${qualities.joinToString { it.name }}"
            ),
            qualities
        )
    }
}
