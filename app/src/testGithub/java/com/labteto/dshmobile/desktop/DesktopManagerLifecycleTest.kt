package com.labteto.dshmobile.desktop

import com.labteto.dshmobile.runtime.DesktopPidFile
import com.labteto.dshmobile.runtime.DesktopFeatureInstall
import com.labteto.dshmobile.runtime.DownloadProgress
import com.labteto.dshmobile.runtime.FeatureRecord
import com.labteto.dshmobile.runtime.GuestCommand
import com.labteto.dshmobile.runtime.GuestCommandRunner
import com.labteto.dshmobile.runtime.HarnessProcess
import com.labteto.dshmobile.runtime.InstalledRecord
import com.labteto.dshmobile.runtime.InstalledStore
import com.labteto.dshmobile.runtime.LayerRecord
import com.labteto.dshmobile.runtime.ProcInfo
import com.labteto.dshmobile.runtime.ProcessLauncher
import com.labteto.dshmobile.runtime.ProcessTable
import com.labteto.dshmobile.runtime.RuntimeLayout
import com.labteto.dshmobile.runtime.RuntimeState
import com.labteto.dshmobile.runtime.UnpackProgress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

/** The desktop lifecycle driven from a plain JVM: every Android and process dependency is a seam. */
@OptIn(ExperimentalCoroutinesApi::class)
class DesktopManagerLifecycleTest {
    @get:Rule val tmp = TemporaryFolder()

    private object TestText : DesktopText {
        override val installing = "Installing the desktop…"
        override val installFailed = "Could not install the desktop"
        override val startFailed = "Could not start the desktop"
        override fun exited(code: Int) = "The desktop exited (code $code)"
    }

    private class FakeHost(override val layout: RuntimeLayout) : DesktopHost {
        private val runtimeStates = MutableStateFlow<RuntimeState>(RuntimeState.NotInstalled)
        override val runtimeState: StateFlow<RuntimeState> get() = runtimeStates
        private val chrootStates = MutableStateFlow(false)
        override val chroot: StateFlow<Boolean> get() = chrootStates
        override val nativeLibraryDir = File("/fake/native")
        override var uid = 10123
        override var gid = 10124
        override var groups = listOf(10123, 3003)
        var geometry = "1280x720"
        override fun vncGeometry() = geometry
        var beginResult = true
        var beginCalls = 0
        var endCalls = 0
        val retainedPids = mutableListOf<Int>()
        val releasedPids = mutableListOf<Int>()
        var prepareGuestRunCalls = 0
        var prepareGuestRunFailure: Exception? = null
        var chrootAvailableCalls = 0
        var chrootAvailableResult = false
        var chrootGrantedResult = false
        var findSuResult: String? = "/system/bin/su"
        var killDesktopCalls = 0
        val killGroups = mutableListOf<Triple<Int, Long, Int>>()
        var onKillGroup: ((Int, Long, Int) -> Unit)? = null
        val installCalls = mutableListOf<InstallCall>()
        var installBehavior: (suspend (InstallCall) -> GuestCommandRunner.Outcome?)? = null
        var featureInstallCalls = 0
        var featureInstallBehavior: (suspend ((RuntimeState) -> Unit) -> DesktopFeatureInstall)? = null
        var desktopFeatureOfferedCalls = 0
        var desktopFeatureOfferedResult = false
        var desktopFeatureOfferedFailure: Exception? = null
        val events = mutableListOf<String>()

        fun setChroot(enabled: Boolean) {
            chrootStates.value = enabled
        }

        override fun beginSession(): Boolean {
            beginCalls++
            return beginResult
        }

        override fun endSession() {
            endCalls++
        }

        override fun retainPid(pid: Int) {
            retainedPids += pid
        }

        override fun releasePid(pid: Int) {
            releasedPids += pid
        }

        override suspend fun runGuestCommand(
            command: GuestCommand,
            timeoutMs: Long,
            forceProot: Boolean,
            onLine: (String) -> Unit,
        ): GuestCommandRunner.Outcome? {
            val call = InstallCall(command, timeoutMs, forceProot, onLine)
            installCalls += call
            return installBehavior?.invoke(call) ?: GuestCommandRunner.Outcome.Exited(0, emptyList())
        }

        override suspend fun installDesktopFeature(onState: (RuntimeState) -> Unit): DesktopFeatureInstall {
            featureInstallCalls++
            return featureInstallBehavior?.invoke(onState) ?: DesktopFeatureInstall.NotAvailable
        }

        override suspend fun desktopFeatureOffered(): Boolean {
            desktopFeatureOfferedCalls++
            desktopFeatureOfferedFailure?.let { throw it }
            return desktopFeatureOfferedResult
        }

        override fun prepareGuestRun() {
            prepareGuestRunCalls++
            prepareGuestRunFailure?.let { throw it }
        }

        override fun chrootAvailable(): Boolean {
            chrootAvailableCalls++
            return chrootAvailableResult
        }

        override fun chrootGranted(): Boolean = chrootGrantedResult
        override fun findSu(): String? = findSuResult
        override fun killDesktop() {
            killDesktopCalls++
            events += "killDesktop"
        }
        override fun killGroup(pid: Int, startTime: Long, signal: Int) {
            killGroups += Triple(pid, startTime, signal)
            onKillGroup?.invoke(pid, startTime, signal)
        }
    }

    private class FakeProbe : DesktopProbe {
        var portOpenResult = false
        val openPorts = mutableListOf<Int>()
        val authPasswords = mutableListOf<String>()
        val authPorts = mutableListOf<Int>()
        var authAnswer: (Int) -> Boolean = { true }

        override fun portOpen(port: Int): Boolean {
            openPorts += port
            return portOpenResult
        }

        override fun authReady(port: Int, password: String): Boolean {
            authPasswords += password
            authPorts += port
            return authAnswer(authPasswords.size)
        }
    }

    private data class RecordedSignal(val timeMs: Long, val pid: Int, val signal: Int)

    private class FakeTable(private val now: () -> Long) : ProcessTable {
        override val selfPid = 1000
        val alive: MutableMap<Int, ProcInfo> = linkedMapOf()
        val signals = mutableListOf<RecordedSignal>()
        var onSignal: (Int, Int) -> Unit = { _, _ -> }
        override fun snapshot(): List<ProcInfo> = alive.values.toList()
        override fun isAlive(pid: Int): Boolean = pid in alive
        override fun signal(pid: Int, signal: Int) {
            signals += RecordedSignal(now(), pid, signal)
            onSignal(pid, signal)
        }
    }

    private class FakeProcess : HarnessProcess {
        val lines = Channel<String>(Channel.UNLIMITED)
        val exit = CompletableDeferred<Int>()
        @Volatile var readerCancelled = false
        override suspend fun readLine(): String? = try {
            lines.receiveCatching().getOrNull()
        } catch (e: CancellationException) {
            readerCancelled = true
            throw e
        }
        override suspend fun awaitExit(): Int = exit.await()
        override val isAlive: Boolean get() = !exit.isCompleted
        fun end(code: Int) {
            lines.close()
            exit.complete(code)
        }
        fun terminate(code: Int) {
            exit.complete(code)
        }
    }

    private data class LaunchRecord(
        val argv: List<String>,
        val environment: Map<String, String>,
        val removeFromEnvironment: Set<String>,
        val workDir: File,
    )

    private class RecordingLauncher : ProcessLauncher {
        val launches = mutableListOf<LaunchRecord>()
        var failure: Exception? = null
        var process: HarnessProcess? = null
        var events: MutableList<String>? = null
        override fun launch(
            argv: List<String>,
            environment: Map<String, String>,
            removeFromEnvironment: Set<String>,
            workDir: File,
        ): HarnessProcess {
            events?.add("launch")
            launches += LaunchRecord(argv.toList(), environment.toMap(), removeFromEnvironment.toSet(), workDir)
            failure?.let { throw it }
            return process ?: error("no fake process configured")
        }
    }

    private class InstallCall(
        val command: GuestCommand,
        val timeoutMs: Long,
        val forceProot: Boolean,
        val onLine: (String) -> Unit,
    )

    private class TestRig(
        val layout: RuntimeLayout,
        val record: InstalledRecord,
        val host: FakeHost,
        val probe: FakeProbe,
        val launcher: RecordingLauncher,
        val table: FakeTable,
        val manager: DesktopManager,
    ) {
        val base: File get() = File(layout.root, record.base.dir)
    }

    /** Let backgroundScope coroutines run; plain advanceUntilIdle() skips them. */
    private fun TestCoroutineScheduler.settle(ms: Long = 120_000L) {
        advanceTimeBy(ms)
        runCurrent()
    }

    private val fastTiming = DesktopTiming(
        readyTimeoutMs = 1_000L,
        readyPollMs = 10L,
        stopPollMs = 10L,
        prootTermGraceMs = 300L,
        prootQuitGraceMs = 200L,
        prootKillGraceMs = 100L,
        chrootTermGraceMs = 300L,
        chrootKillGraceMs = 200L,
        noRootWaitMs = 100L,
    )

    private fun record(baseDir: String = "base-test") = InstalledRecord(
        releaseId = "r",
        sequence = 1,
        abi = "x86_64",
        harnessVersion = "1",
        nodeVersion = "24",
        base = LayerRecord("b", baseDir, "0".repeat(64)),
        harness = LayerRecord("h", "harness-h", "0".repeat(64)),
        entrypoint = "/usr/local/bin/dsh",
        readinessPrefix = "dsh web:",
        fakeProc = emptyList(),
        resolvConf = "/etc/resolv.conf",
    )

    private fun createCompleteBinaries(layout: RuntimeLayout, record: InstalledRecord, qsvgIndex: Int = 0) {
        val base = File(layout.root, record.base.dir)
        for (path in DesktopManager.REQUIRED_BINARIES) {
            val file = File(base, path)
            file.parentFile?.mkdirs()
            file.writeText("")
        }
        val qsvg = File(base, DesktopManager.QSVG_PLUGIN_PATHS[qsvgIndex])
        qsvg.parentFile?.mkdirs()
        qsvg.writeText("")
    }

    private fun installDesktopRecord(layout: RuntimeLayout, old: InstalledRecord): InstalledRecord {
        val next = old.copy(
            releaseId = "r-desktop",
            base = LayerRecord("b-desktop", "base-desktop", "1".repeat(64)),
            features = listOf(FeatureRecord("desktop", listOf(LayerRecord("desktop-1", "base-desktop", "1".repeat(64))))),
        )
        createCompleteBinaries(layout, next)
        InstalledStore(layout).write(next)
        return next
    }

    private fun TestScope.rig(
        timing: DesktopTiming = fastTiming,
        withRecord: Boolean = true,
        completeBinaries: Boolean = true,
        qsvgIndex: Int = 0,
    ): TestRig {
        val layout = RuntimeLayout(File(tmp.root, "runtime").absoluteFile, File(tmp.root, "cache").absoluteFile)
        val rec = record()
        if (withRecord) {
            InstalledStore(layout).write(rec)
            if (completeBinaries) createCompleteBinaries(layout, rec, qsvgIndex)
        }
        if (withRecord) {
            assertEquals(rec, InstalledStore(layout).read())
        }
        val host = FakeHost(layout)
        val probe = FakeProbe()
        val launcher = RecordingLauncher()
        launcher.events = host.events
        val scheduler: TestCoroutineScheduler = testScheduler
        val table = FakeTable { scheduler.currentTime }
        val manager = DesktopManager(
            host = host,
            probe = probe,
            launcher = launcher,
            procs = table,
            scope = backgroundScope,
            ioDispatcher = StandardTestDispatcher(scheduler),
            text = TestText,
            timing = timing,
        )
        return TestRig(layout, rec, host, probe, launcher, table, manager)
    }

    private fun TestRig.armProcess(): FakeProcess {
        val fake = FakeProcess()
        launcher.process = fake
        return fake
    }

    // ---- initial states ----

    @Test
    fun `default timing keeps the old desktop limits`() {
        val timing = DesktopTiming()
        assertEquals(20_000L, timing.readyTimeoutMs)
        assertEquals(150L, timing.readyPollMs)
        assertEquals(50L, timing.stopPollMs)
        assertEquals(2_500L, timing.prootTermGraceMs)
        assertEquals(1_000L, timing.prootQuitGraceMs)
        assertEquals(2_000L, timing.prootKillGraceMs)
        assertEquals(3_000L, timing.chrootTermGraceMs)
        assertEquals(2_000L, timing.chrootKillGraceMs)
        assertEquals(2_000L, timing.noRootWaitMs)
        assertEquals(900_000L, timing.installTimeoutMs)
    }

    @Test
    fun `without an installed record the state is NoRuntime`() = runTest {
        val rig = rig(withRecord = false)
        testScheduler.settle()
        assertEquals(DesktopState.NoRuntime, rig.manager.state.value)
    }

    @Test
    fun `an installed record missing binaries is NeedsInstall`() = runTest {
        val rig = rig(completeBinaries = false)
        testScheduler.settle()
        assertEquals(DesktopState.NeedsInstall, rig.manager.state.value)
    }

    @Test
    fun `an installed record without libqsvgicon is NeedsInstall`() = runTest {
        val rig = rig()
        for (path in DesktopManager.QSVG_PLUGIN_PATHS) File(rig.base, path).delete()
        testScheduler.settle()
        assertEquals(DesktopState.NeedsInstall, rig.manager.state.value)
    }

    @Test
    fun `an installed record with binaries and libqsvgicon is Stopped`() = runTest {
        val rig = rig()
        testScheduler.settle()
        assertEquals(DesktopState.Stopped, rig.manager.state.value)
    }

    // ---- successful start ----

    @Test
    fun `successful proot start registers the pid probes with the start password and stays running on repeat start`() = runTest {
        val rig = rig()
        val process = rig.armProcess()
        process.lines.trySend("4242")
        rig.probe.authAnswer = { call -> call >= 3 }
        rig.manager.startDesktop()
        testScheduler.runCurrent()

        assertEquals(DesktopState.Starting, rig.manager.state.value)
        assertEquals(1, rig.host.beginCalls)
        assertEquals(listOf(4242), rig.host.retainedPids)
        assertEquals(1, rig.probe.authPasswords.size)
        val password = requireNotNull(rig.manager.vncPassword)
        assertEquals(password, rig.probe.authPasswords.single())
        assertEquals(DesktopManager.VNC_PORT, rig.probe.authPorts.single())
        assertEquals(1, rig.launcher.launches.size)
        val launch = rig.launcher.launches.single()
        assertEquals(rig.layout.root, launch.workDir)
        assertEquals(password, launch.environment["DSHM_VNC_PASSWORD"])
        assertTrue(launch.argv.any { it.contains("libproot.so") })
        assertEquals(1, rig.host.prepareGuestRunCalls)
        assertTrue(File(rig.layout.home, ".dshm/start-desktop.sh").isFile)
        assertTrue(File(rig.base, "etc/passwd").isFile)
        assertTrue(File(rig.base, "var/lib/dbus").isDirectory)
        assertEquals(0, rig.host.endCalls)

        testScheduler.settle()
        assertEquals(DesktopState.Running(1), rig.manager.state.value)
        assertEquals(3, rig.probe.authPasswords.size)
        assertTrue(rig.probe.authPasswords.all { it == password })
        assertEquals(0, rig.host.endCalls)
        assertTrue(rig.host.releasedPids.isEmpty())
        assertEquals(password, rig.manager.vncPassword)
        assertEquals(0, rig.host.killDesktopCalls)

        rig.manager.startDesktop()
        testScheduler.settle()
        assertEquals(DesktopState.Running(1), rig.manager.state.value)
        assertEquals(1, rig.launcher.launches.size)
        assertEquals(1, rig.host.beginCalls)
        assertEquals(listOf(4242), rig.host.retainedPids)
    }

    // ---- failure paths ----

    @Test
    fun `beginSession failure reports busy and never launches or ends a lease`() = runTest {
        val rig = rig()
        rig.host.beginResult = false
        rig.manager.startDesktop()
        testScheduler.settle()

        assertEquals(1, rig.host.beginCalls)
        assertEquals(0, rig.host.endCalls)
        assertEquals(0, rig.launcher.launches.size)
        assertTrue(rig.probe.openPorts.isEmpty())
        assertTrue(rig.probe.authPasswords.isEmpty())
        assertTrue(rig.host.retainedPids.isEmpty())
        assertTrue(rig.host.releasedPids.isEmpty())
        assertNull(rig.manager.vncPassword)
        val state = rig.manager.state.value as DesktopState.Failed
        assertEquals(TestText.startFailed, state.message)
        assertEquals("The runtime is busy; try again when it is idle.", state.detail)
    }

    @Test
    fun `a command preparation failure ends the lease exactly once without launching`() = runTest {
        val rig = rig()
        rig.host.prepareGuestRunFailure = IOException("prep failed")
        rig.manager.startDesktop()
        testScheduler.settle()

        assertEquals(DesktopState.Failed("prep failed", ""), rig.manager.state.value)
        assertEquals(1, rig.host.beginCalls)
        assertEquals(1, rig.host.endCalls)
        assertEquals(0, rig.launcher.launches.size)
        assertNull(rig.manager.vncPassword)
        assertTrue(rig.host.retainedPids.isEmpty())
        assertTrue(rig.host.releasedPids.isEmpty())
        assertTrue(rig.probe.authPasswords.isEmpty())
    }

    @Test
    fun `a process launch failure ends the lease exactly once`() = runTest {
        val rig = rig()
        rig.launcher.failure = IOException("exec failed")
        rig.manager.startDesktop()
        testScheduler.settle()

        assertEquals(DesktopState.Failed("exec failed", ""), rig.manager.state.value)
        assertEquals(1, rig.launcher.launches.size)
        assertEquals(1, rig.host.beginCalls)
        assertEquals(1, rig.host.endCalls)
        assertNull(rig.manager.vncPassword)
        assertTrue(rig.host.retainedPids.isEmpty())
        assertTrue(rig.host.releasedPids.isEmpty())
        assertTrue(rig.probe.authPasswords.isEmpty())
    }

    @Test
    fun `auth never ready times out stops the process cancels the reader and releases once`() = runTest {
        val timing = DesktopTiming(
            readyTimeoutMs = 20_000L,
            readyPollMs = 150L,
            stopPollMs = 10L,
            prootTermGraceMs = 100L,
            prootQuitGraceMs = 100L,
            prootKillGraceMs = 100L,
        )
        val rig = rig(timing = timing)
        val process = rig.armProcess()
        rig.probe.authAnswer = { false }
        rig.table.alive[4242] = ProcInfo(4242, 1000, 1, "/fake/libproot.so")
        rig.table.alive[4243] = ProcInfo(4243, 4242, 2, "node")
        rig.table.onSignal = { pid, signal ->
            if (pid == 4242 && signal == ProcessTable.SIGKILL) {
                rig.table.alive.clear()
                process.terminate(137)
            }
        }
        process.lines.trySend("4242")
        process.lines.trySend("auth pending")
        rig.manager.startDesktop()
        testScheduler.settle()

        val state = rig.manager.state.value as DesktopState.Failed
        assertEquals(TestText.startFailed, state.message)
        assertEquals("auth pending\n", state.detail)
        assertTrue("virtual time should reach the 20s readiness timeout", testScheduler.currentTime >= 20_000L)
        assertTrue(rig.probe.authPasswords.size >= 2)
        assertEquals(1, rig.probe.authPasswords.toSet().size)
        assertTrue(rig.probe.authPorts.all { it == DesktopManager.VNC_PORT })
        assertEquals(listOf(4242), rig.host.retainedPids)
        assertEquals(listOf(4242), rig.host.releasedPids)
        assertEquals(1, rig.host.endCalls)
        assertNull(rig.manager.vncPassword)
        assertTrue(process.readerCancelled)
        assertFalse(process.isAlive)
        assertTrue(rig.table.signals.any { it.pid == 4243 && it.signal == ProcessTable.SIGTERM })
        assertTrue(rig.table.signals.any { it.pid == 4242 && it.signal == ProcessTable.SIGQUIT })
        assertTrue(rig.table.signals.any { it.pid == 4242 && it.signal == ProcessTable.SIGKILL })
    }

    @Test
    fun `a process exit before readiness fails with its code and releases once`() = runTest {
        val rig = rig()
        val process = rig.armProcess()
        rig.probe.authAnswer = { false }
        process.lines.trySend("4242")
        process.lines.trySend("boot failed")
        rig.manager.startDesktop()
        testScheduler.runCurrent()
        assertEquals(DesktopState.Starting, rig.manager.state.value)
        assertEquals(listOf(4242), rig.host.retainedPids)

        process.end(3)
        testScheduler.settle()

        val state = rig.manager.state.value as DesktopState.Failed
        assertEquals(TestText.exited(3), state.message)
        assertEquals("boot failed\n", state.detail)
        assertEquals(listOf(4242), rig.host.releasedPids)
        assertEquals(1, rig.host.endCalls)
        assertNull(rig.manager.vncPassword)
    }

    // ---- stop and lease idempotence ----

    @Test
    fun `stop transitions through Stopping to Stopped releases once and a second stop does nothing`() = runTest {
        val rig = rig()
        val process = rig.armProcess()
        process.lines.trySend("4242")
        rig.table.alive[4242] = ProcInfo(4242, 1000, 1, "/fake/libproot.so")
        rig.table.alive[4243] = ProcInfo(4243, 4242, 2, "node")
        rig.table.onSignal = { _, signal ->
            if (signal == ProcessTable.SIGTERM) {
                rig.table.alive.clear()
                process.end(0)
            }
        }
        val states = mutableListOf<DesktopState>()
        backgroundScope.launch(Dispatchers.Unconfined) { rig.manager.state.collect { states += it } }
        rig.manager.startDesktop()
        testScheduler.settle()
        assertEquals(DesktopState.Running(1), rig.manager.state.value)
        assertEquals(0, rig.host.endCalls)

        rig.manager.stopDesktop()
        testScheduler.runCurrent()
        testScheduler.settle()

        assertEquals(DesktopState.Stopped, rig.manager.state.value)
        assertTrue(states.contains(DesktopState.Stopping))
        assertEquals(DesktopState.Stopped, states.last())
        assertEquals(listOf(4242), rig.host.releasedPids)
        assertEquals(1, rig.host.endCalls)
        assertNull(rig.manager.vncPassword)
        assertEquals(
            listOf(4243 to ProcessTable.SIGTERM),
            rig.table.signals.map { it.pid to it.signal },
        )

        val signalCount = rig.table.signals.size
        rig.manager.stopDesktop()
        testScheduler.settle()
        assertEquals(DesktopState.Stopped, rig.manager.state.value)
        assertEquals(listOf(4242), rig.host.releasedPids)
        assertEquals(1, rig.host.endCalls)
        assertEquals(signalCount, rig.table.signals.size)
    }

    @Test
    fun `proot stop escalates from TERM to the guest to SIGQUIT and then SIGKILL on virtual time`() = runTest {
        val timing = fastTiming.copy(
            readyTimeoutMs = 1_000L,
            readyPollMs = 10L,
            prootTermGraceMs = 300L,
            prootQuitGraceMs = 200L,
            prootKillGraceMs = 100L,
            stopPollMs = 10L,
        )
        val rig = rig(timing = timing)
        val process = rig.armProcess()
        process.lines.trySend("4242")
        rig.manager.startDesktop()
        testScheduler.settle()
        assertEquals(DesktopState.Running(1), rig.manager.state.value)

        rig.table.alive[4242] = ProcInfo(4242, 1000, 1, "/fake/libproot.so")
        rig.table.alive[4243] = ProcInfo(4243, 4242, 2, "node")
        rig.table.alive[4244] = ProcInfo(4244, 4243, 3, "git")
        rig.table.onSignal = { pid, signal ->
            if (signal == ProcessTable.SIGKILL) {
                if (pid == 4242) {
                    rig.table.alive.clear()
                    process.end(137)
                } else {
                    rig.table.alive.remove(pid)
                }
            }
        }
        val t0 = testScheduler.currentTime
        rig.manager.stopDesktop()
        testScheduler.runCurrent()
        assertEquals(DesktopState.Stopping, rig.manager.state.value)
        testScheduler.settle()

        assertEquals(DesktopState.Stopped, rig.manager.state.value)
        assertEquals(
            listOf(
                RecordedSignal(t0, 4243, ProcessTable.SIGTERM),
                RecordedSignal(t0 + 300L, 4242, ProcessTable.SIGQUIT),
                RecordedSignal(t0 + 500L, 4243, ProcessTable.SIGKILL),
                RecordedSignal(t0 + 500L, 4244, ProcessTable.SIGKILL),
                RecordedSignal(t0 + 500L, 4242, ProcessTable.SIGKILL),
            ),
            rig.table.signals,
        )
        assertEquals(listOf(4242), rig.host.releasedPids)
        assertEquals(1, rig.host.endCalls)
    }

    @Test
    fun `chroot start writes desktop pid and stop uses killGroup then killDesktop fallback`() = runTest {
        val timing = fastTiming.copy(chrootTermGraceMs = 300L, chrootKillGraceMs = 200L)
        val rig = rig(timing = timing)
        rig.host.setChroot(true)
        rig.host.chrootAvailableResult = true
        rig.host.findSuResult = "/system/bin/fake-su"
        val process = rig.armProcess()
        process.lines.trySend("4242 777")
        rig.probe.authAnswer = { true }

        rig.manager.startDesktop()
        testScheduler.settle()

        assertEquals(DesktopState.Running(1), rig.manager.state.value)
        assertEquals(1, rig.host.chrootAvailableCalls)
        assertEquals(1, rig.host.killDesktopCalls)
        val killIndex = rig.host.events.indexOf("killDesktop")
        val launchIndex = rig.host.events.indexOf("launch")
        assertTrue(killIndex >= 0 && launchIndex >= 0 && killIndex < launchIndex)
        assertEquals(listOf(4242), rig.host.retainedPids)
        assertEquals(4242 to 777L, DesktopPidFile.read(rig.layout))
        assertEquals("/system/bin/fake-su", rig.launcher.launches.single().argv.first())
        assertEquals(0, rig.host.endCalls)
        assertTrue(rig.host.killGroups.isEmpty())

        rig.host.onKillGroup = { _, _, signal ->
            if (signal == ProcessTable.SIGKILL) process.end(137)
        }
        rig.manager.stopDesktop()
        testScheduler.runCurrent()
        assertEquals(DesktopState.Stopping, rig.manager.state.value)
        assertEquals(listOf(Triple(4242, 777L, ProcessTable.SIGTERM)), rig.host.killGroups)

        testScheduler.settle()

        assertEquals(DesktopState.Stopped, rig.manager.state.value)
        assertEquals(
            listOf(
                Triple(4242, 777L, ProcessTable.SIGTERM),
                Triple(4242, 777L, ProcessTable.SIGKILL),
            ),
            rig.host.killGroups,
        )
        assertEquals(2, rig.host.killDesktopCalls)
        assertEquals(1, rig.host.endCalls)
        assertEquals(listOf(4242), rig.host.releasedPids)
        assertNull(DesktopPidFile.read(rig.layout))
        assertNull(rig.manager.vncPassword)
    }

    @Test
    fun `a running desktop that exits on its own fails with the exit code and releases once`() = runTest {
        val rig = rig()
        val process = rig.armProcess()
        process.lines.trySend("4242")
        rig.manager.startDesktop()
        testScheduler.settle()
        assertEquals(DesktopState.Running(1), rig.manager.state.value)
        assertEquals(0, rig.host.endCalls)

        process.end(42)
        testScheduler.settle()

        val state = rig.manager.state.value as DesktopState.Failed
        assertEquals(TestText.exited(42), state.message)
        assertEquals(listOf(4242), rig.host.releasedPids)
        assertEquals(1, rig.host.endCalls)
        assertNull(rig.manager.vncPassword)
    }

    @Test
    fun `reader exit racing stop releases the lease exactly once`() = runTest {
        val rig = rig()
        val process = rig.armProcess()
        process.lines.trySend("4242")
        rig.manager.startDesktop()
        testScheduler.settle()
        assertEquals(DesktopState.Running(1), rig.manager.state.value)

        rig.manager.stopDesktop()
        process.end(7)
        testScheduler.settle()

        assertEquals(DesktopState.Stopped, rig.manager.state.value)
        assertEquals(listOf(4242), rig.host.releasedPids)
        assertEquals(1, rig.host.endCalls)
        assertNull(rig.manager.vncPassword)
    }

    // ---- install ----

    @Test
    fun `desktop install runs apt through proot with 900s timeout and reaches Stopped only after binaries exist`() = runTest {
        val rig = rig(completeBinaries = false)
        testScheduler.settle()
        assertEquals(DesktopState.NeedsInstall, rig.manager.state.value)
        val states = mutableListOf<DesktopState>()
        backgroundScope.launch(Dispatchers.Unconfined) { rig.manager.state.collect { states += it } }
        rig.host.installBehavior = { call ->
            call.onLine("Reading package lists...")
            call.onLine("Setting up lxqt-core...")
            createCompleteBinaries(rig.layout, rig.record)
            GuestCommandRunner.Outcome.Exited(0, emptyList())
        }
        rig.manager.installDesktop()
        testScheduler.settle()

        assertEquals(1, rig.host.installCalls.size)
        val call = rig.host.installCalls.single()
        assertTrue(call.forceProot)
        assertEquals(900_000L, call.timeoutMs)
        assertEquals("/bin/sh", call.command.argv.first())
        assertTrue(call.command.argv.last().contains("apt-get update"))
        assertTrue(call.command.argv.last().contains("lxqt-core"))
        assertEquals(DesktopState.Stopped, rig.manager.state.value)
        assertTrue(states.any { it is DesktopState.Installing })
        assertEquals(DesktopState.Stopped, states.last())
    }

    @Test
    fun `a failed desktop install keeps the last six output lines`() = runTest {
        val rig = rig(completeBinaries = false)
        testScheduler.settle()
        rig.host.installBehavior = { call ->
            for (i in 1..8) call.onLine("line-$i")
            GuestCommandRunner.Outcome.Exited(100, emptyList())
        }
        rig.manager.installDesktop()
        testScheduler.settle()

        val expected = (3..8).joinToString("\n") { "line-$it" }
        val state = rig.manager.state.value as DesktopState.Failed
        assertEquals(TestText.installFailed, state.message)
        assertEquals(expected, state.detail)
        assertEquals(expected, rig.manager.log.value)
        assertEquals(1, rig.host.installCalls.size)
    }

    @Test
    fun `an install that exits zero without the binaries still fails`() = runTest {
        val rig = rig(completeBinaries = false)
        testScheduler.settle()
        rig.host.installBehavior = { call ->
            call.onLine("done")
            GuestCommandRunner.Outcome.Exited(0, emptyList())
        }
        rig.manager.installDesktop()
        testScheduler.settle()

        val state = rig.manager.state.value as DesktopState.Failed
        assertEquals(TestText.installFailed, state.message)
        assertEquals("done", state.detail)
    }

    @Test
    fun `desktop feature install reaches Stopped without running apt or a guest command`() = runTest {
        val rig = rig(completeBinaries = false)
        testScheduler.settle()
        assertEquals(DesktopState.NeedsInstall, rig.manager.state.value)
        val states = mutableListOf<DesktopState>()
        backgroundScope.launch(Dispatchers.Unconfined) { rig.manager.state.collect { states += it } }
        var stateDuringCallback: DesktopState? = null
        rig.host.featureInstallBehavior = { onState ->
            onState(RuntimeState.Downloading(DownloadProgress("base", 0, 3, 1, 2)))
            stateDuringCallback = rig.manager.state.value
            onState(RuntimeState.Unpacking(UnpackProgress("desktop", 1, 3, 1, 4, 1)))
            installDesktopRecord(rig.layout, rig.record)
            DesktopFeatureInstall.Installed
        }

        rig.manager.installDesktop()
        testScheduler.settle()

        assertEquals(1, rig.host.featureInstallCalls)
        assertTrue(rig.host.installCalls.isEmpty())
        assertTrue(stateDuringCallback is DesktopState.Installing)
        assertEquals(DesktopState.Stopped, rig.manager.state.value)
        assertTrue(states.any { it is DesktopState.Installing })
        assertEquals(DesktopState.Stopped, states.last())
    }

    @Test
    fun `desktop feature install failure does not fall back to apt`() = runTest {
        val rig = rig(completeBinaries = false)
        testScheduler.settle()
        rig.host.featureInstallBehavior = { DesktopFeatureInstall.Failed("network is down") }

        rig.manager.installDesktop()
        testScheduler.settle()

        assertEquals(1, rig.host.featureInstallCalls)
        assertTrue(rig.host.installCalls.isEmpty())
        val state = rig.manager.state.value as DesktopState.Failed
        assertEquals(TestText.installFailed, state.message)
        assertEquals("network is down", state.detail)
        assertEquals("network is down", rig.manager.log.value)
    }

    @Test
    fun `desktop feature NotAvailable falls back to apt`() = runTest {
        val rig = rig(completeBinaries = false)
        testScheduler.settle()
        rig.host.featureInstallBehavior = { DesktopFeatureInstall.NotAvailable }
        rig.host.installBehavior = { call ->
            call.onLine("installing lxqt")
            createCompleteBinaries(rig.layout, rig.record)
            GuestCommandRunner.Outcome.Exited(0, emptyList())
        }

        rig.manager.installDesktop()
        testScheduler.settle()

        assertEquals(1, rig.host.featureInstallCalls)
        assertEquals(1, rig.host.installCalls.size)
        assertEquals(DesktopState.Stopped, rig.manager.state.value)
    }

    @Test
    fun `desktop feature Installed with missing binaries still fails`() = runTest {
        val rig = rig(completeBinaries = false)
        testScheduler.settle()
        rig.host.featureInstallBehavior = { DesktopFeatureInstall.Installed }

        rig.manager.installDesktop()
        testScheduler.settle()

        assertTrue(rig.host.installCalls.isEmpty())
        val state = rig.manager.state.value as DesktopState.Failed
        assertEquals(TestText.installFailed, state.message)
        assertTrue(state.detail.startsWith("Missing desktop files:"))
    }

    @Test
    fun `installAndStart starts the desktop after a feature install`() = runTest {
        val rig = rig(completeBinaries = false)
        testScheduler.settle()
        val process = rig.armProcess()
        process.lines.trySend("4242")
        rig.host.featureInstallBehavior = { _ ->
            installDesktopRecord(rig.layout, rig.record)
            DesktopFeatureInstall.Installed
        }

        rig.manager.installAndStart()
        testScheduler.settle()

        assertEquals(1, rig.host.featureInstallCalls)
        assertTrue(rig.host.installCalls.isEmpty())
        assertEquals(DesktopState.Running(1), rig.manager.state.value)
        assertEquals(1, rig.launcher.launches.size)
        assertEquals(1, rig.host.beginCalls)
        assertEquals(listOf(4242), rig.host.retainedPids)
    }

    // ---- legacy desktop upgrade ----

    @Test
    fun `legacy desktop with complete binaries and an offered feature shows the upgrade`() = runTest {
        val rig = rig()
        rig.host.desktopFeatureOfferedResult = true
        testScheduler.settle()

        assertEquals(DesktopState.Stopped, rig.manager.state.value)
        assertTrue(rig.manager.legacyUpgradeAvailable.value)
        assertEquals(1, rig.host.desktopFeatureOfferedCalls)

        // Cached: refreshing while still idle does not hit the network again.
        rig.manager.stopDesktop()
        testScheduler.settle()
        assertEquals(1, rig.host.desktopFeatureOfferedCalls)
        assertTrue(rig.manager.legacyUpgradeAvailable.value)
    }

    @Test
    fun `already installed desktop feature hides the upgrade without a network check`() = runTest {
        val rig = rig()
        rig.host.desktopFeatureOfferedResult = true
        installDesktopRecord(rig.layout, rig.record)
        testScheduler.settle()

        assertEquals(DesktopState.Stopped, rig.manager.state.value)
        assertFalse(rig.manager.legacyUpgradeAvailable.value)
        assertEquals(0, rig.host.desktopFeatureOfferedCalls)
    }

    @Test
    fun `missing binaries do not offer the upgrade and ignore upgradeDesktop`() = runTest {
        val rig = rig(completeBinaries = false)
        rig.host.desktopFeatureOfferedResult = true
        testScheduler.settle()

        assertEquals(DesktopState.NeedsInstall, rig.manager.state.value)
        assertFalse(rig.manager.legacyUpgradeAvailable.value)
        assertEquals(0, rig.host.desktopFeatureOfferedCalls)

        rig.manager.upgradeDesktop()
        testScheduler.settle()
        assertEquals(0, rig.host.featureInstallCalls)
        assertTrue(rig.host.installCalls.isEmpty())
    }

    @Test
    fun `host without a desktop feature offer hides the upgrade`() = runTest {
        val rig = rig()
        testScheduler.settle()

        assertFalse(rig.manager.legacyUpgradeAvailable.value)
        assertEquals(1, rig.host.desktopFeatureOfferedCalls)
    }

    @Test
    fun `a failing feature offer check is silent false`() = runTest {
        val rig = rig()
        rig.host.desktopFeatureOfferedFailure = IOException("offline")
        testScheduler.settle()

        assertEquals(DesktopState.Stopped, rig.manager.state.value)
        assertFalse(rig.manager.legacyUpgradeAvailable.value)
    }

    @Test
    fun `a running desktop hides the upgrade offer`() = runTest {
        val rig = rig()
        rig.host.desktopFeatureOfferedResult = true
        testScheduler.settle()
        assertTrue(rig.manager.legacyUpgradeAvailable.value)

        val process = rig.armProcess()
        process.lines.trySend("4242")
        rig.manager.startDesktop()
        testScheduler.settle()
        assertEquals(DesktopState.Running(1), rig.manager.state.value)
        assertFalse(rig.manager.legacyUpgradeAvailable.value)
    }

    @Test
    fun `upgradeDesktop installs the signed feature without apt and clears the offer`() = runTest {
        val rig = rig()
        rig.host.desktopFeatureOfferedResult = true
        testScheduler.settle()
        assertTrue(rig.manager.legacyUpgradeAvailable.value)
        var stateDuringFeature: DesktopState? = null
        rig.host.featureInstallBehavior = { onState ->
            onState(RuntimeState.Downloading(DownloadProgress("base", 0, 3, 1, 2)))
            stateDuringFeature = rig.manager.state.value
            installDesktopRecord(rig.layout, rig.record)
            DesktopFeatureInstall.Installed
        }

        rig.manager.upgradeDesktop()
        testScheduler.settle()

        assertEquals(1, rig.host.featureInstallCalls)
        assertTrue(rig.host.installCalls.isEmpty())
        assertTrue(stateDuringFeature is DesktopState.Installing)
        assertEquals(DesktopState.Stopped, rig.manager.state.value)
        assertFalse(rig.manager.legacyUpgradeAvailable.value)
        assertNull(rig.manager.upgradeError.value)
        val after = InstalledStore(rig.layout).read()!!
        assertTrue(after.features.any { it.id == "desktop" })
        assertEquals(0, rig.host.beginCalls)
        assertEquals(0, rig.host.endCalls)
    }

    @Test
    fun `upgradeDesktop NotAvailable keeps the old desktop stopped and hides the offer`() = runTest {
        val rig = rig()
        rig.host.desktopFeatureOfferedResult = true
        testScheduler.settle()
        rig.host.featureInstallBehavior = { DesktopFeatureInstall.NotAvailable }

        rig.manager.upgradeDesktop()
        testScheduler.settle()

        assertEquals(1, rig.host.featureInstallCalls)
        assertTrue(rig.host.installCalls.isEmpty())
        assertEquals(DesktopState.Stopped, rig.manager.state.value)
        assertFalse(rig.manager.legacyUpgradeAvailable.value)
        assertTrue(InstalledStore(rig.layout).read()!!.features.isEmpty())

        val process = rig.armProcess()
        process.lines.trySend("4242")
        rig.manager.startDesktop()
        testScheduler.settle()
        assertEquals(DesktopState.Running(1), rig.manager.state.value)
    }

    @Test
    fun `upgradeDesktop failure restores Stopped with the error and the old desktop still starts`() = runTest {
        val rig = rig()
        rig.host.desktopFeatureOfferedResult = true
        testScheduler.settle()
        rig.host.featureInstallBehavior = { DesktopFeatureInstall.Failed("network is down") }

        rig.manager.upgradeDesktop()
        testScheduler.settle()

        assertEquals(DesktopState.Stopped, rig.manager.state.value)
        assertEquals("network is down", rig.manager.log.value)
        assertEquals(TestText.upgradeFailed, rig.manager.upgradeError.value)
        assertTrue(rig.manager.legacyUpgradeAvailable.value)
        assertEquals(1, rig.host.featureInstallCalls)
        assertTrue(rig.host.installCalls.isEmpty())

        val process = rig.armProcess()
        process.lines.trySend("4242")
        rig.manager.startDesktop()
        testScheduler.settle()
        assertEquals(DesktopState.Running(1), rig.manager.state.value)

        rig.manager.stopDesktop()
        testScheduler.settle()
        assertEquals(DesktopState.Stopped, rig.manager.state.value)
        assertTrue(rig.manager.legacyUpgradeAvailable.value)
        rig.host.featureInstallBehavior = {
            installDesktopRecord(rig.layout, rig.record)
            DesktopFeatureInstall.Installed
        }
        rig.manager.upgradeDesktop()
        testScheduler.settle()
        assertFalse(rig.manager.legacyUpgradeAvailable.value)
    }

    @Test
    fun `upgradeDesktop ignores a running desktop and concurrent repeat calls`() = runTest {
        val rig = rig()
        rig.host.desktopFeatureOfferedResult = true
        testScheduler.settle()
        val process = rig.armProcess()
        process.lines.trySend("4242")
        rig.manager.startDesktop()
        testScheduler.settle()
        assertEquals(DesktopState.Running(1), rig.manager.state.value)

        rig.manager.upgradeDesktop()
        testScheduler.settle()
        assertEquals(0, rig.host.featureInstallCalls)
        assertEquals(DesktopState.Running(1), rig.manager.state.value)

        rig.manager.stopDesktop()
        testScheduler.settle()
        assertTrue(rig.manager.legacyUpgradeAvailable.value)
        val gate = CompletableDeferred<Unit>()
        rig.host.featureInstallBehavior = {
            gate.await()
            installDesktopRecord(rig.layout, rig.record)
            DesktopFeatureInstall.Installed
        }
        rig.manager.upgradeDesktop()
        testScheduler.runCurrent()
        assertTrue(rig.manager.state.value is DesktopState.Installing)
        rig.manager.upgradeDesktop()
        testScheduler.runCurrent()
        assertEquals(1, rig.host.featureInstallCalls)
        gate.complete(Unit)
        testScheduler.settle()

        assertEquals(1, rig.host.featureInstallCalls)
        assertTrue(rig.host.installCalls.isEmpty())
        assertEquals(DesktopState.Stopped, rig.manager.state.value)
        assertFalse(rig.manager.legacyUpgradeAvailable.value)
    }

    // ---- viewer open and close ----

    @Test
    fun `openViewer starts Stopped while closeViewer and reopening leave a running session alone`() = runTest {
        val rig = rig()
        testScheduler.settle()
        assertEquals(DesktopState.Stopped, rig.manager.state.value)
        val process = rig.armProcess()
        process.lines.trySend("4242")
        rig.probe.authAnswer = { true }

        rig.manager.openViewer()
        assertTrue(rig.manager.viewerOpen.value)
        testScheduler.settle()
        assertEquals(DesktopState.Running(1), rig.manager.state.value)
        assertEquals(1, rig.launcher.launches.size)
        assertEquals(1, rig.host.beginCalls)
        assertEquals(listOf(4242), rig.host.retainedPids)

        rig.manager.closeViewer()
        assertFalse(rig.manager.viewerOpen.value)
        testScheduler.settle()
        assertEquals(DesktopState.Running(1), rig.manager.state.value)
        assertEquals(0, rig.host.endCalls)
        assertTrue(rig.host.releasedPids.isEmpty())

        rig.manager.openViewer()
        assertTrue(rig.manager.viewerOpen.value)
        testScheduler.settle()
        assertEquals(DesktopState.Running(1), rig.manager.state.value)
        assertEquals(1, rig.launcher.launches.size)
        assertEquals(1, rig.host.beginCalls)
        assertEquals(listOf(4242), rig.host.retainedPids)
    }

    @Test
    fun `openViewer does not start without a runtime`() = runTest {
        val rig = rig(withRecord = false)
        rig.manager.openViewer()
        assertTrue(rig.manager.viewerOpen.value)
        testScheduler.settle()
        assertEquals(DesktopState.NoRuntime, rig.manager.state.value)
        assertEquals(0, rig.host.beginCalls)
        assertTrue(rig.launcher.launches.isEmpty())
        assertTrue(rig.probe.openPorts.isEmpty())
        assertTrue(rig.probe.authPasswords.isEmpty())
        assertTrue(rig.host.retainedPids.isEmpty())
        assertEquals(0, rig.host.endCalls)
    }

    @Test
    fun `openViewer does not start a desktop whose binaries are missing`() = runTest {
        val rig = rig(completeBinaries = false)
        rig.manager.openViewer()
        assertTrue(rig.manager.viewerOpen.value)
        testScheduler.settle()
        assertEquals(DesktopState.NeedsInstall, rig.manager.state.value)
        assertEquals(0, rig.host.beginCalls)
        assertTrue(rig.launcher.launches.isEmpty())
        assertTrue(rig.probe.authPasswords.isEmpty())
    }

    @Test
    fun `openViewer leaves a failed desktop failed without relaunching`() = runTest {
        val rig = rig()
        testScheduler.settle()
        rig.host.beginResult = false
        rig.manager.startDesktop()
        testScheduler.settle()
        val failed = rig.manager.state.value as DesktopState.Failed
        assertEquals(TestText.startFailed, failed.message)
        assertEquals(1, rig.host.beginCalls)

        rig.manager.openViewer()
        testScheduler.settle()
        assertTrue(rig.manager.viewerOpen.value)
        assertEquals(failed, rig.manager.state.value)
        assertEquals(1, rig.host.beginCalls)
        assertTrue(rig.launcher.launches.isEmpty())
    }

    @Test
    fun `openViewer resolves the initial NoRuntime state before starting a ready desktop`() = runTest {
        val rig = rig()
        assertEquals(DesktopState.NoRuntime, rig.manager.state.value)
        val process = rig.armProcess()
        process.lines.trySend("4242")

        rig.manager.openViewer()
        testScheduler.settle()

        assertTrue(rig.manager.viewerOpen.value)
        assertEquals(DesktopState.Running(1), rig.manager.state.value)
        assertEquals(1, rig.launcher.launches.size)
        assertEquals(1, rig.host.beginCalls)
        assertEquals(listOf(4242), rig.host.retainedPids)
        assertEquals(0, rig.host.endCalls)
    }

    // ---- installAndStart ----

    @Test
    fun `installAndStart on Stopped skips apt and starts the desktop`() = runTest {
        val rig = rig()
        testScheduler.settle()
        assertEquals(DesktopState.Stopped, rig.manager.state.value)
        val process = rig.armProcess()
        process.lines.trySend("4242")

        rig.manager.installAndStart()
        testScheduler.settle()

        assertTrue(rig.host.installCalls.isEmpty())
        assertEquals(DesktopState.Running(1), rig.manager.state.value)
        assertEquals(1, rig.launcher.launches.size)
        assertEquals(1, rig.host.beginCalls)
        assertEquals(listOf(4242), rig.host.retainedPids)
    }

    @Test
    fun `installAndStart on NeedsInstall installs and then starts the desktop`() = runTest {
        val rig = rig(completeBinaries = false)
        testScheduler.settle()
        assertEquals(DesktopState.NeedsInstall, rig.manager.state.value)
        val process = rig.armProcess()
        process.lines.trySend("4242")
        val states = mutableListOf<DesktopState>()
        backgroundScope.launch(Dispatchers.Unconfined) { rig.manager.state.collect { states += it } }
        rig.host.installBehavior = { call ->
            call.onLine("installing lxqt")
            createCompleteBinaries(rig.layout, rig.record)
            GuestCommandRunner.Outcome.Exited(0, emptyList())
        }

        rig.manager.installAndStart()
        testScheduler.settle()

        assertEquals(1, rig.host.installCalls.size)
        assertEquals(DesktopState.Running(1), rig.manager.state.value)
        assertEquals(1, rig.launcher.launches.size)
        assertEquals(1, rig.host.beginCalls)
        assertEquals(listOf(4242), rig.host.retainedPids)
        assertTrue(states.any { it is DesktopState.Installing })
        assertEquals(DesktopState.Running(1), states.last())
    }

    @Test
    fun `installAndStart does not start when installation fails`() = runTest {
        val rig = rig(completeBinaries = false)
        testScheduler.settle()
        val process = rig.armProcess()
        process.lines.trySend("4242")
        rig.host.installBehavior = { call ->
            call.onLine("apt failed")
            GuestCommandRunner.Outcome.Exited(100, emptyList())
        }

        rig.manager.installAndStart()
        testScheduler.settle()

        val state = rig.manager.state.value as DesktopState.Failed
        assertEquals(TestText.installFailed, state.message)
        assertEquals("apt failed", state.detail)
        assertEquals(1, rig.host.installCalls.size)
        assertTrue(rig.launcher.launches.isEmpty())
        assertEquals(0, rig.host.beginCalls)
        assertTrue(rig.host.retainedPids.isEmpty())
        assertEquals(0, rig.host.endCalls)
    }

    @Test
    fun `stop queued during installAndStart waits for install and start then stops releasing once`() = runTest {
        val rig = rig(completeBinaries = false)
        testScheduler.settle()
        val process = rig.armProcess()
        process.lines.trySend("4242")
        val gate = CompletableDeferred<Unit>()
        rig.host.installBehavior = {
            gate.await()
            createCompleteBinaries(rig.layout, rig.record)
            GuestCommandRunner.Outcome.Exited(0, emptyList())
        }

        rig.manager.installAndStart()
        testScheduler.runCurrent()
        assertTrue(rig.manager.state.value is DesktopState.Installing)
        assertEquals(1, rig.host.installCalls.size)
        assertTrue(rig.launcher.launches.isEmpty())

        rig.manager.stopDesktop()
        testScheduler.runCurrent()
        assertTrue(rig.manager.state.value is DesktopState.Installing)
        assertEquals(0, rig.host.endCalls)

        gate.complete(Unit)
        testScheduler.settle()

        assertEquals(DesktopState.Stopped, rig.manager.state.value)
        assertEquals(1, rig.host.installCalls.size)
        assertEquals(1, rig.launcher.launches.size)
        assertEquals(1, rig.host.beginCalls)
        assertEquals(1, rig.host.endCalls)
        assertEquals(listOf(4242), rig.host.retainedPids)
        assertEquals(listOf(4242), rig.host.releasedPids)
        assertNull(rig.manager.vncPassword)
    }

    // ---- readiness log and password redaction ----

    @Test
    fun `an occupied port is logged but does not skip auth readiness`() = runTest {
        val rig = rig()
        val process = rig.armProcess()
        process.lines.trySend("4242")
        rig.probe.portOpenResult = true
        rig.probe.authAnswer = { false }

        rig.manager.startDesktop()
        testScheduler.runCurrent()

        val hint = "Port " + DesktopManager.VNC_PORT + " is already in use"
        assertEquals(listOf(DesktopManager.VNC_PORT), rig.probe.openPorts)
        assertTrue(rig.manager.log.value.contains(hint))
        assertEquals(DesktopState.Starting, rig.manager.state.value)
        val password = requireNotNull(rig.manager.vncPassword)
        val callsBefore = rig.probe.authPasswords.size
        assertTrue(callsBefore >= 1)
        assertTrue(rig.probe.authPasswords.all { it == password })

        testScheduler.advanceTimeBy(fastTiming.readyPollMs * 5)
        testScheduler.runCurrent()
        assertEquals(DesktopState.Starting, rig.manager.state.value)
        assertTrue(rig.probe.authPasswords.size > callsBefore)

        rig.probe.authAnswer = { true }
        testScheduler.settle()
        assertEquals(DesktopState.Running(1), rig.manager.state.value)
        assertTrue(rig.probe.authPasswords.all { it == password })
        assertTrue(rig.probe.authPorts.all { it == DesktopManager.VNC_PORT })
        assertTrue(rig.manager.log.value.contains(hint))
        assertEquals(0, rig.host.endCalls)
    }

    @Test
    fun `start output redacts the generated VNC password`() = runTest {
        val rig = rig()
        val process = rig.armProcess()
        process.lines.trySend("4242")
        rig.probe.authAnswer = { false }

        rig.manager.startDesktop()
        testScheduler.runCurrent()
        val password = requireNotNull(rig.manager.vncPassword)
        process.lines.trySend("xvnc: password=" + password)
        process.lines.trySend("plain line")
        testScheduler.runCurrent()

        val log = rig.manager.log.value
        assertTrue(log.contains("password=[redacted]"))
        assertFalse(log.contains(password))
        assertTrue(log.contains("plain line"))

        rig.probe.authAnswer = { true }
        testScheduler.settle()
        assertEquals(DesktopState.Running(1), rig.manager.state.value)
        assertFalse(rig.manager.log.value.contains(password))
    }

    // ---- chroot pid file and lease races ----

    @Test
    fun `proot start retains the pid without writing the chroot desktop pid file`() = runTest {
        val rig = rig()
        val process = rig.armProcess()
        process.lines.trySend("4242 777")
        rig.manager.startDesktop()
        testScheduler.settle()

        assertEquals(DesktopState.Running(1), rig.manager.state.value)
        assertEquals(listOf(4242), rig.host.retainedPids)
        assertNull(DesktopPidFile.read(rig.layout))
        assertEquals(0, rig.host.killDesktopCalls)
        assertEquals(0, rig.host.chrootAvailableCalls)
        assertTrue(rig.host.killGroups.isEmpty())
    }

    @Test
    fun `stop requested while Starting ends Stopped and releases the lease once`() = runTest {
        val timing = fastTiming.copy(readyTimeoutMs = 100L, readyPollMs = 10L)
        val rig = rig(timing = timing)
        val process = rig.armProcess()
        process.lines.trySend("4242")
        rig.probe.authAnswer = { false }

        rig.manager.startDesktop()
        testScheduler.runCurrent()
        assertEquals(DesktopState.Starting, rig.manager.state.value)
        assertEquals(listOf(4242), rig.host.retainedPids)

        rig.manager.stopDesktop()
        testScheduler.runCurrent()
        assertEquals(DesktopState.Starting, rig.manager.state.value)
        assertEquals(0, rig.host.endCalls)

        process.end(5)
        testScheduler.settle()

        assertEquals(DesktopState.Stopped, rig.manager.state.value)
        assertEquals(1, rig.host.beginCalls)
        assertEquals(1, rig.host.endCalls)
        assertEquals(listOf(4242), rig.host.releasedPids)
        assertEquals(1, rig.launcher.launches.size)
        assertNull(rig.manager.vncPassword)
    }

    @Test
    fun `two concurrent stops share one lease release and one signal escalation`() = runTest {
        val rig = rig()
        val process = rig.armProcess()
        process.lines.trySend("4242")
        rig.manager.startDesktop()
        testScheduler.settle()
        assertEquals(DesktopState.Running(1), rig.manager.state.value)

        rig.table.alive[4242] = ProcInfo(4242, 1000, 1, "/fake/libproot.so")
        rig.table.alive[4243] = ProcInfo(4243, 4242, 2, "node")
        rig.table.onSignal = { pid, signal ->
            if (signal == ProcessTable.SIGKILL) {
                if (pid == 4242) {
                    rig.table.alive.clear()
                    process.end(137)
                } else {
                    rig.table.alive.remove(pid)
                }
            }
        }

        rig.manager.stopDesktop()
        rig.manager.stopDesktop()
        testScheduler.runCurrent()
        assertEquals(DesktopState.Stopping, rig.manager.state.value)
        testScheduler.settle()

        assertEquals(DesktopState.Stopped, rig.manager.state.value)
        assertEquals(listOf(4242), rig.host.releasedPids)
        assertEquals(1, rig.host.endCalls)
        assertEquals(4, rig.table.signals.size)
        assertEquals(1, rig.table.signals.count { it.pid == 4242 && it.signal == ProcessTable.SIGKILL })
        assertEquals(1, rig.table.signals.count { it.pid == 4243 && it.signal == ProcessTable.SIGTERM })
        assertNull(rig.manager.vncPassword)
    }

    @Test
    fun `proot stop without a pid and root waits noRootWait then stops`() = runTest {
        val timing = fastTiming.copy(noRootWaitMs = 100L, stopPollMs = 10L)
        val rig = rig(timing = timing)
        val process = rig.armProcess()
        rig.manager.startDesktop()
        testScheduler.settle()
        assertEquals(DesktopState.Running(1), rig.manager.state.value)
        assertTrue(rig.host.retainedPids.isEmpty())

        val t0 = testScheduler.currentTime
        rig.manager.stopDesktop()
        testScheduler.runCurrent()
        assertEquals(DesktopState.Stopping, rig.manager.state.value)
        testScheduler.advanceTimeBy(timing.noRootWaitMs / 2)
        testScheduler.runCurrent()
        assertEquals(DesktopState.Stopping, rig.manager.state.value)
        assertTrue(process.isAlive)
        assertEquals(0, rig.host.endCalls)

        testScheduler.advanceTimeBy(timing.noRootWaitMs / 2)
        testScheduler.runCurrent()

        assertEquals(DesktopState.Stopped, rig.manager.state.value)
        assertTrue(testScheduler.currentTime >= t0 + timing.noRootWaitMs)
        assertTrue(process.isAlive)
        assertTrue(rig.table.signals.isEmpty())
        assertTrue(rig.host.releasedPids.isEmpty())
        assertEquals(1, rig.host.endCalls)
        assertNull(rig.manager.vncPassword)
    }
}
