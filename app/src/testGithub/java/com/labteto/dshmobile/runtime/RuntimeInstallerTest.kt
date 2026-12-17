package com.labteto.dshmobile.runtime

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.CancellationException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RuntimeInstallerTest {
    @get:Rule val tmp = TemporaryFolder()

    private lateinit var fx: RuntimeFixture

    @Before
    fun setUp() {
        fx = RuntimeFixture(tmp)
    }

    @After
    fun tearDown() = fx.close()

    private fun available(installer: RuntimeInstaller): RuntimeInstaller.CheckResult.Available = runBlocking {
        val check = installer.check()
        check as? RuntimeInstaller.CheckResult.Available ?: error("expected an available release, got $check")
    }

    private fun install(installer: RuntimeInstaller, events: MutableList<InstallEvent> = mutableListOf()): InstalledRecord = runBlocking {
        val check = available(installer)
        installer.apply(check.manifest, check.decision, onEvent = { events += it })
    }

    private val oldArchiveTime = 1_600_000_000_000L

    private fun fakeArchive(name: String, size: Int, lastModified: Long): File {
        fx.layout.archives.mkdirs()
        return File(fx.layout.archives, name).apply {
            writeBytes(ByteArray(size))
            setLastModified(lastModified)
        }
    }

    /** Nothing under the runtime root but what [record] names and the user-data directories. */
    private fun assertOnlyCommitted(record: InstalledRecord?) {
        val names = fx.layout.root.list().orEmpty().toSet()
        val layerDirs = names.filter { it.startsWith("base-") || it.startsWith("harness-") || it.startsWith(".staging-") }.toSet()
        val expected = record?.layerDirs().orEmpty()
        assertEquals(expected, layerDirs)
        assertEquals(record != null, fx.layout.installedFile.exists())
    }

    @Test
    fun `a fresh install downloads, verifies, unpacks and commits both layers`() {
        val base = fx.baseLayer()
        val harness = fx.harnessLayer("1.0.0")
        fx.publish(base, harness, sequence = 100)
        val events = mutableListOf<InstallEvent>()
        val record = install(fx.installer(), events)

        assertEquals("test-100", record.releaseId)
        assertEquals("1.0.0", record.harnessVersion)
        assertNull(record.trial)
        assertEquals(record, InstalledStore(fx.layout).read())
        assertOnlyCommitted(record)

        val rootfs = File(fx.layout.root, record.base.dir)
        assertEquals("elf", File(rootfs, "usr/bin/bash").readText())
        assertEquals("usr/bin", fx.fs.linkTarget(File(rootfs, "bin")))
        // Mount points for the binds start adds.
        assertTrue(File(rootfs, "opt/dsh").isDirectory)
        assertTrue(File(rootfs, "usr/local/bin/dsh").isFile)
        assertTrue(File(rootfs, "workspaces").isDirectory)
        val harnessDir = File(fx.layout.root, record.harness.dir)
        assertTrue(File(harnessDir, "opt/dsh/layer.json").readText().contains("1.0.0"))

        // Progress went through every phase for both layers, and the downloads are gone.
        assertTrue(events.any { it is InstallEvent.Downloading && it.progress.layer == "harness" })
        assertEquals(listOf("base", "harness"), events.filterIsInstance<InstallEvent.Verifying>().map { it.layer })
        assertTrue(events.any { it is InstallEvent.Unpacking && it.progress.layer == "base" && it.progress.entriesDone == 21 })
        assertEquals(emptyList<String>(), fx.layout.downloads.list().orEmpty().toList())
    }

    @Test
    fun `a manifest signed by another key is refused before anything is downloaded`() = runBlocking {
        val base = fx.baseLayer()
        val harness = fx.harnessLayer("1.0.0")
        fx.publish(base, harness, sequence = 100, signer = TestSigningKey())
        assertEquals(RuntimeInstaller.CheckResult.Refused(RuntimeFailure.BadSignature), fx.installer().check())
        assertTrue(fx.assetRequests(base).isEmpty())
        assertOnlyCommitted(null)
    }

    @Test
    fun `an app older than minAppVersion is refused`() = runBlocking {
        fx.publish(fx.baseLayer(), fx.harnessLayer("1.0.0"), sequence = 100, minAppVersion = "0.22.0")
        assertEquals(
            RuntimeInstaller.CheckResult.Refused(RuntimeFailure.AppTooOld("0.22.0")),
            fx.installer(appVersion = "0.21.1").check(),
        )
    }

    @Test
    fun `too little space fails before the first byte is fetched`() = runBlocking {
        val base = fx.baseLayer()
        fx.publish(base, fx.harnessLayer("1.0.0"), sequence = 100)
        fx.freeBytes = 4096
        val installer = fx.installer()
        val check = available(installer)
        try {
            installer.apply(check.manifest, check.decision, onEvent = {})
            fail("must refuse for space")
        } catch (e: InstallException) {
            val failure = e.failure as RuntimeFailure.NoSpace
            assertEquals(4096L, failure.availableBytes)
            assertTrue(failure.neededBytes > 128L shl 20)
        }
        assertTrue(fx.assetRequests(base).isEmpty())
        assertOnlyCommitted(null)
    }

    @Test
    fun `a layer that does not match its hash is deleted and nothing is installed`() = runBlocking {
        val base = fx.baseLayer()
        val tampered = base.bytes.copyOf().also { it[600] = (it[600] + 1).toByte() }
        fx.publish(base, fx.harnessLayer("1.0.0"), sequence = 100, servedBase = tampered)
        val installer = fx.installer()
        val check = available(installer)
        try {
            installer.apply(check.manifest, check.decision, onEvent = {})
            fail("must refuse the tampered layer")
        } catch (e: DownloadException) {
            assertEquals(RuntimeFailure.ChecksumMismatch(base.file), e.failure)
        }
        assertOnlyCommitted(null)
        assertEquals(emptyList<String>(), fx.layout.downloads.list().orEmpty().toList())
    }

    @Test
    fun `an archive that breaks a rule halfway leaves nothing installed`() = runBlocking {
        val base = fx.baseLayer()
        val evil = fx.harnessLayer("1.0.0") { file("../../escaped", "x") }
        fx.publish(base, evil, sequence = 100)
        val installer = fx.installer()
        val check = available(installer)
        try {
            installer.apply(check.manifest, check.decision, onEvent = {})
            fail("must refuse")
        } catch (e: InstallException) {
            assertTrue(e.failure.toString(), e.failure is RuntimeFailure.BadArchive)
        }
        // The base had been unpacked and renamed into place; it is taken away again.
        assertOnlyCommitted(null)
        assertFalse(File(fx.layout.root.parentFile, "escaped").exists())
        assertFalse(File(fx.layout.root, "escaped").exists())
    }

    @Test
    fun `a broken-off download resumes on retry and only the rest is fetched`() = runBlocking {
        val base = fx.baseLayer()
        val harness = fx.harnessLayer("1.0.0")
        fx.publish(base, harness, sequence = 100)
        fx.release.breakNext += "rel/assets/${harness.file}"
        val installer = fx.installer()
        val check = available(installer)
        try {
            installer.apply(check.manifest, check.decision, onEvent = {})
            fail("the first attempt breaks off")
        } catch (e: DownloadException) {
            assertTrue(e.failure is RuntimeFailure.Network)
        }
        assertOnlyCommitted(null)
        val record = installer.apply(check.manifest, check.decision, onEvent = {})
        assertOnlyCommitted(record)
        // The base finished the first time and was not fetched again; the harness was resumed.
        assertEquals(1, fx.assetRequests(base).size)
        assertTrue(fx.assetRequests(harness).last().second!!.startsWith("bytes="))
    }

    @Test
    fun `a lower sequence than the installed release is refused`() = runBlocking {
        fx.publish(fx.baseLayer(), fx.harnessLayer("1.0.0"), sequence = 100)
        install(fx.installer())
        fx.publish(fx.baseLayer(), fx.harnessLayer("0.9.0"), sequence = 90)
        assertEquals(
            RuntimeInstaller.CheckResult.Refused(RuntimeFailure.OlderRelease(100, 90)),
            fx.installer().check(),
        )
    }

    @Test
    fun `a harness-only update fetches only the harness and keeps the previous one on trial`() = runBlocking {
        val base = fx.baseLayer()
        val v1 = fx.harnessLayer("1.0.0")
        fx.publish(base, v1, sequence = 100)
        val first = install(fx.installer())

        val v2 = fx.harnessLayer("2.0.0")
        fx.publish(base, v2, sequence = 101)
        val installer = fx.installer()
        val check = available(installer)
        assertEquals(listOf("harness"), check.decision.layers.map { it.name })
        assertEquals(v2.bytes.size.toLong(), check.toUpdate().downloadBytes)
        assertEquals(listOf(v2.bytes.size.toLong()), check.fetchedLayerBytes)
        val updated = installer.apply(check.manifest, check.decision, onEvent = {})

        assertEquals(1, fx.assetRequests(base).size) // only by the first install
        assertEquals(first.base, updated.base)
        assertEquals(first.harness, updated.trial!!.harness)
        assertEquals("1.0.0", updated.trial!!.harnessVersion)
        assertTrue(updated.onTrial)
        assertTrue(updated.toInstalledRuntime().harnessOnTrial)
        assertOnlyCommitted(updated)

        // Ready once: the previous harness goes.
        val committed = installer.commitTrial()!!
        assertNull(committed.trial)
        assertEquals("2.0.0", committed.harnessVersion)
        assertFalse(File(fx.layout.root, first.harness.dir).exists())
        assertOnlyCommitted(committed)
    }

    @Test
    fun `a new archive under the same harness id updates beside the old one`() = runBlocking {
        val base = fx.baseLayer()
        fx.publish(base, fx.harnessLayer("1.0.0"), sequence = 100)
        val first = install(fx.installer())
        // Same id, different bytes: what release 2026.11.14-2 did.
        fx.publish(base, fx.harnessLayer("1.0.0") { file("opt/dsh/runtime-pack/index", "packed") }, sequence = 101)
        val updated = install(fx.installer())
        assertEquals(first.harness.id, updated.harness.id)
        assertTrue(first.harness.dir != updated.harness.dir)
        assertEquals(first.harness, updated.trial?.harness)
        assertTrue(File(fx.layout.root, first.harness.dir).isDirectory)
        assertTrue(File(File(fx.layout.root, updated.harness.dir), "opt/dsh/runtime-pack/index").isFile)
        assertOnlyCommitted(updated)
        assertTrue(fx.installer().check() is RuntimeInstaller.CheckResult.UpToDate)
    }

    @Test
    fun `a harness on trial that never became ready is rolled back`() = runBlocking {
        val base = fx.baseLayer()
        fx.publish(base, fx.harnessLayer("1.0.0"), sequence = 100)
        val first = install(fx.installer())
        fx.publish(base, fx.harnessLayer("2.0.0"), sequence = 101)
        val updated = install(fx.installer())

        val rolledBack = fx.installer().rollbackTrial()!!
        assertEquals(first.harness, rolledBack.harness)
        assertEquals("1.0.0", rolledBack.harnessVersion)
        // The whole release comes back, not only its harness: the next check offers the update again.
        assertEquals(first.releaseId, rolledBack.releaseId)
        assertEquals(100, rolledBack.sequence)
        assertNull(rolledBack.trial)
        assertFalse(File(fx.layout.root, updated.harness.dir).exists())
        assertTrue(File(fx.layout.root, first.harness.dir).isDirectory)
        assertOnlyCommitted(rolledBack)
    }

    @Test
    fun `a base update swaps the base and keeps user data`() = runBlocking {
        val v1 = fx.harnessLayer("1.0.0")
        fx.publish(fx.baseLayer("base-a"), v1, sequence = 100)
        val first = install(fx.installer())
        fx.layout.home.mkdirs()
        File(fx.layout.home, "settings.json").writeText("{\"apiKey\":\"kept\"}")

        fx.publish(fx.baseLayer("base-b"), v1, sequence = 101)
        val updated = install(fx.installer())
        assertEquals("base-b", updated.base.id)
        assertEquals(first.harness, updated.harness)
        // A base change goes on trial too: the old base stays until the new one has started once.
        assertEquals(first.base, updated.trial!!.base)
        assertTrue(File(fx.layout.root, first.base.dir).isDirectory)
        assertOnlyCommitted(updated)

        val committed = fx.installer().commitTrial()!!
        assertFalse(File(fx.layout.root, first.base.dir).exists())
        assertEquals("{\"apiKey\":\"kept\"}", File(fx.layout.home, "settings.json").readText())
        assertOnlyCommitted(committed)
    }

    @Test
    fun `a base and harness update that never starts is rolled back whole and user data stays`() = runBlocking {
        fx.publish(fx.baseLayer("base-a"), fx.harnessLayer("1.0.0"), sequence = 100)
        val first = install(fx.installer())
        fx.layout.home.mkdirs()
        File(fx.layout.home, "sessions.json").writeText("[1]")

        fx.publish(fx.baseLayer("base-b"), fx.harnessLayer("2.0.0"), sequence = 101)
        val updated = install(fx.installer())
        assertEquals(setOf("base-b", "dsh-2.0.0"), setOf(updated.base.id, updated.harness.id))

        val back = fx.installer().rollbackTrial()!!
        assertEquals(first.base, back.base)
        assertEquals(first.harness, back.harness)
        assertEquals(first.releaseId, back.releaseId)
        assertFalse(File(fx.layout.root, updated.base.dir).exists())
        assertFalse(File(fx.layout.root, updated.harness.dir).exists())
        assertEquals("[1]", File(fx.layout.home, "sessions.json").readText())
        assertOnlyCommitted(back)
    }

    @Test
    fun `only the changed layers count toward the download size`() {
        val base = fx.baseLayer()
        fx.publish(base, fx.harnessLayer("1.0.0"), sequence = 100)
        val fresh = available(fx.installer())
        assertEquals(base.bytes.size.toLong() + fx.harnessLayer("1.0.0").bytes.size, fresh.toUpdate().downloadBytes)
        install(fx.installer())

        val v2 = fx.harnessLayer("2.0.0")
        fx.publish(base, v2, sequence = 101)
        val update = available(fx.installer()).toUpdate()
        assertEquals(v2.bytes.size.toLong(), update.downloadBytes)
        assertFalse(update.baseChanges)
        assertEquals(101, update.sequence)

        // A layer still on the device (the release kept for a rollback) is not fetched again.
        val layers = available(fx.installer()).decision.layers
        assertEquals(0, RuntimeInstaller.changedDownloadBytes(layers) { true })
        assertEquals(v2.bytes.size.toLong(), RuntimeInstaller.changedDownloadBytes(layers) { false })
    }

    @Test
    fun `going back fetches the previous manifest, accepts its lower sequence and checks it is that release`() = runBlocking {
        val base = fx.baseLayer()
        fx.publish(base, fx.harnessLayer("1.0.0"), sequence = 100, dir = "r100")
        fx.publish(base, fx.harnessLayer("2.0.0"), sequence = 101, previous = "r100" to 100L)
        val latest = install(fx.installer())
        assertEquals(100, latest.previousRelease!!.sequence)
        assertEquals(fx.manifestUrlOf("r100"), latest.previousRelease!!.manifestUrl)
        fx.installer().commitTrial()

        // The ordinary check still refuses the older release, even fetched from its own URL.
        assertEquals(
            RuntimeInstaller.CheckResult.Refused(RuntimeFailure.OlderRelease(101, 100)),
            fx.installer().check(fx.manifestUrlOf("r100")),
        )

        val back = fx.installer().checkPrevious() as RuntimeInstaller.CheckResult.Available
        assertEquals(100, back.manifest.sequence)
        assertEquals(listOf("harness"), back.decision.layers.map { it.name })
        val record = fx.installer().apply(back.manifest, back.decision, onEvent = {})
        assertEquals(100, record.sequence)
        assertEquals("1.0.0", record.harnessVersion)
        assertNull(record.previousRelease)
        assertTrue(record.onTrial)

        // A pointer whose manifest is another release is refused.
        fx.publish(base, fx.harnessLayer("3.0.0"), sequence = 102, previous = "r100" to 100L)
        install(fx.installer())
        fx.installer().commitTrial()
        fx.publish(base, fx.harnessLayer("1.5.0"), sequence = 99, dir = "r100")
        assertTrue(fx.installer().checkPrevious() is RuntimeInstaller.CheckResult.Refused)
    }

    @Test
    fun `a previous manifest signed by another key is refused`() = runBlocking {
        val base = fx.baseLayer()
        fx.publish(base, fx.harnessLayer("1.0.0"), sequence = 100, dir = "r100", signer = TestSigningKey())
        fx.publish(base, fx.harnessLayer("2.0.0"), sequence = 101, previous = "r100" to 100L)
        install(fx.installer())
        assertEquals(RuntimeInstaller.CheckResult.Refused(RuntimeFailure.BadSignature), fx.installer().checkPrevious())
    }

    @Test
    fun `an address that is not a URL is refused instead of crashing`() = runBlocking {
        fx.publish(fx.baseLayer(), fx.harnessLayer("1.0.0"), sequence = 100)
        val result = fx.installer().check("--es")
        assertTrue(result is RuntimeInstaller.CheckResult.Refused && result.failure is RuntimeFailure.BadManifest)
    }

    @Test
    fun `without a previous pointer there is nothing to go back to`() = runBlocking {
        fx.publish(fx.baseLayer(), fx.harnessLayer("1.0.0"), sequence = 100)
        install(fx.installer())
        assertTrue(fx.installer().checkPrevious() is RuntimeInstaller.CheckResult.Refused)
    }

    @Test
    fun `leftover staging and unreferenced layers are cleaned up`() = runBlocking {
        fx.publish(fx.baseLayer(), fx.harnessLayer("1.0.0"), sequence = 100)
        val record = install(fx.installer())
        File(fx.layout.root, ".staging-base-x/usr").mkdirs()
        File(fx.layout.root, "harness-dsh-0.0.1/opt").mkdirs()
        fx.installer().cleanOrphans()
        assertOnlyCommitted(record)
    }

    @Test
    fun `a feature release installs minimal base plus desktop overlay and independent harness`() = runBlocking {
        val base = fx.baseLayer()
        val feature = fx.featureLayer(content = "v1")
        val harness = fx.harnessLayer("1.0.0")
        fx.publish(base, harness, sequence = 100, features = listOf(fx.desktopFeature(base.id, feature)))
        val events = mutableListOf<InstallEvent>()
        val installer = fx.installer(desktopRuntime = true)
        val check = available(installer)
        assertEquals(listOf("base", "desktop", "harness"), check.decision.layers.map { it.name })
        assertEquals(listOf("desktop"), check.decision.features.map { it.id })
        val record = installer.apply(check.manifest, check.decision, onEvent = { events += it })

        val fingerprint = RuntimeLayout.featureFingerprint(check.decision.features)
        assertTrue(record.base.dir.contains("-f$fingerprint"))
        val featureRecord = record.features.single()
        assertEquals("desktop", featureRecord.id)
        assertEquals(feature.id, featureRecord.layers.single().id)
        assertEquals(sha256Hex(feature.bytes), featureRecord.layers.single().sha256)
        assertEquals(record.base.dir, featureRecord.layers.single().dir)
        assertOnlyCommitted(record)

        val rootfs = File(fx.layout.root, record.base.dir)
        assertEquals("v1", File(rootfs, "usr/share/desktop/marker").readText())
        assertEquals("v1", File(rootfs, "usr/share/readonly").readText())
        assertEquals("elf", File(rootfs, "usr/bin/bash").readText())
        assertEquals("marker", fx.fs.linkTarget(File(rootfs, "usr/share/desktop/link")))
        assertTrue(File(rootfs, "opt/dsh").isDirectory)
        assertFalse(File(rootfs, "opt/dsh/layer.json").exists())

        val harnessDir = File(fx.layout.root, record.harness.dir)
        assertTrue(File(harnessDir, "opt/dsh/layer.json").readText().contains("1.0.0"))
        assertEquals(listOf("base", "desktop", "harness"), events.filterIsInstance<InstallEvent.Verifying>().map { it.layer })
        assertTrue(events.any { it is InstallEvent.Downloading && it.progress.layer == "desktop" })
        assertTrue(events.any { it is InstallEvent.Unpacking && it.progress.layer == "desktop" && it.progress.entriesDone == 4 })
        assertEquals(emptyList<String>(), fx.layout.downloads.list().orEmpty().toList())
    }

    @Test
    fun `a harness-only update of a feature release keeps the composed rootfs`() = runBlocking {
        val base = fx.baseLayer()
        val feature = fx.featureLayer(content = "v1")
        val spec = fx.desktopFeature(base.id, feature)
        fx.publish(base, fx.harnessLayer("1.0.0"), sequence = 100, features = listOf(spec))
        val first = install(fx.installer(desktopRuntime = true))
        val rootfs = File(fx.layout.root, first.base.dir)

        val v2 = fx.harnessLayer("2.0.0")
        fx.publish(base, v2, sequence = 101, features = listOf(spec))
        val installer = fx.installer(desktopRuntime = true)
        val check = available(installer)
        assertEquals(listOf("harness"), check.decision.layers.map { it.name })
        assertEquals(v2.bytes.size.toLong(), check.toUpdate().downloadBytes)
        val updated = installer.apply(check.manifest, check.decision, onEvent = {})

        assertEquals(first.base, updated.base)
        assertEquals(first.features, updated.features)
        assertEquals(1, fx.assetRequests(base).size)
        assertEquals(1, fx.assetRequests(feature).size)
        assertTrue(fx.archiveOf(base).isFile)
        assertTrue(fx.archiveOf(feature).isFile)
        assertEquals(sha256Hex(base.bytes), LayerDownloader.sha256(fx.archiveOf(base)))
        assertEquals(sha256Hex(feature.bytes), LayerDownloader.sha256(fx.archiveOf(feature)))
        assertEquals("v1", File(rootfs, "usr/share/desktop/marker").readText())
        assertEquals(first.harness, updated.trial!!.harness)
        assertEquals(first.features, updated.trial!!.features)
        assertTrue(updated.onTrial)
        assertTrue(updated.toInstalledRuntime().harnessOnTrial)
        assertOnlyCommitted(updated)

        val committed = installer.commitTrial()!!
        assertNull(committed.trial)
        assertEquals(first.base, committed.base)
        assertEquals(first.features, committed.features)
        assertOnlyCommitted(committed)
    }

    @Test
    fun `a changed feature recomposes from the cached base and downloads the new feature`() = runBlocking {
        val base = fx.baseLayer("base-a")
        val firstFeature = fx.featureLayer(id = "desktop-1", content = "v1")
        val harness = fx.harnessLayer("1.0.0")
        fx.publish(base, harness, sequence = 100, features = listOf(fx.desktopFeature(base.id, firstFeature)))
        val first = install(fx.installer(desktopRuntime = true))

        val secondFeature = fx.featureLayer(id = "desktop-2", content = "v2")
        fx.publish(base, harness, sequence = 101, features = listOf(fx.desktopFeature(base.id, secondFeature)))
        val installer = fx.installer(desktopRuntime = true)
        val check = available(installer)
        assertEquals(listOf("base", "desktop"), check.decision.layers.map { it.name })
        assertEquals(base.bytes.size.toLong() + secondFeature.bytes.size.toLong(), check.decision.downloadBytes)
        assertEquals(secondFeature.bytes.size.toLong(), check.downloadBytes)
        assertEquals(listOf(secondFeature.bytes.size.toLong()), check.fetchedLayerBytes)
        val updated = installer.apply(check.manifest, check.decision, onEvent = {})

        assertTrue(first.base.dir != updated.base.dir)
        assertEquals("v2", File(File(fx.layout.root, updated.base.dir), "usr/share/desktop/marker").readText())
        assertTrue(File(fx.layout.root, first.base.dir).isDirectory)
        assertEquals(first.base, updated.trial!!.base)
        assertEquals(first.features, updated.trial!!.features)
        assertEquals(1, fx.assetRequests(base).size)
        assertEquals(1, fx.assetRequests(firstFeature).size)
        assertEquals(1, fx.assetRequests(secondFeature).size)
        assertEquals(1, fx.assetRequests(harness).size)
        assertTrue(fx.archiveOf(base).isFile)
        assertTrue(fx.archiveOf(firstFeature).isFile)
        assertTrue(fx.archiveOf(secondFeature).isFile)
        assertOnlyCommitted(updated)

        val baseB = fx.baseLayer("base-b") { file("usr/share/base-marker", "b") }.copy(entries = 22)
        val thirdFeature = fx.featureLayer(id = "desktop-3", content = "v3")
        val harnessV2 = fx.harnessLayer("2.0.0")
        fx.publish(baseB, harnessV2, sequence = 102, features = listOf(fx.desktopFeature(baseB.id, thirdFeature)))
        val check2 = available(installer)
        assertEquals(listOf("base", "desktop", "harness"), check2.decision.layers.map { it.name })
        assertEquals(baseB.bytes.size.toLong() + thirdFeature.bytes.size.toLong() + harnessV2.bytes.size.toLong(), check2.downloadBytes)
        val updated2 = installer.apply(check2.manifest, check2.decision, onEvent = {})
        val rootfs2 = File(fx.layout.root, updated2.base.dir)
        assertEquals("v3", File(rootfs2, "usr/share/desktop/marker").readText())
        assertEquals("b", File(rootfs2, "usr/share/base-marker").readText())
        assertFalse("the uncommitted intermediate trial is not kept", File(fx.layout.root, updated.base.dir).exists())
        assertTrue("the last known-good rootfs stays for rollback", File(fx.layout.root, first.base.dir).isDirectory)

        val committed = installer.commitTrial()!!
        assertFalse(File(fx.layout.root, updated.base.dir).exists())
        assertFalse(File(fx.layout.root, first.base.dir).exists())
        assertTrue(File(fx.layout.root, updated2.base.dir).isDirectory)
        assertOnlyCommitted(committed)
    }

    @Test
    fun `a feature update that never starts rolls back its base features and harness`() = runBlocking {
        val baseA = fx.baseLayer("base-a")
        val featureA = fx.featureLayer(id = "desktop-1", content = "v1")
        val harnessA = fx.harnessLayer("1.0.0")
        fx.publish(baseA, harnessA, sequence = 100, features = listOf(fx.desktopFeature(baseA.id, featureA)))
        val first = install(fx.installer(desktopRuntime = true))

        val baseB = fx.baseLayer("base-b")
        val featureB = fx.featureLayer(id = "desktop-2", content = "v2")
        val harnessB = fx.harnessLayer("2.0.0")
        fx.publish(baseB, harnessB, sequence = 101, features = listOf(fx.desktopFeature(baseB.id, featureB)))
        val updated = install(fx.installer(desktopRuntime = true))
        assertTrue(updated.base.dir != first.base.dir)
        assertTrue(updated.trial != null)
        assertTrue(File(fx.layout.root, first.base.dir).isDirectory)

        val installer = fx.installer(desktopRuntime = true)
        val rolledBack = installer.rollbackTrial()!!
        assertEquals(first.base, rolledBack.base)
        assertEquals(first.features, rolledBack.features)
        assertEquals(first.harness, rolledBack.harness)
        assertEquals(first.releaseId, rolledBack.releaseId)
        assertEquals(100, rolledBack.sequence)
        assertNull(rolledBack.trial)
        assertTrue(File(fx.layout.root, first.base.dir).isDirectory)
        assertEquals("v1", File(File(fx.layout.root, first.base.dir), "usr/share/desktop/marker").readText())
        assertFalse(File(fx.layout.root, updated.base.dir).exists())
        assertOnlyCommitted(rolledBack)
    }

    @Test
    fun `installing with desktopRuntime off after a feature install removes the feature rootfs`() = runBlocking {
        val base = fx.baseLayer()
        val feature = fx.featureLayer(content = "v1")
        fx.publish(base, fx.harnessLayer("1.0.0"), sequence = 100, features = listOf(fx.desktopFeature(base.id, feature)))
        val first = install(fx.installer(desktopRuntime = true))

        val check = available(fx.installer(desktopRuntime = false))
        assertEquals(listOf("base"), check.decision.layers.map { it.name })
        val updated = fx.installer(desktopRuntime = false).apply(check.manifest, check.decision, onEvent = {})
        assertEquals(emptyList<FeatureRecord>(), updated.features)
        assertTrue(updated.base.dir != first.base.dir)
        assertFalse(File(File(fx.layout.root, updated.base.dir), "usr/share/desktop/marker").exists())
        assertEquals("y", File(File(fx.layout.root, updated.base.dir), "usr/share/readonly").readText())
        assertEquals(first.base, updated.trial!!.base)
        assertOnlyCommitted(updated)
    }

    @Test
    fun `a bad feature overlay fails with BadArchive and cleans staging`() = runBlocking {
        val base = fx.baseLayer()
        val bad = fx.featureLayer(id = "desktop-bad") { file("etc/evil", "x") }
        fx.publish(base, fx.harnessLayer("1.0.0"), sequence = 100, features = listOf(fx.desktopFeature(base.id, bad)))
        val installer = fx.installer(desktopRuntime = true)
        val check = available(installer)
        try {
            installer.apply(check.manifest, check.decision, onEvent = {})
            fail("must refuse a feature overlay outside its owns")
        } catch (e: InstallException) {
            assertTrue(e.failure.toString(), e.failure is RuntimeFailure.BadArchive)
        }
        assertOnlyCommitted(null)
        assertTrue(fx.layout.root.list().orEmpty().none { it.startsWith(RuntimeLayout.STAGING_PREFIX) })
    }

    @Test
    fun `feature manifests with a wrong requiresBase or missing layers are refused`() = runBlocking {
        val base = fx.baseLayer()
        fx.publish(
            base,
            fx.harnessLayer("1.0.0"),
            sequence = 100,
            features = listOf(RuntimeFixture.FeatureSpec("desktop", "other-base", listOf(fx.featureLayer()))),
        )
        val wrongBase = fx.installer(desktopRuntime = true).check()
        assertTrue(wrongBase is RuntimeInstaller.CheckResult.Refused && wrongBase.failure is RuntimeFailure.BadManifest)
        assertTrue(fx.assetRequests(base).isEmpty())

        fx.publish(
            base,
            fx.harnessLayer("1.0.0"),
            sequence = 101,
            features = listOf(RuntimeFixture.FeatureSpec("desktop", base.id, emptyList())),
        )
        val missing = fx.installer(desktopRuntime = true).check()
        assertTrue(missing is RuntimeInstaller.CheckResult.Refused && missing.failure is RuntimeFailure.BadManifest)
    }

    @Test
    fun `space estimation for a feature install covers base feature and harness`() = runBlocking {
        val base = fx.baseLayer()
        val feature = fx.featureLayer()
        val harness = fx.harnessLayer("1.0.0")
        fx.publish(base, harness, sequence = 100, features = listOf(fx.desktopFeature(base.id, feature)))
        fx.freeBytes = 4096
        val installer = fx.installer(desktopRuntime = true)
        val check = available(installer)
        try {
            installer.apply(check.manifest, check.decision, onEvent = {})
            fail("must refuse for space")
        } catch (e: InstallException) {
            val failure = e.failure as RuntimeFailure.NoSpace
            val expected = check.decision.layers.sumOf { it.size } + RuntimeInstaller.unpackNeed(check.decision.layers)
            assertEquals(4096L, failure.availableBytes)
            assertEquals(expected, failure.neededBytes)
        }
        assertTrue(fx.assetRequests(base).isEmpty())
        assertTrue(fx.assetRequests(feature).isEmpty())
        assertTrue(fx.assetRequests(harness).isEmpty())
        assertOnlyCommitted(null)
    }

    @Test
    fun `uninstall removes everything, or everything but user data`() = runBlocking {
        val base = fx.baseLayer()
        fx.publish(base, fx.harnessLayer("1.0.0"), sequence = 100)
        install(fx.installer())
        assertTrue(fx.archiveOf(base).isFile)
        fx.layout.home.mkdirs()
        File(fx.layout.home, "state").writeText("x")
        fx.layout.logs.mkdirs()
        File(fx.layout.logs, "harness.log").writeText("log")

        fx.installer().uninstall(keepUserData = true)
        assertNull(InstalledStore(fx.layout).read())
        assertEquals(setOf("home"), fx.layout.root.list()!!.toSet())
        assertFalse(fx.layout.archives.exists())

        fx.installer().uninstall(keepUserData = false)
        assertEquals(emptySet<String>(), fx.layout.root.list().orEmpty().toSet())
        assertNotNull(fx.layout.root)
    }

    @Test
    fun `installing a feature over a minimal base reuses the cached base archive`() = runBlocking {
        val base = fx.baseLayer()
        val harness = fx.harnessLayer("1.0.0")
        val feature = fx.featureLayer(id = "desktop-1", content = "v1")
        fx.publish(base, harness, sequence = 100, features = listOf(fx.desktopFeature(base.id, feature)))
        install(fx.installer(desktopRuntime = false))
        assertEquals(1, fx.assetRequests(base).size)
        assertEquals(1, fx.assetRequests(harness).size)
        assertEquals(0, fx.assetRequests(feature).size)
        assertTrue(fx.archiveOf(base).isFile)
        assertFalse(fx.archiveOf(feature).exists())

        val installer = fx.installer(desktopRuntime = true)
        val check = available(installer)
        assertEquals(listOf("base", "desktop"), check.decision.layers.map { it.name })
        assertEquals(feature.bytes.size.toLong(), check.downloadBytes)
        assertEquals(listOf(feature.bytes.size.toLong()), check.fetchedLayerBytes)
        val events = mutableListOf<InstallEvent>()
        val updated = installer.apply(check.manifest, check.decision, onEvent = { events += it })

        assertEquals(1, fx.assetRequests(base).size)
        assertEquals(1, fx.assetRequests(feature).size)
        assertEquals(1, fx.assetRequests(harness).size)
        assertTrue(fx.archiveOf(feature).isFile)
        assertEquals(sha256Hex(feature.bytes), LayerDownloader.sha256(fx.archiveOf(feature)))
        val rootfs = File(fx.layout.root, updated.base.dir)
        assertEquals("v1", File(rootfs, "usr/share/desktop/marker").readText())
        assertEquals("v1", File(rootfs, "usr/share/readonly").readText())
        assertEquals("elf", File(rootfs, "usr/bin/bash").readText())

        val downloads = events.filterIsInstance<InstallEvent.Downloading>().filter { it.progress.layer == "desktop" }
        assertTrue(downloads.isNotEmpty())
        assertTrue(downloads.all { it.progress.layerIndex == 0 && it.progress.layerCount == 1 })
        assertTrue(downloads.all { it.progress.bytesTotal == feature.bytes.size.toLong() && it.progress.bytesDone in 0..it.progress.bytesTotal })
        assertTrue(events.filterIsInstance<InstallEvent.Downloading>().none { it.progress.layer == "base" })
        assertEquals(listOf("base", "desktop"), events.filterIsInstance<InstallEvent.Verifying>().map { it.layer })
        assertTrue(events.any { it is InstallEvent.Unpacking && it.progress.layer == "desktop" && it.progress.entriesDone == feature.entries })
        assertOnlyCommitted(updated)
    }

    @Test
    fun `switching to another feature over the same base reuses the cached base archive`() = runBlocking {
        val base = fx.baseLayer("base-a")
        val harness = fx.harnessLayer("1.0.0")
        val first = fx.featureLayer(id = "desktop-1", content = "v1")
        val second = fx.featureLayer(id = "desktop-2", content = "v2")
        fx.publish(base, harness, sequence = 100, features = listOf(fx.desktopFeature(base.id, first)))
        install(fx.installer(desktopRuntime = true))
        assertEquals(1, fx.assetRequests(base).size)
        assertEquals(1, fx.assetRequests(first).size)

        fx.publish(base, harness, sequence = 101, features = listOf(fx.desktopFeature(base.id, second)))
        val installer = fx.installer(desktopRuntime = true)
        val check = available(installer)
        assertEquals(listOf("base", "desktop"), check.decision.layers.map { it.name })
        assertEquals(second.bytes.size.toLong(), check.downloadBytes)
        assertEquals(listOf(second.bytes.size.toLong()), check.fetchedLayerBytes)
        val updated = installer.apply(check.manifest, check.decision, onEvent = {})

        assertEquals(1, fx.assetRequests(base).size)
        assertEquals(1, fx.assetRequests(first).size)
        assertEquals(1, fx.assetRequests(second).size)
        assertEquals(1, fx.assetRequests(harness).size)
        assertEquals("v2", File(File(fx.layout.root, updated.base.dir), "usr/share/desktop/marker").readText())
        assertTrue(fx.archiveOf(first).isFile)
        assertTrue(fx.archiveOf(second).isFile)
        assertOnlyCommitted(updated)
    }

    @Test
    fun `switching features off reuses the cached base archive with no download`() = runBlocking {
        val base = fx.baseLayer()
        val feature = fx.featureLayer(content = "v1")
        fx.publish(base, fx.harnessLayer("1.0.0"), sequence = 100, features = listOf(fx.desktopFeature(base.id, feature)))
        val first = install(fx.installer(desktopRuntime = true))
        assertEquals(1, fx.assetRequests(base).size)

        val installer = fx.installer(desktopRuntime = false)
        val check = available(installer)
        assertEquals(listOf("base"), check.decision.layers.map { it.name })
        assertEquals(0L, check.downloadBytes)
        assertEquals(emptyList<Long>(), check.fetchedLayerBytes)
        val events = mutableListOf<InstallEvent>()
        val updated = installer.apply(check.manifest, check.decision, onEvent = { events += it })

        assertEquals(1, fx.assetRequests(base).size)
        assertTrue(events.filterIsInstance<InstallEvent.Downloading>().isEmpty())
        assertEquals(listOf("base"), events.filterIsInstance<InstallEvent.Verifying>().map { it.layer })
        assertTrue(updated.base.dir != first.base.dir)
        assertEquals(emptyList<FeatureRecord>(), updated.features)
        assertEquals("y", File(File(fx.layout.root, updated.base.dir), "usr/share/readonly").readText())
        assertFalse(File(File(fx.layout.root, updated.base.dir), "usr/share/desktop/marker").exists())
        assertTrue(fx.archiveOf(base).isFile)
        assertOnlyCommitted(updated)
    }

    @Test
    fun `a changed base under the same id bypasses the old cache and is cached`() = runBlocking {
        val baseA = fx.baseLayer("base-a")
        val harness = fx.harnessLayer("1.0.0")
        val first = fx.featureLayer(id = "desktop-1", content = "v1")
        fx.publish(baseA, harness, sequence = 100, features = listOf(fx.desktopFeature(baseA.id, first)))
        install(fx.installer(desktopRuntime = true))
        assertEquals(1, fx.assetRequests(baseA).size)

        val baseB = fx.baseLayer("base-a") { file("usr/share/base-marker", "new") }.copy(entries = 22)
        val second = fx.featureLayer(id = "desktop-2", content = "v2")
        fx.publish(baseB, harness, sequence = 101, features = listOf(fx.desktopFeature(baseB.id, second)))
        val installer = fx.installer(desktopRuntime = true)
        val check = available(installer)
        assertEquals(listOf("base", "desktop"), check.decision.layers.map { it.name })
        assertEquals(baseB.bytes.size.toLong() + second.bytes.size.toLong(), check.downloadBytes)
        assertEquals(listOf(baseB.bytes.size.toLong(), second.bytes.size.toLong()), check.fetchedLayerBytes)
        val updated = installer.apply(check.manifest, check.decision, onEvent = {})

        assertEquals(2, fx.assetRequests(baseA).size)
        assertEquals(sha256Hex(baseA.bytes), LayerDownloader.sha256(fx.archiveOf(baseA)))
        assertTrue(fx.archiveOf(baseB).isFile)
        assertEquals(sha256Hex(baseB.bytes), LayerDownloader.sha256(fx.archiveOf(baseB)))
        val rootfs = File(fx.layout.root, updated.base.dir)
        assertEquals("new", File(rootfs, "usr/share/base-marker").readText())
        assertEquals("v2", File(rootfs, "usr/share/desktop/marker").readText())
        assertOnlyCommitted(updated)
    }

    @Test
    fun `the same archive under a renamed manifest layer reuses the cache`() = runBlocking {
        val base = fx.baseLayer("base-a")
        val harness = fx.harnessLayer("1.0.0")
        val feature = fx.featureLayer(id = "desktop-1", content = "v1")
        fx.publish(base, harness, sequence = 100, features = listOf(fx.desktopFeature(base.id, feature)))
        install(fx.installer(desktopRuntime = true))
        assertEquals(1, fx.assetRequests(base).size)

        val renamed = fx.baseLayer("base-renamed")
        val renamedFeature = fx.featureLayer(id = "desktop-2", content = "v2")
        fx.publish(renamed, harness, sequence = 101, features = listOf(fx.desktopFeature(renamed.id, renamedFeature)))
        val installer = fx.installer(desktopRuntime = true)
        val check = available(installer)
        assertEquals(listOf("base", "desktop"), check.decision.layers.map { it.name })
        assertEquals(renamedFeature.bytes.size.toLong(), check.downloadBytes)
        assertEquals(listOf(renamedFeature.bytes.size.toLong()), check.fetchedLayerBytes)
        val updated = installer.apply(check.manifest, check.decision, onEvent = {})

        assertEquals(0, fx.assetRequests(renamed).size)
        assertEquals(1, fx.assetRequests(base).size)
        assertEquals("base-renamed", updated.base.id)
        assertEquals("v2", File(File(fx.layout.root, updated.base.dir), "usr/share/desktop/marker").readText())
        assertOnlyCommitted(updated)
    }

    @Test
    fun `a corrupted archive cache is discarded and downloaded again`() = runBlocking {
        val base = fx.baseLayer()
        val harness = fx.harnessLayer("1.0.0")
        val feature = fx.featureLayer(content = "v1")
        fx.publish(base, harness, sequence = 100, features = listOf(fx.desktopFeature(base.id, feature)))
        install(fx.installer(desktopRuntime = false))
        val cache = fx.archiveOf(base)
        val bytes = cache.readBytes()
        bytes[0] = (bytes[0] + 1).toByte()
        cache.writeBytes(bytes)

        val installer = fx.installer(desktopRuntime = true)
        val check = available(installer)
        assertEquals(base.bytes.size.toLong() + feature.bytes.size.toLong(), check.downloadBytes)
        assertEquals(listOf(base.bytes.size.toLong(), feature.bytes.size.toLong()), check.fetchedLayerBytes)
        installer.apply(check.manifest, check.decision, onEvent = {})
        assertEquals(2, fx.assetRequests(base).size)
        assertEquals(1, fx.assetRequests(feature).size)
        assertEquals(sha256Hex(base.bytes), LayerDownloader.sha256(fx.archiveOf(base)))
    }

    @Test
    fun `a wrong-sized archive cache is discarded and downloaded again`() = runBlocking {
        val base = fx.baseLayer()
        val harness = fx.harnessLayer("1.0.0")
        val feature = fx.featureLayer(content = "v1")
        fx.publish(base, harness, sequence = 100, features = listOf(fx.desktopFeature(base.id, feature)))
        install(fx.installer(desktopRuntime = false))
        fx.archiveOf(base).writeBytes(base.bytes.copyOf(base.bytes.size / 2))

        val installer = fx.installer(desktopRuntime = true)
        val check = available(installer)
        assertEquals(base.bytes.size.toLong() + feature.bytes.size.toLong(), check.downloadBytes)
        installer.apply(check.manifest, check.decision, onEvent = {})
        assertEquals(2, fx.assetRequests(base).size)
        assertEquals(base.bytes.size.toLong(), fx.archiveOf(base).length())
        assertEquals(sha256Hex(base.bytes), LayerDownloader.sha256(fx.archiveOf(base)))
    }

    @Test
    fun `a cached archive that disappears before apply falls back to downloading`() = runBlocking {
        val base = fx.baseLayer()
        val harness = fx.harnessLayer("1.0.0")
        val feature = fx.featureLayer(content = "v1")
        fx.publish(base, harness, sequence = 100, features = listOf(fx.desktopFeature(base.id, feature)))
        install(fx.installer(desktopRuntime = false))

        val installer = fx.installer(desktopRuntime = true)
        val check = available(installer)
        assertEquals(feature.bytes.size.toLong(), check.downloadBytes)
        fx.archiveOf(base).delete()
        val updated = installer.apply(check.manifest, check.decision, onEvent = {})
        assertEquals(2, fx.assetRequests(base).size)
        assertEquals(sha256Hex(base.bytes), LayerDownloader.sha256(fx.archiveOf(base)))
        assertEquals("v1", File(File(fx.layout.root, updated.base.dir), "usr/share/desktop/marker").readText())
        assertOnlyCommitted(updated)
    }

    @Test
    fun `a failed layer keeps the verified base archive and retry does not download it again`() = runBlocking {
        val base = fx.baseLayer()
        val harness = fx.harnessLayer("1.0.0")
        fx.publish(base, harness, sequence = 100)
        fx.release.files["rel/assets/${harness.file}"] = harness.bytes.copyOf().also { it[100] = (it[100] + 1).toByte() }
        val installer = fx.installer()
        val check = available(installer)
        try {
            installer.apply(check.manifest, check.decision, onEvent = {})
            fail("tampered harness must fail")
        } catch (e: DownloadException) {
            assertTrue(e.failure is RuntimeFailure.ChecksumMismatch)
        }
        assertEquals(1, fx.assetRequests(base).size)
        assertEquals(sha256Hex(base.bytes), LayerDownloader.sha256(fx.archiveOf(base)))
        assertFalse(fx.archiveTempOf(base).exists())
        assertTrue(fx.layout.archives.listFiles().orEmpty().none { it.name.endsWith(".tmp") })
        assertTrue(fx.layout.root.list().orEmpty().none { it.startsWith("base-") || it.startsWith("harness-") || it.startsWith(RuntimeLayout.STAGING_PREFIX) })
        assertOnlyCommitted(null)
        assertEquals(emptyList<String>(), fx.layout.downloads.list().orEmpty().toList())

        fx.release.files["rel/assets/${harness.file}"] = harness.bytes
        val record = installer.apply(check.manifest, check.decision, onEvent = {})
        assertEquals(1, fx.assetRequests(base).size)
        assertEquals(2, fx.assetRequests(harness).size)
        assertOnlyCommitted(record)
    }

    @Test
    fun `a cancelled unpack keeps the verified archive and cleans staging and temp files`() = runBlocking {
        val base = fx.baseLayer()
        fx.publish(base, fx.harnessLayer("1.0.0"), sequence = 100)
        val installer = fx.installer()
        val check = installer.check() as RuntimeInstaller.CheckResult.Available
        try {
            installer.apply(check.manifest, check.decision, onEvent = { event ->
                if (event is InstallEvent.Unpacking && event.progress.layer == LAYER_BASE) throw CancellationException("test cancel")
            })
            fail("must be cancelled")
        } catch (e: CancellationException) {
            // expected
        }
        assertTrue(fx.archiveOf(base).isFile)
        assertEquals(sha256Hex(base.bytes), LayerDownloader.sha256(fx.archiveOf(base)))
        assertTrue(fx.layout.archives.listFiles().orEmpty().none { it.name.endsWith(".tmp") })
        assertTrue(fx.layout.root.list().orEmpty().none { it.startsWith("base-") || it.startsWith("harness-") || it.startsWith(RuntimeLayout.STAGING_PREFIX) })
        assertOnlyCommitted(null)
    }

    @Test
    fun `cleanOrphans keeps cached archives and removes archive temp files`() = runBlocking {
        val base = fx.baseLayer()
        val feature = fx.featureLayer(content = "v1")
        fx.publish(base, fx.harnessLayer("1.0.0"), sequence = 100, features = listOf(fx.desktopFeature(base.id, feature)))
        val record = install(fx.installer(desktopRuntime = true))
        val temp = fx.archiveTempOf(base)
        temp.writeText("partial")
        File(fx.layout.root, ".staging-old/usr").mkdirs()
        File(fx.layout.root, "base-old").mkdirs()

        fx.installer().cleanOrphans()

        assertTrue(fx.layout.archives.isDirectory)
        assertFalse(temp.exists())
        assertEquals(sha256Hex(base.bytes), LayerDownloader.sha256(fx.archiveOf(base)))
        assertEquals(sha256Hex(feature.bytes), LayerDownloader.sha256(fx.archiveOf(feature)))
        assertOnlyCommitted(record)
    }

    @Test
    fun `space estimation with a cached base still requires its unpack space`() = runBlocking {
        val base = fx.baseLayer()
        val feature = fx.featureLayer(content = "v1")
        fx.publish(base, fx.harnessLayer("1.0.0"), sequence = 100, features = listOf(fx.desktopFeature(base.id, feature)))
        install(fx.installer(desktopRuntime = false))

        fx.freeBytes = 4096
        val installer = fx.installer(desktopRuntime = true)
        val check = available(installer)
        assertEquals(feature.bytes.size.toLong(), check.downloadBytes)
        try {
            installer.apply(check.manifest, check.decision, onEvent = {})
            fail("must refuse for space")
        } catch (e: InstallException) {
            val failure = e.failure as RuntimeFailure.NoSpace
            assertEquals(4096L, failure.availableBytes)
            assertEquals(feature.bytes.size.toLong() + RuntimeInstaller.unpackNeed(check.decision.layers), failure.neededBytes)
        }
        assertEquals(1, fx.assetRequests(base).size)
        assertEquals(0, fx.assetRequests(feature).size)
    }

    @Test
    fun `a successful install prunes the oldest unreferenced archives above the cap`() = runBlocking {
        val base = fx.baseLayer()
        val feature = fx.featureLayer(content = "v1")
        fx.publish(base, fx.harnessLayer("1.0.0"), sequence = 100, features = listOf(fx.desktopFeature(base.id, feature)))
        val oldest = fakeArchive("1".repeat(64), 800, oldArchiveTime)
        val older = fakeArchive("2".repeat(64), 700, oldArchiveTime + 10_000)
        val recent = fakeArchive("3".repeat(64), 600, oldArchiveTime + 20_000)
        val protectedBytes = base.bytes.size.toLong() + feature.bytes.size.toLong()
        val cap = protectedBytes + 600 + 64

        install(fx.installer(desktopRuntime = true, archiveCacheLimitBytes = cap))

        assertTrue(fx.archiveOf(base).isFile)
        assertTrue(fx.archiveOf(feature).isFile)
        assertEquals(sha256Hex(base.bytes), LayerDownloader.sha256(fx.archiveOf(base)))
        assertEquals(sha256Hex(feature.bytes), LayerDownloader.sha256(fx.archiveOf(feature)))
        assertFalse(oldest.exists())
        assertFalse(older.exists())
        assertTrue(recent.isFile)
        assertEquals(
            setOf(sha256Hex(base.bytes), sha256Hex(feature.bytes), "3".repeat(64)),
            fx.layout.archives.listFiles().orEmpty().filter { it.isFile }.map { it.name }.toSet(),
        )
        assertEquals(protectedBytes + 600, fx.layout.cachedArchiveBytes())
        assertTrue(fx.layout.cachedArchiveBytes() <= cap)
    }

    @Test
    fun `archive pruning deletes oldest files until the cache total is within the cap`() {
        val first = fakeArchive("a".repeat(64), 100, oldArchiveTime)
        val second = fakeArchive("b".repeat(64), 100, oldArchiveTime + 10_000)
        val third = fakeArchive("c".repeat(64), 100, oldArchiveTime + 20_000)
        val fourth = fakeArchive("d".repeat(64), 100, oldArchiveTime + 30_000)

        fx.installer(archiveCacheLimitBytes = 250).pruneArchiveCache(protectedShas = emptySet())

        assertFalse(first.exists())
        assertFalse(second.exists())
        assertTrue(third.isFile)
        assertTrue(fourth.isFile)
        assertEquals(200L, fx.layout.cachedArchiveBytes())
        assertEquals(setOf("c".repeat(64), "d".repeat(64)), fx.layout.archives.listFiles().orEmpty().map { it.name }.toSet())
    }

    @Test
    fun `startup orphan cleanup skips archive eviction while installs may still be populating it`() {
        val first = fakeArchive("4".repeat(64), 200, oldArchiveTime)
        val second = fakeArchive("5".repeat(64), 200, oldArchiveTime + 10_000)

        fx.installer(archiveCacheLimitBytes = 100).cleanOrphans(trimArchives = false)

        assertTrue(first.isFile)
        assertTrue(second.isFile)
        assertEquals(400L, fx.layout.cachedArchiveBytes())
    }

    @Test
    fun `a current archive larger than the cap is still protected`() = runBlocking {
        val base = fx.baseLayer()
        val feature = fx.featureLayer(content = "v1")
        fx.publish(base, fx.harnessLayer("1.0.0"), sequence = 100, features = listOf(fx.desktopFeature(base.id, feature)))
        val old = fakeArchive("e".repeat(64), 128, oldArchiveTime)
        val cap = 1L

        val record = install(fx.installer(desktopRuntime = true, archiveCacheLimitBytes = cap))

        assertTrue(fx.archiveOf(base).isFile)
        assertTrue(fx.archiveOf(feature).isFile)
        assertEquals(sha256Hex(base.bytes), LayerDownloader.sha256(fx.archiveOf(base)))
        assertEquals(sha256Hex(feature.bytes), LayerDownloader.sha256(fx.archiveOf(feature)))
        assertFalse(old.exists())
        assertTrue(fx.layout.cachedArchiveBytes() > cap)
        assertEquals(
            setOf(record.base.sha256, record.features.single().layers.single().sha256),
            fx.layout.archives.listFiles().orEmpty().map { it.name }.toSet(),
        )
    }

    @Test
    fun `cleanOrphans trims old archives to the cap and keeps the installed record base and features`() = runBlocking {
        val base = fx.baseLayer()
        val feature = fx.featureLayer(content = "v1")
        fx.publish(base, fx.harnessLayer("1.0.0"), sequence = 100, features = listOf(fx.desktopFeature(base.id, feature)))
        val record = install(fx.installer(desktopRuntime = true))
        val old1 = fakeArchive("a".repeat(64), 1024, oldArchiveTime)
        val old2 = fakeArchive("b".repeat(64), 1024, oldArchiveTime + 10_000)
        val protectedBytes = base.bytes.size.toLong() + feature.bytes.size.toLong()

        fx.installer(archiveCacheLimitBytes = protectedBytes).cleanOrphans()

        assertFalse(old1.exists())
        assertFalse(old2.exists())
        val baseArchive = fx.layout.archive(record.base.sha256)
        val featureArchive = fx.layout.archive(record.features.single().layers.single().sha256)
        assertTrue(baseArchive.isFile)
        assertTrue(featureArchive.isFile)
        assertEquals(sha256Hex(base.bytes), LayerDownloader.sha256(baseArchive))
        assertEquals(sha256Hex(feature.bytes), LayerDownloader.sha256(featureArchive))
        assertEquals(protectedBytes, fx.layout.cachedArchiveBytes())
    }

    @Test
    fun `archive pruning ignores temp files directories and non-sha256 names`() {
        val archives = fx.layout.archives.apply { mkdirs() }
        val cacheA = fakeArchive("1".repeat(64), 120, oldArchiveTime)
        val cacheB = fakeArchive("2".repeat(64), 120, oldArchiveTime + 10_000)
        val temp = File(archives, "3".repeat(64) + RuntimeLayout.ARCHIVE_TEMP_SUFFIX).apply {
            writeBytes(ByteArray(500))
            setLastModified(oldArchiveTime - 10_000)
        }
        val notHash = File(archives, "g".repeat(64)).apply {
            writeBytes(ByteArray(500))
            setLastModified(oldArchiveTime - 10_000)
        }
        val otherFile = File(archives, "cached.tar.zst").apply {
            writeBytes(ByteArray(500))
            setLastModified(oldArchiveTime - 10_000)
        }
        val dir = File(archives, "4".repeat(64)).apply { mkdirs() }
        File(dir, "inner").writeBytes(ByteArray(500))

        fx.installer(archiveCacheLimitBytes = 150).pruneArchiveCache(protectedShas = emptySet())

        assertFalse(cacheA.exists())
        assertTrue(cacheB.isFile)
        assertTrue(temp.isFile)
        assertTrue(notHash.isFile)
        assertTrue(otherFile.isFile)
        assertTrue(dir.isDirectory)
        assertTrue(File(dir, "inner").isFile)
        assertEquals(120L, fx.layout.cachedArchiveBytes())
    }

    @Test
    fun `a failed install leaves the archive cache untouched and a later success prunes it`() = runBlocking {
        val base = fx.baseLayer()
        val feature = fx.featureLayer(content = "v1")
        fx.publish(base, fx.harnessLayer("1.0.0"), sequence = 100, features = listOf(fx.desktopFeature(base.id, feature)))
        val old = fakeArchive("f".repeat(64), 512, oldArchiveTime)
        val installer = fx.installer(desktopRuntime = true, archiveCacheLimitBytes = 1L)
        val check = available(installer)
        val tampered = feature.bytes.copyOf().also { it[0] = (it[0] + 1).toByte() }
        fx.release.files["rel/assets/${feature.file}"] = tampered
        try {
            installer.apply(check.manifest, check.decision, onEvent = {})
            fail("tampered feature must fail")
        } catch (e: DownloadException) {
            assertTrue(e.failure is RuntimeFailure.ChecksumMismatch)
        }
        assertTrue("failed install must not prune", old.isFile)
        assertTrue(fx.archiveOf(base).isFile)
        assertFalse(fx.archiveOf(feature).exists())
        assertNull(InstalledStore(fx.layout).read())

        fx.release.files["rel/assets/${feature.file}"] = feature.bytes
        installer.apply(check.manifest, check.decision, onEvent = {})

        assertFalse(old.exists())
        assertTrue(fx.archiveOf(base).isFile)
        assertTrue(fx.archiveOf(feature).isFile)
        assertEquals(sha256Hex(base.bytes), LayerDownloader.sha256(fx.archiveOf(base)))
        assertEquals(sha256Hex(feature.bytes), LayerDownloader.sha256(fx.archiveOf(feature)))
    }
}
