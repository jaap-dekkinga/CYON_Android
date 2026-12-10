package com.dekidea.cyon

import com.dekidea.cyon.domain.TuneUrlMoment
import com.dekidea.cyon.tuneurl.FileTriggerScanner
import com.dekidea.cyon.tuneurl.FingerprintEngine
import com.dekidea.cyon.tuneurl.Resampler
import com.dekidea.cyon.tuneurl.ScanConfig
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The scan algorithm against a fake engine: the "trigger" is a run of a marker
 * sample value, and similarity is the fraction of the window that carries it.
 */
class TriggerScannerTest {

    private val rate = 100 // small sample rate keeps the test arrays tiny
    private val marker: Short = 7

    private val engine = object : FingerprintEngine {
        override fun similarity(window: ShortArray, trigger: ShortArray): Float =
            window.count { it == marker }.toFloat() / trigger.size
        override fun fingerprint(pcm: ShortArray): ByteArray = byteArrayOf(pcm.size.toByte())
    }

    private fun audioWithTriggersAt(seconds: Double, vararg at: Double): ShortArray {
        val pcm = ShortArray((seconds * rate).toInt())
        at.forEach { t -> for (i in 0 until (1.4 * rate).toInt()) pcm[(t * rate).toInt() + i] = marker }
        return pcm
    }

    private fun scanner(resolved: MutableList<Float>) = FileTriggerScanner(
        triggerPcm = { null },
        engine = engine,
        resolver = { _, time -> resolved += time; TuneUrlMoment(1, "n", "", "cyoa", "", 90, time) },
        config = ScanConfig(sampleRate = rate, threshold = 0.5f),
    )

    @Test fun findsEachTrigger_onceAndNearItsStart() = runTest {
        val resolved = mutableListOf<Float>()
        val trigger = ShortArray((1.4 * rate).toInt()) { marker }
        val moments = scanner(resolved).scanPcmForTest(audioWithTriggersAt(120.0, 10.3, 61.0), trigger)
        assertEquals(2, moments.size)
        // the best window starts at or before the trigger and still contains all of it:
        // start in [trigger end - window, trigger start]
        assertTrue(moments[0].timeSeconds in 7.7f..10.3f)
        assertTrue(moments[1].timeSeconds in 58.4f..61.0f)
    }

    @Test fun findsTriggerInTheLastSeconds() = runTest {
        val resolved = mutableListOf<Float>()
        val trigger = ShortArray((1.4 * rate).toInt()) { marker }
        val moments = scanner(resolved).scanPcmForTest(audioWithTriggersAt(30.0, 27.5), trigger)
        assertEquals(1, moments.size)
    }

    @Test fun silenceFindsNothing() = runTest {
        val resolved = mutableListOf<Float>()
        val moments = scanner(resolved).scanPcmForTest(ShortArray(60 * rate), ShortArray(140) { marker })
        assertTrue(moments.isEmpty() && resolved.isEmpty())
    }

    @Test fun resampler_keepsDurationAndLevel() {
        val r = Resampler(44_100, 10_240)
        val out = ArrayList<Short>()
        repeat(10) { out += r.process(FloatArray(4_410) { 1000f }).toList() }
        assertTrue(out.size in 10_230..10_250)
        assertEquals(1000, out[out.size / 2].toInt())
    }

    private suspend fun FileTriggerScanner.scanPcmForTest(pcm: ShortArray, trigger: ShortArray): List<TuneUrlMoment> {
        val m = FileTriggerScanner::class.java.declaredMethods.first { it.name.startsWith("scanPcm") }
        @Suppress("UNCHECKED_CAST")
        val flow = m.invoke(this, pcm, trigger) as kotlinx.coroutines.flow.Flow<TuneUrlMoment>
        return flow.toList()
    }
}
