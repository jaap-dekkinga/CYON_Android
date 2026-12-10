package com.dekidea.cyon

import com.dekidea.cyon.data.CyoaApiClient
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test

class CyoaApiClientTest {
    private fun clientAnswering(vararg answers: Pair<Int, String>): Pair<CyoaApiClient, () -> Int> {
        var calls = 0
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val (code, body) = answers[minOf(calls, answers.size - 1)]
            calls++
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(code).message("x").body(body.toResponseBody("application/json".toMediaType())).build()
        }.build()
        return CyoaApiClient(http) to { calls }
    }

    private val rows = """[{"tuneurl_id":"527","options":"A. Meet the Deacon","mp3_url":"https://x/a.mp3"},""" +
        """{"tuneurl_id":"527","options":"B. Go home","mp3_url":"https://x/b.mp3"}]"""

    @Test fun usesOptionsSentWithHttp400() = runBlocking {
        // seen from the dev backend for ids 525, 527, 529 and 531
        val (client, calls) = clientAnswering(400 to rows)
        assertEquals(2, client.options(527).size)
        assertEquals(1, calls())
    }

    @Test fun retriesAnErrorBody_thenUsesTheOptions() = runBlocking {
        val (client, calls) = clientAnswering(400 to """{"message":"Error in processing your request"}""", 200 to rows)
        assertEquals(2, client.options(527).size)
        assertEquals(2, calls())
    }
}
