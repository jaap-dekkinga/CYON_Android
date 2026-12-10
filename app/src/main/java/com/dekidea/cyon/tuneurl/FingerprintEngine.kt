package com.dekidea.cyon.tuneurl

import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The local fingerprint operations the scanner needs. A port, so the scan
 * algorithm is unit-testable without the native library.
 */
interface FingerprintEngine {
    /** Local trigger similarity of [window] against [trigger], 0.0–1.0. Both mono PCM at 10 240 Hz. */
    fun similarity(window: ShortArray, trigger: ShortArray): Float

    /** Server-search fingerprint of [pcm] (mono PCM at 10 240 Hz), or null on failure. */
    fun fingerprint(pcm: ShortArray): ByteArray?
}

/**
 * [FingerprintEngine] on the TuneURL SDK's native library (`TuneURLNative`, the
 * SDK's JNI class, reached through [NativeBridge]). Versions follow the SDK's own stream
 * detector: the v2 hash for the local trigger gate, v1 for the server search.
 */
class SdkFingerprintEngine : FingerprintEngine {

    override fun similarity(window: ShortArray, trigger: ShortArray): Float = try {
        NativeBridge.getSimilarity(
            window.toDirectBuffer(), window.size,
            trigger.toDirectBuffer(), trigger.size,
            NativeBridge.V2,
        )
    } catch (e: UnsatisfiedLinkError) {
        // the native library is missing: stop the scan instead of failing every window
        throw IllegalStateException("TuneURL native library unavailable", e)
    } catch (e: Exception) {
        Log.e(TAG, "getSimilarity failed", e)
        0f
    }

    override fun fingerprint(pcm: ShortArray): ByteArray? = try {
        NativeBridge.extractFingerprint(pcm.toDirectBuffer(), pcm.size, NativeBridge.V1)
            ?.takeIf { it.isNotEmpty() }
    } catch (e: UnsatisfiedLinkError) {
        throw IllegalStateException("TuneURL native library unavailable", e)
    } catch (e: Exception) {
        Log.e(TAG, "extractFingerprint failed", e)
        null
    }

    private fun ShortArray.toDirectBuffer(): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(size * 2).order(ByteOrder.LITTLE_ENDIAN)
        buffer.asShortBuffer().put(this)
        return buffer
    }

    companion object {
        private const val TAG = "CYON-TURL"

        /** Load the native library early (the SDK's loader class does this in its static init). */
        fun warmUp() {
            try {
                NativeBridge.load()
            } catch (e: Throwable) {
                Log.e(TAG, "TuneURL native library failed to load", e)
            }
        }
    }
}
