package com.dekidea.cyon.tuneurl

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.io.FileDescriptor
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Decodes an audio file to mono 16-bit PCM at [targetRate] (10 240 Hz, the
 * TuneURL fingerprint rate) and hands it out in blocks. Uses the platform codecs,
 * so anything ExoPlayer can play from a file (MP3, AAC/M4A, WAV, Ogg) works.
 */
class PcmDecoder(private val targetRate: Int = FINGERPRINT_SAMPLE_RATE) {

    suspend fun decode(file: File, onBlock: suspend (ShortArray) -> Unit) =
        decode({ setDataSource(file.absolutePath) }, onBlock)

    suspend fun decode(fd: FileDescriptor, offset: Long, length: Long, onBlock: suspend (ShortArray) -> Unit) =
        decode({ setDataSource(fd, offset, length) }, onBlock)

    private suspend fun decode(source: MediaExtractor.() -> Unit, onBlock: suspend (ShortArray) -> Unit) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.source()
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: throw IllegalArgumentException("no audio track")
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val decoder = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec = decoder
            decoder.configure(format, null, null, 0)
            decoder.start()

            var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var floatPcm = false
            var resampler = Resampler(sampleRate, targetRate)
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false

            while (!outputDone) {
                coroutineContext.ensureActive()
                if (!inputDone) {
                    val inIndex = decoder.dequeueInputBuffer(10_000)
                    if (inIndex >= 0) {
                        val buf = decoder.getInputBuffer(inIndex)!!
                        val size = extractor.readSampleData(buf, 0)
                        if (size < 0) {
                            decoder.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(inIndex, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIndex = decoder.dequeueOutputBuffer(info, 10_000)
                when {
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val out = decoder.outputFormat
                        sampleRate = out.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        channels = out.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        floatPcm = out.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                            out.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                        resampler = Resampler(sampleRate, targetRate)
                    }
                    outIndex >= 0 -> {
                        if (info.size > 0) {
                            val buf = decoder.getOutputBuffer(outIndex)!!.order(ByteOrder.nativeOrder())
                            buf.position(info.offset)
                            buf.limit(info.offset + info.size)
                            val mono = if (floatPcm) {
                                val fb = buf.asFloatBuffer()
                                FloatArray(fb.remaining() / channels) { i ->
                                    var sum = 0f
                                    for (c in 0 until channels) sum += fb.get(i * channels + c)
                                    sum / channels * 32767f
                                }
                            } else {
                                val sb = buf.asShortBuffer()
                                FloatArray(sb.remaining() / channels) { i ->
                                    var sum = 0f
                                    for (c in 0 until channels) sum += sb.get(i * channels + c)
                                    sum / channels
                                }
                            }
                            decoder.releaseOutputBuffer(outIndex, false)
                            val block = resampler.process(mono)
                            if (block.isNotEmpty()) onBlock(block)
                        } else {
                            decoder.releaseOutputBuffer(outIndex, false)
                        }
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    }
                }
            }
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            extractor.release()
        }
    }

    companion object {
        const val FINGERPRINT_SAMPLE_RATE = 10_240
    }
}

/**
 * Streaming sample-rate converter: box-filter anti-aliasing then linear
 * interpolation. Adequate for fingerprinting, which only looks at the strongest
 * spectral peaks below 5 kHz.
 */
class Resampler(private val inRate: Int, private val outRate: Int) {
    private val step = inRate.toDouble() / outRate
    private val taps = if (inRate > outRate) kotlin.math.max(1, kotlin.math.round(step).toInt()) else 1
    private val history = FloatArray(taps)
    private var historyPos = 0
    private var historySum = 0f
    private var position = 0.0 // position of the next output sample, in input samples
    private var previous = 0f
    private var consumed = 0L

    fun process(input: FloatArray): ShortArray {
        if (inRate == outRate) return ShortArray(input.size) { clamp(input[it]) }
        val filtered = FloatArray(input.size)
        for (i in input.indices) {
            historySum += input[i] - history[historyPos]
            history[historyPos] = input[i]
            historyPos = (historyPos + 1) % taps
            filtered[i] = historySum / taps
        }
        val out = ArrayList<Short>(input.size * outRate / inRate + 2)
        val base = consumed
        while (position < base + filtered.size) {
            val idx = position - base
            val i0 = kotlin.math.floor(idx).toInt()
            val frac = (idx - i0).toFloat()
            val a = if (i0 < 0) previous else filtered[i0]
            val b = if (i0 + 1 < filtered.size) filtered[i0 + 1] else filtered[filtered.size - 1]
            out += clamp(a + (b - a) * frac)
            position += step
        }
        consumed += filtered.size
        if (filtered.isNotEmpty()) previous = filtered[filtered.size - 1]
        return out.toShortArray()
    }

    private fun clamp(v: Float): Short = v.coerceIn(-32768f, 32767f).toInt().toShort()
}
