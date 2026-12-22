package com.jellymusic.player.cast

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import coil.Coil
import coil.request.ImageRequest
import com.jellymusic.player.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** What to show in the Cast notification - kept separate from this app's
 * own BaseItemDto (which CastManager itself deliberately doesn't know
 * about - see its own doc comments) so this controller only needs
 * display strings, not Jellyfin-specific types. */
data class CastNotificationInfo(
    val title: String,
    val artist: String,
    val artworkUrl: String,
)

/**
 * A notification shown while actively casting - entirely separate from
 * Media3's own automatic notification, which is built from the *local*
 * player's state and stays paused for a whole Cast session, so Android
 * eventually removes it (see TODO.md for the fuller story, including why
 * a more complete fix would need CastManager to be shared with the
 * background PlaybackService, not just this controller).
 *
 * Deliberately scoped to whatever owns it (AppViewModel: [start] from
 * init, [stop] from onCleared) rather than tied to a foreground service -
 * meaning this notification, like the rest of the Cast connection today,
 * only survives while the app process itself is alive. In practice that
 * covers navigating away, switching apps, or the screen turning off; it
 * does not cover the process being killed outright (swiping the app away
 * from recents, or the system reclaiming memory under pressure) - the
 * TODO.md entry for this covers what a fix for that would additionally
 * require.
 */
class CastNotificationController(
    private val context: Context,
    private val castManager: CastManager,
) {
    private val notificationManager = NotificationManagerCompat.from(context)
    private var job: Job? = null
    private var actionReceiver: BroadcastReceiver? = null

    /** [nowPlayingInfo] is expected to already reflect whichever track
     * Cast is actually playing (title/artist/artwork) - this class has no
     * opinion on how that's resolved, it just displays whatever is given,
     * or clears the notification when null. */
    fun start(scope: CoroutineScope, nowPlayingInfo: Flow<CastNotificationInfo?>) {
        ensureChannel()
        registerActionReceiver()
        job = scope.launch {
            combine(
                castManager.isConnected,
                castManager.isCastPlaying,
                castManager.deviceName,
                nowPlayingInfo,
            ) { connected, isPlaying, deviceName, info -> State(connected, isPlaying, deviceName, info) }
                .distinctUntilChanged()
                .collect { state ->
                    if (!state.connected || state.info == null) {
                        notificationManager.cancel(NOTIFICATION_ID)
                    } else {
                        showNotification(state.info, state.isPlaying, state.deviceName)
                    }
                }
        }
    }

    /** Stops updating and clears the notification - called when the
     * owning scope goes away (e.g. AppViewModel.onCleared), not just when
     * casting stops, since this controller has no life of its own beyond
     * that. */
    fun stop() {
        job?.cancel()
        job = null
        unregisterActionReceiver()
        notificationManager.cancel(NOTIFICATION_ID)
    }

    private data class State(
        val connected: Boolean,
        val isPlaying: Boolean,
        val deviceName: String?,
        val info: CastNotificationInfo?,
    )

    private suspend fun showNotification(info: CastNotificationInfo, isPlaying: Boolean, deviceName: String?) {
        val largeIcon = loadArtwork(info.artworkUrl)

        val openAppIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            // android.R.drawable.ic_media_play, not a Media3-internal
            // resource - a prior attempt referenced
            // androidx.media3.R.drawable.media3_notification_small_icon,
            // which turned out not to actually resolve in a real build
            // ("Unresolved reference 'R'"), despite matching what
            // Android's own developer reference docs showed in a code
            // sample. Using a plain platform drawable here instead -
            // guaranteed to exist on every Android version, and already
            // proven to compile in this same file (see the action icons
            // below).
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(info.title)
            .setContentText(info.artist)
            .apply { if (deviceName != null) setSubText("Cast: $deviceName") }
            .apply { if (largeIcon != null) setLargeIcon(largeIcon) }
            .setContentIntent(openAppIntent)
            .setOngoing(isPlaying)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .addAction(
                android.R.drawable.ic_media_previous,
                "Anterior",
                actionPendingIntent(ACTION_PREVIOUS),
            )
            .addAction(
                if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                if (isPlaying) "Pausar" else "Reproduzir",
                actionPendingIntent(ACTION_PLAY_PAUSE),
            )
            .addAction(
                android.R.drawable.ic_media_next,
                "Seguinte",
                actionPendingIntent(ACTION_NEXT),
            )

        notificationManager.notify(NOTIFICATION_ID, builder.build())
    }

    /** Best-effort - a missing/failed image just means no large icon on
     * the notification, never a reason to skip showing it entirely.
     * Reuses the app's own shared, already-configured ImageLoader (set up
     * in JellyMusicApp) rather than building a separate one, so this
     * benefits from the same disk/memory caching as every other image in
     * the app. */
    private suspend fun loadArtwork(url: String): Bitmap? {
        if (url.isEmpty()) return null
        return runCatching {
            val loader = Coil.imageLoader(context)
            val request = ImageRequest.Builder(context).data(url).allowHardware(false).build()
            (loader.execute(request).drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
        }.getOrNull()
    }

    private fun actionPendingIntent(action: String): PendingIntent {
        val intent = Intent(action).setPackage(context.packageName)
        return PendingIntent.getBroadcast(
            context,
            action.hashCode(),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    /** Registered dynamically (not in the manifest) and unregistered in
     * [stop] - scoped to this controller's own lifetime, capturing
     * [castManager] directly rather than needing any app-wide singleton
     * lookup to find "the currently active CastManager" from a
     * statically-declared receiver. NOT_EXPORTED since this is purely
     * for this app's own notification action buttons, never meant to be
     * triggered by another app. */
    private fun registerActionReceiver() {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                when (intent.action) {
                    ACTION_PLAY_PAUSE -> if (castManager.isCastPlaying.value) castManager.pause() else castManager.play()
                    ACTION_NEXT -> castManager.queueNext()
                    ACTION_PREVIOUS -> castManager.queuePrevious()
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(ACTION_PLAY_PAUSE)
            addAction(ACTION_NEXT)
            addAction(ACTION_PREVIOUS)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        actionReceiver = receiver
    }

    private fun unregisterActionReceiver() {
        actionReceiver?.let { runCatching { context.unregisterReceiver(it) } }
        actionReceiver = null
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Transmissão (Chromecast)",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Mostra o que está a tocar enquanto transmites para a Chromecast"
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        // Deliberately different from whatever channel/notification ID
        // Media3's own DefaultMediaNotificationProvider uses internally -
        // this is a separate notification, not a replacement for it, and
        // the two should never collide or overwrite each other.
        private const val CHANNEL_ID = "cast_playback"
        private const val NOTIFICATION_ID = 7351
        private const val ACTION_PLAY_PAUSE = "com.jellymusic.player.cast.PLAY_PAUSE"
        private const val ACTION_NEXT = "com.jellymusic.player.cast.NEXT"
        private const val ACTION_PREVIOUS = "com.jellymusic.player.cast.PREVIOUS"
    }
}
