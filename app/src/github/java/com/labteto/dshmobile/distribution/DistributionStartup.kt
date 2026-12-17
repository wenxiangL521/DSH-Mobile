package com.labteto.dshmobile.distribution

import android.content.Intent
import com.labteto.dshmobile.runtime.RuntimeUpdates
import com.labteto.dshmobile.runtime.workspace.ProjectOperations
import com.labteto.dshmobile.ui.screens.runtime.OpenRuntimeControls
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

/**
 * What the GitHub distribution starts with the process: harness updates, and the projects root.
 *
 * [start] only claims the work; the dependencies (the runtime probe reads `installed.json`, and
 * the projects root scans its directory) are built and started on [Dispatchers.IO], so the
 * application's main thread does no file or runtime setup before the first frame.
 */
@Singleton
class DistributionStartup @Inject constructor(
    // Harness updates: the daily check, the notifications and automatic installs.
    private val runtimeUpdates: Provider<RuntimeUpdates>,
    // Projects of the built-in harness: the Files app's root follows the install.
    private val projects: Provider<ProjectOperations>,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val started = AtomicBoolean(false)

    fun start() {
        if (!started.compareAndSet(false, true)) return
        scope.launch { runtimeUpdates.get().start() }
        scope.launch { projects.get().start() }
    }

    /** Play defers its billing sync here; GitHub already runs its work in the background. */
    fun startAfterFirstFrame() = Unit
}

/** A harness update notification was tapped: the activity is asked to open its control page. */
fun handleDistributionIntent(intent: Intent?) = OpenRuntimeControls.from(intent)
