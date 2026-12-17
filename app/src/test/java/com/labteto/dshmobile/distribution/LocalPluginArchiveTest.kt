package com.labteto.dshmobile.distribution

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.util.zip.GZIPOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class LocalPluginArchiveTest {
    private fun header(name: String, size: Int, type: Char): ByteArray {
        val h = ByteArray(512)
        fun put(offset: Int, value: String) {
            val bytes = value.toByteArray(Charsets.UTF_8)
            bytes.copyInto(h, offset, 0, minOf(bytes.size, 512 - offset))
        }
        put(0, name)
        put(100, "0000644\u0000")
        put(108, "0000000\u0000")
        put(116, "0000000\u0000")
        put(124, size.toString(8).padStart(11, '0') + "\u0000")
        put(136, "00000000000\u0000")
        for (i in 148 until 156) h[i] = ' '.code.toByte()
        h[156] = type.code.toByte()
        put(257, "ustar\u0000")
        put(263, "00")
        var sum = 0
        for (b in h) sum += b.toInt() and 0xff
        put(148, sum.toString(8).padStart(6, '0') + "\u0000 ")
        return h
    }

    private fun tarball(entries: List<Triple<String, ByteArray, Char>>): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { gz ->
            for ((name, data, type) in entries) {
                gz.write(header(name, data.size, type))
                gz.write(data)
                val pad = (512 - data.size % 512) % 512
                if (pad > 0) gz.write(ByteArray(pad))
            }
            gz.write(ByteArray(1024))
        }
        return out.toByteArray()
    }

    private fun writeTmp(bytes: ByteArray): File =
        Files.createTempFile("plugin-test", ".tgz").toFile().apply { writeBytes(bytes) }

    private val manifest = """{"name":"@acme/dsh-demo","version":"1.2.3","dsh":{"bundle":{}}}""".toByteArray()

    @Test fun validTarballReturnsNameAndVersion() {
        val file = writeTmp(
            tarball(
                listOf(
                    Triple("package/package.json", manifest, '0'),
                    Triple("package/index.js", "module.exports = {};".toByteArray(), '0'),
                ),
            ),
        )
        val meta = validateLocalPluginArchive(file)
        assertEquals("@acme/dsh-demo", meta.name)
        assertEquals("1.2.3", meta.version)
        file.delete()
    }

    @Test fun missingBundleIsInvalid() {
        val file = writeTmp(tarball(listOf(Triple("package/package.json", """{"name":"demo","version":"1.0.0"}""".toByteArray(), '0'))))
        val error = assertThrows(LocalPluginArchiveException::class.java) { validateLocalPluginArchive(file) }
        assertEquals(LocalPluginFailure.INVALID, error.failure)
        file.delete()
    }

    @Test fun symlinkIsInvalid() {
        val file = writeTmp(
            tarball(
                listOf(
                    Triple("package/package.json", manifest, '0'),
                    Triple("package/link", "target".toByteArray(), '2'),
                ),
            ),
        )
        val error = assertThrows(LocalPluginArchiveException::class.java) { validateLocalPluginArchive(file) }
        assertEquals(LocalPluginFailure.INVALID, error.failure)
        file.delete()
    }

    @Test fun pathTraversalIsInvalid() {
        val file = writeTmp(
            tarball(
                listOf(
                    Triple("package/package.json", manifest, '0'),
                    Triple("package/../evil", "x".toByteArray(), '0'),
                ),
            ),
        )
        val error = assertThrows(LocalPluginArchiveException::class.java) { validateLocalPluginArchive(file) }
        assertEquals(LocalPluginFailure.INVALID, error.failure)
        file.delete()
    }
}
