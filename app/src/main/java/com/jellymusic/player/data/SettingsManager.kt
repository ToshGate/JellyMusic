package com.jellymusic.player.data

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Playback quality presets. These only ever influence the bitrate/codec
 * ceiling requested from the server via `MaxStreamingBitrate` - the actual
 * decision between Direct Play and Transcoding is always made by the
 * Jellyfin server itself, never on-device. The kbps values are not part of
 * the label (the selector just shows the name); the settings note lists
 * them. */
enum class PlaybackQuality(val label: String, val maxBitrateBps: Int?) {
    AUTO("Automático", null),
    VERY_HIGH("Muito alto", 320_000),
    HIGH("Alto", 160_000),
    NORMAL("Normal", 96_000),
    LOW("Baixo", 24_000),
}

enum class ThemeMode(val label: String) {
    LIGHT("Claro"),
    DARK("Escuro"),
    SYSTEM("Do sistema"),
    ;

    companion object {
        /** Single source of truth for the default theme mode - AppSettings'
         * own default, the persisted-settings fallback in load(), and
         * JellyMusicTheme's own function parameter default (in
         * Theme.kt) all reference this one constant, rather than each
         * independently hardcoding the same choice. */
        val DEFAULT = SYSTEM
    }
}

/** Controls what the third shelf on the Início screen shows, in place of
 * (or as) the artists shelf - a user request to be able to see
 * unfinished albums or play history there instead. CONTINUE_LISTENING
 * uses Jellyfin's own Resume endpoint (items with partial playback
 * progress); RECENTLY_PLAYED uses a DatePlayed-sorted, IsPlayed-filtered
 * query (played items regardless of whether they were finished) -
 * genuinely different data from CONTINUE_LISTENING, not just a rename. */
/** Why a suggestion shows up in the Início "Redescobrir" row; each one can be
 * switched off in Definições. [label] is the setting's name, [chip] the tag on
 * the card. */
enum class RediscoverReason(val label: String, val chip: String) {
    LONG_AGO("Álbuns que não ouves há muito", "Há muito que não ouves"),
    UNHEARD("Álbuns por ouvir", "Nunca ouvido"),
    PLAYLIST("As tuas listas", "Das tuas listas"),
    FAVORITE("Os teus favoritos", "Dos teus favoritos"),
    RANDOM("Faixas ao acaso", "Ao acaso"),
}

enum class HomeShelfMode(val label: String) {
    ARTISTS("Artistas"),
    CONTINUE_LISTENING("Continua a ouvir"),
    RECENTLY_PLAYED("Tocadas recentemente"),
    RECENTLY_PLAYED_ALBUMS("Últimos álbuns ouvidos"),
    PLAYLISTS("Listas"),
}

enum class AppLanguage(val label: String, val tag: String?) {
    SYSTEM("Automático (idioma do dispositivo)", null),
    PORTUGUESE("Português", "pt"),
    ENGLISH("English", "en"),
}

/** A small curated palette rather than a full colour wheel - simpler to use
 * correctly on a phone and guarantees every option stays legible against
 * both the light and dark backgrounds. */
enum class AccentColorOption(val label: String, val darkArgb: Long, val lightArgb: Long) {
    // Dark theme: lighter tones (readable on a dark background, dark text on
    // top). Light theme: each colour darkened until white text on it has a
    // contrast of at least 4.5 (WCAG AA).
    GREEN("Verde", 0xFF1ED760, 0xFF15803D),
    BLUE("Azul", 0xFF4DA3E0, 0xFF1569A8),
    PURPLE("Roxo", 0xFF9B51E0, 0xFF6D3FD1),
    ORANGE("Laranja", 0xFFF2994A, 0xFFC2410C),
    PINK("Rosa", 0xFFEB5B8C, 0xFFBE185D),
    RED("Vermelho", 0xFFEB5757, 0xFFC62828),
    TEAL("Turquesa", 0xFF1AC9A8, 0xFF0F766E),
    ;

    fun argb(dark: Boolean): Long = if (dark) darkArgb else lightArgb

    companion object {
        /** The single source of truth for the app's default accent color -
         * AppSettings' own default, the persisted-settings fallback in
         * load(), and AccentColorStore's initial value (in Color.kt) all
         * derive from this one constant, rather than each independently
         * hardcoding the same choice - found the hard way, after three
         * separate places needed updating by hand for a single "make the
         * default blue" request. */
        val DEFAULT = BLUE
    }
}

data class AppSettings(
    val playbackQuality: PlaybackQuality = PlaybackQuality.AUTO,
    val downloadOnWifiOnly: Boolean = true,
    val lrclibEnabled: Boolean = DEFAULT_LRCLIB_ENABLED,
    val themeMode: ThemeMode = ThemeMode.DEFAULT,
    val accentColor: AccentColorOption = AccentColorOption.DEFAULT,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val homeShelfMode: HomeShelfMode = HomeShelfMode.ARTISTS,
    /** The "Redescobrir" row at the top of Início, and what may appear in it. */
    /** The "Álbuns recentes" shelf of Início. */
    val recentAlbumsEnabled: Boolean = true,
    val rediscoverEnabled: Boolean = true,
    val rediscoverReasons: Set<RediscoverReason> = RediscoverReason.entries.toSet(),
    /** Ids of the server libraries (type Séries) shown as Podcasts. Empty =
     * no Podcasts anywhere in the app. */
    val podcastLibraryIds: Set<String> = emptySet(),
    /** Size limit (MB) of the album/artist artwork cache. Applied the next
     * time the app starts - Coil fixes its disk cache size when it is built. */
    val artworkCacheMb: Int = DEFAULT_ARTWORK_CACHE_MB,
    /** Keep a diagnostic log in a file (see AppLog); shareable from Definições. */
    val loggingEnabled: Boolean = true,
    /** Playback speed of podcast episodes (kept between episodes and app runs; music is always 1x). */
    val podcastSpeed: Float = 1f,
) {
    companion object {
        const val DEFAULT_ARTWORK_CACHE_MB = 250

        /** The choices offered in Definições; 2 GB (2048 MB) is the ceiling. */
        val ARTWORK_CACHE_OPTIONS_MB = listOf(100, 250, 500, 1024, 2048)

        /** Single source of truth for whether synced lyrics are on by
         * default - this class's own constructor default and the
         * persisted-settings fallback in load() both reference this one
         * constant, rather than each independently hardcoding `true`. */
        const val DEFAULT_LRCLIB_ENABLED = true
    }
}

/**
 * Local, per-device app preferences. Deliberately separate from
 * [SessionManager]: these are device settings, not account data, and never
 * need to sync to or be readable from the Jellyfin server.
 */
class SettingsManager(private val appContext: Context) {

    private val masterKey = MasterKey.Builder(appContext)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val prefs = EncryptedSharedPreferences.create(
        appContext,
        "app_settings",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )

    private val _settings = MutableStateFlow(load())
    val settingsFlow: StateFlow<AppSettings> = _settings
    val current: AppSettings get() = _settings.value

    init {
        // Re-apply on every process start, not just when the user changes it
        // in Definições - the OS-level per-app locale isn't itself persisted
        // by us, Android does that, but this keeps the two in sync in case
        // they ever drift (e.g. after a locale reset).
        applyLocale(current.language)
    }

    fun setPlaybackQuality(quality: PlaybackQuality) {
        prefs.edit().putString(KEY_QUALITY, quality.name).apply()
        _settings.value = _settings.value.copy(playbackQuality = quality)
    }

    fun setDownloadOnWifiOnly(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_WIFI_ONLY, enabled).apply()
        _settings.value = _settings.value.copy(downloadOnWifiOnly = enabled)
    }

    /** LRCLIB is a third-party service (lrclib.net), separate from the
     * user's Jellyfin server. Off by default; the user opts in explicitly
     * here before the app ever sends a track title/artist/duration to it. */
    fun setPodcastSpeed(speed: Float) {
        prefs.edit().putFloat(KEY_PODCAST_SPEED, speed).apply()
        _settings.value = _settings.value.copy(podcastSpeed = speed)
    }

    fun setLoggingEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOGGING, enabled).apply()
        _settings.value = _settings.value.copy(loggingEnabled = enabled)
        com.jellymusic.player.util.AppLog.enabled = enabled
    }

    fun setLrclibEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LRCLIB, enabled).apply()
        _settings.value = _settings.value.copy(lrclibEnabled = enabled)
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        _settings.value = _settings.value.copy(themeMode = mode)
    }

    fun setAccentColor(color: AccentColorOption) {
        prefs.edit().putString(KEY_ACCENT_COLOR, color.name).apply()
        _settings.value = _settings.value.copy(accentColor = color)
    }

    fun setLanguage(language: AppLanguage) {
        prefs.edit().putString(KEY_LANGUAGE, language.name).apply()
        _settings.value = _settings.value.copy(language = language)
        applyLocale(language)
    }

    fun setHomeShelfMode(mode: HomeShelfMode) {
        prefs.edit().putString(KEY_HOME_SHELF_MODE, mode.name).apply()
        _settings.value = _settings.value.copy(homeShelfMode = mode)
    }

    fun setRecentAlbumsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_RECENT_ALBUMS_ENABLED, enabled).apply()
        _settings.value = _settings.value.copy(recentAlbumsEnabled = enabled)
    }

    fun setRediscoverEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_REDISCOVER_ENABLED, enabled).apply()
        _settings.value = _settings.value.copy(rediscoverEnabled = enabled)
    }

    fun setRediscoverReason(reason: RediscoverReason, enabled: Boolean) {
        val reasons = if (enabled) _settings.value.rediscoverReasons + reason else _settings.value.rediscoverReasons - reason
        prefs.edit().putStringSet(KEY_REDISCOVER_REASONS, reasons.map { it.name }.toSet()).apply()
        _settings.value = _settings.value.copy(rediscoverReasons = reasons)
    }

    fun setPodcastLibrary(libraryId: String, enabled: Boolean) {
        val ids = if (enabled) _settings.value.podcastLibraryIds + libraryId else _settings.value.podcastLibraryIds - libraryId
        prefs.edit().putStringSet(KEY_PODCAST_LIBRARIES, ids).apply()
        _settings.value = _settings.value.copy(podcastLibraryIds = ids)
    }

    fun setArtworkCacheMb(mb: Int) {
        val value = mb.coerceIn(AppSettings.ARTWORK_CACHE_OPTIONS_MB.first(), AppSettings.ARTWORK_CACHE_OPTIONS_MB.last())
        prefs.edit().putInt(KEY_ARTWORK_CACHE_MB, value).apply()
        _settings.value = _settings.value.copy(artworkCacheMb = value)
    }

    /** Sets the per-app language override via the platform LocaleManager
     * (API 33+, always available since this app's minSdk is 34) - this is
     * the modern replacement for the old AppCompat per-app-locale backport,
     * needs no extra dependency, and works with a plain ComponentActivity
     * (no AppCompatActivity required). Passing an empty LocaleList clears
     * the override and falls back to the device's own language, which for
     * this app's resources resolves to Portuguese for any language other
     * than English (the base values/ resource set is Portuguese). */
    private fun applyLocale(language: AppLanguage) {
        val localeManager = appContext.getSystemService(android.app.LocaleManager::class.java) ?: return
        localeManager.applicationLocales = if (language.tag == null) {
            android.os.LocaleList.getEmptyLocaleList()
        } else {
            android.os.LocaleList.forLanguageTags(language.tag)
        }
    }

    private fun load(): AppSettings {
        // KEY_QUALITY_V1 held the old presets by enum name (HIGH 320, MEDIUM
        // 192, DATA_SAVER 96). HIGH now means 160 kbps, so the new presets
        // are stored under their own key and the old value is only read
        // (and mapped to the closest new preset) when no new one exists.
        val quality = prefs.getString(KEY_QUALITY, null)
            ?.let { runCatching { PlaybackQuality.valueOf(it) }.getOrNull() }
            ?: when (prefs.getString(KEY_QUALITY_V1, null)) {
                "HIGH" -> PlaybackQuality.VERY_HIGH
                "MEDIUM" -> PlaybackQuality.HIGH
                "DATA_SAVER" -> PlaybackQuality.NORMAL
                else -> PlaybackQuality.AUTO
            }
        val themeMode = prefs.getString(KEY_THEME_MODE, null)
            ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
            ?: ThemeMode.DEFAULT
        val accentColor = prefs.getString(KEY_ACCENT_COLOR, null)
            ?.let { runCatching { AccentColorOption.valueOf(it) }.getOrNull() }
            ?: AccentColorOption.DEFAULT
        val language = prefs.getString(KEY_LANGUAGE, null)
            ?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
            ?: AppLanguage.SYSTEM
        val homeShelfMode = prefs.getString(KEY_HOME_SHELF_MODE, null)
            ?.let { runCatching { HomeShelfMode.valueOf(it) }.getOrNull() }
            ?: HomeShelfMode.ARTISTS
        return AppSettings(
            playbackQuality = quality,
            downloadOnWifiOnly = prefs.getBoolean(KEY_WIFI_ONLY, true),
            lrclibEnabled = prefs.getBoolean(KEY_LRCLIB, AppSettings.DEFAULT_LRCLIB_ENABLED),
            themeMode = themeMode,
            accentColor = accentColor,
            language = language,
            homeShelfMode = homeShelfMode,
            recentAlbumsEnabled = prefs.getBoolean(KEY_RECENT_ALBUMS_ENABLED, true),
            rediscoverEnabled = prefs.getBoolean(KEY_REDISCOVER_ENABLED, true),
            rediscoverReasons = prefs.getStringSet(KEY_REDISCOVER_REASONS, null)
                ?.mapNotNull { runCatching { RediscoverReason.valueOf(it) }.getOrNull() }
                ?.toSet()
                ?: RediscoverReason.entries.toSet(),
            podcastLibraryIds = prefs.getStringSet(KEY_PODCAST_LIBRARIES, null)?.toSet() ?: emptySet(),
            artworkCacheMb = prefs.getInt(KEY_ARTWORK_CACHE_MB, AppSettings.DEFAULT_ARTWORK_CACHE_MB)
                .coerceIn(AppSettings.ARTWORK_CACHE_OPTIONS_MB.first(), AppSettings.ARTWORK_CACHE_OPTIONS_MB.last()),
            loggingEnabled = prefs.getBoolean(KEY_LOGGING, true),
            podcastSpeed = prefs.getFloat(KEY_PODCAST_SPEED, 1f),
        )
    }

    companion object {
        private const val KEY_QUALITY = "playback_quality_v2"
        private const val KEY_QUALITY_V1 = "playback_quality"
        private const val KEY_WIFI_ONLY = "download_wifi_only"
        private const val KEY_LRCLIB = "lrclib_enabled"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_ACCENT_COLOR = "accent_color"
        private const val KEY_LANGUAGE = "app_language"
        private const val KEY_HOME_SHELF_MODE = "home_shelf_mode"
        private const val KEY_RECENT_ALBUMS_ENABLED = "recent_albums_enabled"
        private const val KEY_REDISCOVER_ENABLED = "rediscover_enabled"
        private const val KEY_REDISCOVER_REASONS = "rediscover_reasons"
        private const val KEY_ARTWORK_CACHE_MB = "artwork_cache_mb"
        private const val KEY_LOGGING = "logging_enabled"
        private const val KEY_PODCAST_SPEED = "podcast_speed"
        private const val KEY_PODCAST_LIBRARIES = "podcast_library_ids"
    }
}
