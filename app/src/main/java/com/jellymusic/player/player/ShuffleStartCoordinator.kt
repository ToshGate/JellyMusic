package com.jellymusic.player.player

import com.jellymusic.player.util.AppLog
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder
import kotlin.random.Random

private const val TAG = "JellyfinShuffle"

/**
 * Keeps ExoPlayer's shuffle order sensible, in three situations where its
 * own default is not:
 *
 * 1. **A queue started at a chosen track** ([requestStartFirst]). ExoPlayer's
 *    shuffle order is a random permutation of every index, independent of
 *    which index `setMediaItems(items, startIndex, ...)` was told to start
 *    at, so the started track can land anywhere in it, and everything
 *    before it there is never reached by normal forward playback. The
 *    controller (UI side) asks for the fix through a session command, but
 *    that command can reach the service *before* the queue has been applied
 *    to the player (verified against the real Media3 1.5.1: the player still
 *    had 0 items when the command ran, and the same happens on a real
 *    device), so this remembers what was asked for and applies it as soon as
 *    the player's queue actually matches (same number of tracks, same track
 *    at the start position) - whichever of the two arrives first. It also
 *    re-applies if the queue is then replaced by an identical one (replaying
 *    the same album from the same track), which would otherwise reset the
 *    order to a random one again.
 *
 * 2. **Tracks appended afterwards** ([keepAppendedAfterCurrent]). Several
 *    "play X" actions start a first batch and then append the rest (an
 *    artist's other albums, favorited albums...). ExoPlayer inserts each
 *    appended track at a random position of the existing order - including
 *    *before* the track that's playing - which pushes the started track out
 *    of first place and leaves those tracks unreachable. Appended tracks that
 *    land before the current one are moved to a random spot after it
 *    instead; everything already in the order keeps its relative position.
 *
 * 3. **Restoring a saved order** ([requestExactOrder]). The shuffle order is
 *    not something ExoPlayer persists, so after the app (and this service)
 *    were killed it was re-randomised on restore and the queue no longer
 *    matched what had been on screen. The saved order is applied once the
 *    restored queue is in place.
 */
class ShuffleStartCoordinator(private val player: ExoPlayer) : Player.Listener {

    private class Request(
        val anchorIndex: Int,
        val totalCount: Int,
        val anchorMediaId: String,
        /** null = "anchor first, everything else shuffled"; otherwise the exact order. */
        val exactOrder: IntArray?,
        val expiresAtMs: Long,
    )

    private var request: Request? = null

    /** Media ids of the queue as of the previous timeline change, to tell a
     * plain append (same tracks, more at the end) from a replacement. */
    private var knownIds: List<String> = emptyList()

    init {
        player.addListener(this)
        knownIds = currentIds()
    }

    /** Must be called on the player's application thread (the session
     * callback already is). */
    fun requestStartFirst(startIndex: Int, totalCount: Int, startMediaId: String) {
        request = Request(startIndex, totalCount, startMediaId, null, expiry())
        AppLog.d(TAG, "requested: startIndex=$startIndex total=$totalCount id=$startMediaId (player currently has ${player.mediaItemCount} items)")
        applyIfReady()
    }

    /** Applies exactly [order] (indices in play order) once the queue has
     * [order].size tracks with [anchorMediaId] at [anchorIndex]. Returns
     * false, without doing anything, if [order] isn't a valid permutation. */
    fun requestExactOrder(order: IntArray, anchorIndex: Int, anchorMediaId: String): Boolean {
        if (!isPermutation(order)) {
            AppLog.w(TAG, "exact order rejected: not a permutation of 0..${order.size - 1}")
            return false
        }
        request = Request(anchorIndex, order.size, anchorMediaId, order.copyOf(), expiry())
        AppLog.d(TAG, "requested exact order: total=${order.size} anchorIndex=$anchorIndex (player currently has ${player.mediaItemCount} items)")
        applyIfReady()
        return true
    }

    override fun onTimelineChanged(timeline: Timeline, reason: Int) {
        applyIfReady()
        keepAppendedAfterCurrent()
    }

    fun release() {
        player.removeListener(this)
        request = null
    }

    private fun expiry() = System.currentTimeMillis() + REQUEST_LIFETIME_MS

    private fun applyIfReady() {
        val r = request ?: return
        if (System.currentTimeMillis() > r.expiresAtMs) {
            request = null
            return
        }
        val count = player.mediaItemCount
        // Not the queue that was asked about (yet) - e.g. the old queue is
        // still in place, or more chunks of a large queue are still being
        // added. Wait for a later timeline change.
        if (count != r.totalCount || r.anchorIndex !in 0 until count) return
        if (player.getMediaItemAt(r.anchorIndex).mediaId != r.anchorMediaId) return

        val wanted: IntArray
        if (r.exactOrder != null) {
            // Already right - also what stops this from looping, since
            // applying the order itself triggers another timeline change.
            if (currentShuffleOrder() == r.exactOrder.asList()) return
            wanted = r.exactOrder
        } else {
            if (player.currentTimeline.getFirstWindowIndex(/* shuffleModeEnabled= */ true) == r.anchorIndex) return
            val rest = (0 until count).filter { it != r.anchorIndex }.shuffled()
            wanted = IntArray(count)
            wanted[0] = r.anchorIndex
            rest.forEachIndexed { i, index -> wanted[i + 1] = index }
        }
        player.setShuffleOrder(ShuffleOrder.DefaultShuffleOrder(wanted, System.nanoTime()))
        AppLog.d(TAG, "applied: anchorIndex=${r.anchorIndex} of $count (${if (r.exactOrder != null) "saved order restored" else "now first in shuffle order"})")
    }

    private fun keepAppendedAfterCurrent() {
        val ids = currentIds()
        val previous = knownIds
        knownIds = ids
        if (!player.shuffleModeEnabled) return
        if (previous.isEmpty() || ids.size <= previous.size) return
        // Only a plain append: the same tracks as before, with more at the
        // end. A replaced queue (or anything else) is not this class's job.
        if (ids.subList(0, previous.size) != previous) return

        val order = currentShuffleOrder()
        val currentPos = order.indexOf(player.currentMediaItemIndex)
        if (currentPos <= 0) return
        val firstAppended = previous.size
        val behind = order.subList(0, currentPos)
        val misplaced = behind.filter { it >= firstAppended }
        if (misplaced.isEmpty()) return

        val kept = behind.filter { it < firstAppended }
        val upcoming = order.subList(currentPos + 1, order.size).toMutableList()
        for (index in misplaced.shuffled()) upcoming.add(Random.nextInt(upcoming.size + 1), index)
        val newOrder = kept + order[currentPos] + upcoming
        player.setShuffleOrder(ShuffleOrder.DefaultShuffleOrder(newOrder.toIntArray(), System.nanoTime()))
        AppLog.d(TAG, "appended: moved ${misplaced.size} of ${ids.size - previous.size} new tracks from before the current one to after it")
    }

    /** Swaps the item at [index] and puts the shuffle order back as it was.
     * ExoPlayer treats a replacement as "remove + add", and a newly added
     * item gets a random place in the shuffle order - without this, the play
     * order would be scrambled every time a track's URL is swapped. */
    fun replaceItemKeepingOrder(index: Int, newItem: MediaItem) {
        val shuffled = player.shuffleModeEnabled
        val order = if (shuffled) currentShuffleOrder().toIntArray() else IntArray(0)
        player.replaceMediaItem(index, newItem)
        if (shuffled && order.size == player.mediaItemCount && isPermutation(order)) {
            player.setShuffleOrder(ShuffleOrder.DefaultShuffleOrder(order, System.nanoTime()))
        }
    }

    private fun currentIds(): List<String> = List(player.mediaItemCount) { player.getMediaItemAt(it).mediaId }

    /** Indices in the order they'll be played with shuffle on - the same walk
     * PlayerController uses to build what the queue screen shows. */
    private fun currentShuffleOrder(): List<Int> {
        val timeline = player.currentTimeline
        val order = ArrayList<Int>(timeline.windowCount)
        var index = timeline.getFirstWindowIndex(/* shuffleModeEnabled= */ true)
        while (index != C.INDEX_UNSET && order.size < timeline.windowCount) {
            order.add(index)
            index = timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, /* shuffleModeEnabled= */ true)
        }
        return order
    }

    private fun isPermutation(order: IntArray): Boolean {
        if (order.isEmpty()) return false
        val seen = BooleanArray(order.size)
        for (value in order) {
            if (value !in order.indices || seen[value]) return false
            seen[value] = true
        }
        return true
    }

    private companion object {
        /** Long enough for every chunk of even a very large queue to be
         * added, short enough that a request that can never match (the
         * person started something else meanwhile) doesn't linger. */
        const val REQUEST_LIFETIME_MS = 10_000L
    }
}
