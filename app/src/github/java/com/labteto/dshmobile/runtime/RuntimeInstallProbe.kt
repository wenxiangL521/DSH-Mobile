package com.labteto.dshmobile.runtime

/**
 * Reads what is on the device without building [RuntimeEngine] or [HarnessRuntimeController].
 *
 * Mirrors the engine's initial state: a platform that cannot run the runtime is [RuntimeState.NotSupported],
 * otherwise a readable `installed.json` means [RuntimeState.Stopped], and no record means
 * [RuntimeState.NotInstalled]. Used by the lazy host facade, the update gate and the projects root
 * setup so none of them constructs the runtime just to ask this.
 */
class RuntimeInstallProbe(private val layout: RuntimeLayout) {
    private val store = InstalledStore(layout)

    fun initialState(unsupported: RuntimeUnsupported?): RuntimeState {
        if (unsupported != null) return RuntimeState.NotSupported(unsupported)
        val record = store.read() ?: return RuntimeState.NotInstalled
        return RuntimeState.Stopped(record.toInstalledRuntime())
    }

    fun installedRuntime(): InstalledRuntime? = store.read()?.toInstalledRuntime()
}
