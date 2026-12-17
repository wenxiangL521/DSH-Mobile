package com.labteto.dshmobile.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RuntimeLayoutFeatureTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun record(features: List<FeatureRecord> = emptyList()) = InstalledRecord(
        releaseId = "r1",
        sequence = 10,
        abi = "x86_64",
        harnessVersion = "1.0.0",
        nodeVersion = "24.22.3",
        base = LayerRecord("base-1", "base-base-1-aaaaaaaaaaaa", "a".repeat(64)),
        harness = LayerRecord("harness-1", "harness-harness-1-bbbbbbbbbbbb", "b".repeat(64)),
        entrypoint = "/usr/local/bin/dsh",
        readinessPrefix = "dsh web: http://127.0.0.1:",
        fakeProc = emptyList(),
        resolvConf = "/etc/resolv.conf",
        features = features,
    )

    private val desktop = FeatureRecord(
        "desktop",
        listOf(
            LayerRecord("desktop-1", "desktop-desktop-1-cccccccccccc", "c".repeat(64)),
            LayerRecord("icons-1", "desktop-icons-1-dddddddddddd", "d".repeat(64)),
        ),
    )

    @Test
    fun `feature records roll over as prior and restore whole`() {
        val installed = record(listOf(desktop))
        val prior = installed.asPrior()
        assertEquals(listOf(desktop), prior.features)
        assertEquals(installed, prior.restore("x86_64"))
        val dirs = installed.layerDirs()
        assertTrue(
            dirs.containsAll(
                setOf(
                    "base-base-1-aaaaaaaaaaaa",
                    "harness-harness-1-bbbbbbbbbbbb",
                    "desktop-desktop-1-cccccccccccc",
                    "desktop-icons-1-dddddddddddd",
                ),
            ),
        )
        assertEquals(4, dirs.size)
    }

    @Test
    fun `trial keeps both feature sets and rollback brings the old features back`() {
        val old = record(listOf(FeatureRecord("desktop", listOf(LayerRecord("old", "desktop-old", "c".repeat(64))))))
        val new = record(listOf(FeatureRecord("desktop", listOf(LayerRecord("new", "desktop-new", "d".repeat(64))))))
            .copy(trial = old.asPrior())
        assertEquals(
            setOf("base-base-1-aaaaaaaaaaaa", "harness-harness-1-bbbbbbbbbbbb", "desktop-old", "desktop-new"),
            new.layerDirs(),
        )
        val restored = new.trial!!.restore("x86_64")
        assertEquals(old.features, restored.features)
        assertEquals(old, restored)
    }

    @Test
    fun `old installed json without features reads as the empty default`() {
        val layout = RuntimeLayout(tmp.newFolder("runtime-old"), tmp.newFolder("cache-old"))
        val store = InstalledStore(layout)
        val legacy = record()
        store.write(legacy)
        val text = layout.installedFile.readText()
        assertFalse(text.contains("\"features\""))
        val read = store.read()!!
        assertEquals(legacy, read)
        assertEquals(emptyList<FeatureRecord>(), read.features)
    }

    @Test
    fun `features round-trip through installed json and unknown fields are ignored`() {
        val layout = RuntimeLayout(tmp.newFolder("runtime-new"), tmp.newFolder("cache-new"))
        val store = InstalledStore(layout)
        val installed = record(listOf(desktop))
        val trialFeatures = listOf(FeatureRecord("desktop", listOf(LayerRecord("old", "desktop-old", "e".repeat(64)))))
        val withTrial = installed.copy(trial = record(trialFeatures).asPrior())
        store.write(withTrial)
        assertTrue(layout.installedFile.readText().contains("\"features\""))
        assertEquals(withTrial, store.read())
        val extended = layout.installedFile.readText().replaceFirst("{", "{\"futureField\": [1, 2],")
        layout.installedFile.writeText(extended)
        assertEquals(withTrial, store.read())
    }
}
