package com.labteto.dshmobile.runtime

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopLeaseTrackerTest {
    @Test
    fun `starting window closes when the pid is retained and duplicate calls are ignored`() {
        val tracker = DesktopLeaseTracker()
        assertFalse(tracker.protectsStartingChild())
        tracker.begin()
        assertTrue(tracker.protectsStartingChild())

        assertTrue(tracker.retain(4242))
        assertFalse(tracker.protectsStartingChild())
        // A duplicate retain must not consume anything else or underflow.
        assertFalse(tracker.retain(4242))
        assertFalse(tracker.protectsStartingChild())
        assertFalse(tracker.retain(1))

        assertTrue(tracker.release(4242))
        assertFalse(tracker.release(4242))
        assertTrue(tracker.end())
        assertFalse(tracker.end())
        assertFalse(tracker.protectsStartingChild())
    }

    @Test
    fun `an old retained session ending does not clear a new session's starting protection`() {
        val tracker = DesktopLeaseTracker()
        tracker.begin()
        assertTrue(tracker.retain(100))

        tracker.begin()
        assertTrue(tracker.protectsStartingChild())

        // Old session's release+end happens while the new session is still waiting for its pid.
        assertTrue(tracker.release(100))
        assertTrue(tracker.end())
        assertTrue(tracker.protectsStartingChild())

        assertTrue(tracker.retain(200))
        assertFalse(tracker.protectsStartingChild())
        assertTrue(tracker.release(200))
        assertTrue(tracker.end())
    }

    @Test
    fun `duplicate retain cannot close another session's starting window`() {
        val tracker = DesktopLeaseTracker()
        tracker.begin()
        tracker.begin()
        assertTrue(tracker.retain(100))
        assertTrue(tracker.protectsStartingChild())
        assertFalse(tracker.retain(100))
        assertTrue(tracker.protectsStartingChild())

        assertTrue(tracker.release(100))
        assertTrue(tracker.end())
        assertTrue(tracker.protectsStartingChild())
        assertTrue(tracker.retain(200))
        assertFalse(tracker.protectsStartingChild())
        assertTrue(tracker.release(200))
        assertTrue(tracker.end())
    }

    @Test
    fun `a failed start ending before its pid clears the window`() {
        val tracker = DesktopLeaseTracker()
        tracker.begin()
        tracker.begin()
        assertTrue(tracker.end())
        assertTrue(tracker.protectsStartingChild())
        assertTrue(tracker.end())
        assertFalse(tracker.protectsStartingChild())
    }

    @Test
    fun `a surplus end is rejected and resets the window`() {
        val tracker = DesktopLeaseTracker()
        assertFalse(tracker.end())
        tracker.begin()
        assertTrue(tracker.protectsStartingChild())
        assertTrue(tracker.end())
        assertFalse(tracker.end())
        assertFalse(tracker.protectsStartingChild())

        tracker.begin()
        assertTrue(tracker.protectsStartingChild())
        tracker.reset()
        assertFalse(tracker.protectsStartingChild())
    }

    @Test
    fun `ending without release still clears the last lease fallback`() {
        val tracker = DesktopLeaseTracker()
        tracker.begin()
        assertTrue(tracker.retain(4242))
        assertTrue(tracker.end())
        assertFalse(tracker.protectsStartingChild())

        tracker.begin()
        assertTrue(tracker.protectsStartingChild())
        assertTrue(tracker.retain(4243))
        assertFalse(tracker.protectsStartingChild())
        assertTrue(tracker.release(4243))
        assertTrue(tracker.end())
    }
}
