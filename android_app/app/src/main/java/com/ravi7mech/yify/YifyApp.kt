package com.ravi7mech.yify

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.request.crossfade
import okio.Path.Companion.toOkioPath

class YifyApp : Application(), SingletonImageLoader.Factory {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { container.imageHttpClient })) }
            .crossfade(true)
            .apply {
                if (container.isTv) {
                    // TVs have little RAM and storage; posters are cheap to fetch again.
                    memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.1).build() }
                    diskCache {
                        DiskCache.Builder()
                            .directory(context.cacheDir.resolve("image_cache").toOkioPath())
                            .maxSizeBytes(24L * 1024 * 1024)
                            .build()
                    }
                }
            }
            .build()
}
