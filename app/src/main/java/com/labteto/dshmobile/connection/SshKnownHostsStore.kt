package com.labteto.dshmobile.connection

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.labteto.dshmobile.core.wire.WireJson
import kotlinx.coroutines.flow.first
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import javax.inject.Inject
import javax.inject.Singleton

/** Trust-on-first-use SHA-256 fingerprints of SSH server host keys, keyed by host:port. */
@Singleton
class SshKnownHostsStore @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    private val serializer = MapSerializer(String.serializer(), String.serializer())

    suspend fun fingerprint(key: String): String? = all()[key]

    suspend fun remember(key: String, fingerprint: String) {
        val current = all()
        if (current[key] == fingerprint) return
        dataStore.edit { it[KEY] = WireJson.encodeToString(serializer, current + (key to fingerprint)) }
    }

    suspend fun forget(key: String) {
        val current = all()
        if (key !in current) return
        dataStore.edit { it[KEY] = WireJson.encodeToString(serializer, current - key) }
    }

    private suspend fun all(): Map<String, String> {
        val raw = dataStore.data.first()[KEY] ?: return emptyMap()
        return runCatching { WireJson.decodeFromString(serializer, raw) }.getOrDefault(emptyMap())
    }

    private companion object {
        val KEY = stringPreferencesKey("ssh_known_hosts_json")
    }
}
