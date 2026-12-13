package com.ravi7mech.yify

import android.content.Context
import androidx.room.Room
import com.ravi7mech.yify.data.MovieRepository
import com.ravi7mech.yify.data.SettingsRepository
import com.ravi7mech.yify.data.TitleLogoRepository
import com.ravi7mech.yify.data.local.AppDatabase
import com.ravi7mech.yify.data.remote.MirrorInterceptor
import com.ravi7mech.yify.data.remote.YtsApi
import com.ravi7mech.yify.stream.NetworkMonitor
import com.ravi7mech.yify.stream.StreamLibrary
import com.ravi7mech.yify.stream.SubtitleRepository
import com.ravi7mech.yify.stream.TorrentEngine
import kotlinx.serialization.json.Json
import okhttp3.Cache
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.File
import java.util.concurrent.TimeUnit

/** Minimal manual DI container; created once in [YifyApp]. */
class AppContainer(context: Context) {

    val appContext: Context = context.applicationContext

    val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
        isLenient = true
    }

    val mirrorInterceptor = MirrorInterceptor(MirrorInterceptor.DEFAULT_MIRRORS)

    val imageHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val apiHttpClient: OkHttpClient = imageHttpClient.newBuilder()
        .cache(Cache(File(context.cacheDir, "http"), 10L * 1024 * 1024))
        .addInterceptor(mirrorInterceptor)
        .apply {
            if (BuildConfig.DEBUG) {
                addInterceptor(HttpLoggingInterceptor().setLevel(HttpLoggingInterceptor.Level.BASIC))
            }
        }
        .build()

    private val api: YtsApi = Retrofit.Builder()
        .baseUrl(MirrorInterceptor.DEFAULT_MIRRORS.first())
        .client(apiHttpClient)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(YtsApi::class.java)

    private val database = Room.databaseBuilder(context, AppDatabase::class.java, "yify.db").build()

    val movieRepository = MovieRepository(api, database.savedMovieDao(), json)

    val settingsRepository = SettingsRepository(context)

    val titleLogoRepository = TitleLogoRepository(imageHttpClient, json, settingsRepository)

    /** Android TV: no downloads, tiny disk footprint while streaming, smaller caches (see [DeviceProfile]). */
    val isTv = DeviceProfile.isTv(context)

    val torrentEngine = TorrentEngine(context, lowStorage = isTv)

    val subtitleRepository = SubtitleRepository(imageHttpClient, context)

    val networkMonitor = NetworkMonitor(context)

    val streamLibrary = StreamLibrary(appContext, database.streamDao(), torrentEngine, json, settingsRepository, networkMonitor)
}
