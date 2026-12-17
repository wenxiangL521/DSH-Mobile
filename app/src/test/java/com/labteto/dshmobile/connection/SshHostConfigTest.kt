package com.labteto.dshmobile.connection

import com.labteto.dshmobile.core.wire.WireJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SshHostConfigTest {
    private val ssh = SshHostConfig(
        id = "ssh-1",
        name = "lab",
        sshHost = "example.org",
        sshPort = 2222,
        sshUser = "alice",
        remoteHost = "127.0.0.1",
        remotePort = 3080,
        authMode = "key",
        keyName = "id_ed25519",
    )

    @Test fun `ssh host config survives json`() {
        val encoded = WireJson.encodeToString(SshHostConfig.serializer(), ssh)
        assertEquals(ssh, WireJson.decodeFromString(SshHostConfig.serializer(), encoded))
    }

    @Test fun `host config keeps ssh descriptor transient`() {
        val host = HostConfig(id = "ssh-1", name = "lab", host = "example.org", port = 2222, ssh = ssh)
        val encoded = WireJson.encodeToString(HostConfig.serializer(), host)
        assertFalse(encoded.contains("\"ssh\""))
        val decoded = WireJson.decodeFromString(HostConfig.serializer(), encoded)
        assertNull(decoded.ssh)
        assertEquals(host.copy(ssh = null), decoded)
    }

    @Test fun `ssh host key id normalises host case`() {
        assertEquals("example.org:2222", ssh.hostKeyId())
        assertEquals("lab.example.org:22", ssh.copy(sshHost = " Lab.Example.org ", sshPort = 22).hostKeyId())
    }

    @Test fun `ssh host authority names the tunnel`() {
        val host = HostConfig(id = "ssh-1", name = "lab", host = "example.org", port = 2222, ssh = ssh)
        assertTrue(host.authority.contains("alice@example.org:2222"))
        assertTrue(host.authority.contains("127.0.0.1:3080"))
    }
}
