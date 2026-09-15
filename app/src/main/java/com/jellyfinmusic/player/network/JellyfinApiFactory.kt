package com.jellyfinmusic.player.network

import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import com.jellyfinmusic.player.BuildConfig
import com.jellyfinmusic.player.data.SessionManager
import kotlinx.serialization.json.Json
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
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
                    append("MediaBrowser Client=\"JellyfinMusic\", Device=\"Android\", ")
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
    fun buildCastStreamUrl(serverUrl: String, userId: String, itemId: String, token: String): String {
        val base = normalizeServerUrl(serverUrl) ?: return ""
        return "$base/Audio/$itemId/universal?UserId=$userId&DeviceId=${sessionManager.deviceId}" +
            "&Container=mp3&AudioCodec=mp3&TranscodingContainer=mp3&TranscodingProtocol=http" +
            "&ApiKey=$token"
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
