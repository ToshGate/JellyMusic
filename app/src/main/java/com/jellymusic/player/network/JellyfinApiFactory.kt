package com.jellymusic.player.network

import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import com.jellymusic.player.BuildConfig
import com.jellymusic.player.data.SessionManager
import kotlinx.serialization.json.Json
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import com.jellymusic.player.network.model.DeviceProfileDto
import com.jellymusic.player.network.model.DirectPlayProfileDto
import com.jellymusic.player.network.model.PlaybackInfoRequest
import com.jellymusic.player.network.model.TranscodingProfileDto
import retrofit2.Retrofit
import java.util.concurrent.TimeUnit

/**
 * Builds a Retrofit/OkHttp client for a given Jellyfin server.
 *
 * Security & performance:
 *  - Only "https://" base URLs are accepted; anything else is rejected before
 *    a single byte is sent (belt-and-braces with the network security config,
 *    which also blocks cleartext at the OS level).
 *  - TLS session resumption + an HTTP/2-capable [ConnectionPool] with a long
 *    keep-alive are used so that once a device is authenticated, subsequent
 *    requests (browsing, streaming) reuse the existing TLS handshake instead
 *    of renegotiating a new one every time - this is what keeps the "fast
 *    connection" requirement true after the first request.
 *  - Aggressive but sane timeouts fail fast on unreachable servers instead of
 *    hanging the UI.
 */
class JellyfinApiFactory(private val sessionManager: SessionManager) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val sharedConnectionPool = ConnectionPool(
        maxIdleConnections = 5,
        keepAliveDuration = 5,
        timeUnit = TimeUnit.MINUTES,
    )

    fun normalizeServerUrl(raw: String): String? {
        var url = raw.trim()
        if (url.isEmpty()) return null
        if (!url.startsWith("https://", ignoreCase = true)) {
            // Refuse anything that isn't explicitly HTTPS. We do not silently
            // upgrade http:// -> https:// because that would hide a
            // misconfigured server from the user.
            if (url.startsWith("http://", ignoreCase = true)) return null
            url = "https://$url"
        }
        if (url.endsWith("/")) url = url.dropLast(1)
        return url
    }

    fun buildClient(authTokenProvider: (() -> String?)? = null): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectionPool(sharedConnectionPool)
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .protocols(listOf(okhttp3.Protocol.HTTP_2, okhttp3.Protocol.HTTP_1_1))
            .addInterceptor { chain ->
                var request = chain.request()
                // Hard stop: never let a request leave the app unless it's TLS.
                check(request.url.isHttps) { "Refusing non-HTTPS request to ${request.url}" }
                val deviceId = sessionManager.deviceId
                val token = authTokenProvider?.invoke()
                val mediaBrowserAuth = buildString {
                    append("MediaBrowser Client=\"JellyMusic\", Device=\"Android\", ")
                    append("DeviceId=\"$deviceId\", Version=\"${BuildConfig.VERSION_NAME}\"")
                    if (token != null) append(", Token=\"$token\"")
                }
                // Standard Authorization header, not X-Emby-Authorization -
                // Jellyfin 12.0 stopped accepting the legacy X-Emby-*
                // headers entirely (see jellyfin/jellyfin#15559 and the
                // 12.0 release notes). This has been the documented,
                // forward-compatible way to authenticate for a while, so
                // this also keeps working against older servers. No
                // separate X-Emby-Token header either - the token is
                // already embedded in this same Authorization value, that
                // second header was always redundant for any server that
                // reads the MediaBrowser-scheme Authorization header
                // correctly.
                request = request.newBuilder()
                    .header("Authorization", mediaBrowserAuth)
                    .build()
                chain.proceed(request)
            }

        if (BuildConfig.DEBUG) {
            builder.addInterceptor(
                HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC },
            )
        }
        return builder.build()
    }

    fun buildApi(serverUrl: String, authTokenProvider: (() -> String?)? = null): JellyfinApi {
        val base = normalizeServerUrl(serverUrl) ?: error("Invalid HTTPS server URL")
        val contentType = "application/json".toMediaType()
        val retrofit = Retrofit.Builder()
            .baseUrl("$base/")
            .client(buildClient(authTokenProvider))
            .addConverterFactory(json.asConverterFactory(contentType))
            .build()
        return retrofit.create(JellyfinApi::class.java)
    }

    /** Builds an authenticated, direct-stream URL for an audio item.
     *
     * [maxBitrateBps] only sets a ceiling the server is asked to respect; it
     * never causes the *device* to transcode anything. The Jellyfin server
     * itself always decides between Direct Play (original file, unmodified)
     * and Transcoding (server re-encodes) based on this ceiling and the
     * client's declared supported codecs/containers.
     */
    fun buildStreamUrl(
        serverUrl: String,
        userId: String,
        itemId: String,
        token: String,
        maxBitrateBps: Int? = null,
    ): String {
        val base = normalizeServerUrl(serverUrl) ?: return ""
        val bitrateParam = "&MaxStreamingBitrate=${maxBitrateBps ?: 140_000_000}"
        return "$base/Audio/$itemId/universal?UserId=$userId&DeviceId=${sessionManager.deviceId}" +
            bitrateParam +
            "&Container=opus,ogg,mp3,aac,m4a,flac,wav" +
            "&TranscodingContainer=ts&TranscodingProtocol=hls&AudioCodec=aac" +
            "&ApiKey=$token"
    }

    /** Audio of a video episode: the server's universal audio endpoint with no
     * container list a video file could match, so it always answers with an
     * audio-only HLS transcode (the picture is never sent) - what ExoPlayer
     * seeks in and shows the length of. */
    fun buildEpisodeAudioUrl(
        serverUrl: String,
        userId: String,
        itemId: String,
        token: String,
        maxBitrateBps: Int? = null,
        deviceId: String = sessionManager.deviceId,
    ): String {
        val base = normalizeServerUrl(serverUrl) ?: return ""
        val bitrate = maxBitrateBps ?: 140_000_000
        // The HLS playlist itself (main.m3u8), not "universal": that one answers with a
        // master playlist that only points at this one, which is a round trip (~0.7 s on
        // the test server) before playback can start.
        return "$base/Audio/$itemId/main.m3u8?UserId=$userId&DeviceId=$deviceId" +
            "&MaxStreamingBitrate=$bitrate" +
            "&Container=opus,ogg,mp3,aac,flac,wav" +
            "&TranscodingContainer=ts&TranscodingProtocol=hls&AudioCodec=aac" +
            "&SegmentContainer=ts" +
            "&ApiKey=$token"
    }

    /** The PlaybackInfo request for one track at the chosen quality: what this
     * device can play as is, and what it accepts when the server has to
     * transcode (AAC in HLS segments - ExoPlayer seeks and shows the length
     * of those natively, which it cannot do with a progressive transcode).
     * [maxBitrateBps] null = Automático: the server only transcodes what the
     * device cannot play at all (e.g. ALAC). */
    fun buildPlaybackInfoRequest(userId: String, maxBitrateBps: Int?): PlaybackInfoRequest {
        val streamingLimit = maxBitrateBps ?: AUTO_MAX_STREAMING_BITRATE
        val staticLimit = maxBitrateBps ?: AUTO_MAX_STATIC_BITRATE
        val profile = DeviceProfileDto(
            name = "JellyMusic Android",
            maxStreamingBitrate = streamingLimit,
            maxStaticBitrate = staticLimit,
            musicStreamingTranscodingBitrate = maxBitrateBps ?: AUTO_TRANSCODE_BITRATE,
            maxStaticMusicBitrate = staticLimit,
            directPlayProfiles = listOf(
                DirectPlayProfileDto(container = "mp3", type = "Audio"),
                DirectPlayProfileDto(container = "flac", type = "Audio"),
                DirectPlayProfileDto(container = "wav", type = "Audio"),
                DirectPlayProfileDto(container = "ogg", type = "Audio"),
                DirectPlayProfileDto(container = "opus", type = "Audio"),
                // AAC decodes natively on every Android device; ALAC (also .m4a)
                // does not, so it is left out and gets transcoded.
                DirectPlayProfileDto(container = "m4a", type = "Audio", audioCodec = "aac"),
                DirectPlayProfileDto(container = "mp4", type = "Audio", audioCodec = "aac"),
                DirectPlayProfileDto(container = "aac", type = "Audio"),
            ),
            transcodingProfiles = listOf(
                TranscodingProfileDto(
                    container = "ts",
                    type = "Audio",
                    audioCodec = "aac",
                    protocol = "Hls",
                    context = "Streaming",
                    maxAudioChannels = "2",
                    minSegments = 1,
                ),
            ),
        )
        return PlaybackInfoRequest(
            userId = userId,
            maxStreamingBitrate = streamingLimit,
            enableDirectPlay = true,
            // The server turns this off for HTTP anyway (remuxing is not
            // supported there); sent explicitly so that is not a surprise.
            enableDirectStream = false,
            enableTranscoding = true,
            deviceProfile = profile,
        )
    }

    /** HEVC (H.265) and AV1 are only announced to the server when this phone decodes them
     * in hardware: in software they stutter, and the server's H.264 transcode is smoother. */
    private fun hardwareVideoCodecs(): List<String> {
        val infos = runCatching {
            android.media.MediaCodecList(android.media.MediaCodecList.REGULAR_CODECS).codecInfos
        }.getOrNull() ?: return emptyList()
        fun hardware(mime: String) = infos.any { info ->
            !info.isEncoder && info.isHardwareAccelerated && !info.isSoftwareOnly &&
                info.supportedTypes.any { it.equals(mime, ignoreCase = true) }
        }
        return buildList {
            if (hardware("video/hevc")) add("hevc")
            if (hardware("video/av01")) add("av1")
        }
    }

    /** The PlaybackInfo request for a video episode: what the phone plays as
     * is (H.264, VP9 and, when it decodes them in hardware, HEVC / AV1 in MP4 or Matroska) and, when it cannot, an HLS
     * transcode to H.264 + AAC. */
    fun buildVideoPlaybackInfoRequest(userId: String, maxBitrateBps: Int?): PlaybackInfoRequest {
        val streamingLimit = maxBitrateBps ?: AUTO_MAX_STREAMING_BITRATE
        val staticLimit = maxBitrateBps ?: AUTO_MAX_STATIC_BITRATE
        val audio = "aac,mp3,opus,vorbis,flac"
        val modern = hardwareVideoCodecs()
        val profile = DeviceProfileDto(
            name = "JellyMusic Android video",
            maxStreamingBitrate = streamingLimit,
            maxStaticBitrate = staticLimit,
            musicStreamingTranscodingBitrate = maxBitrateBps ?: AUTO_TRANSCODE_BITRATE,
            maxStaticMusicBitrate = staticLimit,
            directPlayProfiles = listOf(
                DirectPlayProfileDto(container = "mp4,m4v", type = "Video", audioCodec = audio, videoCodec = (listOf("h264") + modern + "vp9").joinToString(",")),
                DirectPlayProfileDto(container = "mkv", type = "Video", audioCodec = audio, videoCodec = (listOf("h264") + modern + listOf("vp8", "vp9")).joinToString(",")),
                DirectPlayProfileDto(container = "webm", type = "Video", audioCodec = audio, videoCodec = (listOf("vp8", "vp9") + modern.filter { it == "av1" }).joinToString(",")),
            ),
            transcodingProfiles = listOf(
                TranscodingProfileDto(
                    container = "ts",
                    type = "Video",
                    audioCodec = "aac",
                    videoCodec = "h264",
                    protocol = "Hls",
                    context = "Streaming",
                    maxAudioChannels = "2",
                    minSegments = 1,
                ),
            ),
        )
        return PlaybackInfoRequest(
            userId = userId,
            maxStreamingBitrate = streamingLimit,
            enableDirectPlay = true,
            enableDirectStream = false,
            enableTranscoding = true,
            deviceProfile = profile,
        )
    }

    /** URL of the original file, served as is (no transcoding). */
    fun buildOriginalFileUrl(
        serverUrl: String,
        itemId: String,
        mediaSourceId: String?,
        token: String,
        playSessionId: String?,
        video: Boolean = false,
    ): String {
        val base = normalizeServerUrl(serverUrl) ?: return ""
        val kind = if (video) "Videos" else "Audio"
        val sb = StringBuilder("$base/$kind/$itemId/stream?static=true&DeviceId=${sessionManager.deviceId}")
        if (!mediaSourceId.isNullOrEmpty()) sb.append("&MediaSourceId=").append(mediaSourceId)
        if (!playSessionId.isNullOrEmpty()) sb.append("&PlaySessionId=").append(playSessionId)
        sb.append("&ApiKey=").append(token)
        return sb.toString()
    }

    /** Absolute URL for the relative TranscodingUrl of a PlaybackInfo
     * response. The server normally embeds the token as api_key; the player's
     * HTTP client sends no auth header, so it is added when missing. */
    fun buildTranscodingUrl(serverUrl: String, transcodingUrl: String, token: String): String {
        val base = normalizeServerUrl(serverUrl) ?: return ""
        val path = if (transcodingUrl.startsWith("/")) transcodingUrl else "/$transcodingUrl"
        val full = "$base$path"
        val hasKey = Regex("[?&](api_key|apikey)=[^&]+", RegexOption.IGNORE_CASE).containsMatchIn(full)
        return if (hasKey) full else full + (if (full.contains("?")) "&" else "?") + "ApiKey=" + token
    }

    private companion object {
        const val AUTO_MAX_STREAMING_BITRATE = 140_000_000
        const val AUTO_MAX_STATIC_BITRATE = 100_000_000
        /** What a track the device cannot play at all is transcoded to on Automático. */
        const val AUTO_TRANSCODE_BITRATE = 320_000
    }

    /** Unlike [buildStreamUrl] (which lets the server return whichever
     * container best avoids transcoding, since ExoPlayer can flexibly
     * handle several), a Cast receiver needs a MIME type declared up
     * front that reliably matches the actual bytes it fetches. Forcing a
     * single, universally supported container (MP3) here keeps that
     * declaration correct regardless of what format the original file
     * happens to be in - without this, a source file that isn't already
     * MP3 would be sent with a MIME type that doesn't match, and most
     * Cast receivers (including the Default Media Receiver used here)
     * would fail to play it. */
    fun buildCastStreamUrl(
        serverUrl: String,
        userId: String,
        itemId: String,
        token: String,
    ): String {
        val base = normalizeServerUrl(serverUrl) ?: return ""
        return "$base/Audio/$itemId/universal?UserId=$userId&DeviceId=${sessionManager.deviceId}" +
            "&Container=mp3&AudioCodec=mp3&TranscodingContainer=mp3&TranscodingProtocol=http" +
            "&ApiKey=$token"
    }

    /** The track's own file, untouched (seekable, no transcode): for formats the Chromecast
     * plays itself. */
    fun buildCastOriginalUrl(serverUrl: String, itemId: String, token: String): String {
        val base = normalizeServerUrl(serverUrl) ?: return ""
        return "$base/Audio/$itemId/stream?static=true&DeviceId=${sessionManager.deviceId}&ApiKey=$token"
    }

    fun buildImageUrl(serverUrl: String, itemId: String, tag: String?): String {
        val base = normalizeServerUrl(serverUrl) ?: return ""
        val tagParam = if (tag != null) "?tag=$tag" else ""
        return "$base/Items/$itemId/Images/Primary$tagParam"
    }

    /** Downloads should keep the original file for permanent offline listening,
     * not a transcoded/quality-limited stream - unlike [buildStreamUrl], which
     * is used for live playback and honors the chosen quality ceiling. */
    fun buildDownloadUrl(serverUrl: String, itemId: String, token: String): String {
        val base = normalizeServerUrl(serverUrl) ?: return ""
        return "$base/Items/$itemId/Download?ApiKey=$token"
    }
}
