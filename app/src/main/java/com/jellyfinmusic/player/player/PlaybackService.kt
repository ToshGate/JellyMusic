package com.jellyfinmusic.player.player

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.jellyfinmusic.player.JellyfinMusicApp
import com.jellyfinmusic.player.MainActivity

/**
 * Keeps audio playing while the app is backgrounded and exposes standard
 * media controls (lock screen, notification, Bluetooth/Android Auto,
 * headset buttons) via a [MediaSession], following Google's recommended
 * Media3 architecture for music apps.
 */
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()

        // Shares the same connection-pooled, HTTP/2-capable OkHttp client
        // already used for the Jellyfin API - without this, ExoPlayer falls
        // back to Android's basic HttpURLConnection stack, which doesn't
        // reuse connections/TLS sessions between tracks nearly as well and
        // was a real, measurable source of the delay switching tracks.
        val app = application as JellyfinMusicApp
        val okHttpClient = app.apiFactory.buildClient()
        val mediaSourceFactory = DefaultMediaSourceFactory(this)
            .setDataSourceFactory(
                // DefaultDataSource.Factory still handles file:// and
                // content:// URIs itself (needed for downloaded tracks) and
                // only defers to the given factory for http(s):// - using
                // OkHttpDataSource.Factory directly as the *only* data
                // source (the previous version) broke local file playback
                // entirely, since OkHttp only understands HTTP(S) URLs.
                DefaultDataSource.Factory(this, OkHttpDataSource.Factory(okHttpClient)),
            )

        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(mediaSourceFactory)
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

        // Without this, Media3's auto-generated notification has no action
        // wired up for tapping it - the notification/lock-screen controls
        // still worked, but tapping the notification itself did nothing.
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(openAppIntent)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onDestroy() {
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }
}
