package com.labteto.dshmobile.connection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HostReleaseParseTest {
    @Test
    fun `reads the release from the boot graph`() {
        val html = """<html><head><script>globalThis["__DSH_BOOT__"] = {"rev":"x","release":{"version":"0.3.0-rc.2","commit":"abc"},"entries":[]}</script></head></html>"""
        assertEquals("0.3.0-rc.2", hostReleaseFromIndex(html))
    }

    @Test
    fun `an index without the boot graph has no version`() {
        assertNull(hostReleaseFromIndex("<html><body>Connect to this Host</body></html>"))
    }
}
