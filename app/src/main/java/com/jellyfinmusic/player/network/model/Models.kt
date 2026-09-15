package com.jellyfinmusic.player.network.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class AuthRequest(
    @SerialName("Username") val username: String,
    @SerialName("Pw") val password: String,
)

@Serializable
data class AuthResponse(
    @SerialName("User") val user: UserDto,
    @SerialName("AccessToken") val accessToken: String,
)

@Serializable
data class UserDto(
    @SerialName("Id") val id: String,
    @SerialName("Name") val name: String,
)

@Serializable
data class PublicSystemInfo(
    @SerialName("ServerName") val serverName: String? = null,
    @SerialName("Version") val version: String? = null,
)

@Serializable
data class BaseItemDtoQueryResult(
    @SerialName("Items") val items: List<BaseItemDto> = emptyList(),
    @SerialName("TotalRecordCount") val totalRecordCount: Int = 0,
)

@Serializable
data class BaseItemDto(
    @SerialName("Id") val id: String,
    @SerialName("Name") val name: String? = null,
    @SerialName("AlbumId") val albumId: String? = null,
    @SerialName("Album") val album: String? = null,
    @SerialName("ArtistItems") val artistItems: List<NameIdPair> = emptyList(),
    @SerialName("Artists") val artists: List<String> = emptyList(),
    @SerialName("Type") val type: String? = null,
    @SerialName("IndexNumber") val indexNumber: Int? = null,
    /** Disc number, for multi-disc albums - null/1 means "no disc grouping needed". */
    @SerialName("ParentIndexNumber") val parentIndexNumber: Int? = null,
    @SerialName("ProductionYear") val productionYear: Int? = null,
    @SerialName("ImageTags") val imageTags: Map<String, String> = emptyMap(),
    @SerialName("UserData") val userData: UserDataDto? = null,
    @SerialName("MediaSources") val mediaSources: List<MediaSourceInfo> = emptyList(),
    /** Only present when fetched via Playlists/{Id}/Items - identifies this
     * specific entry within that playlist, needed to remove it (a track can
     * appear more than once in the same playlist, so the item's own Id
     * alone isn't enough to say "remove this occurrence"). */
    @SerialName("PlaylistItemId") val playlistItemId: String? = null,
) {
    val displayArtist: String
        get() = artists.firstOrNull() ?: artistItems.firstOrNull()?.name ?: ""

    val hasPrimaryImage: Boolean get() = imageTags.containsKey("Primary")

    /** Server-reported favorite flag at the time this item was fetched. The
     * ViewModel keeps a locally-updated set of ids as the source of truth
     * after toggling, since this value goes stale as soon as it's loaded. */
    val isFavoriteInitially: Boolean get() = userData?.isFavorite == true
}

/** Jellyfin's per-user metadata for an item: favorite flag, playback progress, etc.
 * Only the fields this app needs are modelled. */
@Serializable
data class UserDataDto(
    @SerialName("IsFavorite") val isFavorite: Boolean = false,
    @SerialName("Played") val played: Boolean = false,
)

/** Technical details for the "Informações da música" dialog: directory,
 * bitrate, size. Only the fields we actually show are modelled. */
@Serializable
data class MediaSourceInfo(
    @SerialName("Path") val path: String? = null,
    @SerialName("Container") val container: String? = null,
    @SerialName("Size") val size: Long? = null,
    @SerialName("Bitrate") val bitrate: Int? = null,
)

@Serializable
data class CreatePlaylistRequest(
    @SerialName("Name") val name: String,
    @SerialName("Ids") val ids: List<String>,
    @SerialName("UserId") val userId: String,
    @SerialName("MediaType") val mediaType: String = "Audio",
)

/** Bodies for the three playback-reporting endpoints (POST
 * Sessions/Playing, /Progress, /Stopped) - without these, the Jellyfin
 * server never learns that anything was played at all, which is why
 * neither "Continua a ouvir" (needs partial-playback records) nor
 * "Tocadas recentemente" (needs DatePlayed to actually update) worked
 * correctly before this was added. PositionTicks is Jellyfin's own unit:
 * 1 tick = 10,000 ticks per millisecond (i.e. multiply ms by 10,000). */
@Serializable
data class PlaybackStartInfo(
    @SerialName("ItemId") val itemId: String,
    @SerialName("PositionTicks") val positionTicks: Long = 0L,
    @SerialName("PlayMethod") val playMethod: String = "DirectPlay",
    @SerialName("IsPaused") val isPaused: Boolean = false,
    @SerialName("CanSeek") val canSeek: Boolean = true,
)

@Serializable
data class PlaybackProgressInfo(
    @SerialName("ItemId") val itemId: String,
    @SerialName("PositionTicks") val positionTicks: Long,
    @SerialName("PlayMethod") val playMethod: String = "DirectPlay",
    @SerialName("IsPaused") val isPaused: Boolean = false,
    @SerialName("CanSeek") val canSeek: Boolean = true,
)

@Serializable
data class PlaybackStopInfo(
    @SerialName("ItemId") val itemId: String,
    @SerialName("PositionTicks") val positionTicks: Long,
)

@Serializable
data class CreatePlaylistResponse(
    @SerialName("Id") val id: String,
)

@Serializable
data class NameIdPair(
    @SerialName("Name") val name: String? = null,
    @SerialName("Id") val id: String? = null,
)
