package com.labteto.dshmobile.distribution

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.labteto.dshmobile.runtime.runtimeLayoutFor
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Copy a phone-picked .tgz into the built-in runtime's DSH home and return the guest path the
 * harness plugin manager can install. Only applies to the built-in harness; remote and Termux hosts
 * have no filesystem shared with the app.
 */
fun stageLocalPluginArchive(context: Context, uri: Uri): LocalPluginStage {
    val displayName = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()
    if (displayName != null && !displayName.lowercase().endsWith(".tgz")) {
        return LocalPluginStage.Failed(LocalPluginFailure.INVALID)
    }
    val layout = runtimeLayoutFor(context)
    if (!layout.home.isDirectory) return LocalPluginStage.Failed(LocalPluginFailure.UNSUPPORTED)
    val imports = File(layout.home, ".dsh/profiles/web/.dsh-go-imports")
    if (!imports.isDirectory && !imports.mkdirs()) return LocalPluginStage.Failed(LocalPluginFailure.READ_FAILED)
    val stagedDirectory = File(imports, "import-" + UUID.randomUUID().toString())
    if (!stagedDirectory.mkdirs()) return LocalPluginStage.Failed(LocalPluginFailure.READ_FAILED)
    val archive = File(stagedDirectory, "package.tgz")
    try {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw java.io.IOException("no input stream")
        input.use { source ->
            FileOutputStream(archive).use { output ->
                val buffer = ByteArray(64 * 1024)
                var copied = 0L
                while (true) {
                    val read = source.read(buffer)
                    if (read < 0) break
                    copied += read
                    if (copied > LOCAL_PLUGIN_ARCHIVE_MAX_BYTES) {
                        throw LocalPluginArchiveException(LocalPluginFailure.TOO_LARGE)
                    }
                    output.write(buffer, 0, read)
                }
            }
        }
        val meta = validateLocalPluginArchive(archive)
        val guestSpec = "/root/.dsh/profiles/web/.dsh-go-imports/" + stagedDirectory.name + "/package.tgz"
        return LocalPluginStage.Ready(
            StagedLocalPluginArchive(
                name = meta.name,
                version = meta.version,
                spec = guestSpec,
                directory = stagedDirectory,
            ),
        )
    } catch (failure: LocalPluginArchiveException) {
        stagedDirectory.deleteRecursively()
        return LocalPluginStage.Failed(failure.failure)
    } catch (_: Exception) {
        stagedDirectory.deleteRecursively()
        return LocalPluginStage.Failed(LocalPluginFailure.READ_FAILED)
    }
}
