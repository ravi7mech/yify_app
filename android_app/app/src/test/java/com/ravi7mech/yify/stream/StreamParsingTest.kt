package com.ravi7mech.yify.stream

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StreamParsingTest {

    private val hex = "08ada5a7a6183aae1e09d831df6748d566095a10"

    @Test
    fun `info hash is read from hex and base32 magnets`() {
        assertEquals(hex, TorrentEngine.infoHashHex("magnet:?xt=urn:btih:${hex.uppercase()}&dn=Sintel"))
        assertEquals(hex, TorrentEngine.infoHashHex("magnet:?dn=Sintel&xt=urn:btih:BCW2LJ5GDA5K4HQJ3AY56Z2I2VTASWQQ"))
    }

    @Test
    fun `invalid magnets have no info hash`() {
        assertNull(TorrentEngine.infoHashHex("https://example.com/movie.torrent"))
        assertNull(TorrentEngine.infoHashHex("magnet:?xt=urn:btih:not-a-hash"))
    }

    @Test
    fun `subtitle language is guessed from the file name`() {
        assertEquals("German", SubtitleRepository.languageFromFileName("Sintel.de.srt"))
        assertEquals("English", SubtitleRepository.languageFromFileName("Movie.2010.720p.BluRay.x264.[YTS].eng.srt"))
        assertEquals("Spanish", SubtitleRepository.languageFromFileName("Movie_Spanish.srt"))
        assertNull(SubtitleRepository.languageFromFileName("Movie.2010.720p.BluRay.x264.[YTS].srt"))
        assertEquals("English", SubtitleRepository.languageFromFileName("English (United States) [SDH].eng.HI.srt"))
        assertEquals("Hindi", SubtitleRepository.languageFromFileName("Movie.2010.hi.srt"))
    }

    @Test
    fun `non utf8 subtitles fall back to the language code page`() {
        val cyrillic = "Привет".toByteArray(charset("windows-1251"))
        assertEquals("Привет", SubtitleRepository.decode(cyrillic, "Russian"))
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "héllo".toByteArray()
        assertEquals("héllo", SubtitleRepository.decode(bom, "French"))
    }

    @Test
    fun `saved subtitle choice survives a round trip through the library json`() {
        val tracks = listOf(
            SubtitleTrack("yify-1", "English", "Movie.720p", 3, SubtitleTrack.Source.Online("movie-english-yify-1")),
            SubtitleTrack("torrent-2", "German", "Movie.de.srt", source = SubtitleTrack.Source.InTorrent(2)),
            SubtitleTrack("local-3", "From device", "my.srt", source = SubtitleTrack.Source.Local("content://docs/my.srt")),
        )
        val json = Json { ignoreUnknownKeys = true }
        for (track in tracks) {
            val encoded = json.encodeToString(SubtitleTrack.serializer(), track)
            assertEquals(track, json.decodeFromString(SubtitleTrack.serializer(), encoded))
        }
    }
}
