package com.labteto.dshmobile.distribution

import androidx.compose.runtime.Composable

/** Play builds have no built-in harness, so the wire baseline is shown. */
@Composable
fun rememberBuiltInHarnessVersion(): String? = null
