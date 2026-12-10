package com.dekidea.cyon.data

import android.util.Log
import com.dekidea.cyon.domain.CyoaOption
import com.dekidea.cyon.domain.CyoaSource
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Loads a choice moment's options as soon as the scan finds the moment, minutes
 * before its sheet opens, and keeps them for the session. The dev backend has
 * spells of answering 400 to every `get-cyoa-mp3` request; fetching only when
 * the sheet opened (3 tries in ~2 s) left the sheet without options, and the
 * story then continued on its default branch with no choice shown.
 */
class PrefetchingCyoaSource(
    private val delegate: CyoaSource,
    private val scope: CoroutineScope,
    private val retryDelaysMs: List<Long> = listOf(2_000, 5_000, 10_000, 20_000, 30_000, 60_000),
) : CyoaSource {

    private val loaded = ConcurrentHashMap<Int, List<CyoaOption>>()
    private val prefetching = ConcurrentHashMap<Int, Job>()

    override suspend fun options(tuneUrlId: Int): List<CyoaOption> {
        loaded[tuneUrlId]?.let { return it }
        val fetched = delegate.options(tuneUrlId)
        if (fetched.isNotEmpty()) loaded[tuneUrlId] = fetched
        return fetched
    }

    override fun prefetch(tuneUrlId: Int) {
        if (loaded.containsKey(tuneUrlId)) return
        prefetching.compute(tuneUrlId) { _, running ->
            running?.takeIf { it.isActive } ?: scope.launch {
                for (wait in listOf(0L) + retryDelaysMs) {
                    if (wait > 0) delay(wait)
                    if (options(tuneUrlId).isNotEmpty()) {
                        Log.d(TAG, "prefetched options for id=$tuneUrlId")
                        return@launch
                    }
                }
                Log.w(TAG, "could not prefetch options for id=$tuneUrlId")
            }
        }
    }

    private companion object {
        const val TAG = "CYON-CYOA"
    }
}
