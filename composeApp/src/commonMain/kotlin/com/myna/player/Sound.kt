package com.myna.player

import kotlin.math.max

/** Everything that shapes the sound, as both decks use it. Gains are dB on [BANDS]. */
class SoundSet(
    val space: Int = 0, val eq: List<Float> = FLAT, val level: Float = 0f, val clearBass: Int = 0, val phones: Phones? = null,
    val even: Boolean = false, val skipSilence: Boolean = false, val speed: Float = 1f, val semitones: Int = 0,
) {
    companion object {
        val BANDS = listOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)
        val FLAT = List(10) { 0f }
        val PRESETS = listOf("Flat", "Bass", "Vocal", "Bright", "Warm")
        private val CURVES = listOf(
            FLAT,
            listOf(6f, 6f, 5f, 2.5f, 1f, 0f, 0f, 0f, 0f, 0f),
            listOf(-2f, -2f, -1.5f, -1f, 1.5f, 3f, 3.5f, 4f, 2.5f, 1f),
            listOf(0f, 0f, 0f, 0f, 0f, 0f, 2f, 3f, 4.5f, 6f),
            listOf(3f, 3f, 2.5f, 2f, 1f, 0f, -0.5f, -1f, -2f, -2.5f),
        )
        fun preset(i: Int) = CURVES.getOrElse(i) { FLAT }
        /** How far to turn down so [gains] can't push the music past full volume. */
        fun safe(gains: List<Float>) = -max(0f, gains.max())
    }
}

/** A pair of headphones and the curve that corrects it, from AutoEq. */
data class Phones(val name: String, val kind: String, val path: String, val level: Float = 0f, val gains: List<Float> = emptyList()) {
    fun encode() = (listOf(name, kind, path, "$level") + gains.map { "$it" }).joinToString("\t")

    companion object {
        fun decode(s: String): Phones? {
            val f = s.split('\t')
            val g = f.drop(4).mapNotNull { it.toFloatOrNull() }
            return if (g.size != 10) null else Phones(f[0], f[1], f[2], f[3].toFloatOrNull() ?: 0f, g)
        }
    }
}
