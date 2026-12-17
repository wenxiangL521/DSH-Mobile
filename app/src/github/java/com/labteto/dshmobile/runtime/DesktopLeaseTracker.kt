package com.labteto.dshmobile.runtime

/**
 * Counts desktop leases that have been taken but whose process id has not been registered yet.
 *
 * The harness stale sweep leaves direct children of the app alone while a guest command is
 * starting, before its first output line reports its pid. A running desktop must not keep that
 * exemption for hours: once [retain] records its pid, only that pid stays protected through
 * [GuestCommandRunner]'s external pid set, and [protectsStartingChild] turns false.
 *
 * Calls are synchronized because the desktop reader coroutine (retain), the stop path (release)
 * and a failing start (end) can overlap. An old retained session ending while a new session is
 * still waiting for its pid must not consume the new session's starting window; a [release]
 * followed by [end] records that the ending lease already had a pid.
 */
internal class DesktopLeaseTracker {
    private val lock = Any()
    private var sessions = 0
    private var startingWithoutPid = 0
    private var withPid = 0
    private var releasedAwaitingEnd = 0
    private val retainedPids = HashSet<Int>()

    /** A desktop lease was taken; it starts unprotected by pid until [retain]. */
    fun begin() {
        synchronized(lock) {
            sessions++
            startingWithoutPid++
        }
    }

    /**
     * Register [pid] for a starting lease. Returns true when it was newly retained; a duplicate
     * call for the same pid (or a pid outside any active lease) changes nothing, so the starting
     * window is consumed at most once.
     */
    fun retain(pid: Int): Boolean {
        if (pid <= 1) return false
        synchronized(lock) {
            if (sessions <= 0) return false
            if (!retainedPids.add(pid)) return false
            if (startingWithoutPid > 0) {
                startingWithoutPid--
                withPid++
            }
            return true
        }
    }

    /**
     * [pid] was handed back just before the lease ends ([DesktopManager.releaseSession] calls
     * release then end). Remember that the next [end] belongs to a lease that had a pid.
     * Duplicate or unknown releases are ignored.
     */
    fun release(pid: Int): Boolean {
        if (pid <= 1) return false
        synchronized(lock) {
            if (!retainedPids.remove(pid)) return false
            if (withPid > 0) {
                withPid--
                releasedAwaitingEnd++
            }
            return true
        }
    }

    /**
     * End one lease. Returns false for a surplus end (no active lease), which must not release a
     * RuntimeEngine guest lease. When the last lease ends every counter and pid is cleared as a
     * fallback, in case a start failed before its pid was ever reported.
     */
    fun end(): Boolean = synchronized(lock) {
        if (sessions <= 0) {
            resetLocked()
            false
        } else {
            sessions--
            when {
                releasedAwaitingEnd > 0 -> releasedAwaitingEnd--
                startingWithoutPid > 0 -> startingWithoutPid--
                withPid > 0 -> withPid--
            }
            if (sessions == 0) resetLocked()
            true
        }
    }

    /** True only while an active desktop lease has not registered its pid yet. */
    fun protectsStartingChild(): Boolean = synchronized(lock) { startingWithoutPid > 0 }

    /** Drop all trackers after a surplus end, without touching RuntimeEngine's guest counter. */
    fun reset() {
        synchronized(lock) { resetLocked() }
    }

    private fun resetLocked() {
        sessions = 0
        startingWithoutPid = 0
        withPid = 0
        releasedAwaitingEnd = 0
        retainedPids.clear()
    }
}
