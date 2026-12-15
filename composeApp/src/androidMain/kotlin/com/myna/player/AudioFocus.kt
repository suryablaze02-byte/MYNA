package com.myna.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Pauses for calls and other apps' sound, and when headphones come off. One focus request for the whole
 * player: the two decks of a crossfade must not take focus from each other. Android itself lowers the
 * volume for short sounds such as a navigation voice.
 */
class AudioFocus(private val ctx: Context, private val engine: Engine, scope: CoroutineScope) {
    private val am = ctx.getSystemService(AudioManager::class.java)
    /** Paused for something short, such as a call: play again when it is over. */
    private var resume = false
    private var listening = false

    private val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
        .setOnAudioFocusChangeListener { change ->
            val playing = engine.state.value.playing
            when (change) {
                AudioManager.AUDIOFOCUS_LOSS -> { resume = false; if (playing) engine.toggle() }
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> if (playing) { resume = true; engine.toggle() }
                AudioManager.AUDIOFOCUS_GAIN -> if (resume) { resume = false; if (!playing) engine.toggle() }
            }
        }.build()

    private val unplugged = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { if (engine.state.value.playing) engine.toggle() }
    }

    init {
        scope.launch {
            engine.state.map { it.playing }.distinctUntilChanged().collect { playing ->
                if (playing) {
                    resume = false
                    // Refused during a call.
                    if (am.requestAudioFocus(request) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) engine.toggle()
                    else if (!listening) {
                        ctx.registerReceiver(unplugged, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
                        listening = true
                    }
                } else {
                    if (listening) { ctx.unregisterReceiver(unplugged); listening = false }
                    if (!resume) am.abandonAudioFocusRequest(request)
                }
            }
        }
    }
}
