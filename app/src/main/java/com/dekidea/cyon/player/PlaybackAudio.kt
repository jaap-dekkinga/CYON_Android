package com.dekidea.cyon.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import java.nio.ByteBuffer

/**
 * Upsamples low-rate audio (below 32 kHz, e.g. the 24 kHz mono MP3s of the CYOA
 * stories) to 48 kHz before it reaches the AudioTrack. A test on an x86_64
 * emulator played 24 kHz episodes about 1.8x too fast because the platform audio
 * path consumed the 24 kHz track at the wrong rate. Handing the platform its
 * native 48 kHz avoids that path; on phones it is inaudible and cheap.
 */
@OptIn(UnstableApi::class)
internal class LowRateUpsampler : AudioProcessor {
    private val sonic = SonicAudioProcessor()

    override fun configure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            sonic.reset() // Sonic only takes 16-bit PCM: stay inactive
            return AudioFormat.NOT_SET
        }
        val upsample = inputAudioFormat.sampleRate in 1 until MIN_NATIVE_RATE
        sonic.setOutputSampleRateHz(if (upsample) TARGET_RATE else SonicAudioProcessor.SAMPLE_RATE_NO_CHANGE)
        // with no rate change (and speed 1) Sonic reports itself inactive and is skipped
        return sonic.configure(inputAudioFormat)
    }

    override fun isActive(): Boolean = sonic.isActive
    override fun queueInput(inputBuffer: ByteBuffer) = sonic.queueInput(inputBuffer)
    override fun queueEndOfStream() = sonic.queueEndOfStream()
    override fun getOutput(): ByteBuffer = sonic.output
    override fun isEnded(): Boolean = sonic.isEnded
    override fun getDurationAfterProcessorApplied(durationUs: Long): Long = durationUs
    @Suppress("DEPRECATION")
    override fun flush() = sonic.flush()
    override fun reset() = sonic.reset()

    private companion object {
        const val MIN_NATIVE_RATE = 32_000
        const val TARGET_RATE = 48_000
    }
}

/** Renderers whose audio sink runs [LowRateUpsampler] ahead of ExoPlayer's own processors. */
@OptIn(UnstableApi::class)
internal class CyonRenderersFactory(context: Context) : DefaultRenderersFactory(context) {
    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioTrackPlaybackParams: Boolean,
    ): AudioSink = DefaultAudioSink.Builder(context)
        .setEnableFloatOutput(enableFloatOutput)
        .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
        .setAudioProcessors(arrayOf(LowRateUpsampler()))
        .build()
}

/** ExoPlayer builder with [CyonRenderersFactory]. */
@OptIn(UnstableApi::class)
internal fun cyonPlayerBuilder(context: Context): ExoPlayer.Builder =
    ExoPlayer.Builder(context, CyonRenderersFactory(context))
