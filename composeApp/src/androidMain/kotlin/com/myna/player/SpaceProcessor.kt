package com.myna.player

import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessorChain
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Runs [SpaceDsp] inside ExoPlayer, on 16-bit sound. Mono songs become stereo first. */
@UnstableApi
class SpaceProcessor(s: Space) : BaseAudioProcessor() {
    val dsp = SpaceDsp(s)
    private var mono = false

    override fun onConfigure(f: AudioFormat): AudioFormat {
        if (f.encoding != C.ENCODING_PCM_16BIT || f.channelCount > 2) return AudioFormat.NOT_SET
        mono = f.channelCount == 1
        dsp.reset(f.sampleRate)
        return AudioFormat(f.sampleRate, 2, C.ENCODING_PCM_16BIT)
    }

    override fun queueInput(input: ByteBuffer) {
        val two = if (!mono) input else ByteBuffer.allocate(input.remaining() * 2).order(ByteOrder.nativeOrder()).apply {
            while (input.remaining() >= 2) { val x = input.short; putShort(x); putShort(x) }
            flip()
        }
        val out = replaceOutputBuffer(two.remaining())
        dsp.process(two, out)
        out.flip()
    }

    override fun onFlush() { if (isActive) dsp.reset() }
}

/** MYNA's sound, then speed and pitch. Tells the player how much silence was dropped, so its clock stays right. */
@UnstableApi
class SoundChain(private val space: SpaceProcessor) : AudioProcessorChain {
    private val sonic = SonicAudioProcessor()
    override fun getAudioProcessors(): Array<AudioProcessor> = arrayOf(space, sonic)
    override fun applyPlaybackParameters(p: PlaybackParameters): PlaybackParameters { sonic.setSpeed(p.speed); sonic.setPitch(p.pitch); return p }
    override fun applySkipSilenceEnabled(on: Boolean) = false
    override fun getMediaDuration(playoutDurationUs: Long) = sonic.getMediaDuration(playoutDurationUs)
    override fun getSkippedOutputFrameCount() = space.dsp.dropped
}
