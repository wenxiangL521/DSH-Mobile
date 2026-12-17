package com.labteto.dshmobile.distribution

import android.content.Context
import android.net.Uri

/** Google Play has no built-in runtime on this phone, so there is no harness home to stage into. */
@Suppress("UNUSED_PARAMETER")
fun stageLocalPluginArchive(context: Context, uri: Uri): LocalPluginStage =
    LocalPluginStage.Failed(LocalPluginFailure.UNSUPPORTED)
