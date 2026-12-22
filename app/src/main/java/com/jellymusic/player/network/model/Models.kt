package com.jellymusic.player.network.model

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
    /** Length the server has stored for this track (1 tick = 100 ns). */
    @SerialName("RunTimeTicks") val runTimeTicks: Long? = null,
    // Podcasts (Jellyfin "Séries" libraries): a show is a Series, an episode
    // an Episode that belongs to it. CollectionType is only set on the
    // libraries (views) themselves.
    @SerialName("SeriesName") val seriesName: String? = null,
    @SerialName("SeriesId") val seriesId: String? = null,
    @SerialName("ChildCount") val childCount: Int? = null,
    @SerialName("RecursiveItemCount") val recursiveItemCount: Int? = null,
    @SerialName("MediaType") val mediaType: String? = null,
    @SerialName("CollectionType") val collectionType: String? = null,
) {
    val displayArtist: String
        get() = artists.firstOrNull() ?: artistItems.firstOrNull()?.name ?: seriesName ?: ""

    /** Podcast episode (or any non-music video item played as one). */
    val isEpisode: Boolean get() = type == "Episode"

    /** Episodes in a show: what the server counts below it. */
    val episodeCount: Int get() = recursiveItemCount ?: childCount ?: 0

    /** True when the file has a picture track (not just cover art), i.e. it is
     * a video episode and not an audio one. Unknown streams count as video
     * for a Video media type. */
    val hasVideo: Boolean
        get() {
            val streams = mediaSources.firstOrNull()?.mediaStreams.orEmpty()
            if (streams.isEmpty()) return mediaType == "Video"
            return streams.any { it.type == "Video" && it.codec?.lowercase() !in COVER_CODECS }
        }

    /** How far through an episode the person got, 0..1 (0 when unknown). */
    val playedFraction: Float
        get() {
            val total = runTimeTicks ?: return 0f
            val position = userData?.playbackPositionTicks ?: return 0f
            return if (total <= 0L) 0f else (position.toFloat() / total).coerceIn(0f, 1f)
        }

    val hasPrimaryImage: Boolean get() = imageTags.containsKey("Primary")

    /** Server-reported favorite flag at the time this item was fetched. The
     * ViewModel keeps a locally-updated set of ids as the source of truth
     * after toggling, since this value goes stale as soon as it's loaded. */
    val isFavoriteInitially: Boolean get() = userData?.isFavorite == true

    private companion object {
        val COVER_CODECS = setOf("mjpeg", "png", "bmp", "gif", "jpeg", "jpg")
    }
}

/** Jellyfin's per-user metadata for an item: favorite flag, playback progress, etc.
 * Only the fields this app needs are modelled. */
@Serializable
data class UserDataDto(
    @SerialName("IsFavorite") val isFavorite: Boolean = false,
    @SerialName("Played") val played: Boolean = false,
    @SerialName("PlaybackPositionTicks") val playbackPositionTicks: Long? = null,
)

/** Technical details for the "Informações da música" dialog: directory,
 * bitrate, size. Only the fields we actually show are modelled. */
@Serializable
data class MediaSourceInfo(
    @SerialName("Path") val path: String? = null,
    @SerialName("Container") val container: String? = null,
    @SerialName("Size") val size: Long? = null,
    @SerialName("Bitrate") val bitrate: Int? = null,
    /** Length the server has stored for this file (1 tick = 100 ns). */
    @SerialName("RunTimeTicks") val runTimeTicks: Long? = null,
    /** Only filled in by PlaybackInfo responses: */
    @SerialName("Id") val id: String? = null,
    /** Relative URL of the transcoded stream; null means the file is played as is. */
    @SerialName("TranscodingUrl") val transcodingUrl: String? = null,
    /** "hls" or "http" when [transcodingUrl] is set. */
    @SerialName("TranscodingSubProtocol") val transcodingSubProtocol: String? = null,
    @SerialName("MediaStreams") val mediaStreams: List<MediaStreamInfo> = emptyList(),
)

@Serializable
data class MediaStreamInfo(
    @SerialName("Type") val type: String? = null,
    @SerialName("Codec") val codec: String? = null,
)

/** Body of POST Items/{id}/PlaybackInfo. Deliberately without default values,
 * so every field is always sent (the serializer skips properties that equal
 * their default, and the server's own defaults differ from ours). */
@Serializable
data class PlaybackInfoRequest(
    @SerialName("UserId") val userId: String,
    @SerialName("MaxStreamingBitrate") val maxStreamingBitrate: Int,
    @SerialName("EnableDirectPlay") val enableDirectPlay: Boolean,
    @SerialName("EnableDirectStream") val enableDirectStream: Boolean,
    @SerialName("EnableTranscoding") val enableTranscoding: Boolean,
    @SerialName("DeviceProfile") val deviceProfile: DeviceProfileDto,
)

@Serializable
data class DeviceProfileDto(
    @SerialName("Name") val name: String,
    @SerialName("MaxStreamingBitrate") val maxStreamingBitrate: Int,
    @SerialName("MaxStaticBitrate") val maxStaticBitrate: Int,
    @SerialName("MusicStreamingTranscodingBitrate") val musicStreamingTranscodingBitrate: Int,
    @SerialName("MaxStaticMusicBitrate") val maxStaticMusicBitrate: Int,
    @SerialName("DirectPlayProfiles") val directPlayProfiles: List<DirectPlayProfileDto>,
    @SerialName("TranscodingProfiles") val transcodingProfiles: List<TranscodingProfileDto>,
)

@Serializable
data class DirectPlayProfileDto(
    @SerialName("Container") val container: String,
    @SerialName("Type") val type: String,
    @SerialName("AudioCodec") val audioCodec: String? = null,
    @SerialName("VideoCodec") val videoCodec: String? = null,
)

@Serializable
data class TranscodingProfileDto(
    @SerialName("Container") val container: String,
    @SerialName("Type") val type: String,
    @SerialName("AudioCodec") val audioCodec: String,
    @SerialName("Protocol") val protocol: String,
    @SerialName("Context") val context: String,
    @SerialName("MaxAudioChannels") val maxAudioChannels: String,
    @SerialName("MinSegments") val minSegments: Int,
    @SerialName("VideoCodec") val videoCodec: String? = null,
)

@Serializable
data class PlaybackInfoResponse(
    @SerialName("MediaSources") val mediaSources: List<MediaSourceInfo> = emptyList(),
    @SerialName("PlaySessionId") val playSessionId: String? = null,
    @SerialName("ErrorCode") val errorCode: String? = null,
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
    /** Ties the report to the transcoding job the server started for this
     * stream: progress reports keep it alive, "stopped" ends it. */
    @SerialName("PlaySessionId") val playSessionId: String? = null,
)

@Serializable
data class PlaybackProgressInfo(
    @SerialName("ItemId") val itemId: String,
    @SerialName("PositionTicks") val positionTicks: Long,
    @SerialName("PlayMethod") val playMethod: String = "DirectPlay",
    @SerialName("IsPaused") val isPaused: Boolean = false,
    @SerialName("CanSeek") val canSeek: Boolean = true,
    @SerialName("PlaySessionId") val playSessionId: String? = null,
)

@Serializable
data class PlaybackStopInfo(
    @SerialName("ItemId") val itemId: String,
    @SerialName("PositionTicks") val positionTicks: Long,
    @SerialName("PlaySessionId") val playSessionId: String? = null,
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
