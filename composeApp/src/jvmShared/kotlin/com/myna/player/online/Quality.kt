package com.myna.player.online

import java.io.File

/** The line under the seek bar that says how good the song sounds, e.g. "AAC · 44.1 kHz · 128 kbps". */
object Quality {
    /**
     * [codec] is a MIME type ("audio/flac") or an FFmpeg codec name ("flac"). [bitsPerSample], [bps] and
     * [bytes] are 0 when not known; without [bps] the bitrate comes from the size and [durationMs].
     */
    fun label(codec: String?, hz: Int, bitsPerSample: Int, bps: Int, bytes: Long, durationMs: Long): String {
        val c = codec?.lowercase().orEmpty()
        val name = when {
            "opus" in c -> "Opus"
            "mp4a" in c || "aac" in c -> "AAC"
            "flac" in c -> "FLAC"
            "alac" in c -> "ALAC"
            "vorbis" in c -> "Vorbis"
            "mpeg" in c || "mp3" in c -> "MP3"
            "wav" in c || "raw" in c || "pcm" in c -> "WAV"
            "ac3" in c -> "Dolby"
            c.isBlank() -> return ""
            else -> c.substringAfterLast('/').uppercase()
        }
        val kbps = if (bps > 0) bps / 1000 else if (bytes > 0 && durationMs > 0) (bytes * 8 / durationMs).toInt() else 0
        val khz = if (hz <= 0) null else if (hz % 1000 == 0) "${hz / 1000} kHz" else "${String.format(java.util.Locale.ROOT, "%.1f", hz / 1000f)} kHz"
        return listOfNotNull(
            name,
            bitsPerSample.takeIf { it > 0 && name in setOf("FLAC", "ALAC", "WAV") }?.let { "$it-bit" },
            khz,
            kbps.takeIf { it > 0 }?.let { "$it kbps" },
        ).joinToString(" · ")
    }

    /** Size of the song at [uri]: a resolved YouTube stream's length, or a file's size. 0 when not known. Never blocks. */
    fun bytes(uri: String): Long =
        SongLinks.knownVideoId(uri)?.let { YouTubeStreams.lengthOf(it) }
            ?: File(uri).takeIf { it.isFile }?.length() ?: 0

    init {
        check(label("audio/flac", 44100, 16, 0, 5_000_000, 40_000) == "FLAC · 16-bit · 44.1 kHz · 1000 kbps")
        check(label("opus", 48000, 0, 0, 0, 0) == "Opus · 48 kHz")
        check(label("audio/mp4a-latm", 44100, 16, 128_000, 0, 0) == "AAC · 44.1 kHz · 128 kbps")
    }
}
