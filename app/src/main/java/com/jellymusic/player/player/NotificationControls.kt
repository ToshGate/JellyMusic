package com.jellymusic.player.player

import android.os.Bundle
import androidx.media3.common.Player
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import com.google.common.collect.ImmutableList
import com.jellymusic.player.R
import com.jellymusic.player.data.JellyfinRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The two extra buttons of the playback notification / lock screen / media
 * output panel: shuffle (left) and favourite heart (right) around the usual
 * previous / play-pause / next. Both show their state (shuffle on or dimmed;
 * heart filled or outline) and are kept in step with what happens in the app.
 *
 * Not for podcast episodes: they have neither shuffle nor a heart, so the layout is empty.
 *
 * The favourite state of a track is read from the server when it starts
 * (once per track and session) and changed through the same
 * [JellyfinRepository.setFavorite] the app uses, so the app's hearts follow.
 */
class NotificationControls(
    private val player: Player,
    private val repository: JellyfinRepository,
    private val scope: CoroutineScope,
) : Player.Listener {

    private var session: MediaSession? = null
    private val favorites = HashMap<String, Boolean>()

    val shuffleCommand = SessionCommand(ACTION_TOGGLE_SHUFFLE, Bundle.EMPTY)
    val favoriteCommand = SessionCommand(ACTION_TOGGLE_FAVORITE, Bundle.EMPTY)

    fun attach(session: MediaSession) {
        this.session = session
        player.addListener(this)
        scope.launch {
            repository.favoriteChanges.collect { (id, favorite) ->
                favorites[id] = favorite
                refresh()
            }
        }
        refresh()
    }

    fun release() {
        player.removeListener(this)
        session = null
    }

    /** Handles a tap on one of the two buttons; false if [action] is not theirs. */
    fun handle(action: String): Boolean {
        when (action) {
            ACTION_TOGGLE_SHUFFLE -> player.shuffleModeEnabled = !player.shuffleModeEnabled
            ACTION_TOGGLE_FAVORITE -> toggleFavorite()
            else -> return false
        }
        return true
    }

    private fun toggleFavorite() {
        val id = player.currentMediaItem?.mediaId?.takeIf { it.isNotEmpty() } ?: return
        val newValue = favorites[id] != true
        favorites[id] = newValue
        refresh()
        scope.launch {
            // On failure (offline, server down) go back to what it was.
            runCatching { repository.setFavorite(id, newValue) }.onFailure {
                favorites[id] = !newValue
                refresh()
            }
        }
    }

    override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = refresh()

    override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
        refresh()
        val id = mediaItem?.mediaId?.takeIf { it.isNotEmpty() } ?: return
        if (id in favorites || repository.isKnownEpisode(id)) return
        scope.launch {
            // Unknown (offline track, no answer): stays an outline heart.
            val favorite = runCatching { repository.getItemDetails(id)?.isFavoriteInitially }.getOrNull() ?: return@launch
            if (player.currentMediaItem?.mediaId == id || id !in favorites) {
                favorites[id] = favorite
                refresh()
            }
        }
    }

    private fun refresh() {
        val session = session ?: return
        val id = player.currentMediaItem?.mediaId
        if (id != null && repository.isKnownEpisode(id)) {
            session.setCustomLayout(ImmutableList.of())
            return
        }
        val favorite = id != null && favorites[id] == true
        val shuffle = CommandButton.Builder()
            .setDisplayName("Aleatório")
            .setIconResId(if (player.shuffleModeEnabled) R.drawable.ic_notif_shuffle_on else R.drawable.ic_notif_shuffle_off)
            .setSessionCommand(shuffleCommand)
            .build()
        val heart = CommandButton.Builder()
            .setDisplayName(if (favorite) "Remover dos favoritos" else "Adicionar aos favoritos")
            .setIconResId(if (favorite) R.drawable.ic_notif_heart_filled else R.drawable.ic_notif_heart)
            .setSessionCommand(favoriteCommand)
            .build()
        session.setCustomLayout(ImmutableList.of(shuffle, heart))
    }

    companion object {
        const val ACTION_TOGGLE_SHUFFLE = "com.jellymusic.player.TOGGLE_SHUFFLE"
        const val ACTION_TOGGLE_FAVORITE = "com.jellymusic.player.TOGGLE_FAVORITE"
    }
}
