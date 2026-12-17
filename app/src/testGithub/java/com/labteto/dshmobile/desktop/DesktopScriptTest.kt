package com.labteto.dshmobile.desktop

import com.labteto.dshmobile.runtime.RuntimeLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DesktopScriptTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun layout() = RuntimeLayout(File(tmp.root, "runtime"), File(tmp.root, "cache"))

    @Test
    fun `start script is written once and rewritten when stale`() {
        val layout = layout()
        val script = File(layout.home, ".dshm/start-desktop.sh")
        assertFalse(script.exists())
        assertTrue(DesktopFiles.writeScript(layout))
        assertTrue(script.isFile)
        assertEquals(DesktopFiles.SCRIPT, script.readText())
        assertFalse(DesktopFiles.writeScript(layout))
        script.writeText("stale\n")
        assertTrue(DesktopFiles.writeScript(layout))
        assertEquals(DesktopFiles.SCRIPT, script.readText())
    }

    @Test
    fun `start script leaves per-device state to bind mounts and keeps the rc seed check`() {
        val layout = layout()
        DesktopFiles.writeScript(layout)
        val script = File(layout.home, ".dshm/start-desktop.sh").readText()
        assertFalse(script.contains("/etc/machine-id"))
        assertFalse(script.contains("/etc/passwd"))
        assertFalse(script.contains("/var/lib/openbox"))
        assertTrue(script.contains("[ ! -s /root/.config/openbox/rc.xml ]"))
        assertTrue(script.contains("/usr/bin/dbus-launch --exit-with-session /usr/bin/startlxqt"))
    }

    @Test
    fun `start script parses with sh -n when sh is available`() {
        val sh = File("/bin/sh")
        assumeTrue("/bin/sh is available", sh.isFile && sh.canExecute())
        val layout = layout()
        DesktopFiles.writeScript(layout)
        val script = File(layout.home, ".dshm/start-desktop.sh")
        val process = ProcessBuilder(sh.path, "-n", script.path)
            .redirectErrorStream(true)
            .start()
        val output = process.inputStream.bufferedReader().use { it.readText() }
        val code = process.waitFor()
        assertEquals("sh -n failed: $output", 0, code)
    }
}
