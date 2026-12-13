package com.ravi7mech.yify.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class YtsResponse<T>(
    val status: String = "",
    @SerialName("status_message") val statusMessage: String = "",
    val data: T? = null,
)

@Serializable
data class MovieListData(
    @SerialName("movie_count") val movieCount: Int = 0,
    val limit: Int = 0,
    @SerialName("page_number") val pageNumber: Int = 1,
    val movies: List<Movie> = emptyList(),
)

@Serializable
data class MovieDetailsData(
    val movie: Movie? = null,
)

@Serializable
data class Movie(
    val id: Int,
    val url: String = "",
    @SerialName("imdb_code") val imdbCode: String = "",
    val title: String = "",
    @SerialName("title_long") val titleLong: String = "",
    val slug: String = "",
    val year: Int = 0,
    val rating: Double = 0.0,
    @SerialName("rt_rating") val rtRating: Double? = null,
    @SerialName("rt_critics_rating") val rtCriticsRating: Double? = null,
    val runtime: Int = 0,
    val genres: List<String> = emptyList(),
    val summary: String = "",
    @SerialName("description_full") val descriptionFull: String = "",
    @SerialName("description_intro") val descriptionIntro: String = "",
    val synopsis: String = "",
    @SerialName("yt_trailer_code") val ytTrailerCode: String = "",
    val language: String = "",
    @SerialName("mpa_rating") val mpaRating: String = "",
    @SerialName("like_count") val likeCount: Int = 0,
    @SerialName("download_count") val downloadCount: Int = 0,
    @SerialName("background_image") val backgroundImage: String = "",
    @SerialName("background_image_original") val backgroundImageOriginal: String = "",
    @SerialName("small_cover_image") val smallCoverImage: String = "",
    @SerialName("medium_cover_image") val mediumCoverImage: String = "",
    @SerialName("large_cover_image") val largeCoverImage: String = "",
    @SerialName("medium_screenshot_image1") val mediumScreenshot1: String = "",
    @SerialName("medium_screenshot_image2") val mediumScreenshot2: String = "",
    @SerialName("medium_screenshot_image3") val mediumScreenshot3: String = "",
    @SerialName("large_screenshot_image1") val largeScreenshot1: String = "",
    @SerialName("large_screenshot_image2") val largeScreenshot2: String = "",
    @SerialName("large_screenshot_image3") val largeScreenshot3: String = "",
    @SerialName("date_uploaded_unix") val dateUploadedUnix: Long = 0,
    val cast: List<Cast> = emptyList(),
    val torrents: List<Torrent> = emptyList(),
) {
    val description: String
        get() = listOf(descriptionFull, synopsis, summary, descriptionIntro)
            .firstOrNull { it.isNotBlank() }.orEmpty()

    val poster: String get() = mediumCoverImage.ifBlank { largeCoverImage.ifBlank { smallCoverImage } }

    val backdrop: String get() = backgroundImageOriginal.ifBlank { backgroundImage.ifBlank { largeCoverImage } }

    /** YTS backdrops are pre-blurred; the first large screenshot (details endpoint only) is sharp. */
    val sharpBackdrop: String get() = largeScreenshot1.ifBlank { backdrop }

    val screenshots: List<Pair<String, String>>
        get() = listOf(
            mediumScreenshot1 to largeScreenshot1,
            mediumScreenshot2 to largeScreenshot2,
            mediumScreenshot3 to largeScreenshot3,
        ).filter { it.first.isNotBlank() }
            .map { (m, l) -> m to l.ifBlank { m } }

    val displayTitle: String get() = titleLong.ifBlank { if (year > 0) "$title ($year)" else title }

    val runtimeText: String?
        get() = if (runtime > 0) {
            val h = runtime / 60
            val m = runtime % 60
            if (h > 0) "${h}h ${m}m" else "${m}m"
        } else null
}

@Serializable
data class Cast(
    val name: String = "",
    @SerialName("character_name") val characterName: String = "",
    @SerialName("url_small_image") val imageUrl: String? = null,
    @SerialName("imdb_code") val imdbCode: String = "",
)

@Serializable
data class Torrent(
    val url: String = "",
    val hash: String = "",
    val quality: String = "",
    val type: String = "",
    @SerialName("video_codec") val videoCodec: String = "",
    @SerialName("audio_channels") val audioChannels: String = "",
    @SerialName("bit_depth") val bitDepth: String = "",
    val seeds: Int = 0,
    val peers: Int = 0,
    val size: String = "",
    @SerialName("size_bytes") val sizeBytes: Long = 0,
)
