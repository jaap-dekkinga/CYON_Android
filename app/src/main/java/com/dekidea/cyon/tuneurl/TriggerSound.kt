package com.dekidea.cyon.tuneurl

import android.content.Context
import android.util.Log
import kotlinx.coroutines.runBlocking

/**
 * The trigger sound (`assets/trigger_sound.wav`, the same `Trigger-Sound.wav` the
 * iOS app passes to `Detector.setTrigger`), decoded once to 10 240 Hz mono PCM.
 */
class TriggerSound(private val context: Context) {

    @Volatile private var cached: ShortArray? = null

    fun pcm(): ShortArray? {
        cached?.let { return it }
        return synchronized(this) {
            cached ?: load().also { cached = it }
        }
    }

    private fun load(): ShortArray? = try {
        val blocks = mutableListOf<ShortArray>()
        context.assets.openFd(ASSET).use { afd ->
            runBlocking {
                PcmDecoder().decode(afd.fileDescriptor, afd.startOffset, afd.length) { blocks += it }
            }
        }
        val pcm = ShortArray(blocks.sumOf { it.size })
        var at = 0
        blocks.forEach { System.arraycopy(it, 0, pcm, at, it.size); at += it.size }
        Log.d("CYON-TURL", "trigger sound loaded: ${pcm.size} samples (${pcm.size / 10240.0}s)")
        pcm
    } catch (e: Exception) {
        Log.e("CYON-TURL", "trigger sound failed to load", e)
        null
    }

    companion object {
        const val ASSET = "trigger_sound.wav"
    }
}
