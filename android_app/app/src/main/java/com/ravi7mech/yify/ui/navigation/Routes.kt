package com.ravi7mech.yify.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.ui.graphics.vector.ImageVector
import com.ravi7mech.yify.data.MovieQuery
import com.ravi7mech.yify.data.SortBy
import kotlinx.serialization.Serializable

@Serializable data object DiscoverRoute
@Serializable data class SearchRoute(val genre: String? = null)
@Serializable data object SavedRoute
@Serializable data object StreamsRoute
@Serializable data object SettingsRoute
@Serializable data class DetailsRoute(val movieId: Int, val sharedKey: String? = null)

/**
 * Full-screen torrent streaming player. [imdbCode] enables online subtitle search; [poster] and
 * [movieId] are stored in the stream library. Playback resumes from the saved position unless [fromStart].
 */
@Serializable
data class PlayerRoute(
    val magnet: String,
    val title: String,
    val subtitle: String = "",
    val imdbCode: String = "",
    val poster: String = "",
    val movieId: Int = 0,
    val fromStart: Boolean = false,
)

@Serializable
data class BrowseRoute(
    val title: String,
    val sortBy: String = SortBy.DATE_ADDED.api,
    val genre: String? = null,
    val quality: String? = null,
    val minimumRating: Int = 0,
) {
    fun toQuery() = MovieQuery(
        sortBy = SortBy.fromApi(sortBy),
        genre = genre,
        quality = quality,
        minimumRating = minimumRating,
    )

    companion object {
        fun from(title: String, q: MovieQuery) =
            BrowseRoute(title, q.sortBy.api, q.genre, q.quality, q.minimumRating)
    }
}

enum class TopLevel(
    val label: String,
    val route: Any,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
) {
    DISCOVER("Discover", DiscoverRoute, Icons.Outlined.Explore, Icons.Rounded.Explore),
    SEARCH("Search", SearchRoute(), Icons.Outlined.Search, Icons.Rounded.Search),
    SAVED("Saved", SavedRoute, Icons.Outlined.Bookmarks, Icons.Rounded.Bookmarks),
    STREAMS("Streams", StreamsRoute, Icons.Outlined.SmartDisplay, Icons.Rounded.SmartDisplay),
    SETTINGS("Settings", SettingsRoute, Icons.Outlined.Settings, Icons.Rounded.Settings),
}
