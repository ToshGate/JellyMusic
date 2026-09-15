package com.jellyfinmusic.player.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

/** One saved, authenticated Jellyfin server connection. */
@Serializable
data class Session(
    @SerialName("profileId") val profileId: String = UUID.randomUUID().toString(),
    val serverUrl: String,
    val userId: String,
    val accessToken: String,
    val username: String,
    /** Friendly label shown in the server switcher, e.g. the server name reported by /System/Info. */
    val serverName: String = "",
)

/**
 * Persists every Jellyfin server the user has signed into, plus which one is
 * currently active, inside an [EncryptedSharedPreferences] file backed by a
 * hardware-attested Android Keystore key (AES-256-GCM). Tokens never leave
 * the device in plain text and are excluded from backups (see
 * data_extraction_rules.xml). Supports multiple simultaneous server
 * profiles so the user can switch between servers from Settings without
 * re-authenticating each time.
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

    private val _servers = MutableStateFlow(loadServers())
    val serversFlow: StateFlow<List<Session>> = _servers

    private val _activeId = MutableStateFlow(prefs.getString(KEY_ACTIVE_ID, null))

    private val _session = MutableStateFlow(computeActiveSession())
    val sessionFlow: StateFlow<Session?> = _session

    val currentSession: Session? get() = _session.value
    val allServers: List<Session> get() = _servers.value

    /** Saves a newly authenticated server (or refreshes its token if it
     * already exists) and makes it the active one. */
    fun save(session: Session) {
        val existing = _servers.value.toMutableList()
        val index = existing.indexOfFirst { it.serverUrl == session.serverUrl && it.userId == session.userId }
        if (index >= 0) {
            existing[index] = session.copy(profileId = existing[index].profileId)
        } else {
            existing.add(session)
        }
        persistServers(existing)
        setActive(existing[if (index >= 0) index else existing.lastIndex].profileId)
    }

    fun setActive(profileId: String) {
        prefs.edit().putString(KEY_ACTIVE_ID, profileId).apply()
        _activeId.value = profileId
        _session.value = computeActiveSession()
    }

    /** Removes one saved server. If it was the active one, another saved
     * server (if any) becomes active automatically. */
    fun removeServer(profileId: String) {
        val remaining = _servers.value.filterNot { it.profileId == profileId }
        persistServers(remaining)
        if (_activeId.value == profileId) {
            val next = remaining.firstOrNull()?.profileId
            prefs.edit().putString(KEY_ACTIVE_ID, next).apply()
            _activeId.value = next
        }
        _session.value = computeActiveSession()
    }

    /** Signs out of every saved server. */
    fun clear() {
        prefs.edit().remove(KEY_SERVERS).remove(KEY_ACTIVE_ID).apply()
        _servers.value = emptyList()
        _activeId.value = null
        _session.value = null
    }

    private fun computeActiveSession(): Session? {
        val id = _activeId.value ?: _servers.value.firstOrNull()?.profileId ?: return null
        return _servers.value.firstOrNull { it.profileId == id }
    }

    private fun persistServers(list: List<Session>) {
        prefs.edit().putString(KEY_SERVERS, json.encodeToString(list)).apply()
        _servers.value = list
    }

    private fun loadServers(): List<Session> {
        val raw = prefs.getString(KEY_SERVERS, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<Session>>(raw) }.getOrDefault(emptyList())
    }

    private fun getOrCreateDeviceId(): String {
        val existing = prefs.getString(KEY_DEVICE_ID, null)
        if (existing != null) return existing
        val fresh = UUID.randomUUID().toString()
        prefs.edit().putString(KEY_DEVICE_ID, fresh).apply()
        return fresh
    }

    companion object {
        private const val KEY_SERVERS = "servers_json"
        private const val KEY_ACTIVE_ID = "active_server_id"
        private const val KEY_DEVICE_ID = "device_id"
    }
}
