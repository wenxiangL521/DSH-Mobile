package com.labteto.dshmobile.runtime

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RuntimeUpdateGateTest {

    private val now = 10_000_000_000L

    @Test
    fun `automatic check needs an installed runtime, the switch, and the interval`() {
        assertTrue(due(installed = true, enabled = true, lastCheckAt = 0L))
        assertFalse(due(installed = false, enabled = true, lastCheckAt = 0L))
        assertFalse(due(installed = true, enabled = false, lastCheckAt = 0L))

        // Just inside the interval: not due; exactly at it: due.
        assertFalse(due(installed = true, enabled = true, lastCheckAt = now - RuntimeUpdateCoordinator.CHECK_INTERVAL_MS + 1))
        assertTrue(due(installed = true, enabled = true, lastCheckAt = now - RuntimeUpdateCoordinator.CHECK_INTERVAL_MS))
    }

    @Test
    fun `a clock that moved backwards counts as due`() {
        assertTrue(due(installed = true, enabled = true, lastCheckAt = now + 1))
    }

    private fun due(installed: Boolean, enabled: Boolean, lastCheckAt: Long) = RuntimeUpdateGate.automaticCheckDue(
        installed = installed,
        updateCheckEnabled = enabled,
        lastCheckAt = lastCheckAt,
        now = now,
    )
}
