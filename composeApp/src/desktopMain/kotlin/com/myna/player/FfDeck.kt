package com.myna.player

import com.myna.player.online.Streams
import org.bytedeco.ffmpeg.global.avutil
import org.bytedeco.javacv.FFmpegFrameFilter
import org.bytedeco.javacv.FFmpegFrameGrabber
import org.bytedeco.javacv.Frame
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.ShortBuffer
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * A Windows deck: FFmpeg decodes the song (any file format, or a YouTube stream) to 44.1 kHz
 * 16-bit stereo, MYNA's sound space is added, and Java Sound plays it.
 * [master] is MYNA's own volume, on top of the deck's crossfade [volume].
 */
class FfDeck(private val space: Space, private val master: () -> Float) : Deck {
    @Volatile private var song: Song? = null
    @Volatile override var volume = 1f

    override fun load(uri: String, startMs: Long) {
        song?.finish()
        song = Song(uri, startMs).also { it.start() }
    }

    override fun play() { song?.playing = true }
    override fun pause() { song?.playing = false }
    override fun seek(ms: Long) { song?.let { it.seekTo = ms; it.position = ms } }
    override val positionMs get() = song?.position ?: 0
    override val durationMs get() = song?.duration ?: -1
    override val ended get() = song?.ended ?: false
    override val failed get() = song?.failed ?: false
    override val quality get() = song?.quality.orEmpty()
    override val quietMs get() = song?.quietMs ?: 0
    override fun release() { song?.finish(); song = null }

    private inner class Song(private val uri: String, private val startMs: Long) : Thread("MYNA deck") {
        @Volatile var playing = false
        @Volatile var seekTo = if (startMs > 0) startMs else -1L
        @Volatile var position = startMs
        @Volatile var duration = -1L
        @Volatile var ended = false
        @Volatile var failed = false
        @Volatile var quality = ""
        @Volatile var quietMs = 0L
        @Volatile private var done = false

        init { isDaemon = true }

        fun finish() { done = true }

        override fun run() {
            var g: FFmpegFrameGrabber? = null
            var line: SourceDataLine? = null
            try {
                g = open()
                g.start()
                g.lengthInTime.takeIf { it > 0 }?.let { duration = it / 1000 }
                // The source's own rate and depth: the grabber's sampleRate is what it resamples to.
                quality = runCatching {
                    val par = g.formatContext.streams(g.audioStream).codecpar()
                    val size = com.myna.player.online.Quality.bytes(uri)
                    // FFmpeg guesses a stream's bitrate from its first chunk and gets it far too low.
                    val bps = if (size > 0 && !java.io.File(uri).isFile) 0 else par.bit_rate().toInt()
                    com.myna.player.online.Quality.label(g.audioCodecName, par.sample_rate(), par.bits_per_raw_sample(), bps, size, duration)
                }.getOrDefault("")
                val fmt = AudioFormat(RATE.toFloat(), 16, 2, true, false)
                // A quarter of a second of buffer: pause and seek answer quickly.
                line = AudioSystem.getSourceDataLine(fmt).apply { open(fmt, RATE) }
                val dsp = SpaceDsp(space).apply { reset(RATE); lead = startMs == 0L }
                var base = position
                var lineBase = 0L
                var skipped = 0L
                var pace = Pace(1f, 0)
                while (!done) {
                    val s = seekTo
                    if (s >= 0) {
                        seekTo = -1
                        g.setAudioTimestamp(s * 1000)
                        line.flush()
                        dsp.reset(); dsp.lead = false; skipped = dsp.dropped
                        pace.close(); pace = Pace(1f, 0)
                        base = s; lineBase = line.longFramePosition; position = s
                    }
                    if (!playing) {
                        if (line.isRunning) line.stop()
                        sleep(15)
                        continue
                    }
                    if (!line.isRunning) line.start()
                    val f = g.grabSamples()
                    if (f == null) {
                        line.drain()
                        ended = true
                        break
                    }
                    val fx = space.fx
                    if (fx.speed != pace.speed || fx.semitones != pace.semitones) {
                        // Positions count on from here at the new speed.
                        base = position; lineBase = line.longFramePosition; skipped = dsp.dropped
                        pace.close(); pace = Pace(fx.speed, fx.semitones)
                    }
                    val samples = pace.run(f) ?: continue
                    val n = samples.remaining()
                    val input = ByteBuffer.allocate(n * 2).order(ByteOrder.LITTLE_ENDIAN)
                    input.asShortBuffer().put(samples)
                    val out = ByteBuffer.allocate(n * 2).order(ByteOrder.LITTLE_ENDIAN)
                    dsp.process(input, out, volume * master())
                    line.write(out.array(), 0, out.position())
                    if (seekTo < 0) position = base + ((line.longFramePosition - lineBase + dsp.dropped - skipped) * 1000 / RATE * pace.speed).toLong()
                    quietMs = dsp.quietMs
                }
            } catch (e: Throwable) {
                if (!done) {
                    DesktopPlatform.log("can't play $uri: ${e.stackTraceToString().take(1500)}")
                    failed = true
                }
            } finally {
                runCatching { line?.close() }
                runCatching { g?.close() }
            }
        }

        private fun open(): FFmpegFrameGrabber {
            val s = Streams.resolve(uri)
            val g = if (s == null) FFmpegFrameGrabber(uri) else {
                FFmpegFrameGrabber(s.url).apply {
                    s.headers.forEach { (k, v) -> if (k.equals("User-Agent", true)) setOption("user_agent", v) }
                    val rest = s.headers.filterKeys { !it.equals("User-Agent", true) }
                    if (rest.isNotEmpty()) setOption("headers", rest.entries.joinToString("") { "${it.key}: ${it.value}\r\n" })
                    setOption("reconnect", "1")
                    setOption("reconnect_streamed", "1")
                    setOption("reconnect_delay_max", "5")
                }
            }
            return g.apply {
                sampleRate = RATE
                audioChannels = 2
                sampleFormat = avutil.AV_SAMPLE_FMT_S16
            }
        }
    }

    /** Changes speed and pitch separately, with FFmpeg's filters. Does nothing at normal speed and pitch. */
    private class Pace(val speed: Float, val semitones: Int) {
        private val filter = if (speed == 1f && semitones == 0) null else {
            val k = 2.0.pow(semitones / 12.0)
            // Playing faster raises the pitch; atempo then takes the speed back without touching it. One atempo goes down to half.
            var tempo = speed / k
            val steps = ArrayList<String>()
            while (tempo < 0.5) { steps += "atempo=0.5"; tempo /= 0.5 }
            steps += "atempo=$tempo"
            FFmpegFrameFilter("asetrate=${(RATE * k).roundToInt()},aresample=$RATE,${steps.joinToString(",")}", 2).apply {
                sampleRate = RATE; sampleFormat = avutil.AV_SAMPLE_FMT_S16; start()
            }
        }

        fun run(f: Frame): ShortBuffer? {
            val g = filter ?: return f.samples?.firstOrNull() as? ShortBuffer
            g.push(f)
            val parts = generateSequence { g.pullSamples() }.mapNotNull { it.samples?.firstOrNull() as? ShortBuffer }
                .map { b -> ShortArray(b.remaining()).also { b.get(it) } }.toList()
            return if (parts.isEmpty()) null else ShortBuffer.allocate(parts.sumOf { it.size }).apply { parts.forEach { put(it) }; flip() }
        }

        fun close() { runCatching { filter?.close() } }
    }

    companion object { const val RATE = 44100 }
}
