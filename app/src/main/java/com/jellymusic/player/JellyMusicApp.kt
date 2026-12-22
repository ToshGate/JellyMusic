package com.jellymusic.player

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.annotation.ExperimentalCoilApi
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.jellymusic.player.data.ArtistReleaseTracker
import com.jellymusic.player.data.SessionManager
import com.jellymusic.player.data.SettingsManager
import com.jellymusic.player.download.DownloadsManager
import com.jellymusic.player.network.JellyfinApiFactory
import com.jellymusic.player.data.JellyfinRepository

/**
 * Simple hand-rolled dependency container (no DI framework needed for an
 * app of this size). Everything is created lazily and lives for the
 * lifetime of the process.
 */
class JellyMusicApp : Application(), ImageLoaderFactory {

    lateinit var sessionManager: SessionManager
        private set

    lateinit var settingsManager: SettingsManager
        private set

    lateinit var apiFactory: JellyfinApiFactory
        private set

    lateinit var repository: JellyfinRepository
        private set

    lateinit var downloadsManager: DownloadsManager
        private set

    lateinit var artistReleaseTracker: ArtistReleaseTracker
        private set

    override fun onCreate() {
        super.onCreate()
        sessionManager = SessionManager(this)
        settingsManager = SettingsManager(this)
        com.jellymusic.player.util.AppLog.init(this, settingsManager.current.loggingEnabled)
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: android.app.Activity) { com.jellymusic.player.util.AppLog.i("App", "Ecrã visível") }
            override fun onActivityStopped(activity: android.app.Activity) { com.jellymusic.player.util.AppLog.i("App", "Ecrã deixou de estar visível (a mudar de configuração: ${activity.isChangingConfigurations})") }
            override fun onActivityCreated(activity: android.app.Activity, savedInstanceState: android.os.Bundle?) {}
            override fun onActivityResumed(activity: android.app.Activity) {}
            override fun onActivityPaused(activity: android.app.Activity) {}
            override fun onActivitySaveInstanceState(activity: android.app.Activity, outState: android.os.Bundle) {}
            override fun onActivityDestroyed(activity: android.app.Activity) {}
        })
        apiFactory = JellyfinApiFactory(sessionManager)
        repository = JellyfinRepository(sessionManager, apiFactory, settingsManager)
        downloadsManager = DownloadsManager(this)
        artistReleaseTracker = ArtistReleaseTracker(this)

        // See DownloadsManager's class doc: this pair is the actual fix for
        // downloads completing but never being picked up by the app.
        downloadsManager.registerLiveReceiver()
        downloadsManager.reconcileAll()

        removeOldStreamCache()
    }

    /** Streamed music is no longer cached (only buffered by the player), so
     * the cache folder and database left by 1.31.6 and earlier are deleted
     * once, on a background thread - it can hold up to 2 GB. */
    private fun removeOldStreamCache() {
        val prefs = getSharedPreferences("stream_cache_meta", MODE_PRIVATE)
        if (prefs.getBoolean("removed", false)) return
        Thread {
            cacheDir.resolve("stream_cache").deleteRecursively()
            deleteDatabase("exoplayer_internal.db")
            prefs.edit().putBoolean("removed", true).apply()
        }.start()
    }

    /** Explicit artwork cache configuration instead of relying purely on
     * Coil's defaults: a generous disk cache (album art is small but there
     * can be a lot of it) so covers load instantly on repeat visits instead
     * of re-fetching from the Jellyfin server every time, plus a crossfade
     * so the popping-in of newly-loaded covers reads as intentional rather
     * than janky. */
    @OptIn(ExperimentalCoilApi::class)
    override fun newImageLoader(): ImageLoader {
        // Caps how many images can be mid-flight (network fetch, disk cache
        // read/write, decode) at once, across the whole app - without this,
        // a screen with many covers visible at once (e.g. Início's several
        // shelves) fires off every image's request simultaneously, and
        // they all queue up behind Coil's internal disk cache lock,
        // confirmed by "Long monitor contention... DiskLruCache" warnings
        // in Logcat during a cold cache. Reusing Dispatchers.IO's existing
        // thread pool rather than spinning up a separate one - this is
        // Coil's own maintainer-recommended way to bound concurrency
        // (from a project discussion on gentle image prefetching).
        val imagePipelineDispatcher = kotlinx.coroutines.Dispatchers.IO.limitedParallelism(4)
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(settingsManager.current.artworkCacheMb * 1024L * 1024L) // set in Definições > Cache
                    .build()
            }
            .interceptorDispatcher(imagePipelineDispatcher)
            .fetcherDispatcher(imagePipelineDispatcher)
            .decoderDispatcher(imagePipelineDispatcher)
            // Without this, Coil defers to whatever Cache-Control headers
            // the server happens to send for each image response to decide
            // whether it's even allowed to persist it to disk - if
            // Jellyfin doesn't send permissive caching headers for
            // artwork, Coil silently refuses to write to our disk cache at
            // all, and every single load re-fetches from the network no
            // matter how large we made the cache. This makes the 250MB
            // disk cache the sole authority instead, since we already
            // manage its size/eviction ourselves and artwork essentially
            // never changes once tagged.
            .respectCacheHeaders(false)
            .apply {
                if (BuildConfig.DEBUG) {
                    logger(coil.util.DebugLogger())
                }
            }
            .crossfade(true)
            .build()
    }
}
