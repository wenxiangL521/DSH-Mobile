package com.labteto.dshmobile.connection

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.labteto.dshmobile.core.wire.WireJson
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import javax.inject.Inject
import javax.inject.Singleton

/** Persisted SSH remote-host definitions (secrets live separately, encrypted). */
@Singleton
class SshHostStore @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    private val serializer = ListSerializer(SshHostConfig.serializer())

    val hosts: Flow<List<SshHostConfig>> = dataStore.data.map { prefs -> decode(prefs[KEY]) }

    suspend fun hostsOnce(): List<SshHostConfig> = hosts.first()

    suspend fun upsert(host: SshHostConfig) {
        val current = hostsOnce().filterNot { it.id == host.id }
        write((listOf(host) + current).sortedByDescending { it.createdAt })
    }

    suspend fun remove(id: String) {
        write(hostsOnce().filterNot { it.id == id })
    }

    private fun decode(raw: String?): List<SshHostConfig> = raw?.let {
        runCatching { WireJson.decodeFromString(serializer, it) }.getOrDefault(emptyList())
    } ?: emptyList()

    private suspend fun write(next: List<SshHostConfig>) {
        dataStore.edit { it[KEY] = WireJson.encodeToString(serializer, next) }
    }

    private companion object {
        val KEY = stringPreferencesKey("ssh_hosts_json")
    }
}
