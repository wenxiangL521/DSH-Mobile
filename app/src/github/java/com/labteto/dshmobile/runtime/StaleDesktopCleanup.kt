package com.labteto.dshmobile.runtime

import com.labteto.dshmobile.runtime.ProcessTable.Companion.SIGKILL
import com.labteto.dshmobile.runtime.ProcessTable.Companion.SIGTERM
import kotlinx.coroutines.delay

/**
 * Cleans a chroot desktop left behind by an earlier app process, using only a root grant the app
 * already has (never asking for one). [cleanup] is a no-op unless [rootGranted] is true and no
 * desktop session is active, verifies the recorded process start time before signaling, sends
 * SIGTERM to its group, waits, escalates to SIGKILL only if it is still alive, and finally clears
 * the pid record only when it still names the same pid and start time.
 */
internal class StaleDesktopCleanup(
    private val layout: RuntimeLayout,
    private val rootGranted: () -> Boolean,
    private val activeSessions: () -> Int,
    private val processAlive: (pid: Int, startTime: Long) -> Boolean,
    private val killGroup: (pid: Int, startTime: Long, signal: Int) -> Unit,
    private val delayMs: suspend (Long) -> Unit = { delay(it) },
    private val timing: Timing = Timing(),
) {
    data class Timing(
        val termGraceMs: Long = 3_000,
        val killGraceMs: Long = 2_000,
        val pollMs: Long = 100,
    )

    data class Result(val pid: Int?, val steps: List<String>)

    suspend fun cleanup(): Result {
        if (!rootGranted()) return Result(null, emptyList())
        if (activeSessions() != 0) return Result(null, emptyList())
        val (pid, startTime) = DesktopPidFile.read(layout) ?: return Result(null, emptyList())
        // Re-check after reading: a desktop start may have taken its lease meanwhile.
        if (activeSessions() != 0) return Result(null, emptyList())
        val steps = ArrayList<String>()
        // killGroup verifies the recorded /proc start time itself, so SIGTERM is a safe no-op when
        // the process already exited or its pid was reused.
        killGroup(pid, startTime, SIGTERM)
        steps += "SIGTERM group $pid"
        if (!awaitGone(pid, startTime, timing.termGraceMs)) {
            if (processAlive(pid, startTime)) {
                killGroup(pid, startTime, SIGKILL)
                steps += "SIGKILL group $pid"
                awaitGone(pid, startTime, timing.killGraceMs)
            }
        }
        // Only removes the record if it still matches; a new desktop's record stays intact.
        DesktopPidFile.clear(layout, pid, startTime)
        return Result(pid, steps)
    }

    private suspend fun awaitGone(pid: Int, startTime: Long, timeoutMs: Long): Boolean {
        if (!processAlive(pid, startTime)) return true
        val poll = timing.pollMs.coerceAtLeast(1L)
        var waited = 0L
        while (waited < timeoutMs) {
            delayMs(poll)
            waited += poll
            if (!processAlive(pid, startTime)) return true
        }
        return !processAlive(pid, startTime)
    }
}

/** True when [pid] is alive and its /proc start time still matches [startTime]. */
internal fun ProcessTable.hasLiveProcess(pid: Int, startTime: Long): Boolean =
    snapshot().any { it.pid == pid && it.startTime == startTime }
