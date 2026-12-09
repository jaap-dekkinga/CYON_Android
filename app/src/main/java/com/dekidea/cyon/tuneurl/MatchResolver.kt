package com.dekidea.cyon.tuneurl

import android.util.Log
import com.dekidea.cyon.domain.TuneUrlMoment
import com.dekidea.tuneurl.api.TuneUrlApi
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject

/** Identifies the audio after a trigger: fingerprint in, TuneURL moment out. */
fun interface MatchResolver {
    suspend fun resolve(fingerprint: ByteArray, timeSeconds: Float): TuneUrlMoment?
}

/** [MatchResolver] on the SDK's `search-fingerprint` client. */
class SdkMatchResolver(
    private val api: TuneUrlApi,
    private val minMatchPercentage: Int = DEFAULT_MIN_MATCH_PERCENTAGE,
) : MatchResolver {

    override suspend fun resolve(fingerprint: ByteArray, timeSeconds: Float): TuneUrlMoment? {
        // The SDK's own detectors send the fingerprint bytes comma-joined.
        val result = api.searchFingerprint(fingerprint.joinToString(","))
        val rows = result.getOrElse {
            Log.w(TAG, "search-fingerprint failed at ${timeSeconds}s", it)
            return null
        }
        val best = parseMatches(rows, timeSeconds).maxByOrNull { it.matchPercentage }
        Log.d(TAG, "search-fingerprint at ${timeSeconds}s -> ${best ?: "no match"}")
        return best?.takeIf { it.matchPercentage >= minMatchPercentage }
    }

    companion object {
        private const val TAG = "CYON-TURL"
        const val DEFAULT_MIN_MATCH_PERCENTAGE = 25

        fun parseMatches(rows: JsonArray, timeSeconds: Float): List<TuneUrlMoment> =
            rows.mapNotNull { el -> (el as? JsonObject)?.let { toMoment(it, timeSeconds) } }

        private fun toMoment(o: JsonObject, time: Float): TuneUrlMoment? {
            val id = o.get("id")?.asIntOrNull() ?: return null
            return TuneUrlMoment(
                id = id,
                name = o.str("name"),
                description = o.str("description"),
                type = o.str("type"),
                info = o.str("info"),
                matchPercentage = o.get("matchPercentage")?.asIntOrNull() ?: 0,
                timeSeconds = time,
            )
        }

        private fun JsonObject.str(key: String): String =
            get(key)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()

        private fun JsonElement.asIntOrNull(): Int? =
            runCatching { if (isJsonPrimitive) asString.toDouble().toInt() else null }.getOrNull()
    }
}
