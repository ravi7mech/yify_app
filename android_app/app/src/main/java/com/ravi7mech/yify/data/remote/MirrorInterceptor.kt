package com.ravi7mech.yify.data.remote

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

/**
 * YTS is served from several mirrors that come and go. Requests are sent to the last mirror
 * that worked; on network failure or a non-JSON / server error response the next mirror is tried.
 */
class MirrorInterceptor(mirrors: List<String>) : Interceptor {

    private val mirrors: List<HttpUrl> = mirrors.map { it.toHttpUrl() }

    @Volatile
    private var active = 0

    val activeMirror: String get() = mirrors[active].host

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val placeholder = mirrors.first()
        val relative = original.url.encodedPath.removePrefix(placeholder.encodedPath)

        var lastError: IOException? = null
        val start = active
        for (offset in mirrors.indices) {
            val index = (start + offset) % mirrors.size
            val mirror = mirrors[index]
            val url = original.url.newBuilder()
                .scheme(mirror.scheme)
                .host(mirror.host)
                .port(mirror.port)
                .encodedPath(mirror.encodedPath + relative)
                .build()
            try {
                val response = chain.proceed(original.newBuilder().url(url).build())
                val isJson = response.body?.contentType()?.subtype?.contains("json") == true
                if (response.isSuccessful && isJson) {
                    active = index
                    return response
                }
                if (offset == mirrors.lastIndex) return response
                response.close()
            } catch (e: IOException) {
                lastError = e
            }
        }
        throw lastError ?: IOException("All mirrors failed")
    }

    companion object {
        val DEFAULT_MIRRORS = listOf(
            "https://movies-api.accel.li/api/v2/",
            "https://yts.pw/api/v2/",
            "https://yts.gg/api/v2/",
        )
    }
}
