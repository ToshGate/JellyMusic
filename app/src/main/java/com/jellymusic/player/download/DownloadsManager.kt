package com.jellymusic.player.download

import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import android.app.DownloadManager
import android.content.Context
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Environment
import com.jellymusic.player.util.AppLog
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import coil.imageLoader
import coil.request.ImageRequest
import com.jellymusic.player.network.model.BaseItemDto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream

private const val TAG = "JellyfinDownloads"

/**
 * Manages offline downloads of tracks.
 *
 * The actual transfer is handed off entirely to Android's system
 * [DownloadManager] service, which runs outside this app's process - that's
 * what makes downloads survive the app being killed: once [enqueue] returns,
 * the OS owns the transfer regardless of what happens to this app.
 *
 * Detecting *completion* is the part that needed fixing: a manifest-declared
 * receiver for `ACTION_DOWNLOAD_COMPLETE` (the original approach) never
 * actually fires on Android 8+ (API 26+), because that broadcast is not on
 * the platform's short list of implicit-broadcast exceptions allowed to
 * wake a manifest receiver - confirmed against Android's own documentation.
 * Every download was completing successfully at the OS level and then just
 * never getting picked up by the app, which is exactly the "downloads but
 * never processes them" symptom. Two mechanisms replace it, used together:
 *
 * 1. [registerLiveReceiver] - a *dynamically* registered receiver (works
 *    while this app process is alive; registered from [com.jellymusic.player.JellyMusicApp]),
 *    for instant updates when a download finishes with the app running.
 * 2. [reconcileAll] - queries DownloadManager directly for every download
 *    that was still pending/downloading last time the app ran. Called once
 *    at every app start, this is what catches a download that finished
 *    while the app was completely killed, since it doesn't depend on any
 *    broadcast being delivered at all.
 */
class DownloadsManager(private val appContext: Context) {

    private val json = Json { ignoreUnknownKeys = true }
    private val prefs = appContext.getSharedPreferences("downloads_registry", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val artworkDir = File(appContext.filesDir, "artwork").apply { mkdirs() }

    private val _downloads = MutableStateFlow(load())
    val downloads: StateFlow<List<DownloadRecord>> = _downloads

    /** Mirrors [_downloads] as a Map for O(1) lookups by itemId - the plain
     * list is what the "Transferências" screen and [persist] need (it
     * cares about order), but [getLocalUri]/[getLocalArtworkUri] are called
     * once per track while building a playback queue, and a large "play
     * all albums" queue could mean this happening thousands of times in a
     * row - a linear scan of the whole registry for every single one of
     * those adds up to quadratic work for no reason. */
    private var lookupById: Map<String, DownloadRecord> = _downloads.value.associateBy { it.itemId }

    fun isDownloaded(itemId: String): Boolean =
        lookupById[itemId]?.status == DownloadStatus.COMPLETED

    fun statusFor(itemId: String): DownloadStatus? =
        lookupById[itemId]?.status

    /** The local file to play from instead of streaming, if this track has
     * finished downloading. Returns null for anything not fully downloaded,
     * so playback transparently falls back to streaming. */
    fun getLocalUri(itemId: String): String? =
        lookupById[itemId]?.takeIf { it.status == DownloadStatus.COMPLETED }?.localUri

    /** The locally cached artwork for a downloaded track, if it was saved
     * successfully and is still on disk - lets artwork show up fully
     * offline instead of depending on Coil's own cache still having it. */
    fun getLocalArtworkUri(itemId: String): String? {
        val path = lookupById[itemId]?.localArtworkPath ?: return null
        val file = File(path)
        return if (file.exists()) Uri.fromFile(file).toString() else null
    }

    /** Queues a track for download via the system DownloadManager, and
     * separately fetches and saves its artwork alongside it so it's still
     * viewable with no network at all - safe to call even if [artworkUrl]
     * is blank (that track just won't have offline artwork). Safe to call
     * again for an already-downloading/downloaded item (it's a no-op). */
    fun enqueue(item: BaseItemDto, url: String, wifiOnly: Boolean, artworkUrl: String = "", artistArtworkUrl: String = "") {
        if (url.isBlank()) return
        if (_downloads.value.any { it.itemId == item.id && it.status != DownloadStatus.FAILED }) return

        val artistId = item.artistItems.firstOrNull()?.id
        val artistFile = artistId?.let { File(artworkDir, "artist_$it.jpg") }
        val downloadManager = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val fileName = "jellyfin_${item.id}"
        val request = DownloadManager.Request(url.toUri())
            .setTitle(item.name ?: "Música")
            .setDescription(item.displayArtist)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(appContext, Environment.DIRECTORY_MUSIC, fileName)
            .setAllowedNetworkTypes(
                if (wifiOnly) DownloadManager.Request.NETWORK_WIFI
                else DownloadManager.Request.NETWORK_WIFI or DownloadManager.Request.NETWORK_MOBILE,
            )
            .setAllowedOverRoaming(false)

        val downloadManagerId = downloadManager.enqueue(request)
        AppLog.d(TAG, "enqueue: itemId=${item.id} downloadManagerId=$downloadManagerId wifiOnly=$wifiOnly")

        val record = DownloadRecord(
            itemId = item.id,
            downloadManagerId = downloadManagerId,
            title = item.name ?: "",
            artist = item.displayArtist,
            album = item.album,
            albumId = item.albumId,
            status = DownloadStatus.DOWNLOADING,
            trackNumber = item.indexNumber,
            artistId = artistId,
            artistArtworkPath = artistFile?.takeIf { it.exists() }?.absolutePath,
        )
        replaceRecord(item.id, record)

        // One portrait per artist, fetched with the first download of that
        // artist and shared by every later track of theirs.
        if (artistId != null && artistFile != null && artistArtworkUrl.isNotBlank() &&
            !artistFile.exists() && artistArtworkInFlight.add(artistId)
        ) {
            scope.launch { saveArtistArtwork(artistId, artistFile, artistArtworkUrl) }
        }

        if (artworkUrl.isNotBlank()) {
            scope.launch { saveArtwork(item.id, artworkUrl) }
        }
    }

    /** Fetches the artwork via the app's shared Coil image loader (same one
     * used everywhere else, so this benefits from whatever it already has
     * cached) and writes a permanent local copy this manager owns - unlike
     * Coil's own cache, which can be evicted and isn't guaranteed to still
     * have it later. Failing silently here (logged, not thrown) is
     * intentional: a missing thumbnail is a much smaller problem than
     * losing the actual downloaded audio over an artwork hiccup. */
    private val artistArtworkInFlight: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    private suspend fun saveArtistArtwork(artistId: String, file: File, url: String) {
        try {
            val request = ImageRequest.Builder(appContext).data(url).allowHardware(false).build()
            val result = appContext.imageLoader.execute(request)
            val bitmap = (result.drawable as? BitmapDrawable)?.bitmap ?: return
            FileOutputStream(file).use { out -> bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out) }
            _downloads.value.filter { it.artistId == artistId }.forEach { rec ->
                replaceRecord(rec.itemId, rec.copy(artistArtworkPath = file.absolutePath))
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "saveArtistArtwork: failed for artistId=$artistId: ${e.message}")
        } finally {
            artistArtworkInFlight.remove(artistId)
        }
    }

    private suspend fun saveArtwork(itemId: String, artworkUrl: String) {
        try {
            val request = ImageRequest.Builder(appContext)
                .data(artworkUrl)
                // Hardware bitmaps live in GPU memory and can't be read
                // pixel-by-pixel for saving to a file - this forces a
                // regular software-backed Bitmap instead.
                .allowHardware(false)
                .build()
            val result = appContext.imageLoader.execute(request)
            val bitmap = (result.drawable as? BitmapDrawable)?.bitmap
            if (bitmap == null) {
                AppLog.w(TAG, "saveArtwork: no bitmap for itemId=$itemId (artwork may not exist on the server)")
                return
            }
            val file = File(artworkDir, "$itemId.jpg")
            FileOutputStream(file).use { out -> bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out) }
            val existing = _downloads.value.firstOrNull { it.itemId == itemId }
            if (existing != null) {
                replaceRecord(itemId, existing.copy(localArtworkPath = file.absolutePath))
            }
            AppLog.d(TAG, "saveArtwork: saved for itemId=$itemId to ${file.absolutePath}")
        } catch (e: Exception) {
            AppLog.w(TAG, "saveArtwork: failed for itemId=$itemId: ${e.message}")
        }
    }

    /** Cancels an in-progress download or deletes a completed one, and drops
     * the registry entry. Removing via DownloadManager also deletes the file
     * it owns. */
    fun remove(itemId: String) {
        val existing = _downloads.value.firstOrNull { it.itemId == itemId } ?: return
        val downloadManager = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        runCatching { downloadManager.remove(existing.downloadManagerId) }
        existing.localArtworkPath?.let { runCatching { File(it).delete() } }
        val remaining = _downloads.value.filterNot { it.itemId == itemId }
        // The artist portrait is shared: only delete it with the last track.
        existing.artistArtworkPath?.let { path ->
            if (remaining.none { it.artistArtworkPath == path }) runCatching { File(path).delete() }
        }
        persist(remaining)
    }

    /** Registers a *dynamic* (runtime) receiver for instant updates while
     * this app process is alive - call once from [com.jellymusic.player.JellyMusicApp.onCreate].
     * This is a valid, supported way to receive `ACTION_DOWNLOAD_COMPLETE`
     * (unlike a manifest declaration, which the OS ignores for this
     * broadcast on API 26+); it just doesn't help if the app was killed,
     * which is what [reconcileAll] is for. */
    fun registerLiveReceiver() {
        val filter = IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: Context, intent: android.content.Intent) {
                val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
                if (id != -1L) syncStatus(id)
            }
        }
        // EXPORTED on purpose: the completion broadcast is sent by the system
        // DownloadManager (another uid), and a NOT_EXPORTED receiver silently
        // drops it - downloads then only showed as finished after a restart.
        // It is a protected system action, so only the system can send it.
        ContextCompat.registerReceiver(appContext, receiver, filter, ContextCompat.RECEIVER_EXPORTED)

        // Belt and braces: while anything is still pending, ask DownloadManager
        // every couple of seconds, so the UI never depends on the broadcast.
        // The loop only exists while something is pending: when every
        // download is finished nothing wakes up at all (it used to tick
        // every 2s forever).
        scope.launch {
            _downloads
                .map { list -> list.any { it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.DOWNLOADING } }
                .distinctUntilChanged()
                .collectLatest { anyPending ->
                    if (anyPending) {
                        while (true) {
                            kotlinx.coroutines.delay(2000)
                            runCatching { reconcileAll() }
                        }
                    }
                }
        }
    }

    /** Catches up on every download that's still QUEUED/DOWNLOADING according
     * to our own registry - i.e. anything that may have finished (or
     * failed, or gotten stuck waiting for Wi-Fi) since we last checked.
     * Called once at app start, but safe and cheap to call again any time
     * (e.g. while looking at the Transferências screen, to refresh live). */
    fun reconcileAll() {
        val pending = _downloads.value.filter { it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.DOWNLOADING }
        AppLog.d(TAG, "reconcileAll: checking ${pending.size} pending download(s)")
        pending.forEach { syncStatus(it.downloadManagerId) }
    }

    /** Looks a transfer up by its DownloadManager id and updates the
     * registry to match DownloadManager's real, current status - used by
     * both the live receiver and [reconcileAll]. Only ever marks a record
     * COMPLETED or FAILED when DownloadManager actually reports a terminal
     * state; a still-running download is left untouched. */
    private fun syncStatus(downloadManagerId: Long) {
        val existing = _downloads.value.firstOrNull { it.downloadManagerId == downloadManagerId } ?: return
        val downloadManager = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val query = DownloadManager.Query().setFilterById(downloadManagerId)
        val cursor = runCatching { downloadManager.query(query) }.getOrNull()

        if (cursor == null) {
            AppLog.w(TAG, "syncStatus: query threw for itemId=${existing.itemId} downloadManagerId=$downloadManagerId - treating as failed")
            // DownloadManager doesn't know this id at all anymore (e.g. the
            // user cleared it from the system Downloads app) - treat as failed
            // so the UI doesn't show it as perpetually "downloading".
            replaceRecord(existing.itemId, existing.copy(status = DownloadStatus.FAILED))
            return
        }

        cursor.use {
            if (!it.moveToFirst()) {
                AppLog.w(TAG, "syncStatus: no row for itemId=${existing.itemId} downloadManagerId=$downloadManagerId - treating as failed")
                replaceRecord(existing.itemId, existing.copy(status = DownloadStatus.FAILED))
                return
            }
            val statusIdx = it.getColumnIndex(DownloadManager.COLUMN_STATUS)
            val uriIdx = it.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)
            val reasonIdx = it.getColumnIndex(DownloadManager.COLUMN_REASON)
            val status = if (statusIdx >= 0) it.getInt(statusIdx) else DownloadManager.STATUS_FAILED
            val localUri: String? = if (uriIdx >= 0) it.getString(uriIdx) else null
            val reason = if (reasonIdx >= 0) it.getInt(reasonIdx) else -1

            AppLog.d(
                TAG,
                "syncStatus: itemId=${existing.itemId} downloadManagerId=$downloadManagerId " +
                    "status=${statusName(status)} reason=$reason localUri=$localUri",
            )

            when (status) {
                DownloadManager.STATUS_SUCCESSFUL -> {
                    if (!localUri.isNullOrBlank()) {
                        replaceRecord(existing.itemId, existing.copy(status = DownloadStatus.COMPLETED, localUri = localUri))
                    } else {
                        AppLog.w(TAG, "syncStatus: itemId=${existing.itemId} reported SUCCESSFUL but localUri was empty")
                        replaceRecord(existing.itemId, existing.copy(status = DownloadStatus.FAILED))
                    }
                }
                DownloadManager.STATUS_FAILED -> {
                    AppLog.w(TAG, "syncStatus: itemId=${existing.itemId} FAILED, reason=${failureReasonName(reason)}")
                    replaceRecord(existing.itemId, existing.copy(status = DownloadStatus.FAILED))
                }
                DownloadManager.STATUS_PENDING -> {
                    // This is the single most common cause of a download
                    // that "never finishes": DownloadManager is deliberately
                    // waiting - almost always for the allowed network type
                    // (e.g. Wi-Fi-only is on but the device isn't actually on
                    // Wi-Fi right now) - not actually transferring anything
                    // and not going to until that condition is met.
                    AppLog.w(TAG, "syncStatus: itemId=${existing.itemId} is PENDING (usually means waiting for Wi-Fi/network - check Transferir apenas com Wi-Fi in Definições, or the device's actual connection)")
                }
                // STATUS_RUNNING, STATUS_PAUSED: genuinely in progress -
                // leave the record as DOWNLOADING, nothing to do.
                else -> Unit
            }
        }
    }

    private fun statusName(status: Int): String = when (status) {
        DownloadManager.STATUS_PENDING -> "PENDING (waiting - not actually transferring)"
        DownloadManager.STATUS_RUNNING -> "RUNNING"
        DownloadManager.STATUS_PAUSED -> "PAUSED"
        DownloadManager.STATUS_SUCCESSFUL -> "SUCCESSFUL"
        DownloadManager.STATUS_FAILED -> "FAILED"
        else -> "UNKNOWN($status)"
    }

    private fun failureReasonName(reason: Int): String = when (reason) {
        DownloadManager.ERROR_CANNOT_RESUME -> "ERROR_CANNOT_RESUME"
        DownloadManager.ERROR_DEVICE_NOT_FOUND -> "ERROR_DEVICE_NOT_FOUND"
        DownloadManager.ERROR_FILE_ALREADY_EXISTS -> "ERROR_FILE_ALREADY_EXISTS"
        DownloadManager.ERROR_FILE_ERROR -> "ERROR_FILE_ERROR"
        DownloadManager.ERROR_HTTP_DATA_ERROR -> "ERROR_HTTP_DATA_ERROR"
        DownloadManager.ERROR_INSUFFICIENT_SPACE -> "ERROR_INSUFFICIENT_SPACE"
        DownloadManager.ERROR_TOO_MANY_REDIRECTS -> "ERROR_TOO_MANY_REDIRECTS"
        DownloadManager.ERROR_UNHANDLED_HTTP_CODE -> "ERROR_UNHANDLED_HTTP_CODE"
        DownloadManager.ERROR_UNKNOWN -> "ERROR_UNKNOWN"
        else -> "reason code $reason (may be an HTTP status code, e.g. 401/403/404)"
    }

    private fun replaceRecord(itemId: String, record: DownloadRecord) {
        val updated = _downloads.value.filterNot { it.itemId == itemId } + record
        persist(updated)
    }

    private fun persist(records: List<DownloadRecord>) {
        prefs.edit().putString(KEY_RECORDS, json.encodeToString(records)).apply()
        _downloads.value = records
        lookupById = records.associateBy { it.itemId }
    }

    private fun load(): List<DownloadRecord> {
        val raw = prefs.getString(KEY_RECORDS, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<DownloadRecord>>(raw) }.getOrDefault(emptyList())
    }

    companion object {
        private const val KEY_RECORDS = "records_json"
    }
}
