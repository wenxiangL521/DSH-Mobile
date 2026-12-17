package com.labteto.dshmobile.distribution

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The first-frame hold on the app's automatic update check. */
class AutoUpdateCheckGateTest {

    @Test
    fun `a resume before the first frame is deferred until the frame is drawn`() {
        val gate = AutoUpdateCheckGate()
        assertFalse(gate.onResume())
        assertTrue(gate.onFirstFrame())
        assertFalse("the deferred check runs once", gate.onFirstFrame())
        assertTrue("a later foreground return checks immediately", gate.onResume())
    }

    @Test
    fun `a resume after the first frame checks immediately`() {
        val gate = AutoUpdateCheckGate()
        assertFalse("no check runs before the app is resumed", gate.onFirstFrame())
        assertTrue(gate.onResume())
    }
}
