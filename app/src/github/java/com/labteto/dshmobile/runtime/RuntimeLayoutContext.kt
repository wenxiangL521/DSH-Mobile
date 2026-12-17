package com.labteto.dshmobile.runtime

import android.content.Context
import java.io.File

/**
 * The runtime's directories in this app's private storage, matching [RuntimeLayout]'s
 * `noBackupFilesDir/runtime` and `cacheDir/runtime` used by [HarnessRuntimeController].
 */
fun runtimeLayoutFor(context: Context): RuntimeLayout = RuntimeLayout(
    root = File(context.noBackupFilesDir, "runtime"),
    cache = File(context.cacheDir, "runtime"),
)
