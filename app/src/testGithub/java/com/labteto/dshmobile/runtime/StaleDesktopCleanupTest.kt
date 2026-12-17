package com.labteto.dshmobile.runtime

import com.labteto.dshmobile.runtime.ProcessTable.Companion.SIGKILL
import com.labteto.dshmobile.runtime.ProcessTable.Companion.SIGTERM
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class StaleDesktopCleanupTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun layout() = RuntimeLayout(File(tmp.root, "root"), File(tmp.root, "cache"))

    private fun cleaner(
        layout: RuntimeLayout,
        rootGranted: () -> Boolean = { true },
        sessions: () -> Int = { 0 },
        alive: (Int, Long) -> Boolean = { _, _ -> false },
        killGroup: (Int, Long, Int) -> Unit = { _, _, _ -> },
    ) = StaleDesktopCleanup(
        layout = layout,
        rootGranted = rootGranted,
        activeSessions = sessions,
        processAlive = alive,
        killGroup = killGroup,
        delayMs = {},
        timing = StaleDesktopCleanup.Timing(termGraceMs = 300, killGraceMs = 200, pollMs = 100),
    )

    @Test
    fun `does nothing without a root grant that already exists`() = runTest {
        val layout = layout()
        DesktopPidFile.write(layout, 4242, 987654L)
        val kills = ArrayList<Triple<Int, Long, Int>>()
        val result = cleaner(layout, rootGranted = { false }, alive = { _, _ -> true }, killGroup = { pid, start, signal ->
            kills += Triple(pid, start, signal)
        }).cleanup()

        assertNull(result.pid)
        assertTrue(kills.isEmpty())
        assertEquals(4242 to 987654L, DesktopPidFile.read(layout))
    }

    @Test
    fun `does nothing while a desktop session is active`() = runTest {
        val layout = layout()
        DesktopPidFile.write(layout, 4242, 987654L)
        val kills = ArrayList<Triple<Int, Long, Int>>()
        val result = cleaner(layout, sessions = { 1 }, alive = { _, _ -> true }, killGroup = { pid, start, signal ->
            kills += Triple(pid, start, signal)
        }).cleanup()

        assertNull(result.pid)
        assertTrue(kills.isEmpty())
        assertEquals(4242 to 987654L, DesktopPidFile.read(layout))
    }

    @Test
    fun `sends SIGTERM then SIGKILL only when still alive and clears the record`() = runTest {
        val layout = layout()
        DesktopPidFile.write(layout, 4242, 987654L)
        var alive = true
        val kills = ArrayList<Triple<Int, Long, Int>>()
        val result = cleaner(layout, alive = { _, _ -> alive }, killGroup = { pid, start, signal ->
            kills += Triple(pid, start, signal)
            if (signal == SIGKILL) alive = false
        }).cleanup()

        assertEquals(listOf(Triple(4242, 987654L, SIGTERM), Triple(4242, 987654L, SIGKILL)), kills)
        assertEquals(4242, result.pid)
        assertEquals(listOf("SIGTERM group 4242", "SIGKILL group 4242"), result.steps)
        assertNull(DesktopPidFile.read(layout))
    }

    @Test
    fun `SIGTERM alone is enough when the process exits in time`() = runTest {
        val layout = layout()
        DesktopPidFile.write(layout, 4242, 987654L)
        var alive = true
        val kills = ArrayList<Triple<Int, Long, Int>>()
        val result = cleaner(layout, alive = { _, _ -> alive }, killGroup = { pid, start, signal ->
            kills += Triple(pid, start, signal)
            if (signal == SIGTERM) alive = false
        }).cleanup()

        assertEquals(listOf(Triple(4242, 987654L, SIGTERM)), kills)
        assertEquals(listOf("SIGTERM group 4242"), result.steps)
        assertNull(DesktopPidFile.read(layout))
    }

    @Test
    fun `a gone or reused pid gets only the guarded SIGTERM and is cleared`() = runTest {
        val layout = layout()
        DesktopPidFile.write(layout, 4242, 111L)
        val kills = ArrayList<Triple<Int, Long, Int>>()
        val result = cleaner(layout, alive = { _, _ -> false }, killGroup = { pid, start, signal ->
            kills += Triple(pid, start, signal)
        }).cleanup()

        assertEquals(4242, result.pid)
        assertEquals(listOf(Triple(4242, 111L, SIGTERM)), kills)
        assertEquals(listOf("SIGTERM group 4242"), result.steps)
        assertNull(DesktopPidFile.read(layout))
    }

    @Test
    fun `a new desktop record written during cleanup is preserved`() = runTest {
        val layout = layout()
        DesktopPidFile.write(layout, 4242, 111L)
        var alive = true
        val result = cleaner(layout, alive = { _, _ -> alive }, killGroup = { _, _, _ ->
            alive = false
            DesktopPidFile.write(layout, 5555, 222L)
        }).cleanup()

        assertEquals(4242, result.pid)
        assertEquals(5555 to 222L, DesktopPidFile.read(layout))
    }

    @Test
    fun `an invalid pid file is left alone`() = runTest {
        val layout = layout()
        DesktopPidFile.file(layout).apply {
            parentFile?.mkdirs()
            writeText("not a pid")
        }
        val kills = ArrayList<Triple<Int, Long, Int>>()
        val result = cleaner(layout, alive = { _, _ -> true }, killGroup = { pid, start, signal ->
            kills += Triple(pid, start, signal)
        }).cleanup()

        assertNull(result.pid)
        assertTrue(kills.isEmpty())
        assertTrue(DesktopPidFile.file(layout).isFile)
    }

    @Test
    fun `process liveness requires both pid and start time`() {
        val table = object : ProcessTable {
            val live = linkedMapOf(4242 to ProcInfo(4242, 1, 987654L, "/bin/sh"))
            override val selfPid = 1000
            override fun snapshot() = live.values.toList()
            override fun isAlive(pid: Int) = pid in live
            override fun signal(pid: Int, signal: Int) {}
        }
        assertTrue(table.hasLiveProcess(4242, 987654L))
        assertFalse(table.hasLiveProcess(4242, 1L))
        assertFalse(table.hasLiveProcess(4243, 987654L))
    }
}
