package com.dekidea.cyon.tuneurl

import android.util.Log
import com.dekidea.cyon.domain.TriggerScanner
import com.dekidea.cyon.domain.TuneUrlMoment
import java.io.File
import android.os.Process
import java.util.concurrent.Executors
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

/**
 * Android counterpart of iOS `Detector.processAudio(for:)`: scans a whole
 * downloaded episode for the trigger sound and resolves each occurrence with the
 * server. Unlike the iOS batch call it streams: the file is decoded block by
 * block and every moment is emitted as soon as it is resolved, so the scan runs
 * ahead of the playhead (see docs/adr/0003-file-scan-on-android.md).
 *
 * Search per position:
 * 1. Coarse pass: a [ScanConfig.windowSeconds] window every [ScanConfig.coarseHopSeconds].
 * 2. When the local similarity passes [ScanConfig.threshold], refine ±1 hop in
 *    [ScanConfig.fineHopSeconds] steps and keep the best window start.
 * 3. Fingerprint [ScanConfig.matchSeconds] from that start (trigger + identifiable
 *    audio, like iOS `totalMatchSize`) and ask the server; skip past it.
 */
class FileTriggerScanner(
    private val triggerPcm: () -> ShortArray?,
    private val engine: FingerprintEngine,
    private val resolver: MatchResolver,
    private val decoder: PcmDecoder = PcmDecoder(),
    private val config: ScanConfig = ScanConfig(),
) : TriggerScanner {

    override fun scan(file: File): Flow<TuneUrlMoment> = flow {
        val trigger = triggerPcm()
        if (trigger == null || trigger.isEmpty()) {
            Log.e(TAG, "no trigger sound: scan skipped")
            return@flow
        }
        val started = System.currentTimeMillis()
        val state = ScanState(config, trigger)
        decoder.decode(file) { block -> state.append(block, endOfFile = false, this) }
        state.append(ShortArray(0), endOfFile = true, this)
        Log.d(TAG, "scan done ${file.name}: ${state.found} moments in ${System.currentTimeMillis() - started} ms")
    }.flowOn(scanDispatcher)

    /** Exposed for unit tests: run the search over PCM already in memory. */
    internal fun scanPcm(pcm: ShortArray, trigger: ShortArray): Flow<TuneUrlMoment> = flow {
        val state = ScanState(config, trigger)
        state.append(pcm, endOfFile = true, this)
    }

    private inner class ScanState(private val cfg: ScanConfig, private val trigger: ShortArray) {
        private val buffer = PcmBuffer()
        private var next = 0L // absolute sample index of the next window start to test
        var found = 0
        private var lastLogged = 0L

        private val rate = cfg.sampleRate
        private val window = (cfg.windowSeconds * rate).toInt()
        private val match = (cfg.matchSeconds * rate).toInt()
        private val coarse = (cfg.coarseHopSeconds * rate).toLong()
        private val fine = (cfg.fineHopSeconds * rate).toLong()

        suspend fun append(block: ShortArray, endOfFile: Boolean, out: FlowCollector<TuneUrlMoment>) {
            buffer.append(block)
            // need room for a refine step past `next` and the match audio after it
            while (true) {
                val needed = next + coarse + match
                if (!endOfFile && buffer.end < needed) break
                if (next + window > buffer.end) break
                val sim = engine.similarity(buffer.slice(next, window), trigger)
                if (sim > cfg.threshold) {
                    var bestStart = next
                    var bestSim = sim
                    var s = maxOf(buffer.start, next - coarse)
                    val last = next + coarse
                    while (s <= last && s + window <= buffer.end) {
                        if (s != next) {
                            val v = engine.similarity(buffer.slice(s, window), trigger)
                            if (v > bestSim) { bestSim = v; bestStart = s }
                        }
                        s += fine
                    }
                    val length = minOf(match.toLong(), buffer.end - bestStart).toInt()
                    val time = bestStart.toFloat() / rate
                    Log.d(TAG, "trigger at ${time}s similarity=$bestSim")
                    val fp = engine.fingerprint(buffer.slice(bestStart, length))
                    val moment = fp?.let { resolver.resolve(it, time) }
                    if (moment != null) {
                        found++
                        out.emit(moment)
                    }
                    next = bestStart + maxOf(match.toLong(), (cfg.minimumMomentSpacingSeconds * rate).toLong())
                } else {
                    next += coarse
                }
                if (next / rate / PROGRESS_LOG_SECONDS > lastLogged) {
                    lastLogged = next / rate / PROGRESS_LOG_SECONDS
                    Log.d(TAG, "scanned to ${next / rate}s")
                }
                buffer.trimBefore(next - coarse)
            }
        }
    }

    companion object {
        private const val TAG = "CYON-TURL"
        private const val PROGRESS_LOG_SECONDS = 60

        /**
         * One dedicated thread, a notch below normal priority. Not
         * THREAD_PRIORITY_BACKGROUND: Android caps background-group threads to a
         * small CPU share, and the scan must finish well before the listener
         * reaches the first moment. Playback runs on its own audio threads.
         */
        private val scanDispatcher = Executors.newSingleThreadExecutor { r ->
            Thread({
                Process.setThreadPriority(Process.THREAD_PRIORITY_DEFAULT + Process.THREAD_PRIORITY_LESS_FAVORABLE)
                r.run()
            }, "cyon-scan")
        }.asCoroutineDispatcher()
    }
}

data class ScanConfig(
    val sampleRate: Int = PcmDecoder.FINGERPRINT_SAMPLE_RATE,
    /** Local comparison window (the SDK detector's 40 960-sample window). */
    val windowSeconds: Double = 4.0,
    val coarseHopSeconds: Double = 1.0,
    val fineHopSeconds: Double = 0.125,
    /** Trigger + identifiable audio sent to the server (iOS: 1 120 fingerprint bytes, 7 s). */
    val matchSeconds: Double = 7.0,
    /** Local similarity pass mark (SDK/iOS plain v1 gate: 0.10). */
    val threshold: Float = 0.10f,
    val minimumMomentSpacingSeconds: Double = 7.0,
)

/** Growable PCM buffer addressed by absolute sample index, trimmed from the front. */
internal class PcmBuffer {
    private var data = ShortArray(1 shl 16)
    private var offset = 0 // index in data of `start`
    private var size = 0
    var start = 0L
        private set
    val end: Long get() = start + size

    fun append(block: ShortArray) {
        if (offset + size + block.size > data.size) {
            val needed = size + block.size
            val target = if (needed > data.size / 2) ShortArray(maxOf(needed * 2, data.size)) else data
            System.arraycopy(data, offset, target, 0, size)
            data = target
            offset = 0
        }
        System.arraycopy(block, 0, data, offset + size, block.size)
        size += block.size
    }

    fun slice(from: Long, length: Int): ShortArray {
        val i = (from - start).toInt()
        require(i >= 0 && i + length <= size) { "slice $from+$length outside $start..$end" }
        return data.copyOfRange(offset + i, offset + i + length)
    }

    fun trimBefore(sample: Long) {
        val drop = (sample - start).coerceIn(0, size.toLong()).toInt()
        offset += drop
        size -= drop
        start += drop
    }
}
