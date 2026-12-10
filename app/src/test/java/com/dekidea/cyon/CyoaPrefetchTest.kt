package com.dekidea.cyon

import com.dekidea.cyon.data.PrefetchingCyoaSource
import com.dekidea.cyon.domain.CyoaOption
import com.dekidea.cyon.domain.CyoaSource
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class CyoaPrefetchTest {
    private class FlakySource(var failuresLeft: Int) : CyoaSource {
        var calls = 0
        override suspend fun options(tuneUrlId: Int): List<CyoaOption> {
            calls++
            if (failuresLeft > 0) { failuresLeft--; return emptyList() }
            return listOf(CyoaOption("$tuneUrlId", "A. Go", "https://x/a.mp3"))
        }
    }

    @Test fun prefetch_retriesThroughAnOutage_andTheSheetGetsCachedOptions() = runTest {
        val backend = FlakySource(failuresLeft = 3)
        val source = PrefetchingCyoaSource(backend, this, retryDelaysMs = listOf(10, 10, 10, 10))
        source.prefetch(527)
        advanceUntilIdle()
        assertEquals(4, backend.calls)
        assertEquals(1, source.options(527).size)
        assertEquals(4, backend.calls) // served from the cache
    }

    @Test fun prefetch_givesUpAfterItsRetries() = runTest {
        val backend = FlakySource(failuresLeft = 100)
        val source = PrefetchingCyoaSource(backend, this, retryDelaysMs = listOf(10, 10))
        source.prefetch(529)
        advanceUntilIdle()
        assertEquals(3, backend.calls)
    }
}
