package com.jellymusic.player.player

import androidx.media3.common.MediaItem
import androidx.media3.session.MediaController

/**
 * Sets [items] as the playback queue, starting at [startIndex], without
 * ever sending more than [batchSize] items in a single call (a single huge
 * call risks a TransactionTooLargeException across the session IPC - see
 * PlayerController.QUEUE_BATCH_SIZE for the reasoning).
 *
 * The batch that *contains* the start position is sent first, as the
 * initial queue, so [startIndex] is always valid within what's being set -
 * the previous version always sent the *first* batch with the full list's
 * startIndex, which made Media3 throw an IllegalSeekPositionException (a
 * crash) for any start position past the first batch, e.g. tapping the
 * 120th track of a long playlist. Everything before that batch is then
 * inserted in front of it, in order, and everything after it appended -
 * the final queue is exactly [items], in order, with playback already
 * running from the right track throughout.
 */
fun MediaController.setQueueInBatches(
    items: List<MediaItem>,
    startIndex: Int,
    startPositionMs: Long,
    batchSize: Int,
) {
    if (items.isEmpty()) return
    val batches = items.chunked(batchSize)
    val safeStart = startIndex.coerceIn(0, items.lastIndex)
    val startBatch = safeStart / batchSize

    setMediaItems(batches[startBatch], safeStart - startBatch * batchSize, startPositionMs)
    for (k in 0 until startBatch) addMediaItems(k * batchSize, batches[k])
    for (k in startBatch + 1..batches.lastIndex) addMediaItems(batches[k])
}
