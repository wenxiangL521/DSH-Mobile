package com.labteto.dshmobile.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DesktopPidFileTest {
    private fun layout(temp: File) = RuntimeLayout(File(temp, "root"), File(temp, "cache"))

    @Test
    fun `desktop pid record round trips and only clears when the session matches`() {
        val temp = File(System.getProperty("java.io.tmpdir"), "dshm-desktop-pid-" + System.nanoTime())
        try {
            val layout = layout(temp)
            DesktopPidFile.write(layout, 4242, 987654321L)
            assertEquals(4242 to 987654321L, DesktopPidFile.read(layout))
            assertTrue(DesktopPidFile.file(layout).isFile)

            DesktopPidFile.clear(layout, pid = 1111, startTime = 987654321L)
            assertEquals(4242 to 987654321L, DesktopPidFile.read(layout))
            DesktopPidFile.clear(layout, pid = 4242, startTime = 1L)
            assertEquals(4242 to 987654321L, DesktopPidFile.read(layout))

            DesktopPidFile.clear(layout, pid = 4242, startTime = 987654321L)
            assertNull(DesktopPidFile.read(layout))
            DesktopPidFile.write(layout, 1, 5)
            DesktopPidFile.write(layout, 4242, 0)
            assertNull(DesktopPidFile.read(layout))

            DesktopPidFile.file(layout).writeText("not a pid")
            assertNull(DesktopPidFile.read(layout))
        } finally {
            temp.deleteRecursively()
        }
    }
}
