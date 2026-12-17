package com.labteto.dshmobile.runtime

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.labteto.dshmobile.connection.ConnectionManager
import com.labteto.dshmobile.connection.HostsStore
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/**
 * Light, app-scoped singletons for screens that only need to read the built-in harness's state or
 * connection. Reading these must not build [BuiltInHarnessHost].
 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface BuiltInRuntimeEntryPoint {
    fun lazyBuiltInHarness(): LazyBuiltInHarness
    fun connectionManager(): ConnectionManager
    fun hostsStore(): HostsStore
}

fun builtInRuntimeEntryPoint(context: Context): BuiltInRuntimeEntryPoint =
    EntryPointAccessors.fromApplication(context.applicationContext, BuiltInRuntimeEntryPoint::class.java)

@Composable
fun rememberBuiltInRuntimeEntryPoint(): BuiltInRuntimeEntryPoint {
    val appContext = LocalContext.current.applicationContext
    return remember(appContext) { builtInRuntimeEntryPoint(appContext) }
}
