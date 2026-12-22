package com.jellymusic.player.player

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.jellymusic.player.JellyMusicApp
import com.jellymusic.player.MainActivity
import com.jellymusic.player.util.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Keeps audio playing while the app is backgrounded and exposes standard
 * media controls (lock screen, notification, Bluetooth, headset buttons) via
 * a [MediaLibraryService.MediaLibrarySession], following Google's recommended
 * Media3 architecture for music apps. Being a library service (not just a
 * session service) is what lets Android Auto and the Assistant browse the
 * library and start playback - see [AutoLibrary].
 */
class PlaybackService : MediaLibraryService() {

    private val TAG = "PlaybackService"

    private var mediaSession: MediaLibraryService.MediaLibrarySession? = null

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    // Keeps the queue's URLs right while it plays (see its own doc comment).
    private var streamCoordinator: StreamCoordinator? = null

    // Holds the shuffle-start logic (see its own doc comment) - it needs
    // the concrete ExoPlayer, not just the generic Player a
    // MediaController is limited to, which is why this lives here in the
    // service rather than on the controller side.
    private var shuffleCoordinator: ShuffleStartCoordinator? = null

    private var notificationControls: NotificationControls? = null

    override fun onCreate() {
        super.onCreate()
        AppLog.i(TAG, "Serviço de media a arrancar")
        try {
            create()
            AppLog.i(TAG, "Serviço de media pronto")
        } catch (e: Throwable) {
            AppLog.e(TAG, "Serviço de media falhou ao arrancar", e)
            throw e
        }
    }

    private fun create() {

        // Shares the same connection-pooled, HTTP/2-capable OkHttp client
        // already used for the Jellyfin API - without this, ExoPlayer falls
        // back to Android's basic HttpURLConnection stack, which doesn't
        // reuse connections/TLS sessions between tracks nearly as well and
        // was a real, measurable source of the delay switching tracks.
        val app = application as JellyMusicApp
        val okHttpClient = app.apiFactory.buildClient()
        val okHttpFactory = OkHttpDataSource.Factory(okHttpClient)
        val mediaSourceFactory = DefaultMediaSourceFactory(this)
            .setDataSourceFactory(
                // DefaultDataSource.Factory still handles file:// and
                // content:// URIs itself (needed for downloaded tracks) and
                // only defers to the given factory for http(s):// - using
                // OkHttpDataSource.Factory directly as the *only* data
                // source (the previous version) broke local file playback
                // entirely, since OkHttp only understands HTTP(S) URLs.
                DefaultDataSource.Factory(this, okHttpFactory),
            )

        // No stream cache: streaming is only buffered, as in Jellify - 30 s
        // minimum / 120 s maximum ahead, 30 s kept behind for quick rewinds.
        // Time (not bytes) decides the limit so lossless files also get the
        // full 120 s; playback starts after 1.5 s buffered (2.5 s default).
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 30_000,
                /* maxBufferMs = */ 120_000,
                /* bufferForPlaybackMs = */ 1_500,
                /* bufferForPlaybackAfterRebufferMs = */ 3_000,
            )
            .setBackBuffer(/* backBufferDurationMs = */ 30_000, /* retainBackBufferFromKeyframe = */ false)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val exoPlayer = ExoPlayer.Builder(this)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setHandleAudioBecomingNoisy(true)
            .build()
        // Audio only for now: an episode that has a picture track plays its sound
        // (no surface to draw on, so decoding the picture would be wasted work).
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
            .build()

        exoPlayer.addListener(object : androidx.media3.common.Player.Listener {
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                AppLog.e(TAG, "Erro de reprodução: ${error.errorCodeName} (${error.errorCode}) em ${exoPlayer.currentMediaItem?.mediaId}: ${error.message}", error)
            }
        })

        val coordinator = ShuffleStartCoordinator(exoPlayer)
        shuffleCoordinator = coordinator

        // Without this, Media3's auto-generated notification has no action
        // wired up for tapping it - the notification/lock-screen controls
        // still worked, but tapping the notification itself did nothing.
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val streams = StreamCoordinator(exoPlayer, app.repository, app.downloadsManager, coordinator, serviceScope)
        streams.start()
        streamCoordinator = streams
        // A new quality limit means the answers asked for the old one are void.
        serviceScope.launch {
            app.settingsManager.settingsFlow
                .map { it.playbackQuality }
                .distinctUntilChanged()
                .drop(1)
                .collect { streams.refresh() }
        }

        val library = AutoLibrary(app.repository, app.downloadsManager)
        val controls = NotificationControls(exoPlayer, app.repository, serviceScope)
        notificationControls = controls
        val session = MediaLibraryService.MediaLibrarySession.Builder(
            this,
            exoPlayer,
            PlaybackSessionCallback(coordinator, controls, library, serviceScope, packageName),
        )
            .setSessionActivity(openAppIntent)
            .build()
        mediaSession = session
        controls.attach(session)

        // The app's own mark as the notification's small icon (the default is
        // a generic play symbol).
        setMediaNotificationProvider(
            androidx.media3.session.DefaultMediaNotificationProvider.Builder(this).build().also {
                it.setSmallIcon(com.jellymusic.player.R.drawable.ic_stat_notification)
            },
        )
    }

    // Who binds to the service and how (the action tells a browse connection, as Android Auto
    // makes, from a session connection).
    override fun onBind(intent: Intent?): android.os.IBinder? {
        AppLog.i(TAG, "onBind: ação=${intent?.action}, pacote=${intent?.`package`}, componente=${intent?.component?.shortClassName}")
        return super.onBind(intent)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        AppLog.i(TAG, "onUnbind: ação=${intent?.action}")
        return super.onUnbind(intent)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibraryService.MediaLibrarySession? {
        AppLog.i(TAG, "onGetSession: ${controllerInfo.packageName} (sessão existe=${mediaSession != null})")
        return mediaSession
    }

    override fun onDestroy() {
        AppLog.i(TAG, "Serviço de media a terminar")
        streamCoordinator?.release()
        streamCoordinator = null
        notificationControls?.release()
        notificationControls = null
        serviceScope.cancel()
        shuffleCoordinator?.release()
        shuffleCoordinator = null
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }
}
