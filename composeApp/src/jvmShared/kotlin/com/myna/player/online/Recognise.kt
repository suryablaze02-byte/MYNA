package com.myna.player.online

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sin

/**
 * A sound's fingerprint in the form Shazam's servers read: the strongest points of its spectrum, by time and pitch.
 * The sound itself is never sent. Shazam offers no official way in, so this can stop working any day.
 */
object Fingerprint {
    private const val RATE = 16_000
    private const val N = 2048
    private const val HOP = 128
    private const val BINS = N / 2 + 1
    private val window = FloatArray(N) { (0.5 * (1 - cos(2 * PI * (it + 1) / (N + 1)))).toFloat() }

    private class Peak(val pass: Int, val strength: Int, val bin: Int)

    /** The fingerprint of 16 kHz mono [pcm], ready to send. */
    fun of(pcm: ShortArray): ByteArray {
        val bands = Array(4) { ArrayList<Peak>() }
        val passes = pcm.size / HOP
        val plain = Array(passes) { i -> spectrum(pcm, (i + 1) * HOP) }
        // Each point grows over its neighbours in pitch, then backwards in time, so only the tops of hills stand out.
        val grown = Array(passes) { plain[it].copyOf() }
        for (i in 0 until passes) {
            val g = grown[i]
            for (b in 0 until BINS) {
                if (b < BINS - 2) g[b] = max(g[b], max(g[b + 1], g[b + 2]))
                var m = g[b]
                for (back in intArrayOf(1, 3, 6)) if (i >= back) { m = max(m, grown[i - back][b]); grown[i - back][b] = m }
            }
            // The point 46 passes back has all the neighbours it needs now.
            if (i >= 45) peaks(plain, grown, i + 1, bands)
        }
        return encode(bands, pcm.size)
    }

    private fun peaks(plain: Array<FloatArray>, grown: Array<FloatArray>, done: Int, bands: Array<ArrayList<Peak>>) {
        val at = done - 46
        val p = plain[at]
        val near = grown.getOrNull(done - 49) ?: EMPTY
        for (b in 10 until 1015) {
            val v = p[b]
            if (v < 1f / 64 || v < near[b - 1]) continue
            var m = 0f
            for (o in NEAR) m = max(m, near[b + o])
            if (v <= m) continue
            for (o in FAR) {
                // The far neighbours count from a 256-pass ring, so the late ones are passes before this.
                val j = done + if (o > 0) o - 256 else o
                if (j in 0 until done) m = max(m, grown[j][b - 1])
            }
            if (v <= m) continue
            val mid = strength(v); val low = strength(p[b - 1]); val high = strength(p[b + 1])
            val bend = mid * 2 - low - high
            if (bend <= 0) continue
            val bin = (b * 64 + (high - low) * 32 / bend).toInt()
            val hz = bin * (RATE / 2.0 / 1024 / 64)
            val band = when { hz < 250 -> continue; hz < 520 -> 0; hz < 1450 -> 1; hz < 3500 -> 2; hz <= 5500 -> 3; else -> continue }
            bands[band] += Peak(at, mid.toInt(), bin)
        }
    }

    private val EMPTY = FloatArray(BINS)
    private val NEAR = intArrayOf(-10, -7, -4, -3, 1, 2, 5, 8)
    private val FAR = (listOf(-53, -45) + (165..200 step 7) + (214..249 step 7)).toIntArray()
    private fun strength(v: Float) = ln(max(1f / 64, v).toDouble()) * 1477.3 + 6144

    /** How strong each pitch is in the [N] samples up to [end]. */
    private fun spectrum(pcm: ShortArray, end: Int): FloatArray {
        val re = DoubleArray(N); val im = DoubleArray(N)
        for (i in 0 until N) { val j = end - N + i; if (j >= 0) re[i] = (pcm[j] * window[i]).toDouble() }
        fft(re, im)
        return FloatArray(BINS) { max((re[it] * re[it] + im[it] * im[it]) / (1 shl 17), 1e-10).toFloat() }
    }

    private fun fft(re: DoubleArray, im: DoubleArray) {
        var j = 0
        for (i in 1 until N) {
            var bit = N shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) { val t = re[i]; re[i] = re[j]; re[j] = t }
        }
        var len = 2
        while (len <= N) {
            val step = N / len
            for (i in 0 until N step len) for (k in 0 until len / 2) {
                val c = COS[k * step]; val s = SIN[k * step]
                val a = i + k; val b = a + len / 2
                val x = re[b] * c - im[b] * s; val y = re[b] * s + im[b] * c
                re[b] = re[a] - x; im[b] = im[a] - y
                re[a] += x; im[a] += y
            }
            len = len shl 1
        }
    }

    private val COS = DoubleArray(N / 2) { cos(-2 * PI * it / N) }
    private val SIN = DoubleArray(N / 2) { sin(-2 * PI * it / N) }

    private fun le(n: Int) = ByteBuffer.allocate(n).order(ByteOrder.LITTLE_ENDIAN)

    private fun encode(bands: Array<ArrayList<Peak>>, samples: Int): ByteArray {
        val body = ByteArrayOutputStream()
        bands.forEachIndexed { i, ps ->
            if (ps.isEmpty()) return@forEachIndexed
            val o = ByteArrayOutputStream()
            var last = 0
            for (p in ps) {
                if (p.pass - last >= 255) { o.write(255); o.write(le(4).putInt(p.pass).array()); last = p.pass }
                o.write(p.pass - last)
                o.write(le(4).putShort(p.strength.toShort()).putShort(p.bin.toShort()).array())
                last = p.pass
            }
            body.write(le(8).putInt(0x60030040 + i).putInt(o.size()).array())
            body.write(o.toByteArray())
            repeat((4 - o.size() % 4) % 4) { body.write(0) }
        }
        val size = body.size() + 8
        val b = le(48 + size).putInt(0xCAFE2580.toInt()).putInt(0).putInt(size).putInt(0x94119C00.toInt())
            .putInt(0).putInt(0).putInt(0).putInt(3 shl 27).putInt(0).putInt(0).putInt((samples + RATE * 0.24).toInt()).putInt(0x7C0000)
            .putInt(0x40000000).putInt(size).put(body.toByteArray())
        val crc = CRC32().apply { update(b.array(), 8, b.capacity() - 8) }
        b.putInt(4, crc.value.toInt())
        return b.array()
    }
}
