package com.ravi7mech.yify.data

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.ravi7mech.yify.data.local.SavedMovieDao
import com.ravi7mech.yify.data.local.SavedMovieEntity
import com.ravi7mech.yify.data.remote.Movie
import com.ravi7mech.yify.data.remote.MovieListData
import com.ravi7mech.yify.data.remote.YtsApi
import com.ravi7mech.yify.data.remote.YtsResponse
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import java.io.IOException

class MovieRepository(
    private val api: YtsApi,
    private val dao: SavedMovieDao,
    private val json: Json,
) {
    private val cache = object : LinkedHashMap<Int, Movie>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Movie>) = size > 300
    }

    fun cached(id: Int): Movie? = synchronized(cache) { cache[id] }

    private fun remember(movies: List<Movie>) = synchronized(cache) {
        movies.forEach { m -> if (cache[m.id]?.cast.isNullOrEmpty()) cache[m.id] = m }
    }

    suspend fun list(query: MovieQuery, page: Int = 1, limit: Int = 20): MovieListData {
        val data = api.listMovies(
            page = page,
            limit = limit,
            sortBy = query.sortBy.api,
            orderBy = query.orderBy.api,
            genre = query.genre,
            quality = query.quality,
            minimumRating = query.minimumRating.takeIf { it > 0 },
            queryTerm = query.queryTerm.trim().ifBlank { null },
        ).requireData()
        remember(data.movies)
        return data
    }

    fun pager(query: MovieQuery): Flow<PagingData<Movie>> = Pager(
        config = PagingConfig(pageSize = PAGE_SIZE, initialLoadSize = PAGE_SIZE, enablePlaceholders = false),
        pagingSourceFactory = { MoviePagingSource(this, query) },
    ).flow

    suspend fun details(id: Int): Movie {
        val movie = api.movieDetails(id).requireData().movie ?: throw IOException("Movie not found")
        synchronized(cache) { cache[id] = movie }
        return movie
    }

    suspend fun suggestions(id: Int): List<Movie> =
        api.movieSuggestions(id).requireData().movies.also(::remember)

    val saved: Flow<List<Movie>> = dao.observeAll().map { list ->
        list.mapNotNull { runCatching { json.decodeFromString<Movie>(it.json) }.getOrNull() }
    }

    fun isSaved(id: Int): Flow<Boolean> = dao.observeIsSaved(id)

    suspend fun savedMovie(id: Int): Movie? =
        dao.get(id)?.let { runCatching { json.decodeFromString<Movie>(it.json) }.getOrNull() }

    suspend fun save(movie: Movie) = dao.upsert(
        SavedMovieEntity(
            id = movie.id,
            title = movie.title,
            year = movie.year,
            rating = movie.rating,
            poster = movie.poster,
            json = json.encodeToString(Movie.serializer(), movie),
            savedAt = System.currentTimeMillis(),
        )
    )

    suspend fun unsave(id: Int) = dao.delete(id)

    private fun <T> YtsResponse<T>.requireData(): T {
        if (status != "ok" || data == null) throw IOException(statusMessage.ifBlank { "Unexpected response" })
        return data
    }

    companion object {
        const val PAGE_SIZE = 24
    }
}

private class MoviePagingSource(
    private val repository: MovieRepository,
    private val query: MovieQuery,
) : PagingSource<Int, Movie>() {

    // Lists sorted by upload date can shift between page requests; drop duplicates so
    // lazy-list keys stay unique.
    private val seen = HashSet<Int>()

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, Movie> {
        val page = params.key ?: 1
        return try {
            val data = repository.list(query, page, MovieRepository.PAGE_SIZE)
            val fresh = data.movies.filter { seen.add(it.id) }
            val end = data.movies.isEmpty() || page * MovieRepository.PAGE_SIZE >= data.movieCount
            LoadResult.Page(
                data = fresh,
                prevKey = null,
                nextKey = if (end) null else page + 1,
            )
        } catch (e: Exception) {
            LoadResult.Error(e)
        }
    }

    override fun getRefreshKey(state: PagingState<Int, Movie>): Int? = null
}
