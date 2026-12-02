package com.ravi7mech.yify.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ravi7mech.yify.data.MovieQuery
import com.ravi7mech.yify.data.MovieRepository
import com.ravi7mech.yify.data.SortBy
import com.ravi7mech.yify.data.remote.Movie
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class Shelf(
    val id: String,
    val title: String,
    val query: MovieQuery,
    val movies: List<Movie> = emptyList(),
    val loading: Boolean = true,
    val error: Throwable? = null,
)

data class DiscoverUiState(
    val hero: Shelf,
    val shelves: List<Shelf>,
    val refreshing: Boolean = false,
) {
    val allFailed: Boolean
        get() = hero.error != null && shelves.all { it.error != null }
}

class DiscoverViewModel(private val repository: MovieRepository) : ViewModel() {

    private val initial = DiscoverUiState(
        hero = Shelf("hero", "Featured", MovieQuery(sortBy = SortBy.DATE_ADDED, minimumRating = 6)),
        shelves = listOf(
            Shelf("latest", "Latest uploads", MovieQuery(sortBy = SortBy.DATE_ADDED)),
            Shelf("top", "Top rated", MovieQuery(sortBy = SortBy.RATING)),
            Shelf("uhd", "Fresh in 4K", MovieQuery(sortBy = SortBy.DATE_ADDED, quality = "2160p")),
            Shelf("downloads", "Most downloaded", MovieQuery(sortBy = SortBy.DOWNLOADS)),
            Shelf("action", "Action", MovieQuery(genre = "Action", sortBy = SortBy.DATE_ADDED, minimumRating = 5)),
            Shelf("comedy", "Comedy", MovieQuery(genre = "Comedy", sortBy = SortBy.DATE_ADDED, minimumRating = 5)),
            Shelf("liked", "Fan favourites", MovieQuery(sortBy = SortBy.LIKES)),
            Shelf("scifi", "Sci-Fi", MovieQuery(genre = "Sci-Fi", sortBy = SortBy.DATE_ADDED, minimumRating = 5)),
            Shelf("horror", "Horror", MovieQuery(genre = "Horror", sortBy = SortBy.DATE_ADDED, minimumRating = 5)),
            Shelf("animation", "Animation", MovieQuery(genre = "Animation", sortBy = SortBy.DATE_ADDED, minimumRating = 5)),
        ),
    )

    private val _state = MutableStateFlow(initial)
    val state: StateFlow<DiscoverUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun refresh() = load(isRefresh = true)

    private fun load(isRefresh: Boolean = false) {
        viewModelScope.launch {
            _state.update { s ->
                s.copy(
                    refreshing = isRefresh,
                    hero = if (isRefresh) s.hero else s.hero.copy(loading = true, error = null),
                    shelves = if (isRefresh) s.shelves else s.shelves.map { it.copy(loading = true, error = null) },
                )
            }
            val hero = async { fetch(_state.value.hero, limit = 8) }
            val shelves = _state.value.shelves.map { shelf -> async { fetch(shelf, limit = 20) } }
            val loadedHero = hero.await()
            _state.update { it.copy(hero = loadedHero) }
            val loadedShelves = shelves.awaitAll()
            _state.update { it.copy(shelves = loadedShelves, refreshing = false) }
        }
    }

    private suspend fun fetch(shelf: Shelf, limit: Int): Shelf = try {
        val movies = repository.list(shelf.query, page = 1, limit = limit).movies
        shelf.copy(movies = movies.distinctBy { it.id }, loading = false, error = null)
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        shelf.copy(loading = false, error = if (shelf.movies.isEmpty()) e else null)
    }
}
