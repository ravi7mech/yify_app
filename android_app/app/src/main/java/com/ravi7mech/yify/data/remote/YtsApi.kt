package com.ravi7mech.yify.data.remote

import retrofit2.http.GET
import retrofit2.http.Query

interface YtsApi {
    @GET("list_movies.json")
    suspend fun listMovies(
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20,
        @Query("sort_by") sortBy: String? = null,
        @Query("order_by") orderBy: String? = null,
        @Query("genre") genre: String? = null,
        @Query("quality") quality: String? = null,
        @Query("minimum_rating") minimumRating: Int? = null,
        @Query("query_term") queryTerm: String? = null,
        @Query("with_rt_ratings") withRtRatings: Boolean = true,
    ): YtsResponse<MovieListData>

    @GET("movie_details.json")
    suspend fun movieDetails(
        @Query("movie_id") movieId: Int,
        @Query("with_images") withImages: Boolean = true,
        @Query("with_cast") withCast: Boolean = true,
        @Query("with_rt_ratings") withRtRatings: Boolean = true,
    ): YtsResponse<MovieDetailsData>

    @GET("movie_suggestions.json")
    suspend fun movieSuggestions(
        @Query("movie_id") movieId: Int,
    ): YtsResponse<MovieListData>
}
