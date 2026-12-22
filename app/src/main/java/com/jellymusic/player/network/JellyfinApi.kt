package com.jellymusic.player.network

import com.jellymusic.player.network.model.AuthRequest
import com.jellymusic.player.network.model.AuthResponse
import com.jellymusic.player.network.model.BaseItemDto
import com.jellymusic.player.network.model.BaseItemDtoQueryResult
import com.jellymusic.player.network.model.CreatePlaylistRequest
import com.jellymusic.player.network.model.CreatePlaylistResponse
import com.jellymusic.player.network.model.PlaybackInfoRequest
import com.jellymusic.player.network.model.PlaybackInfoResponse
import com.jellymusic.player.network.model.PlaybackProgressInfo
import com.jellymusic.player.network.model.PlaybackStartInfo
import com.jellymusic.player.network.model.PlaybackStopInfo
import com.jellymusic.player.network.model.PublicSystemInfo
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/** Minimal Jellyfin REST surface needed for a music-only client. */
interface JellyfinApi {

    @GET("System/Info/Public")
    suspend fun getPublicSystemInfo(): Response<PublicSystemInfo>

    @POST("Users/AuthenticateByName")
    suspend fun authenticateByName(
        @Header("Authorization") authHeader: String,
        @Body body: AuthRequest,
    ): Response<AuthResponse>

    /** Without these three, the server never learns that anything was
     * played - "Continua a ouvir" (needs partial-playback records) and
     * "Tocadas recentemente" (needs DatePlayed to update) both silently
     * depend on this being called correctly through a track's lifecycle:
     * start once, progress periodically while playing, stopped once at
     * the end (or on pause/skip/app close). All three tolerate failure
     * gracefully server-side (respond 204 regardless), so no response
     * body to model. */
    /** Asks the server how it would play this item for the given device
     * profile and bitrate ceiling: as is (no TranscodingUrl) or transcoded
     * (TranscodingUrl, usually HLS). Nothing is transcoded by this call. */
    @POST("Items/{itemId}/PlaybackInfo")
    suspend fun getPlaybackInfo(
        @Path("itemId") itemId: String,
        @Query("UserId") userId: String,
        @Body body: PlaybackInfoRequest,
    ): Response<PlaybackInfoResponse>

    @POST("Sessions/Playing")
    suspend fun reportPlaybackStart(@Body body: PlaybackStartInfo): Response<Unit>

    @POST("Sessions/Playing/Progress")
    suspend fun reportPlaybackProgress(@Body body: PlaybackProgressInfo): Response<Unit>

    @POST("Sessions/Playing/Stopped")
    suspend fun reportPlaybackStopped(@Body body: PlaybackStopInfo): Response<Unit>

    /** The user's libraries (views); each has a CollectionType such as
     * "music" or "tvshows". */
    @GET("Users/{userId}/Views")
    suspend fun getViews(@Path("userId") userId: String): Response<BaseItemDtoQueryResult>

    /** Asks the server to look for new and changed files in a library (or any item),
     * like "Scan library" in its dashboard. Needs an administrator account; answers 204. */
    @POST("Items/{itemId}/Refresh")
    suspend fun refreshItem(
        @Path("itemId") itemId: String,
        @Query("Recursive") recursive: Boolean = true,
        @Query("MetadataRefreshMode") metadataRefreshMode: String = "Default",
        @Query("ImageRefreshMode") imageRefreshMode: String = "Default",
        @Query("ReplaceAllMetadata") replaceAllMetadata: Boolean = false,
        @Query("ReplaceAllImages") replaceAllImages: Boolean = false,
    ): Response<Unit>

    /** Generic item query: recently played, albums, artists, tracks, etc. */
    @GET("Users/{userId}/Items")
    suspend fun getItems(
        @Path("userId") userId: String,
        @Query("ParentId") parentId: String? = null,
        @Query("ArtistIds") artistIds: String? = null,
        @Query("AlbumArtistIds") albumArtistIds: String? = null,
        @Query("IncludeItemTypes") includeItemTypes: String? = null,
        @Query("Recursive") recursive: Boolean = true,
        @Query("SortBy") sortBy: String? = null,
        @Query("SortOrder") sortOrder: String? = null,
        @Query("Limit") limit: Int? = null,
        @Query("SearchTerm") searchTerm: String? = null,
        @Query("Filters") filters: String? = null,
        @Query("Genres") genres: String? = null,
        @Query("AlbumIds") albumIds: String? = null,
        @Query("Ids") ids: String? = null,
        @Query("Fields") fields: String? = "UserData",
    ): Response<BaseItemDtoQueryResult>

    /** Jellyfin's dedicated artists endpoint - deliberately NOT the generic
     * /Items?IncludeItemTypes=MusicArtist query, which can miss artists
     * that only exist as metadata references on albums/tracks (no
     * standalone artist folder of their own). Confirmed by testing: a
     * server with two MusicArtist entries for the same real artist (one
     * from a sanitized folder name, one from the actual file tags) only
     * returned the folder-derived one via /Items - this endpoint returns
     * both. */
    @GET("Artists")
    suspend fun getArtistsEndpoint(
        @Query("userId") userId: String,
        @Query("ParentId") parentId: String? = null,
        @Query("Recursive") recursive: Boolean = true,
        @Query("SortBy") sortBy: String? = null,
        @Query("Limit") limit: Int? = null,
        @Query("Fields") fields: String? = "UserData",
    ): Response<BaseItemDtoQueryResult>

    @GET("Users/{userId}/Items/Resume")
    suspend fun getResumeItems(
        @Path("userId") userId: String,
        @Query("Limit") limit: Int = 12,
        @Query("IncludeItemTypes") includeItemTypes: String = "Audio",
        @Query("Fields") fields: String? = "UserData",
    ): Response<BaseItemDtoQueryResult>

    /** Marks an item as favorite for the current user. The flag is stored
     * server-side against the user account, not on the device. */
    @POST("Users/{userId}/FavoriteItems/{itemId}")
    suspend fun addFavorite(
        @Path("userId") userId: String,
        @Path("itemId") itemId: String,
    ): Response<Unit>

    /** Marks an item as not watched (Jellyfin also resets its resume position and play count). */
    @DELETE("Users/{userId}/PlayedItems/{itemId}")
    suspend fun markUnplayed(
        @Path("userId") userId: String,
        @Path("itemId") itemId: String,
    ): Response<Unit>

    @DELETE("Users/{userId}/FavoriteItems/{itemId}")
    suspend fun removeFavorite(
        @Path("userId") userId: String,
        @Path("itemId") itemId: String,
    ): Response<Unit>

    /** Full detail for a single item, including MediaSources (path, bitrate,
     * size) - used for the "Informações da música" dialog. */
    @GET("Users/{userId}/Items/{itemId}")
    suspend fun getItemDetails(
        @Path("userId") userId: String,
        @Path("itemId") itemId: String,
        @Query("Fields") fields: String = "MediaSources",
    ): Response<BaseItemDto>

    /** Dedicated endpoint for music genre listing. The generic Items query
     * with IncludeItemTypes=MusicGenre silently returns nothing unless a
     * music-library ParentId is also supplied (confirmed against a Jellyfin
     * maintainer's explanation) - this endpoint sidesteps that entirely. */
    @GET("MusicGenres")
    suspend fun getMusicGenres(
        @Query("userId") userId: String,
        @Query("SortBy") sortBy: String = "SortName",
        @Query("Recursive") recursive: Boolean = true,
    ): Response<BaseItemDtoQueryResult>

    @POST("Playlists")
    suspend fun createPlaylist(
        @Body body: CreatePlaylistRequest,
    ): Response<CreatePlaylistResponse>

    @POST("Playlists/{playlistId}/Items")
    suspend fun addToPlaylist(
        @Path("playlistId") playlistId: String,
        @Query("ids") itemIds: String,
        @Query("userId") userId: String,
    ): Response<Unit>

    /** Tracks inside a playlist, via the dedicated endpoint - unlike the
     * generic Items?ParentId= query used for a normal album, this includes
     * each entry's PlaylistItemId, needed to remove a specific track. */
    @GET("Playlists/{playlistId}/Items")
    suspend fun getPlaylistItems(
        @Path("playlistId") playlistId: String,
        @Query("userId") userId: String,
        @Query("Fields") fields: String? = null,
    ): Response<BaseItemDtoQueryResult>

    @DELETE("Playlists/{playlistId}/Items")
    suspend fun removeFromPlaylist(
        @Path("playlistId") playlistId: String,
        @Query("entryIds") entryIds: String,
    ): Response<Unit>

    /** Deleting a playlist uses the same generic item-delete endpoint as any
     * other library item - Jellyfin has no separate "delete playlist" call. */
    @DELETE("Items/{itemId}")
    suspend fun deleteItem(
        @Path("itemId") itemId: String,
    ): Response<Unit>
}
