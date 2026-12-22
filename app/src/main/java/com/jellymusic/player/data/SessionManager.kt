package com.jellymusic.player.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

/** The authenticated Jellyfin server connection. */
@Serializable
data class Session(
    val serverUrl: String,
    val userId: String,
    val accessToken: String,
    val username: String,
    /** Friendly label for the server, e.g. the name reported by /System/Info. */
    val serverName: String = "",
)

/** The old multi-server format, only read once to migrate (see [SessionManager.loadSession]). */
@Serializable
private data class LegacySession(
    val profileId: String = "",
    val serverUrl: String,
    val userId: String,
    val accessToken: String,
    val username: String,
    val serverName: String = "",
)

/**
 * Persists the one Jellyfin server the user is signed into, inside an
 * [EncryptedSharedPreferences] file backed by a hardware-attested Android
 * Keystore key (AES-256-GCM). The token never leaves the device in plain
 * text and is excluded from backups (see data_extraction_rules.xml).
 *
 * The app talks to a single server. Versions before 1.30.0 could keep
 * several; if one of those lists is found, the server that was active is
 * kept and the others are dropped.
 */
class SessionManager(context: Context) {

    // Stable per-install client identifier sent to Jellyfin as the device id.
    val deviceId: String by lazy { getOrCreateDeviceId() }

    private val json = Json { ignoreUnknownKeys = true }

    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val prefs: SharedPreferences = EncryptedSharedPreferences.create(
        context,
        "secure_session",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )

    private val _session = MutableStateFlow(loadSession())
    val sessionFlow: StateFlow<Session?> = _session

    val currentSession: Session? get() = _session.value

    /** Saves the newly authenticated session, replacing any previous one. */
    fun save(session: Session) {
        prefs.edit().putString(KEY_SESSION, json.encodeToString(session)).apply()
        _session.value = session
    }

    /** Signs out. */
    fun clear() {
        prefs.edit().remove(KEY_SESSION).remove(LEGACY_KEY_SERVERS).remove(LEGACY_KEY_ACTIVE_ID).apply()
        _session.value = null
    }

    private fun loadSession(): Session? {
        prefs.getString(KEY_SESSION, null)?.let { raw ->
            runCatching { json.decodeFromString<Session>(raw) }.getOrNull()?.let { return it }
        }
        return migrateLegacy()
    }

    /** From the multi-server format: keep the active server (or the first). */
    private fun migrateLegacy(): Session? {
        val raw = prefs.getString(LEGACY_KEY_SERVERS, null) ?: return null
        val servers = runCatching { json.decodeFromString<List<LegacySession>>(raw) }.getOrDefault(emptyList())
        val activeId = prefs.getString(LEGACY_KEY_ACTIVE_ID, null)
        val chosen = servers.firstOrNull { it.profileId == activeId } ?: servers.firstOrNull()
        val session = chosen?.let { Session(it.serverUrl, it.userId, it.accessToken, it.username, it.serverName) }
        if (session != null) prefs.edit().putString(KEY_SESSION, json.encodeToString(session)).apply()
        prefs.edit().remove(LEGACY_KEY_SERVERS).remove(LEGACY_KEY_ACTIVE_ID).apply()
        return session
    }

    private fun getOrCreateDeviceId(): String {
        val existing = prefs.getString(KEY_DEVICE_ID, null)
        if (existing != null) return existing
        val fresh = UUID.randomUUID().toString()
        prefs.edit().putString(KEY_DEVICE_ID, fresh).apply()
        return fresh
    }

    companion object {
        private const val KEY_SESSION = "session_json"
        private const val KEY_DEVICE_ID = "device_id"
        private const val LEGACY_KEY_SERVERS = "servers_json"
        private const val LEGACY_KEY_ACTIVE_ID = "active_server_id"
    }
}
