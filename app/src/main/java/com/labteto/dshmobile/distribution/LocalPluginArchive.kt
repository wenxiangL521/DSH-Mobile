package com.labteto.dshmobile.distribution

import android.content.Context
import android.net.Uri
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.util.zip.GZIPInputStream
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Result of staging a local .tgz plugin package for the built-in harness. */
sealed interface LocalPluginStage {
    data class Ready(val archive: StagedLocalPluginArchive) : LocalPluginStage
    data class Failed(val failure: LocalPluginFailure) : LocalPluginStage
}

enum class LocalPluginFailure { INVALID, TOO_LARGE, READ_FAILED, UNSUPPORTED }

data class LocalPluginArchiveMeta(val name: String, val version: String)

class LocalPluginArchiveException(val failure: LocalPluginFailure) : Exception(failure.name)

/** An npm plugin tarball copied into the built-in runtime's DSH home. */
data class StagedLocalPluginArchive(
    val name: String,
    val version: String,
    /** Path inside the built-in harness guest (/root/.dsh/profiles/web/.dsh-go-imports/...). */
    val spec: String,
    /** Directory on the phone holding package.tgz; kept after a successful install. */
    val directory: File?,
) {
    fun discard() {
        runCatching { directory?.deleteRecursively() }
    }
}


internal const val LOCAL_PLUGIN_ARCHIVE_MAX_BYTES = 32L * 1024 * 1024
internal const val LOCAL_PLUGIN_TAR_MAX_BYTES = 128L * 1024 * 1024
internal const val LOCAL_PLUGIN_MANIFEST_MAX_BYTES = 128 * 1024
private val pluginNamePattern = Regex("^(?:@[a-z0-9][a-z0-9._-]*/)?[a-z0-9][a-z0-9._-]*$")
private val pluginVersionPattern = Regex("^[0-9]+\\.[0-9]+\\.[0-9]+(?:-[0-9A-Za-z.-]+)?(?:\\+[0-9A-Za-z.-]+)?$")

/**
 * Validate an npm package tarball the way the local plugin import expects: gzip-compressed tar,
 * every entry under package/, no links or traversal, exactly one package/package.json declaring a
 * valid name, version and dsh.bundle. Reads the archive without extracting other files.
 */
internal fun validateLocalPluginArchive(file: File): LocalPluginArchiveMeta {
    if (file.length() <= 0L) throw LocalPluginArchiveException(LocalPluginFailure.INVALID)
    if (file.length() > LOCAL_PLUGIN_ARCHIVE_MAX_BYTES) throw LocalPluginArchiveException(LocalPluginFailure.TOO_LARGE)
    var manifest: ByteArray? = null
    try {
        GZIPInputStream(BufferedInputStream(FileInputStream(file))).use { input ->
            val header = ByteArray(512)
            var total = 0L
            fun account(bytes: Long) {
                total += bytes
                if (total > LOCAL_PLUGIN_TAR_MAX_BYTES) throw LocalPluginArchiveException(LocalPluginFailure.TOO_LARGE)
            }
            fun readFully(buffer: ByteArray, length: Int): Boolean {
                var offset = 0
                while (offset < length) {
                    val read = input.read(buffer, offset, length - offset)
                    if (read < 0) return false
                    offset += read
                }
                account(length.toLong())
                return true
            }
            var entryCount = 0
            while (true) {
                val filled = readFully(header, 512)
                if (!filled) break
                if (header.all { it.toInt() == 0 }) break
                entryCount++
                if (entryCount > 4096) throw LocalPluginArchiveException(LocalPluginFailure.INVALID)
                val name = tarString(header, 0, 100)
                val prefix = tarString(header, 345, 155)
                val fullName = if (prefix.isBlank()) name else "$prefix/$name"
                val type = header[156].toInt().toChar()
                val isFile = type == '0' || type == '\u0000'
                val isDirectory = type == '5'
                if (!isFile && !isDirectory) throw LocalPluginArchiveException(LocalPluginFailure.INVALID)
                if (fullName.contains('\\') || fullName.startsWith("/") || fullName.isBlank()) {
                    throw LocalPluginArchiveException(LocalPluginFailure.INVALID)
                }
                val parts = fullName.split('/').filter { it.isNotEmpty() }
                if (parts.isEmpty() || parts.first() != "package" || parts.any { it == "." || it == ".." }) {
                    throw LocalPluginArchiveException(LocalPluginFailure.INVALID)
                }
                val size = tarOctal(header, 124, 12)
                if (size < 0 || size > LOCAL_PLUGIN_TAR_MAX_BYTES) throw LocalPluginArchiveException(LocalPluginFailure.TOO_LARGE)
                val padded = (size + 511L) / 512L * 512L
                val isManifest = parts.size == 2 && parts[0] == "package" && parts[1] == "package.json"
                if (isManifest) {
                    if (!isFile || manifest != null || size !in 1..LOCAL_PLUGIN_MANIFEST_MAX_BYTES) {
                        throw LocalPluginArchiveException(LocalPluginFailure.INVALID)
                    }
                    val bytes = ByteArray(size.toInt())
                    if (!readFully(bytes, bytes.size)) throw LocalPluginArchiveException(LocalPluginFailure.INVALID)
                    manifest = bytes
                    val padding = (padded - size).toInt()
                    if (padding > 0) {
                        val skip = ByteArray(512)
                        if (!readFully(skip, padding)) throw LocalPluginArchiveException(LocalPluginFailure.INVALID)
                    }
                } else {
                    var remaining = padded
                    val skip = ByteArray(512)
                    while (remaining > 0) {
                        val step = minOf(remaining, 512L).toInt()
                        if (!readFully(skip, step)) throw LocalPluginArchiveException(LocalPluginFailure.INVALID)
                        remaining -= step
                    }
                }
            }
        }
    } catch (failure: LocalPluginArchiveException) {
        throw failure
    } catch (_: Exception) {
        throw LocalPluginArchiveException(LocalPluginFailure.INVALID)
    }
    val bytes = manifest ?: throw LocalPluginArchiveException(LocalPluginFailure.INVALID)
    val manifestObject = try {
        Json.parseToJsonElement(bytes.decodeToString()).jsonObject
    } catch (_: Exception) {
        throw LocalPluginArchiveException(LocalPluginFailure.INVALID)
    }
    val name = manifestObject["name"]?.jsonPrimitive?.contentOrNull ?: throw invalid()
    val version = manifestObject["version"]?.jsonPrimitive?.contentOrNull ?: throw invalid()
    val dsh = manifestObject["dsh"] as? JsonObject ?: throw invalid()
    if (name.length > 214 || !pluginNamePattern.matches(name)) throw invalid()
    if (version.length > 256 || !pluginVersionPattern.matches(version)) throw invalid()
    if (dsh["bundle"] !is JsonObject) throw invalid()
    return LocalPluginArchiveMeta(name, version)
}

private fun invalid() = LocalPluginArchiveException(LocalPluginFailure.INVALID)

private fun tarString(bytes: ByteArray, offset: Int, length: Int): String {
    var end = offset
    val limit = offset + length
    while (end < limit && bytes[end].toInt() != 0) end++
    return bytes.decodeToString(startIndex = offset, endIndex = end)
}

private fun tarOctal(bytes: ByteArray, offset: Int, length: Int): Long {
    val text = tarString(bytes, offset, length).trim().trimEnd('\u0000')
    if (text.isEmpty()) return 0L
    return try {
        java.lang.Long.parseLong(text, 8)
    } catch (_: NumberFormatException) {
        throw LocalPluginArchiveException(LocalPluginFailure.INVALID)
    }
}
