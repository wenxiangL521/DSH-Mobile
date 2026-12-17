package com.labteto.dshmobile.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RuntimeInstallProbeTest {

    @get:Rule val tmp = TemporaryFolder()

    private lateinit var layout: RuntimeLayout
    private lateinit var store: InstalledStore
    private lateinit var probe: RuntimeInstallProbe

    @Before
    fun setUp() {
        layout = RuntimeLayout(
            root = File(tmp.newFolder("no_backup"), "runtime"),
            cache = File(tmp.newFolder("cache"), "runtime"),
        )
        store = InstalledStore(layout)
        probe = RuntimeInstallProbe(layout)
    }

    private fun record() = InstalledRecord(
        releaseId = "r1",
        sequence = 1,
        abi = "x86_64",
        harnessVersion = "0.2.2",
        nodeVersion = "24",
        base = LayerRecord("base", "base-r1", "a".repeat(64)),
        harness = LayerRecord("harness", "harness-r1", "b".repeat(64)),
        entrypoint = "/opt/dsh/bin.js",
        readinessPrefix = "listening",
        fakeProc = emptyList(),
        resolvConf = "",
    )

    @Test
    fun `unsupported wins over an installed record`() {
        store.write(record())
        val unsupported = RuntimeUnsupported.BinariesMissing
        assertEquals(RuntimeState.NotSupported(unsupported), probe.initialState(unsupported))
    }

    @Test
    fun `no record means not installed`() {
        assertEquals(RuntimeState.NotInstalled, probe.initialState(unsupported = null))
        assertNull(probe.installedRuntime())
    }

    @Test
    fun `a record means stopped with the installed runtime`() {
        store.write(record())
        val state = probe.initialState(unsupported = null)
        assertTrue(state is RuntimeState.Stopped)
        val installed = (state as RuntimeState.Stopped).installed
        assertEquals("r1", installed.releaseId)
        assertEquals(1L, installed.sequence)
        assertEquals("0.2.2", installed.harnessVersion)
        assertEquals("base", installed.baseId)
        assertEquals("harness", installed.harnessId)
        assertFalse(installed.harnessOnTrial)
        assertEquals(installed, probe.installedRuntime())
    }
}
