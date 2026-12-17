package com.labteto.dshmobile.connection

import kotlinx.serialization.Serializable

/** A saved SSH remote-host definition. Also carried transiently on [HostConfig.ssh]. */
@Serializable
data class SshHostConfig(
    val id: String,
    val name: String,
    val sshHost: String,
    val sshPort: Int = 22,
    val sshUser: String,
    val remoteHost: String = "127.0.0.1",
    val remotePort: Int = 3080,
    /** `password` or `key`. */
    val authMode: String = "password",
    /** Display name of the selected private-key file, for the key auth mode. */
    val keyName: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
) {
    val isKeyAuth: Boolean get() = authMode == "key"

    /** Stable key for the pinned host-key fingerprint (host and port, case-normalised). */
    fun hostKeyId(): String = "${sshHost.trim().lowercase()}:$sshPort"
}

/** The encrypted credential payload for one SSH host. */
@Serializable
data class SshSecret(
    val password: String? = null,
    val privateKey: String? = null,
    val passphrase: String? = null,
)
