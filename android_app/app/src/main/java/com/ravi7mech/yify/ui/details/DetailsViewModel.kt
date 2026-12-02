package com.ravi7mech.yify.ui.details

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ravi7mech.yify.data.MovieRepository
import com.ravi7mech.yify.data.remote.Movie
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DetailsUiState(
    val movie: Movie? = null,
    val loadingDetails: Boolean = true,
    val error: Throwable? = null,
    val suggestions: List<Movie> = emptyList(),
)

class DetailsViewModel(
    private val repository: MovieRepository,
    private val movieId: Int,
) : ViewModel() {

    private val _state = MutableStateFlow(DetailsUiState(movie = repository.cached(movieId)))
    val state: StateFlow<DetailsUiState> = _state.asStateFlow()

    val isSaved: StateFlow<Boolean> = repository.isSaved(movieId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            if (_state.value.movie == null) {
                repository.savedMovie(movieId)?.let { saved -> _state.update { it.copy(movie = saved) } }
            }
            _state.update { it.copy(loadingDetails = true, error = null) }
            try {
                val full = repository.details(movieId)
                _state.update { it.copy(movie = full, loadingDetails = false) }
                // Keep the saved copy fresh (seeds/peers, cast) when it's bookmarked.
                if (isSaved.value || repository.savedMovie(movieId) != null) repository.save(full)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _state.update { it.copy(loadingDetails = false, error = e) }
            }
        }
        viewModelScope.launch {
            runCatching { repository.suggestions(movieId) }
                .onSuccess { list -> _state.update { it.copy(suggestions = list.filter { m -> m.id != movieId }) } }
        }
    }

    fun toggleSaved() {
        val movie = _state.value.movie ?: return
        viewModelScope.launch {
            if (isSaved.value) repository.unsave(movie.id) else repository.save(movie)
        }
    }
}
