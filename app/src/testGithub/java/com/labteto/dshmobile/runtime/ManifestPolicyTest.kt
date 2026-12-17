package com.labteto.dshmobile.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ManifestPolicyTest {

    private val real: ByteArray =
        requireNotNull(javaClass.getResourceAsStream("/runtime/release-2026.11.14-1.manifest.json")).use { it.readBytes() }
    private val manifest = RuntimeManifest.parse(real)
    private val x86 = manifest.archs.getValue("x86_64")
    private val minimalBase = x86.layers.first { it.name == LAYER_BASE }
    private val harness = x86.layers.first { it.name == LAYER_HARNESS }

    private fun feature(
        id: String = "desktop",
        requiresBase: String = minimalBase.id,
        owns: List<String> = listOf("/usr/share/desktop"),
    ) = RuntimeManifest.Feature(
        id = id,
        requiresBase = requiresBase,
        layers = listOf(
            RuntimeManifest.Layer(
                file = "feature-$id.tar.zst",
                size = 1234,
                sha256 = "e".repeat(64),
                name = id,
                id = "$id-1",
                compression = "zstd",
                unpackedSize = 5678,
                entries = 3,
                owns = owns,
            ),
        ),
    )

    private fun featureManifest(
        features: List<RuntimeManifest.Feature> = listOf(feature()),
        desktopBase: RuntimeManifest.Layer? = null,
        base: RuntimeManifest.Layer = minimalBase,
        harnessLayer: RuntimeManifest.Layer = harness,
    ): RuntimeManifest = manifest.copy(
        archs = manifest.archs + ("x86_64" to x86.copy(
            layers = listOf(base, harnessLayer),
            desktopBase = desktopBase,
            features = features,
        )),
    )

    private fun featureRecords(vararg features: RuntimeManifest.Feature) = features.map { feature ->
        FeatureRecord(feature.id, feature.layers.map { LayerRecord(it.id, "base-dir", it.sha256) })
    }

    private fun featureInstalled(
        features: List<FeatureRecord>,
        harnessLayer: RuntimeManifest.Layer = harness,
    ) = installed("x", "y").copy(
        base = LayerRecord(minimalBase.id, "base-dir", minimalBase.sha256),
        harness = LayerRecord(harnessLayer.id, "harness-dir", harnessLayer.sha256),
        features = features,
    )

    private fun installed(base: String, harness: String, sequence: Long = manifest.sequence, abi: String = "x86_64") = InstalledRecord(
        releaseId = "old",
        sequence = sequence,
        abi = abi,
        harnessVersion = "0.0.1",
        nodeVersion = "24",
        base = LayerRecord(base, "base-$base", "0".repeat(64)),
        harness = LayerRecord(harness, "harness-$harness", "0".repeat(64)),
        entrypoint = "/usr/local/bin/dsh",
        readinessPrefix = "dsh web: http://127.0.0.1:",
        fakeProc = emptyList(),
        resolvConf = "/etc/resolv.conf",
    )

    @Test
    fun `minAppVersion refuses an older app`() {
        val decision = ManifestPolicy.decide(manifest, "0.21.1", listOf("x86_64"), null)
        assertEquals(ManifestPolicy.Decision.Refused(RuntimeFailure.AppTooOld("0.22.0")), decision)
        // A prerelease of the minimum version is still older than it.
        assertTrue(ManifestPolicy.decide(manifest, "0.22.0-rc.1", listOf("x86_64"), null) is ManifestPolicy.Decision.Refused)
        assertTrue(ManifestPolicy.decide(manifest, "garbage", listOf("x86_64"), null) is ManifestPolicy.Decision.Refused)
    }

    @Test
    fun `a manifest naming a key the app does not pin is refused as bad manifest`() {
        val unknown = manifest.copy(signing = manifest.signing.copy(keyId = "0000000000000000"))
        assertEquals(
            ManifestPolicy.Decision.Refused(RuntimeFailure.BadManifest("keyId 0000000000000000")),
            ManifestPolicy.decide(unknown, "0.22.0", listOf("x86_64"), null),
        )
    }

    @Test
    fun `a fresh install takes both layers for the first supported ABI`() {
        val decision = ManifestPolicy.decide(manifest, "0.22.0", listOf("arm64-v8a", "x86_64"), null) as ManifestPolicy.Decision.Install
        assertEquals("arm64-v8a", decision.abi)
        assertEquals(listOf("base", "harness"), decision.layers.map { it.name })
        assertEquals(74011586L + 85601767L, decision.downloadBytes)
        val x86 = ManifestPolicy.decide(manifest, "1.0.0", listOf("x86_64"), null) as ManifestPolicy.Decision.Install
        assertEquals("x86_64", x86.abi)
    }

    @Test
    fun `a device with no 64-bit ABI we ship gets no build`() {
        val decision = ManifestPolicy.decide(manifest, "0.22.0", listOf("armeabi-v7a"), null)
        assertTrue((decision as ManifestPolicy.Decision.Refused).failure is RuntimeFailure.NoBuildForDevice)
        assertEquals(null, ManifestPolicy.deviceAbi(listOf("x86", "armeabi-v7a")))
    }

    @Test
    fun `a lower sequence than the installed one is a rollback and refused`() {
        val newer = installed(base = "x", harness = "y", sequence = manifest.sequence + 1)
        val decision = ManifestPolicy.decide(manifest, "0.22.0", listOf("x86_64"), newer)
        assertEquals(
            ManifestPolicy.Decision.Refused(RuntimeFailure.OlderRelease(manifest.sequence + 1, manifest.sequence)),
            decision,
        )
    }

    @Test
    fun `a lower sequence is accepted only for the person's own go back`() {
        val newer = installed(base = "x", harness = "y", sequence = manifest.sequence + 1)
        val goBack = ManifestPolicy.decide(manifest, "0.22.0", listOf("x86_64"), newer, allowOlder = true)
        assertTrue(goBack is ManifestPolicy.Decision.Install)
        // Every other path (the default) still refuses it.
        assertTrue(ManifestPolicy.decide(manifest, "0.22.0", listOf("x86_64"), newer) is ManifestPolicy.Decision.Refused)
        assertTrue(ManifestPolicy.decide(manifest, "0.22.0", listOf("x86_64"), newer, allowOlder = false) is ManifestPolicy.Decision.Refused)
        // Going back does not get past the other checks: an app too old for it is still refused.
        assertEquals(
            ManifestPolicy.Decision.Refused(RuntimeFailure.AppTooOld(manifest.minAppVersion)),
            ManifestPolicy.decide(manifest, "0.21.1", listOf("x86_64"), newer, allowOlder = true),
        )
    }

    @Test
    fun `only changed layers are fetched`() {
        val base = manifest.layer("x86_64", "base")!!
        val harness = manifest.layer("x86_64", "harness")!!
        fun record(layer: RuntimeManifest.Layer) = LayerRecord(layer.id, "dir", layer.sha256)
        val current = installed("x", "y").copy(base = record(base), harness = record(harness))
        fun decide(record: InstalledRecord) = ManifestPolicy.decide(manifest, "0.22.0", listOf("x86_64"), record)

        assertTrue(decide(current) is ManifestPolicy.Decision.UpToDate)
        val harnessOnly = decide(current.copy(harness = LayerRecord("dsh-0.1.0", "dir", "0".repeat(64)))) as ManifestPolicy.Decision.Install
        assertEquals(listOf("harness"), harnessOnly.layers.map { it.name })
        assertFalse(harnessOnly.baseChanges)
        val baseOnly = decide(current.copy(base = LayerRecord("old-base", "dir", "0".repeat(64)))) as ManifestPolicy.Decision.Install
        assertEquals(listOf("base"), baseOnly.layers.map { it.name })
    }

    @Test
    fun `a different archive under the same layer id is still an update`() {
        // Release 2026.11.14-2 shipped a new harness archive as dsh-0.2.2-rc.1, the id 2026.11.14-1 used.
        val base = manifest.layer("x86_64", "base")!!
        val harness = manifest.layer("x86_64", "harness")!!
        val record = installed("x", "y").copy(
            base = LayerRecord(base.id, "dir", base.sha256),
            harness = LayerRecord(harness.id, "dir", "f".repeat(64)),
        )
        val decision = ManifestPolicy.decide(manifest, "0.22.0", listOf("x86_64"), record) as ManifestPolicy.Decision.Install
        assertEquals(listOf("harness"), decision.layers.map { it.name })
        val layout = RuntimeLayout(java.io.File("r"), java.io.File("c"))
        assertTrue(layout.harnessDir(harness.id, harness.sha256) != layout.harnessDir(harness.id, "f".repeat(64)))
    }

    @Test
    fun `a feature manifest selects minimal base and desktop feature when desktopRuntime is true`() {
        val featureLayer = feature().layers.single()
        val desktopBase = minimalBase.copy(file = "desktop.tar.zst", id = "desktop-base", sha256 = "d".repeat(64))
        val fm = featureManifest(desktopBase = desktopBase)
        val decision = ManifestPolicy.decide(fm, "0.22.0", listOf("x86_64"), null, desktopRuntime = true)
            as ManifestPolicy.Decision.Install
        assertEquals(minimalBase, decision.targetBase)
        assertEquals(harness, decision.targetHarness)
        assertEquals(listOf("desktop"), decision.features.map { it.id })
        assertEquals(listOf("base", "desktop", "harness"), decision.layers.map { it.name })
        assertEquals(listOf(featureLayer), decision.featureLayers)
        assertEquals(minimalBase.size + featureLayer.size + harness.size, decision.downloadBytes)
    }

    @Test
    fun `desktopRuntime false skips features and uses the minimal base on a feature manifest`() {
        val desktopBase = minimalBase.copy(file = "desktop.tar.zst", id = "desktop-base", sha256 = "d".repeat(64))
        val fm = featureManifest(desktopBase = desktopBase)
        val decision = ManifestPolicy.decide(fm, "0.22.0", listOf("x86_64"), null, desktopRuntime = false)
            as ManifestPolicy.Decision.Install
        assertEquals(minimalBase, decision.targetBase)
        assertEquals(emptyList<RuntimeManifest.Feature>(), decision.features)
        assertEquals(listOf("base", "harness"), decision.layers.map { it.name })
    }

    @Test
    fun `old manifests keep the desktopBase fallback`() {
        val desktopBase = minimalBase.copy(file = "desktop.tar.zst", id = "desktop-base", sha256 = "d".repeat(64))
        val old = manifest.copy(
            archs = manifest.archs + ("x86_64" to x86.copy(layers = listOf(minimalBase, harness), desktopBase = desktopBase)),
        )
        val desktop = ManifestPolicy.decide(old, "0.22.0", listOf("x86_64"), null, desktopRuntime = true)
            as ManifestPolicy.Decision.Install
        assertEquals(desktopBase, desktop.targetBase)
        assertEquals(emptyList<RuntimeManifest.Feature>(), desktop.features)
        assertEquals(listOf("base", "harness"), desktop.layers.map { it.name })

        val plain = ManifestPolicy.decide(old, "0.22.0", listOf("x86_64"), null, desktopRuntime = false)
            as ManifestPolicy.Decision.Install
        assertEquals(minimalBase, plain.targetBase)
    }

    @Test
    fun `a harness-only update keeps the current feature rootfs`() {
        val desktop = feature()
        val fm = featureManifest(listOf(desktop))
        val current = featureInstalled(featureRecords(desktop))
        val newHarness = harness.copy(file = "harness-new.tar.zst", id = "dsh-new", sha256 = "9".repeat(64))
        val next = featureManifest(listOf(desktop), harnessLayer = newHarness)
        val decision = ManifestPolicy.decide(next, "0.22.0", listOf("x86_64"), current, desktopRuntime = true)
            as ManifestPolicy.Decision.Install
        assertEquals(listOf("harness"), decision.layers.map { it.name })
        assertEquals(listOf("desktop"), decision.features.map { it.id })
        assertFalse(decision.baseChanges)
        assertTrue(decision.harnessChanges)
        assertEquals(newHarness.size, decision.downloadBytes)

        val upToDate = current.copy(harness = LayerRecord(newHarness.id, "harness-dir", newHarness.sha256))
        assertTrue(ManifestPolicy.decide(next, "0.22.0", listOf("x86_64"), upToDate, desktopRuntime = true) is ManifestPolicy.Decision.UpToDate)
    }

    @Test
    fun `feature changes or an old record without features recompose base plus features`() {
        val first = feature()
        val second = feature().copy(
            layers = listOf(first.layers.single().copy(sha256 = "f".repeat(64))),
        )
        val current = featureInstalled(featureRecords(first))
        val changed = ManifestPolicy.decide(
            featureManifest(listOf(second)),
            "0.22.0",
            listOf("x86_64"),
            current,
            desktopRuntime = true,
        ) as ManifestPolicy.Decision.Install
        assertEquals(listOf("base", "desktop"), changed.layers.map { it.name })
        assertTrue(changed.baseChanges)
        assertFalse(changed.harnessChanges)

        // The old record may point at a legacy desktopBase with the same base id/hash; the missing
        // feature record still forces base+feature recomposition.
        val legacy = current.copy(features = emptyList())
        val recompose = ManifestPolicy.decide(
            featureManifest(listOf(first)),
            "0.22.0",
            listOf("x86_64"),
            legacy,
            desktopRuntime = true,
        ) as ManifestPolicy.Decision.Install
        assertEquals(listOf("base", "desktop"), recompose.layers.map { it.name })
    }

    @Test
    fun `switching features off unpacks the plain base again`() {
        val desktop = feature()
        val fm = featureManifest(listOf(desktop))
        val current = featureInstalled(featureRecords(desktop))
        val decision = ManifestPolicy.decide(fm, "0.22.0", listOf("x86_64"), current, desktopRuntime = false)
            as ManifestPolicy.Decision.Install
        assertEquals(listOf("base"), decision.layers.map { it.name })
        assertEquals(emptyList<RuntimeManifest.Feature>(), decision.features)
        assertTrue(decision.baseChanges)
        assertFalse(decision.harnessChanges)
    }

    @Test
    fun `explicit features are selected and bad feature manifests are refused`() {
        val desktop = feature()
        val fonts = feature(id = "fonts", owns = listOf("/usr/share/fonts"))
        val fm = featureManifest(listOf(desktop, fonts))
        val explicit = ManifestPolicy.decide(
            fm,
            "0.22.0",
            listOf("x86_64"),
            null,
            desktopRuntime = false,
            desiredFeatures = setOf("fonts"),
        ) as ManifestPolicy.Decision.Install
        assertEquals(listOf("fonts"), explicit.features.map { it.id })
        assertEquals(listOf("base", "fonts", "harness"), explicit.layers.map { it.name })

        val unknown = ManifestPolicy.decide(
            fm,
            "0.22.0",
            listOf("x86_64"),
            null,
            desiredFeatures = setOf("missing"),
        )
        assertTrue((unknown as ManifestPolicy.Decision.Refused).failure is RuntimeFailure.BadManifest)

        val wrongBase = ManifestPolicy.decide(
            featureManifest(listOf(feature(requiresBase = "other-base"))),
            "0.22.0",
            listOf("x86_64"),
            null,
            desktopRuntime = true,
        )
        assertTrue((wrongBase as ManifestPolicy.Decision.Refused).failure is RuntimeFailure.BadManifest)

        val noLayers = ManifestPolicy.decide(
            featureManifest(listOf(desktop.copy(layers = emptyList()))),
            "0.22.0",
            listOf("x86_64"),
            null,
            desktopRuntime = true,
        )
        assertTrue((noLayers as ManifestPolicy.Decision.Refused).failure is RuntimeFailure.BadManifest)
    }

    @Test
    fun `unknown fields are ignored and a newer schema is refused`() {
        val text = real.decodeToString()
        val extended = text.replaceFirst("{", """{"somethingNew": {"nested": [1, 2]},""")
        assertEquals(manifest, RuntimeManifest.parse(extended.toByteArray()))
        expectBad(text.replace("\"schemaVersion\": 1", "\"schemaVersion\": 2"), "schema")
    }

    @Test
    fun `asset names that are not plain file names are refused`() {
        val text = real.decodeToString()
        expectBad(text.replace("\"dsh-runtime-base-x86_64.tar.zst\"", "\"../../evil.tar.zst\""), "asset name")
        expectBad(text.replace("https://github.com/sorsama", "http://github.com/sorsama"), "https")
        expectBad(text.replace("\"compression\": \"zstd\"", "\"compression\": \"xz\""), "compression")
    }

    @Test
    fun `manifest guest paths reject traversal, colon and control characters`() {
        for (good in listOf(
            "/usr/local/bin/dsh", "/etc/resolv.conf", "/proc/stat", "/opt/dsh-runtime/proc/loadavg",
            "/usr/local/bin/dsh_1.2+3@x-y",
        )) {
            assertTrue("should be valid: $good", isGuestPath(good))
        }
        for (bad in listOf(
            "dsh", "/", "//", "/usr/../bin/dsh", "/usr/./bin/dsh", "/usr//bin/dsh", "/usr/bin/",
            "/usr/bin/dsh:x", "/usr/bin/dsh\n", "/usr/bin/dsh\r", "/usr/bin/dsh with space",
            "/usr/bin/dsh;id",
        )) {
            assertFalse("should be rejected: $bad", isGuestPath(bad))
        }
        val text = real.decodeToString()
        expectBad(text.replace("\"/usr/local/bin/dsh\"", "\"/usr/local/bin/dsh; id\""), "entrypoint")
        expectBad(text.replace("\"/etc/resolv.conf\"", "\"/etc/../resolv.conf\""), "resolvConf")
        expectBad(text.replace("\"/etc/resolv.conf\"", "\"/etc/resolv.conf:x\""), "resolvConf")
    }

    @Test
    fun `semantic versions compare like semver`() {
        fun v(s: String) = AppVersion.parse(s)!!
        assertTrue(v("0.22.0") > v("0.21.9"))
        assertTrue(v("1.0.0") > v("0.99.99"))
        assertTrue(v("0.22.0") > v("0.22.0-rc.2"))
        assertTrue(v("0.22.0-rc.10") > v("0.22.0-rc.2"))
        assertTrue(v("0.22.0-beta") > v("0.22.0-alpha.9"))
        assertEquals(0, v("v0.22.0+build.5").compareTo(v("0.22.0")))
        assertEquals(0, v("0.22").compareTo(v("0.22.0")))
        assertEquals(null, AppVersion.parse("latest"))
        assertTrue(AppVersion.satisfies("0.22.0", "0.22.0"))
        assertFalse(AppVersion.satisfies("0.21.1", "0.22.0"))
    }

    private fun expectBad(json: String, mention: String) {
        try {
            RuntimeManifest.parse(json.toByteArray())
            fail("expected a refusal mentioning '$mention'")
        } catch (e: ManifestException) {
            assertTrue("'${e.message}' should mention '$mention'", e.message!!.contains(mention))
        }
    }
}
