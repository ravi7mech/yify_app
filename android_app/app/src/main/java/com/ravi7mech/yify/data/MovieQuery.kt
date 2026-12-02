package com.ravi7mech.yify.data

data class MovieQuery(
    val queryTerm: String = "",
    val genre: String? = null,
    val quality: String? = null,
    val minimumRating: Int = 0,
    val sortBy: SortBy = SortBy.DATE_ADDED,
    val orderBy: OrderBy = OrderBy.DESC,
) {
    val hasFilters: Boolean
        get() = genre != null || quality != null || minimumRating > 0 ||
            sortBy != SortBy.DATE_ADDED || orderBy != OrderBy.DESC
}

enum class SortBy(val api: String, val label: String) {
    DATE_ADDED("date_added", "Recently added"),
    RATING("rating", "IMDb rating"),
    DOWNLOADS("download_count", "Most downloaded"),
    LIKES("like_count", "Most liked"),
    YEAR("year", "Release year"),
    TITLE("title", "Title"),
    SEEDS("seeds", "Seeds"),
    PEERS("peers", "Peers");

    companion object {
        fun fromApi(value: String) = entries.firstOrNull { it.api == value } ?: DATE_ADDED
    }
}

enum class OrderBy(val api: String, val label: String) {
    DESC("desc", "Descending"),
    ASC("asc", "Ascending"),
}

object Catalog {
    val genres = listOf(
        "Action", "Adventure", "Animation", "Biography", "Comedy", "Crime", "Documentary",
        "Drama", "Family", "Fantasy", "Film-Noir", "History", "Horror", "Music", "Musical",
        "Mystery", "Romance", "Sci-Fi", "Sport", "Thriller", "War", "Western",
    )
    val qualities = listOf("480p", "720p", "1080p", "1080p.x265", "2160p", "3D")
    fun qualityLabel(api: String) = api.replace(".", " ")
    val ratings = (1..9).toList()
}
