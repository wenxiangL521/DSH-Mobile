package com.labteto.dshmobile.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.labteto.dshmobile.connection.ConnectionManager
import com.labteto.dshmobile.connection.ConnectionUiState
import com.labteto.dshmobile.connection.HostConfig
import com.labteto.dshmobile.connection.SshCredentialStore
import com.labteto.dshmobile.connection.SshHostConfig
import com.labteto.dshmobile.connection.SshHostStore
import com.labteto.dshmobile.connection.SshKnownHostsStore
import com.labteto.dshmobile.connection.SshSecret
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SshHostsViewModel @Inject constructor(
    private val store: SshHostStore,
    private val credentials: SshCredentialStore,
    private val connectionManager: ConnectionManager,
    private val knownHosts: SshKnownHostsStore,
) : ViewModel() {
    val hosts: StateFlow<List<SshHostConfig>> = store.hosts.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList(),
    )

    val connectionState: StateFlow<ConnectionUiState> = connectionManager.state.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        ConnectionUiState(),
    )

    fun saveHost(host: SshHostConfig, secret: SshSecret, onDone: () -> Unit) {
        viewModelScope.launch {
            store.upsert(host)
            credentials.put(host.id, secret)
            onDone()
        }
    }

    fun deleteHost(host: SshHostConfig, onDone: () -> Unit) {
        viewModelScope.launch {
            credentials.remove(host.id)
            knownHosts.forget(host.hostKeyId())
            store.remove(host.id)
            onDone()
        }
    }

    /** Forget the pinned host-key fingerprint so a deliberate server key change can be trusted again. */
    fun forgetHostKey(host: SshHostConfig, onDone: () -> Unit) {
        viewModelScope.launch {
            knownHosts.forget(host.hostKeyId())
            onDone()
        }
    }

    fun connect(host: SshHostConfig) {
        viewModelScope.launch {
            val config = HostConfig(
                id = host.id,
                name = host.name,
                host = host.sshHost,
                port = host.sshPort,
                ssh = host,
            )
            connectionManager.connect(config)
        }
    }

    fun cancelConnect() = connectionManager.disconnect()
}
