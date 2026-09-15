package com.jellyfinmusic.player.download

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.jellyfinmusic.player.JellyfinMusicApp

/**
 * Manifest-registered receiver for `ACTION_DOWNLOAD_COMPLETE`.
 *
 * Important: on Android 8+ (API 26+), the OS does **not** deliver implicit
 * broadcasts to manifest-declared receivers unless the specific action is on
 * a short platform exception list - and `ACTION_DOWNLOAD_COMPLETE` isn't on
 * it (confirmed against Android's own "Implicit broadcast exceptions"
 * documentation). In practice this receiver's `onReceive` is unlikely to
 * ever run on a modern device; it's kept only as a harmless no-cost fallback
 * in case a particular OEM build behaves more leniently.
 *
 * The real fix for "downloads that finish but never get picked up" lives in
 * [DownloadsManager]: a *dynamically* registered receiver
 * ([DownloadsManager.registerLiveReceiver], set up from
 * [com.jellyfinmusic.player.JellyfinMusicApp]) catches completions while the
 * app process is alive, and [DownloadsManager.reconcileAll] - called once at
 * every app start - directly queries DownloadManager for anything that was
 * still pending last time the app ran, which is what actually handles a
 * download finishing while the app was completely killed.
 */
class DownloadCompleteReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
        val app = context.applicationContext as? JellyfinMusicApp ?: return
        app.downloadsManager.reconcileAll()
    }
}
