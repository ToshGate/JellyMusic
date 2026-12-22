package com.jellymusic.player.player

import android.os.Bundle
import com.jellymusic.player.util.AppLog
import androidx.media3.common.MediaItem
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The app's session callback. Beyond Media3's defaults it does three things:
 *
 * - two custom commands about the shuffle order - see [ShuffleStartCoordinator]
 *   for what they're for and why they work the way they do. They need to be
 *   commands (rather than done controller-side) because setShuffleOrder() only
 *   exists on the real ExoPlayer, which only the service has - MediaController
 *   is limited to the shared Player interface;
 * - the browsable library and voice search that Android Auto and the Assistant
 *   use (see [AutoLibrary]);
 * - deciding who may connect: the app itself, the system, and the few Google
 *   apps that drive the car screen. The service is exported for Android Auto,
 *   and a connected controller can read what is playing (including the URL),
 *   so any other app is turned away.
 */
class PlaybackSessionCallback(
    private val shuffleCoordinator: ShuffleStartCoordinator,
    private val notificationControls: NotificationControls,
    private val library: AutoLibrary,
    private val scope: CoroutineScope,
    private val ownPackage: String,
) : MediaLibrarySession.Callback {

    companion object {
        /** Make the track a new queue was started from first in shuffle order. */
        const val ACTION_SET_SHUFFLE_START = "com.jellymusic.player.SET_SHUFFLE_START"

        /** Apply an exact, previously saved shuffle order. */
        const val ACTION_SET_SHUFFLE_ORDER = "com.jellymusic.player.SET_SHUFFLE_ORDER"

        const val EXTRA_START_INDEX = "startIndex"
        const val EXTRA_TOTAL_COUNT = "totalCount"
        const val EXTRA_START_MEDIA_ID = "startMediaId"
        const val EXTRA_ORDER = "order"

        private const val TAG = "JellyAuto"

        /** Besides the app itself and anything the system trusts (the system UI,
         * the media notification, Bluetooth): Android Auto, the Google
         * Assistant / car assistant and the Wear OS companion app. */
        private val KNOWN_CLIENTS = setOf(
            "com.google.android.projection.gearhead",
            "com.google.android.googlequicksearchbox",
            "com.google.android.carassistant",
            "com.google.android.wearable.app",
        )

        /** Arguments for [ACTION_SET_SHUFFLE_START]. Built in one place so
         * the app and its tests use exactly the same format. */
        @JvmStatic
        fun startFirstArgs(startIndex: Int, totalCount: Int, startMediaId: String): Bundle = Bundle().apply {
            putInt(EXTRA_START_INDEX, startIndex)
            putInt(EXTRA_TOTAL_COUNT, totalCount)
            putString(EXTRA_START_MEDIA_ID, startMediaId)
        }

        /** Arguments for [ACTION_SET_SHUFFLE_ORDER]: [order] is the indices
         * in play order; [anchorIndex]/[anchorMediaId] identify the queue
         * it belongs to (the track that was current when it was saved). */
        @JvmStatic
        fun exactOrderArgs(order: IntArray, anchorIndex: Int, anchorMediaId: String): Bundle = Bundle().apply {
            putIntArray(EXTRA_ORDER, order)
            putInt(EXTRA_START_INDEX, anchorIndex)
            putString(EXTRA_START_MEDIA_ID, anchorMediaId)
        }
    }

    private val setShuffleStartCommand = SessionCommand(ACTION_SET_SHUFFLE_START, Bundle.EMPTY)
    private val setShuffleOrderCommand = SessionCommand(ACTION_SET_SHUFFLE_ORDER, Bundle.EMPTY)

    override fun onConnect(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
    ): MediaSession.ConnectionResult {
        AppLog.i(TAG, "onConnect: ${controller.packageName} (uid ${controller.uid}, confiável=${controller.isTrusted})")
        if (!isAllowed(controller)) {
            // The package name is logged so a legitimate client that is missing
            // from KNOWN_CLIENTS can be found in logcat (tag JellyAuto).
            AppLog.w(TAG, "Ligação recusada: ${controller.packageName}")
            return MediaSession.ConnectionResult.reject()
        }
        // The builder (not ConnectionResult.accept(...)) so everything
        // Media3's own default onConnect grants is kept as-is, with just
        // these commands added to the available session commands.
        // The default of a *library* session includes the library commands
        // (DEFAULT_SESSION_AND_LIBRARY_COMMANDS). With DEFAULT_SESSION_COMMANDS
        // only, Media3 refuses the browse connection before onGetLibraryRoot is ever
        // called (MediaLibraryServiceLegacyStub.onGetRoot returns null), so Android Auto
        // dropped the service right after connecting and never listed the app.
        val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon()
            .add(setShuffleStartCommand)
            .add(setShuffleOrderCommand)
            .add(notificationControls.shuffleCommand)
            .add(notificationControls.favoriteCommand)
            .build()
        AppLog.i(TAG, "Ligação aceite: ${controller.packageName}")
        return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
            .setAvailableSessionCommands(sessionCommands)
            .build()
    }

    override fun onDisconnected(session: MediaSession, controller: MediaSession.ControllerInfo) {
        AppLog.i(TAG, "Desligado: ${controller.packageName}")
    }

    override fun onCustomCommand(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
        customCommand: SessionCommand,
        args: Bundle,
    ): ListenableFuture<SessionResult> {
        if (notificationControls.handle(customCommand.customAction)) {
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
        when (customCommand.customAction) {
            ACTION_SET_SHUFFLE_START -> {
                val startIndex = args.getInt(EXTRA_START_INDEX, -1)
                val totalCount = args.getInt(EXTRA_TOTAL_COUNT, -1)
                val startMediaId = args.getString(EXTRA_START_MEDIA_ID)
                if (startIndex < 0 || totalCount <= 0 || startMediaId == null) {
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_BAD_VALUE))
                }
                shuffleCoordinator.requestStartFirst(startIndex, totalCount, startMediaId)
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            ACTION_SET_SHUFFLE_ORDER -> {
                val order = args.getIntArray(EXTRA_ORDER)
                val anchorIndex = args.getInt(EXTRA_START_INDEX, -1)
                val anchorMediaId = args.getString(EXTRA_START_MEDIA_ID)
                if (order == null || anchorIndex < 0 || anchorMediaId == null ||
                    !shuffleCoordinator.requestExactOrder(order, anchorIndex, anchorMediaId)
                ) {
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_BAD_VALUE))
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
        }
        return super.onCustomCommand(session, controller, customCommand, args)
    }

    private fun isAllowed(controller: MediaSession.ControllerInfo): Boolean =
        controller.packageName == ownPackage ||
            controller.isTrusted ||
            controller.packageName in KNOWN_CLIENTS

    // --- Library (Android Auto, Assistant) -----------------------------------

    override fun onGetLibraryRoot(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        params: LibraryParams?,
    ): ListenableFuture<LibraryResult<MediaItem>> {
        AppLog.i(TAG, "onGetLibraryRoot: ${browser.packageName} (recente=${params?.isRecent}, sugerido=${params?.isSuggested}, offline=${params?.isOffline})")
        return Futures.immediateFuture(LibraryResult.ofItem(library.rootItem(), params))
    }

    override fun onGetItem(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        mediaId: String,
    ): ListenableFuture<LibraryResult<MediaItem>> = libraryFuture("onGetItem $mediaId") {
        val item = library.item(mediaId)
        if (item != null) LibraryResult.ofItem(item, null) else LibraryResult.ofError(SessionResult.RESULT_ERROR_BAD_VALUE)
    }

    override fun onGetChildren(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        parentId: String,
        page: Int,
        pageSize: Int,
        params: LibraryParams?,
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = libraryFuture("onGetChildren $parentId (página $page, $pageSize)") {
        val items = library.children(parentId)
        if (items != null) {
            LibraryResult.ofItemList(pageOf(items, page, pageSize), params)
        } else {
            LibraryResult.ofError(SessionResult.RESULT_ERROR_BAD_VALUE)
        }
    }

    override fun onSearch(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        query: String,
        params: LibraryParams?,
    ): ListenableFuture<LibraryResult<Void>> = libraryFuture("onSearch \"$query\"") {
        val results = searchCached(query)
        session.notifySearchResultChanged(browser, query, results.size, params)
        LibraryResult.ofVoid()
    }

    override fun onGetSearchResult(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        query: String,
        page: Int,
        pageSize: Int,
        params: LibraryParams?,
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = libraryFuture("onGetSearchResult \"$query\"") {
        LibraryResult.ofItemList(pageOf(searchCached(query), page, pageSize), params)
    }

    override fun onSetMediaItems(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
        mediaItems: MutableList<MediaItem>,
        startIndex: Int,
        startPositionMs: Long,
    ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
        // The app's own queues arrive complete (with a URL) and are left as they are.
        if (mediaItems.all { it.localConfiguration != null }) {
            return Futures.immediateFuture(MediaSession.MediaItemsWithStartPosition(mediaItems, startIndex, startPositionMs))
        }
        // From the car or the Assistant: a track id or a spoken search.
        AppLog.i(TAG, "onSetMediaItems de ${controller.packageName}: ${mediaItems.size} item(ns), ids=${mediaItems.take(3).map { it.mediaId }}, pesquisa=${mediaItems.firstOrNull()?.requestMetadata?.searchQuery}")
        return future { library.expandForPlayback(mediaItems, startIndex, startPositionMs) }
    }

    @Volatile
    private var searchCache: Pair<String, List<MediaItem>>? = null

    private suspend fun searchCached(query: String): List<MediaItem> {
        searchCache?.takeIf { it.first == query }?.let { return it.second }
        return library.search(query).also { searchCache = query to it }
    }

    private fun pageOf(items: List<MediaItem>, page: Int, pageSize: Int): ImmutableList<MediaItem> {
        val from = (page.toLong() * pageSize).coerceIn(0L, items.size.toLong()).toInt()
        val to = (from.toLong() + pageSize).coerceIn(0L, items.size.toLong()).toInt()
        return ImmutableList.copyOf(items.subList(from, to))
    }

    /** Runs [block] in the service's scope and hands its result to Media3. */
    private fun <T> future(block: suspend () -> T): ListenableFuture<T> {
        val result = SettableFuture.create<T>()
        scope.launch {
            try {
                result.set(block())
            } catch (e: CancellationException) {
                result.cancel(false)
                throw e
            } catch (e: Throwable) {
                AppLog.w(TAG, "Falhou: ${e.message}", e)
                result.setException(e)
            }
        }
        return result
    }

    /** Same, for library calls: a failure (no network, not signed in) becomes
     * an error result the car can show, not an exception. */
    private fun <T : Any> libraryFuture(what: String, block: suspend () -> LibraryResult<T>): ListenableFuture<LibraryResult<T>> {
        val result = SettableFuture.create<LibraryResult<T>>()
        scope.launch {
            val started = android.os.SystemClock.elapsedRealtime()
            try {
                val answer = block()
                val took = android.os.SystemClock.elapsedRealtime() - started
                val count = (answer.value as? List<*>)?.size
                AppLog.i(TAG, "$what -> código ${answer.resultCode}${count?.let { ", $it item(ns)" } ?: ""} em $took ms")
                result.set(answer)
            } catch (e: CancellationException) {
                AppLog.w(TAG, "$what cancelado")
                result.cancel(false)
                throw e
            } catch (e: Throwable) {
                AppLog.w(TAG, "Biblioteca falhou em $what: ${e.message}", e)
                result.set(LibraryResult.ofError(SessionResult.RESULT_ERROR_UNKNOWN))
            }
        }
        return result
    }
}
