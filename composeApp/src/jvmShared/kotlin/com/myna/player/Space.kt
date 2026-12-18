package com.myna.player

import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** How a sound space sounds (reverb amount, room size, damping, pre-delay, stereo width), and the equaliser. Shared by both decks. */
class Space {
    @Volatile var wet = 0f
    @Volatile var room = 0.5f
    @Volatile var damp = 0.5f
    @Volatile var preMs = 0f
    @Volatile var width = 1f
    @Volatile var fx = SoundSet()
    /** Even volume's last gain, in dB: the next song starts from it. */
    @Volatile var evenGain = 0f

    fun set(s: SoundSet) { fx = s; set(s.space) }

    /** Sets the space: 0 Off, 1 Studio, 2 Stage, 3 Big Hall, 4 Headset. */
    fun set(space: Int) {
        // wet, room size, damping, pre-delay ms, width.
        // Studio: a small, close, bright room. Stage: live, a medium hall in front of you.
        // Big Hall: a large concert hall with a long tail. Headset: very wide, almost no room.
        val v = when (space) {
            1 -> floatArrayOf(0.10f, 0.30f, 0.65f, 4f, 1.15f)
            2 -> floatArrayOf(0.20f, 0.65f, 0.40f, 18f, 1.35f)
            3 -> floatArrayOf(0.30f, 0.90f, 0.20f, 40f, 1.45f)
            4 -> floatArrayOf(0.05f, 0.15f, 0.70f, 0f, 1.75f)
            else -> floatArrayOf(0f, 0.5f, 0.5f, 0f, 1f)
        }
        room = v[1]; damp = v[2]; preMs = v[3]; width = v[4]; wet = v[0]
    }
}

/** One equaliser band: a peak (or with [shelf] everything below) at [hz], for both channels. */
private class Band(val hz: Double, val shelf: Boolean = false) {
    var gain = 0f; private set
    private var b0 = 1.0; private var b1 = 0.0; private var b2 = 0.0; private var a1 = 0.0; private var a2 = 0.0
    private var l1 = 0.0; private var l2 = 0.0; private var r1 = 0.0; private var r2 = 0.0

    /** The usual cookbook filter. The memory stays, so turning a band while a song plays doesn't click. */
    fun tune(db: Float, rate: Int) {
        gain = db
        val a = 10.0.pow(db / 40.0)
        val w = 2 * PI * hz / rate
        val c = cos(w)
        val q = if (shelf) 0.707 else 1.41
        val alpha = sin(w) / (2 * q)
        val a0: Double
        if (shelf) {
            val k = 2 * sqrt(a) * alpha
            a0 = (a + 1) + (a - 1) * c + k
            b0 = a * ((a + 1) - (a - 1) * c + k) / a0
            b1 = 2 * a * ((a - 1) - (a + 1) * c) / a0
            b2 = a * ((a + 1) - (a - 1) * c - k) / a0
            a1 = -2 * ((a - 1) + (a + 1) * c) / a0
            a2 = ((a + 1) + (a - 1) * c - k) / a0
        } else {
            a0 = 1 + alpha / a
            b0 = (1 + alpha * a) / a0; b1 = -2 * c / a0; b2 = (1 - alpha * a) / a0
            a1 = -2 * c / a0; a2 = (1 - alpha / a) / a0
        }
    }

    fun left(x: Double): Double { val y = b0 * x + l1; l1 = b1 * x - a1 * y + l2; l2 = b2 * x - a2 * y; return y }
    fun right(x: Double): Double { val y = b0 * x + r1; r1 = b1 * x - a1 * y + r2; r2 = b2 * x - a2 * y; return y }
}

/**
 * MYNA's sound, inside the player itself so it is the same on every device and speaker: the equaliser,
 * headphone correction, Clear Bass and Even volume, then a Freeverb-style room (8 comb + 4 all-pass
 * filters per side) and a mid/side widener, on 16-bit little-endian stereo. One per song.
 */
class SpaceDsp(private val s: Space) {
    private class Comb(n: Int) {
        val buf = FloatArray(n); var i = 0; var store = 0f
        fun run(x: Float, fb: Float, damp: Float): Float {
            val y = buf[i]
            store = y * (1 - damp) + store * damp
            buf[i] = x + store * fb
            if (++i == buf.size) i = 0
            return y
        }
    }

    private class AllPass(n: Int) {
        val buf = FloatArray(n); var i = 0
        fun run(x: Float): Float {
            val b = buf[i]
            buf[i] = x + b * 0.5f
            if (++i == buf.size) i = 0
            return b - x
        }
    }

    private var combsL = emptyList<Comb>(); private var combsR = emptyList<Comb>()
    private var allL = emptyList<AllPass>(); private var allR = emptyList<AllPass>()
    private var pre = FloatArray(1); private var preI = 0
    private var rate = 44100

    /** Clears the room's echo (after a seek) and sets the sample rate. */
    fun reset(sampleRate: Int = rate) {
        rate = sampleRate
        val k = rate / 44100f
        fun n(x: Int) = max(1, (x * k).toInt())
        combsL = COMBS.map { Comb(n(it)) }; combsR = COMBS.map { Comb(n(it + SPREAD)) }
        allL = ALLS.map { AllPass(n(it)) }; allR = ALLS.map { AllPass(n(it + SPREAD)) }
        pre = FloatArray(max(1, rate / 10)); preI = 0
    }

    init { reset() }

    // ---- equaliser, headphones, Clear Bass
    private val eq = SoundSet.BANDS.map { Band(it.toDouble()) }
    private val phones = SoundSet.BANDS.map { Band(it.toDouble()) }
    private val bass = Band(90.0, shelf = true)
    private var bands = emptyList<Band>()
    private var tuned: SoundSet? = null
    private var tunedRate = 0
    private var level = 1f

    private fun tune(f: SoundSet) {
        tuned = f; tunedRate = rate
        eq.forEachIndexed { i, b -> b.tune(f.eq[i], rate) }
        phones.forEachIndexed { i, b -> b.tune(f.phones?.gains?.getOrNull(i) ?: 0f, rate) }
        bass.tune(f.clearBass * 0.9f, rate)
        bands = (eq + phones + bass).filter { it.gain != 0f }
        level = db(f.level + (f.phones?.level ?: 0f) - f.clearBass * 0.45f)
    }

    // ---- even volume: the song's loudness so far decides how far to turn it up or down
    private var blockSum = 0.0
    private var blockN = 0
    private var total = 0.0
    private var blocks = 0
    private var even = s.evenGain
    private var evenWant = db(s.evenGain)
    private var evenMul = evenWant

    private fun measure(l: Float, r: Float) {
        blockSum += l * l + r * r
        if (++blockN < rate * 2 / 5) return
        val p = blockSum / blockN
        blockSum = 0.0; blockN = 0
        // Silence and quiet breaks don't count.
        if (p < 1e-5 || blocks > 0 && p < total / blocks * 0.1) return
        total += p; blocks++
        val want = (TARGET - 10 * log10(total / blocks)).toFloat().coerceIn(-15f, 6f)
        // Found within the first seconds; after that it only drifts.
        val step = if (blocks <= 8) 3f else 0.2f
        even += (want - even).coerceIn(-step, step)
        evenWant = db(even)
        s.evenGain = even
    }

    // ---- silence
    /** Set for a song played from its start: its silent opening is dropped. */
    @Volatile var lead = false
    /** Frames dropped, so the place in the song stays right. */
    @Volatile var dropped = 0L; private set
    private var quiet = 0
    /** How long it has been silent, in ms. */
    val quietMs: Long get() = quiet * 1000L / rate
    private var hold = 1f

    /** Reads stereo frames from [input] and writes them, with the space and [gain], to [out]. */
    fun process(input: ByteBuffer, out: ByteBuffer, gain: Float = 1f) {
        // ExoPlayer starts a song with one empty buffer as both input and output, which can't be copied into itself.
        if (!input.hasRemaining()) return
        val f = s.fx
        if (f !== tuned || rate != tunedRate) tune(f)
        if (f.skipSilence) {
            if (lead) while (input.remaining() >= 4) {
                val at = input.position()
                if (max(abs(input.getShort(at).toInt()), abs(input.getShort(at + 2).toInt())) > SILENT || dropped > rate * 15L) { lead = false; break }
                input.position(at + 4)
                dropped++
            }
            for (i in input.position()..input.limit() - 4 step 4) {
                if (max(abs(input.getShort(i).toInt()), abs(input.getShort(i + 2).toInt())) > SILENT) quiet = 0 else quiet++
            }
        } else quiet = 0
        val wet = s.wet; val width = s.width
        val shape = bands.isNotEmpty() || f.even || level != 1f
        if (wet == 0f && width == 1f && gain == 1f && !shape) { out.put(input); return }
        val fb = s.room * 0.28f + 0.7f
        val damp = s.damp * 0.4f
        val delay = (s.preMs * rate / 1000).toInt().coerceIn(0, pre.size - 1)
        val w = wet * 3f
        val dry = 1f - wet * 0.5f
        val room = wet > 0f
        while (input.remaining() >= 4) {
            var l = input.short / 32768f
            var r = input.short / 32768f
            if (shape) {
                if (f.even) {
                    measure(l, r)
                    evenMul += (evenWant - evenMul) * SLIDE
                }
                var x = l.toDouble() * level; var y = r.toDouble() * level
                for (b in bands) { x = b.left(x); y = b.right(y) }
                l = x.toFloat(); r = y.toFloat()
                if (f.even) { l *= evenMul; r *= evenMul }
                // Peaks past full volume are turned down for a moment instead of crackling.
                val peak = max(abs(l), abs(r)) * hold
                if (peak > 0.98f) hold *= 0.98f / peak else if (hold < 1f) hold = (hold + RELEASE).coerceAtMost(1f)
                l *= hold; r *= hold
            }
            var rl = 0f; var rr = 0f
            if (room) {
                // Pre-delay: the gap before the room answers, longer in bigger rooms.
                pre[preI] = (l + r) * 0.015f
                val x = pre[(preI - delay + pre.size) % pre.size]
                if (++preI == pre.size) preI = 0
                for (c in combsL) rl += c.run(x, fb, damp)
                for (c in combsR) rr += c.run(x, fb, damp)
                for (a in allL) rl = a.run(rl)
                for (a in allR) rr = a.run(rr)
            }
            var ol = l * dry + rl * w
            var or = r * dry + rr * w
            // Mid / side: more side makes the sound wider than the speakers.
            val m = (ol + or) * 0.5f; val sd = (ol - or) * 0.5f * width
            ol = (m + sd) * gain; or = (m - sd) * gain
            out.putShort((ol.coerceIn(-1f, 1f) * 32767).toInt().toShort())
            out.putShort((or.coerceIn(-1f, 1f) * 32767).toInt().toShort())
        }
    }

    private companion object {
        val COMBS = listOf(1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617)
        val ALLS = listOf(556, 441, 341, 225)
        const val SPREAD = 23
        /** Even volume's loudness, in dB: about where streaming services put it. */
        const val TARGET = -14.0
        /** About -54 dB. */
        const val SILENT = 64
        const val SLIDE = 0.0002f
        const val RELEASE = 0.00002f
        fun db(x: Float) = 10f.pow(x / 20)
    }
}
