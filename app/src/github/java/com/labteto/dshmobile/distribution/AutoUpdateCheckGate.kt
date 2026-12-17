package com.labteto.dshmobile.distribution

/**
 * Decides when the GitHub [UpdatesHost] runs the automatic app update check.
 *
 * UpdateChecker already rate-limits the check (six hours, the update-check switch, dismissed
 * releases). This gate handles only the very first composition: its check waits until the first
 * frame is drawn, while every later return to the foreground passes straight through. Either the
 * first RESUMED callback or the first frame may arrive first; exactly one of them releases the
 * deferred check.
 */
internal class AutoUpdateCheckGate {
    private var firstFrameSeen = false
    private var resumedBeforeFirstFrame = false

    /** Called on every RESUMED entry. Returns whether an automatic check should run now. */
    fun onResume(): Boolean {
        if (!firstFrameSeen) {
            resumedBeforeFirstFrame = true
            return false
        }
        return true
    }

    /** Called once after the first frame. Returns whether to run the check deferred from resume. */
    fun onFirstFrame(): Boolean {
        firstFrameSeen = true
        val due = resumedBeforeFirstFrame
        resumedBeforeFirstFrame = false
        return due
    }
}
