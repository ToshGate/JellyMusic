package com.jellyfinmusic.player.data

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Playback quality presets. These only ever influence the bitrate/codec
 * ceiling requested from the server via `MaxStreamingBitrate` - the actual
 * decision between Direct Play and Transcoding is always made by the
 * Jellyfin server itself, never on-device. */
enum class PlaybackQuality(val label: String, val maxBitrateBps: Int?) {
    AUTO("Automático (rede)", null),
    HIGH("Alta (até 320 kbps)", 320_000),
    MEDIUM("Média (até 192 kbps)", 192_000),
    DATA_SAVER("Poupança de dados (até 96 kbps)", 96_000),
}

enum class ThemeMode(val label: String) {
    LIGHT("Claro"),
    DARK("Escuro"),
    SYSTEM("Do sistema"),
}

/** Controls what the third shelf on the Início screen shows, in place of
 * (or as) the artists shelf - a user request to be able to see
 * unfinished albums or play history there instead. CONTINUE_LISTENING
 * uses Jellyfin's own Resume endpoint (items with partial playback
 * progress); RECENTLY_PLAYED uses a DatePlayed-sorted, IsPlayed-filtered
 * query (played items regardless of whether they were finished) -
 * genuinely different data from CONTINUE_LISTENING, not just a rename. */
enum class HomeShelfMode(val label: String) {
    ARTISTS("Artistas"),
    CONTINUE_LISTENING("Continua a ouvir"),
    RECENTLY_PLAYED("Tocadas recentemente"),
    RECENTLY_PLAYED_ALBUMS("Últimos álbuns ouvidos"),
}

enum class AppLanguage(val label: String, val tag: String?) {
    SYSTEM("Automático (idioma do dispositivo)", null),
    PORTUGUESE("Português", "pt"),
    ENGLISH("English", "en"),
}

/** A small curated palette rather than a full colour wheel - simpler to use
 * correctly on a phone and guarantees every option stays legible against
 * both the light and dark backgrounds. */
enum class AccentColorOption(val label: String, val argb: Long) {
    GREEN("Verde", 0xFF1ED760),
    BLUE("Azul", 0xFF2D9CDB),
    PURPLE("Roxo", 0xFF9B51E0),
    ORANGE("Laranja", 0xFFF2994A),
    PINK("Rosa", 0xFFEB5B8C),
    RED("Vermelho", 0xFFEB5757),
    TEAL("Turquesa", 0xFF1AC9A8),
}

data class AppSettings(
    val playbackQuality: PlaybackQuality = PlaybackQuality.AUTO,
    val downloadOnWifiOnly: Boolean = true,
    val lrclibEnabled: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accentColor: AccentColorOption = AccentColorOption.GREEN,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val homeShelfMode: HomeShelfMode = HomeShelfMode.ARTISTS,
)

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
        val quality = prefs.getString(KEY_QUALITY, null)
            ?.let { runCatching { PlaybackQuality.valueOf(it) }.getOrNull() }
            ?: PlaybackQuality.AUTO
        val themeMode = prefs.getString(KEY_THEME_MODE, null)
            ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
            ?: ThemeMode.SYSTEM
        val accentColor = prefs.getString(KEY_ACCENT_COLOR, null)
            ?.let { runCatching { AccentColorOption.valueOf(it) }.getOrNull() }
            ?: AccentColorOption.GREEN
        val language = prefs.getString(KEY_LANGUAGE, null)
            ?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
            ?: AppLanguage.SYSTEM
        val homeShelfMode = prefs.getString(KEY_HOME_SHELF_MODE, null)
            ?.let { runCatching { HomeShelfMode.valueOf(it) }.getOrNull() }
            ?: HomeShelfMode.ARTISTS
        return AppSettings(
            playbackQuality = quality,
            downloadOnWifiOnly = prefs.getBoolean(KEY_WIFI_ONLY, true),
            lrclibEnabled = prefs.getBoolean(KEY_LRCLIB, false),
            themeMode = themeMode,
            accentColor = accentColor,
            language = language,
            homeShelfMode = homeShelfMode,
        )
    }

    companion object {
        private const val KEY_QUALITY = "playback_quality"
        private const val KEY_WIFI_ONLY = "download_wifi_only"
        private const val KEY_LRCLIB = "lrclib_enabled"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_ACCENT_COLOR = "accent_color"
        private const val KEY_LANGUAGE = "app_language"
        private const val KEY_HOME_SHELF_MODE = "home_shelf_mode"
    }
}
