package com.labteto.dshmobile.desktop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/** Native RFB helpers that can be tested without an Android Bitmap or a running phone. */
class VncClientTest {

    @Test
    fun `right click uses RFB button-mask bit 4 (button 3), not wheel-up bit 8`() {
        assertEquals(1, VncClient.pointerButtonMask(rightClick = false))
        assertEquals(4, VncClient.pointerButtonMask(rightClick = true))
    }

    @Test
    fun `the readiness probe authenticates against a VncAuth server`() {
        val receivedResponse = AtomicBoolean(false)
        val failure = AtomicReference<Throwable?>(null)
        val server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val worker = Thread {
            try {
                server.use { listener ->
                    listener.soTimeout = 3_000
                    listener.accept().use { socket ->
                        socket.soTimeout = 3_000
                        val inp = DataInputStream(BufferedInputStream(socket.getInputStream()))
                        val out = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))
                        out.write("RFB 003.008\n".toByteArray(Charsets.US_ASCII))
                        out.flush()
                        val version = ByteArray(12)
                        inp.readFully(version)
                        out.write(byteArrayOf(1, 2))
                        out.flush()
                        assertEquals(2, inp.readUnsignedByte())
                        val challenge = ByteArray(16) { (it + 1).toByte() }
                        out.write(challenge)
                        out.flush()
                        val response = ByteArray(16)
                        inp.readFully(response)
                        assertVncResponse("abc12345", challenge, response)
                        receivedResponse.set(response.any { it.toInt() != 0 })
                        out.writeInt(0)
                        out.flush()
                    }
                }
            } catch (e: Throwable) {
                failure.set(e)
            }
        }
        worker.start()
        val ok = VncClient.probeAuth(server.localPort, "abc12345", timeoutMs = 1_500)
        worker.join(3_000)
        assertTrue(ok)
        assertTrue(receivedResponse.get())
        assertNull(failure.get())
    }

    @Test
    fun `the readiness probe rejects a wrong password and a non-VncAuth server`() {
        val wrong = AtomicReference<Throwable?>(null)
        val server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val worker = Thread {
            try {
                server.use { listener ->
                    listener.soTimeout = 3_000
                    listener.accept().use { socket ->
                        socket.soTimeout = 3_000
                        val inp = DataInputStream(BufferedInputStream(socket.getInputStream()))
                        val out = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))
                        out.write("RFB 003.008\n".toByteArray(Charsets.US_ASCII))
                        out.flush()
                        val version = ByteArray(12)
                        inp.readFully(version)
                        out.write(byteArrayOf(1, 2))
                        out.flush()
                        assertEquals(2, inp.readUnsignedByte())
                        out.write(ByteArray(16) { 7 })
                        out.flush()
                        val response = ByteArray(16)
                        inp.readFully(response)
                        assertVncResponse("wrongpass", ByteArray(16) { 7 }, response)
                        out.writeInt(1) // SecurityResult: failed
                        out.flush()
                    }
                }
            } catch (e: Throwable) {
                wrong.set(e)
            }
        }
        worker.start()
        assertFalse(VncClient.probeAuth(server.localPort, "wrongpass", timeoutMs = 1_500))
        worker.join(3_000)
        assertNull(wrong.get())

        val noAuth = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val noAuthWorker = Thread {
            runCatching {
                noAuth.use { listener ->
                    listener.soTimeout = 3_000
                    listener.accept().use { socket ->
                        socket.soTimeout = 3_000
                        val inp = DataInputStream(BufferedInputStream(socket.getInputStream()))
                        val out = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))
                        out.write("RFB 003.008\n".toByteArray(Charsets.US_ASCII))
                        out.flush()
                        val version = ByteArray(12)
                        inp.readFully(version)
                        out.write(byteArrayOf(1, 1)) // None only
                        out.flush()
                    }
                }
            }
        }
        noAuthWorker.start()
        assertFalse(VncClient.probeAuth(noAuth.localPort, "abc12345", timeoutMs = 1_500))
        noAuthWorker.join(3_000)
    }

    /** Independently checks that the VNC response decrypts to the challenge under the bit-reversed key. */
    private fun assertVncResponse(password: String, challenge: ByteArray, response: ByteArray) {
        val raw = password.toByteArray(Charsets.ISO_8859_1)
        val key = ByteArray(8) { i ->
            if (i < raw.size) (Integer.reverse(raw[i].toInt() and 0xFF) ushr 24).toByte() else 0
        }
        val cipher = Cipher.getInstance("DES/ECB/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "DES"))
        assertEquals(challenge.toList(), cipher.doFinal(response).toList())
    }
}
