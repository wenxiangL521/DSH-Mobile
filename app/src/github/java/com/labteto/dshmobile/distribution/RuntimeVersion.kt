package com.labteto.dshmobile.distribution

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.labteto.dshmobile.runtime.rememberBuiltInRuntimeEntryPoint

/**
 * Installed built-in harness version, read without constructing the host. Null when the runtime
 * is not installed yet (the app then shows its wire baseline).
 */
@Composable
fun rememberBuiltInHarnessVersion(): String? {
    val harness = rememberBuiltInRuntimeEntryPoint().lazyBuiltInHarness()
    val state by harness.state.collectAsStateWithLifecycle()
    return state.installed?.harnessVersion
}
