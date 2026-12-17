package com.labteto.dshmobile.connection

import android.util.Log
import com.jcraft.jsch.HostKey
import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import com.jcraft.jsch.UserInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Opens a local SSH port forward for a remote harness.
 *
 * Android-only: the app connects its normal HTTP/WebSocket client to `127.0.0.1:<localPort>`,
 * which JSch forwards to the harness port on the computer or server. One tunnel is kept at a
 * time, matching the app's single active host. The SSH host key is pinned on first use in
 * [SshKnownHostsStore]; a changed key refuses the connection.
 */
@Singleton
class SshTunnelManager @Inject constructor(
    private val credentials: SshCredentialStore,
    private val knownHosts: SshKnownHostsStore,
) {
    private val lock = Any()
    private var session: Session? = null
    private var localPort: Int? = null
    private var ownerId: String? = null

    suspend fun open(hostId: String, ssh: SshHostConfig): Int = withContext(Dispatchers.IO) {
        close()
        val secret = credentials.secret(hostId)
            ?: throw IllegalStateException("SSH credentials missing")
        val hostKeyId = ssh.hostKeyId()
        val expectedFingerprint = knownHosts.fingerprint(hostKeyId)
        val repository = TofuHostKeyRepository(expectedFingerprint)
        val jsch = JSch()
        if (ssh.isKeyAuth) {
            val key = secret.privateKey?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("SSH private key missing")
            val passphrase = secret.passphrase?.takeIf { it.isNotEmpty() }?.toByteArray()
            jsch.addIdentity(ssh.keyName?.takeIf { it.isNotBlank() } ?: "dsh-key", key.toByteArray(), null, passphrase)
        }
        val newSession = jsch.getSession(ssh.sshUser, ssh.sshHost.trim(), ssh.sshPort)
        if (ssh.isKeyAuth) {
            newSession.setConfig("PreferredAuthentications", "publickey")
        } else {
            val password = secret.password?.takeIf { it.isNotEmpty() }
                ?: throw IllegalStateException("SSH password missing")
            newSession.setPassword(password)
            newSession.setConfig("PreferredAuthentications", "password,keyboard-interactive")
        }
        newSession.hostKeyRepository = repository
        newSession.setConfig("StrictHostKeyChecking", "yes")
        newSession.timeout = 15_000
        newSession.setServerAliveInterval(15_000)
        newSession.setServerAliveCountMax(3)
        try {
            newSession.connect(15_000)
            val remoteHost = ssh.remoteHost.trim().ifBlank { "127.0.0.1" }
            val assigned = newSession.setPortForwardingL("127.0.0.1", 0, remoteHost, ssh.remotePort)
            if (assigned <= 0) throw IllegalStateException("SSH port forward failed")
            repository.newFingerprint?.let { fingerprint ->
                runCatching { knownHosts.remember(hostKeyId, fingerprint) }
            }
            synchronized(lock) {
                session?.disconnect()
                session = newSession
                localPort = assigned
                ownerId = hostId
            }
            assigned
        } catch (failure: Exception) {
            Log.w(TAG, "SSH tunnel failed: ${failure.javaClass.simpleName}")
            runCatching { newSession.disconnect() }
            throw failure
        }
    }

    /** The forwarded localhost port while [hostId] owns the open tunnel, otherwise null. */
    fun localPort(hostId: String): Int? = synchronized(lock) {
        if (ownerId == hostId) localPort else null
    }

    /** Close the active tunnel, if any. Safe to call from any thread. */
    fun close() {
        val toClose = synchronized(lock) {
            val current = session
            session = null
            localPort = null
            ownerId = null
            current
        }
        runCatching { toClose?.disconnect() }
    }

    private class TofuHostKeyRepository(expected: String?) : HostKeyRepository {
        private val expected = expected
        var newFingerprint: String? = null
            private set

        override fun check(host: String, key: ByteArray): Int {
            val fingerprint = fingerprintOf(key)
            return when {
                expected == null -> {
                    if (newFingerprint == null) newFingerprint = fingerprint
                    HostKeyRepository.OK
                }
                expected == fingerprint -> HostKeyRepository.OK
                else -> HostKeyRepository.CHANGED
            }
        }

        override fun add(hostkey: HostKey?, ui: UserInfo?) = Unit

        override fun remove(host: String?, type: String?) = Unit

        override fun remove(host: String?, type: String?, key: ByteArray?) = Unit

        override fun getKnownHostsRepositoryID(): String = "dsh-mobile-tofu"

        override fun getHostKey(): Array<HostKey>? = null

        override fun getHostKey(host: String?, type: String?): Array<HostKey>? = null

        private fun fingerprintOf(key: ByteArray): String =
            Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(key))
    }

    private companion object {
        const val TAG = "DshSshTunnel"
    }
}
