package com.ravi7mech.yify.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.ravi7mech.yify.data.MovieQuery
import com.ravi7mech.yify.data.MovieRepository
import com.ravi7mech.yify.data.SettingsRepository
import com.ravi7mech.yify.data.remote.Movie
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SearchViewModel(
    private val repository: MovieRepository,
    private val settings: SettingsRepository,
    initialGenre: String?,
) : ViewModel() {

    private val _text = MutableStateFlow("")
    val text: StateFlow<String> = _text.asStateFlow()

    private val _filters = MutableStateFlow(
        MovieQuery(genre = initialGenre)
    )
    val filters: StateFlow<MovieQuery> = _filters.asStateFlow()

    val recent: StateFlow<List<String>> = settings.settings.map { it.recentSearches }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    @OptIn(FlowPreview::class)
    private val debouncedText = _text.debounce(400).map { it.trim() }.distinctUntilChanged()

    private val effectiveQuery = MutableStateFlow(_filters.value)

    val isIdle: StateFlow<Boolean> = effectiveQuery
        .map { it.queryTerm.isBlank() && !it.hasFilters }
        .stateIn(viewModelScope, SharingStarted.Eagerly, !_filters.value.hasFilters)

    @OptIn(ExperimentalCoroutinesApi::class)
    val results: Flow<PagingData<Movie>> = effectiveQuery
        .flatMapLatest { repository.pager(it) }
        .cachedIn(viewModelScope)

    init {
        viewModelScope.launch {
            debouncedText.collect { term -> effectiveQuery.value = _filters.value.copy(queryTerm = term) }
        }
    }

    fun onTextChange(value: String) {
        _text.value = value
    }

    fun submit(term: String = _text.value) {
        _text.value = term
        effectiveQuery.value = _filters.value.copy(queryTerm = term.trim())
        viewModelScope.launch { settings.addRecentSearch(term) }
    }

    fun updateFilters(transform: (MovieQuery) -> MovieQuery) {
        _filters.update(transform)
        effectiveQuery.value = _filters.value.copy(queryTerm = _text.value.trim())
    }

    fun clearFilters() = updateFilters { MovieQuery() }

    fun removeRecent(term: String) = viewModelScope.launch { settings.removeRecentSearch(term) }

    fun clearRecent() = viewModelScope.launch { settings.clearRecentSearches() }

    fun rememberCurrentSearch() {
        val term = _text.value
        if (term.isNotBlank()) viewModelScope.launch { settings.addRecentSearch(term) }
    }
}
