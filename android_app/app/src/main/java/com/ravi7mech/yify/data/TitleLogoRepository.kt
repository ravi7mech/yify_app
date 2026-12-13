package com.ravi7mech.yify.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import java.io.IOException
import okhttp3.Request

/**
 * Movie title logos (the title artwork from the poster, on a transparent background) from TMDB,
 * looked up by IMDb code. Needs the user's own TMDB key (Settings); without one, nothing is fetched.
 */
class TitleLogoRepository(
    private val http: OkHttpClient,
    private val json: Json,
    settings: SettingsRepository,
) {
    private val key: Flow<String> = settings.settings.map { it.tmdbKey.trim() }
    val enabled: Flow<Boolean> = key.map { it.isNotEmpty() }

    /** IMDb code → logo URL, or "" when the movie has no logo (so it isn't looked up again). */
    private val cache = object : LinkedHashMap<String, String>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>) = size > 300
    }

    suspend fun logoUrl(imdbCode: String): String? {
        if (imdbCode.isBlank()) return null
        synchronized(cache) { cache[imdbCode] }?.let { return it.ifEmpty { null } }
        val key = key.first()
        if (key.isEmpty()) return null
        // Network errors aren't remembered (only real "no logo" answers are), and get one retry.
        val url = withContext(Dispatchers.IO) {
            runCatching { fetch(imdbCode, key) }.recoverCatching { fetch(imdbCode, key) }
        }.getOrElse { return null }
        synchronized(cache) { cache[imdbCode] = url.orEmpty() }
        return url
    }

    /** The logo URL, null if TMDB has none; throws if TMDB couldn't be asked. */
    private fun fetch(imdbCode: String, key: String): String? {
        val found = get("find/$imdbCode?external_source=imdb_id", key)
        val id = found["movie_results"]?.jsonArray?.firstOrNull()?.jsonObject?.get("id")?.jsonPrimitive?.intOrNull ?: return null
        val logos = get("movie/$id/images?include_image_language=en,null", key)["logos"]?.jsonArray ?: return null
        val best = logos.map { it.jsonObject }.maxByOrNull { logo ->
            val lang = logo["iso_639_1"]?.jsonPrimitive?.contentOrNull
            val votes = logo["vote_average"]?.jsonPrimitive?.doubleOrNull ?: 0.0
            // English logos first, then language-neutral ones, then the best rated; PNGs keep their transparency.
            val path = logo["file_path"]?.jsonPrimitive?.contentOrNull.orEmpty()
            (if (lang == "en") 100.0 else if (lang == null) 50.0 else 0.0) + (if (path.endsWith(".png")) 10.0 else 0.0) + votes
        } ?: return null
        val path = best["file_path"]?.jsonPrimitive?.contentOrNull ?: return null
        return "https://image.tmdb.org/t/p/w500$path"
    }

    /** Accepts either a v3 API key or a v4 read access token (a long JWT starting "eyJ"). */
    private fun get(path: String, key: String): JsonObject {
        val bearer = key.startsWith("eyJ")
        val sep = if ('?' in path) '&' else '?'
        val url = "https://api.themoviedb.org/3/$path" + if (bearer) "" else "${sep}api_key=$key"
        val request = Request.Builder().url(url)
            .apply { if (bearer) header("Authorization", "Bearer $key") }
            .header("Accept", "application/json")
            .build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("TMDB ${response.code}")
            return json.parseToJsonElement(response.body?.string().orEmpty()).jsonObject
        }
    }
}
