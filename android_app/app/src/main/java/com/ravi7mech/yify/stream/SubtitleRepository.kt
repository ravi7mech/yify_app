package com.ravi7mech.yify.stream

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.Locale
import java.util.zip.ZipInputStream

@Serializable
data class SubtitleTrack(
    val id: String,
    /** English language name, e.g. "English" or "Brazilian Portuguese". */
    val language: String,
    /** Release/file name shown under the language. */
    val title: String,
    val rating: Int = 0,
    val source: Source,
) {
    @Serializable
    sealed interface Source {
        @Serializable @SerialName("online") data class Online(val slug: String) : Source
        @Serializable @SerialName("torrent") data class InTorrent(val fileIndex: Int) : Source
        @Serializable @SerialName("local") data class Local(val uri: String) : Source
    }

    val languageCode: String? get() = SubtitleRepository.languageCode(language)
}

/** A subtitle file ready for the player: UTF-8 on disk plus its MIME type. */
data class LoadedSubtitle(val track: SubtitleTrack, val file: File, val mimeType: String)

/**
 * Finds and prepares subtitles for streaming: files bundled in the torrent, YIFY Subtitles
 * (matched to YTS releases by IMDb id) and files picked from the device.
 */
@OptIn(UnstableApi::class)
class SubtitleRepository(private val http: OkHttpClient, context: Context) {

    private val dir = File(context.cacheDir, "subtitles")
    private val resolver = context.contentResolver

    fun inTorrent(stream: TorrentStream): List<SubtitleTrack> = stream.subtitleIndices.map { index ->
        val name = stream.subtitleName(index)
        SubtitleTrack(
            id = "torrent-$index",
            language = languageFromFileName(name) ?: "Unknown",
            title = name,
            source = SubtitleTrack.Source.InTorrent(index),
        )
    }

    suspend fun searchOnline(imdbCode: String): List<SubtitleTrack> = withContext(Dispatchers.IO) {
        if (imdbCode.isBlank()) return@withContext emptyList()
        val html = get("$BASE/movie-imdb/$imdbCode", referer = BASE).use { it.body!!.string() }
        val preferred = Locale.getDefault().getDisplayLanguage(Locale.ENGLISH)
        ROW.findAll(html).mapNotNull { row ->
            val body = row.groupValues[2]
            val slug = SLUG.find(body)?.groupValues?.get(1) ?: return@mapNotNull null
            SubtitleTrack(
                id = "yify-${row.groupValues[1]}",
                language = LANG.find(body)?.groupValues?.get(1)?.trim()?.htmlDecode() ?: return@mapNotNull null,
                title = RELEASE.find(body)?.groupValues?.get(1)?.trim()?.htmlDecode().orEmpty(),
                rating = RATING.find(body)?.groupValues?.get(1)?.toIntOrNull() ?: 0,
                source = SubtitleTrack.Source.Online(slug),
            )
        }.toList().sortedWith(
            compareBy<SubtitleTrack>(
                { it.language != preferred },
                { it.language != "English" },
                { it.language },
            ).thenByDescending { it.rating },
        )
    }

    fun local(uri: Uri): SubtitleTrack {
        val name = resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            ?: uri.lastPathSegment.orEmpty()
        return SubtitleTrack(
            id = "local-${uri.hashCode()}",
            language = languageFromFileName(name) ?: "From device",
            title = name,
            source = SubtitleTrack.Source.Local(uri.toString()),
        )
    }

    suspend fun load(track: SubtitleTrack, stream: TorrentStream?): LoadedSubtitle = withContext(Dispatchers.IO) {
        val (name, bytes) = when (val source = track.source) {
            is SubtitleTrack.Source.Online -> downloadZip(source.slug)
            is SubtitleTrack.Source.InTorrent -> {
                val s = stream ?: throw IOException("Stream not ready")
                var waited = 0
                while (!s.isFileComplete(source.fileIndex)) {
                    if (waited > 30_000) throw IOException("Subtitle file hasn't downloaded yet")
                    delay(250); waited += 250
                }
                s.subtitleName(source.fileIndex) to s.subtitleFile(source.fileIndex).readBytes()
            }
            is SubtitleTrack.Source.Local -> {
                track.title to (resolver.openInputStream(Uri.parse(source.uri))?.use { it.readBytes() }
                    ?: throw IOException("Couldn't open file"))
            }
        }
        val ext = name.substringAfterLast('.', "srt").lowercase()
        val mime = when (ext) {
            "vtt" -> MimeTypes.TEXT_VTT
            "ass", "ssa" -> MimeTypes.TEXT_SSA
            "srt" -> MimeTypes.APPLICATION_SUBRIP
            else -> throw IOException("Unsupported subtitle format: .$ext")
        }
        dir.mkdirs()
        val out = File(dir, "${track.id}.$ext")
        out.writeText(decode(bytes, track.language), Charsets.UTF_8)
        LoadedSubtitle(track, out, mime)
    }

    private fun downloadZip(slug: String): Pair<String, ByteArray> {
        get("$BASE/subtitle/$slug.zip", referer = "$BASE/subtitles/$slug").use { response ->
            ZipInputStream(response.body!!.byteStream()).use { zip ->
                generateSequence { zip.nextEntry }.forEach { entry ->
                    val ext = entry.name.substringAfterLast('.').lowercase()
                    if (!entry.isDirectory && ext in TorrentEngine.SUBTITLE_EXTENSIONS) {
                        return entry.name.substringAfterLast('/') to zip.readBytes()
                    }
                }
            }
        }
        throw IOException("No subtitle file in the download")
    }

    private fun get(url: String, referer: String) = http.newCall(
        Request.Builder()
            .url(url)
            // The site rejects downloads without a browser UA and a same-site referer.
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126 Mobile Safari/537.36")
            .header("Referer", referer)
            .build(),
    ).execute().also { if (!it.isSuccessful) { it.close(); throw IOException("Subtitle service returned HTTP ${it.code}") } }

    companion object {
        private const val BASE = "https://yifysubtitles.ch"
        private val ROW = Regex("""<tr data-id="(\d+)">(.*?)</tr>""", RegexOption.DOT_MATCHES_ALL)
        private val LANG = Regex("""class="sub-lang">([^<]+)<""")
        private val SLUG = Regex("""href="/subtitles/([^"]+)"""")
        private val RELEASE = Regex("""</span>\s*([^<]+)</a>""")
        private val RATING = Regex("""<span class="label[^"]*">(-?\d+)</span>""")

        private val namesToCodes: Map<String, String> by lazy {
            Locale.getISOLanguages().associateBy { Locale(it).getDisplayLanguage(Locale.ENGLISH).lowercase() } +
                mapOf("brazilian portuguese" to "pt", "farsi/persian" to "fa", "farsi" to "fa", "chinese bg code" to "zh")
        }

        fun languageCode(name: String): String? = namesToCodes[name.lowercase()]

        /** "Sintel.de.srt" / "movie_eng.srt" → "German" / "English". */
        fun languageFromFileName(name: String): String? {
            val tokens = name.substringBeforeLast('.').split('.', '_', '-', ' ', '[', ']', '(', ')').filter { it.isNotBlank() }
            // "eng.HI" / "eng.SDH": HI means hearing impaired, not Hindi, when another language is named.
            var tagFallback: String? = null
            for (token in tokens.asReversed()) {
                val t = token.lowercase()
                if (t in SUBTITLE_TAGS) {
                    if (t == "hi" && tagFallback == null) tagFallback = "Hindi"
                    continue
                }
                namesToCodes[t]?.let { return Locale(it).getDisplayLanguage(Locale.ENGLISH) }
                if (t.length == 2 || t.length == 3) {
                    val lang = runCatching { Locale(t).getDisplayLanguage(Locale.ENGLISH) }.getOrNull()
                    if (!lang.isNullOrBlank() && !lang.equals(t, ignoreCase = true)) return lang
                }
            }
            return tagFallback
        }

        private val SUBTITLE_TAGS = setOf("hi", "sdh", "cc", "forced")

        /** Many .srt files aren't UTF-8; fall back to the usual legacy code page for the language. */
        fun decode(bytes: ByteArray, language: String): String {
            val text = try {
                Charsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString()
            } catch (_: CharacterCodingException) {
                val charset = when (language.lowercase()) {
                    "arabic", "farsi/persian", "persian", "farsi", "urdu" -> "windows-1256"
                    "greek" -> "windows-1253"
                    "hebrew" -> "windows-1255"
                    "turkish" -> "windows-1254"
                    "russian", "bulgarian", "ukrainian", "macedonian", "serbian" -> "windows-1251"
                    "polish", "czech", "slovak", "hungarian", "romanian", "croatian", "slovenian", "bosnian", "albanian" -> "windows-1250"
                    "vietnamese" -> "windows-1258"
                    "chinese", "chinese bg code" -> "GBK"
                    "thai" -> "TIS-620"
                    else -> "windows-1252"
                }
                String(bytes, runCatching { Charset.forName(charset) }.getOrDefault(Charsets.ISO_8859_1))
            }
            return text.removePrefix("\uFEFF")
        }

        private fun String.htmlDecode() = replace("&amp;", "&").replace("&#039;", "'").replace("&quot;", "\"")
            .replace("&lt;", "<").replace("&gt;", ">")
    }
}
