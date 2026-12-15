package com.myna.player

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.audiofx.Virtualizer
import androidx.media3.common.PlaybackParameters
import androidx.media3.exoplayer.ExoPlayer
import kotlin.math.pow

/**
 * What Android adds around MYNA's own sound ([SpaceProcessor], inside each deck): speed and pitch, the
 * headset virtualiser, Dolby and the chosen output. Both decks share one audio session.
 */
class AndroidSound(private val ctx: Context) {
    val session: Int = ctx.getSystemService(AudioManager::class.java).generateAudioSessionId()
    private val wide = runCatching { Virtualizer(0, session) }.getOrNull()
    /** The room and width, applied inside each deck by [SpaceProcessor]. */
    val space = Space()
    private val decks = mutableSetOf<ExoPlayer>()

    fun attach(p: ExoPlayer) { decks += p; pace(p); runCatching { p.setPreferredAudioDevice(preferred) } }

    /** The speaker or headphones picked in "Play on"; null lets Android choose. */
    var preferred: android.media.AudioDeviceInfo? = null
        set(v) { field = v; decks.forEach { runCatching { it.setPreferredAudioDevice(v) } } }
    fun detach(p: ExoPlayer) { decks -= p }

    /** The sound now; a deck made later starts with it. */
    private var set = SoundSet()

    fun apply(s: SoundSet) {
        set = s
        space.set(s)
        // Android's own virtualiser only helps in headphones, so only Headset uses it.
        runCatching { wide?.apply { if (s.space == 4 && strengthSupported) setStrength(1000); enabled = s.space == 4 } }
        decks.forEach(::pace)
    }

    private fun pace(p: ExoPlayer) { p.playbackParameters = PlaybackParameters(set.speed, 2f.pow(set.semitones / 12f)) }

    /** The phone's Dolby Atmos app, if it has one. */
    private fun dolby(): Intent? = DOLBY_APPS.firstNotNullOfOrNull { ctx.packageManager.getLaunchIntentForPackage(it) }

    val hasDolby get() = dolby() != null

    /** Opens Dolby Atmos; false when the phone has none. */
    fun openDolby(): Boolean = dolby()?.let { runCatching { ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess } ?: false

    companion object {
        private val DOLBY_APPS = listOf(
            "com.motorola.dolby.dolbyui", "com.dolby.daxappui", "com.dolby.dax2appUI", "com.dolby.atmos",
            "com.dolby.ds1appUI", "com.oneplus.sound.tuner", "com.samsung.android.soundassistant",
        )
    }
}
