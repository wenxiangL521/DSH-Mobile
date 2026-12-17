package com.labteto.dshmobile.runtime

import android.content.Context
import android.net.ConnectivityManager
import com.labteto.dshmobile.ui.screens.connect.BuiltInHarness
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

/**
 * The built-in harness as [BuiltInHarness], without building [BuiltInHarnessHost] until something
 * really needs it.
 *
 * The app process starts with the application and the first screen; constructing the host builds
 * [HarnessRuntimeController] and its engine, installer and supervisor. This facade answers the
 * screens' initial questions from [RuntimeInstallProbe] alone (supported, installed, stopped) and
 * creates the real host on the first call to [host]. Once created, the host's state is mirrored into
 * [state] and [RuntimeUpdates.onHostReady] starts the update coordinator.
 */
@Singleton
class LazyBuiltInHarness @Inject constructor(
    @ApplicationContext private val context: Context,
    private val hostProvider: Provider<BuiltInHarnessHost>,
    private val runtimeUpdatesProvider: Provider<RuntimeUpdates>,
) : BuiltInHarness {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val probe = RuntimeInstallProbe(runtimeLayoutFor(context))
    private val system = AndroidRuntimeSystem(context)

    private val _state = MutableStateFlow(
        BuiltInHarnessState(runtime = probe.initialState(system.unsupportedReason())),
    )
    override val state: StateFlow<BuiltInHarnessState> = _state.asStateFlow()

    @Volatile
    private var hostInstance: BuiltInHarnessHost? = null

    private val lock = Any()

    /** The real host, created once on first real use. Call on the main thread when creating it. */
    fun host(): BuiltInHarnessHost {
        hostInstance?.let { return it }
        val created = synchronized(lock) {
            hostInstance?.let { return it }
            val fresh = hostProvider.get()
            hostInstance = fresh
            // Publish the host's current state before returning, then follow it for the process.
            _state.value = fresh.state.value
            scope.launch { fresh.state.collect { _state.value = it } }
            fresh
        }
        // Notify outside the lock; the coordinator is started asynchronously and idempotently.
        scope.launch { runCatching { runtimeUpdatesProvider.get().onHostReady() } }
        return created
    }

    /** The host if it has already been built, without creating it. */
    fun hostOrNull(): BuiltInHarnessHost? = hostInstance

    fun isHostCreated(): Boolean = hostInstance != null

    /** The current runtime state without forcing the host to exist. */
    fun currentRuntime(): RuntimeState = hostInstance?.controller?.state?.value ?: _state.value.runtime

    /** Whether the built-in harness served [port] in this process (only possible once the host exists). */
    fun servedThisProcess(port: Int): Boolean {
        val host = hostInstance ?: return false
        if (host.servedThisProcess(port)) return true
        // The host was built after the controller was already running (for example through a direct
        // controller user); the host's own follow collector may not have seen Running yet.
        val runtime = host.controller.state.value
        return runtime is RuntimeState.Running && runtime.port == port
    }

    /** Whether a download now would count against a data plan; read locally, without the host. */
    fun isMetered(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        return cm.isActiveNetworkMetered
    }

    override fun setUp(port: Int) = host().setUp(port)

    override fun start(port: Int) = host().start(port)

    override fun stop() = host().stop()

    override fun restart() = host().restart()
}
