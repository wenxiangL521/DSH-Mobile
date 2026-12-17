package com.labteto.dshmobile.runtime

/**
 * The cheap first check for an automatic harness update check, before the host and coordinator
 * exist. Mirrors the preconditions of [RuntimeUpdateCoordinator.onAppOpen] / [onBackground]:
 * a runtime is installed, the app's update switch is on, and the last check is at least
 * [RuntimeUpdateCoordinator.CHECK_INTERVAL_MS] old (or the clock moved backwards).
 */
internal object RuntimeUpdateGate {
    fun automaticCheckDue(
        installed: Boolean,
        updateCheckEnabled: Boolean,
        lastCheckAt: Long,
        now: Long,
        intervalMs: Long = RuntimeUpdateCoordinator.CHECK_INTERVAL_MS,
    ): Boolean = installed && updateCheckEnabled && shouldCheck(now, lastCheckAt, intervalMs)
}
