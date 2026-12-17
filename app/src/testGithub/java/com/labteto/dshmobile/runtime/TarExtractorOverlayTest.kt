package com.labteto.dshmobile.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions

class TarExtractorOverlayTest {
    @get:Rule val tmp = TemporaryFolder()

    private val fs = RecordingFsOps()

    private fun overlay(
        tar: TarBuilder,
        target: File,
        owns: List<String>,
        excludes: List<String> = emptyList(),
    ): TarExtractor.Stats =
        TarExtractor(fs).extractOverlay(ByteArrayInputStream(tar.bytes()), target, owns, excludes)

    private fun assertRefused(
        tar: TarBuilder,
        target: File,
        owns: List<String>,
        expect: String,
        excludes: List<String> = emptyList(),
    ): File {
        try {
            overlay(tar, target, owns, excludes)
            fail("expected the overlay to be refused ($expect)")
        } catch (e: ArchiveException) {
            assertTrue("message '${e.message}' should mention '$expect'", e.message.orEmpty().contains(expect))
        }
        return target
    }

    @Test
    fun `overlay adds, replaces and merges without touching neighbours`() {
        val target = tmp.newFolder("rootfs-merge")
        File(target, "usr/share/app").mkdirs()
        File(target, "usr/share/app/keep.txt").writeText("keep")
        File(target, "usr/share/app/replace.txt").writeText("old")
        File(target, "usr/share/app/extra").mkdirs()

        val stats = overlay(
            TarBuilder()
                .dir("usr/share/app")
                .file("usr/share/app/added.txt", "new", "755".toInt(8))
                .file("usr/share/app/replace.txt", "newer")
                .file("usr/share/app/extra/nested.txt", "nested")
                .symlink("usr/share/app/link", "added.txt"),
            target,
            owns = listOf("/usr/share/app"),
        )
        assertEquals(5, stats.entries)
        assertEquals(3, stats.files)
        assertEquals(1, stats.directories)
        assertEquals(1, stats.symlinks)
        assertEquals("new", File(target, "usr/share/app/added.txt").readText())
        assertEquals("newer", File(target, "usr/share/app/replace.txt").readText())
        assertEquals("keep", File(target, "usr/share/app/keep.txt").readText())
        assertEquals("nested", File(target, "usr/share/app/extra/nested.txt").readText())
        assertEquals("added.txt", fs.linkTarget(File(target, "usr/share/app/link")))
        assertEquals("755".toInt(8), fs.modeOf(File(target, "usr/share/app/added.txt")))
        assertFalse(target.parentFile!!.list()!!.any { it.startsWith(RuntimeLayout.STAGING_PREFIX + "overlay-") })
    }

    @Test
    fun `replacing a symlink unlinks the link instead of writing through it`() {
        val outside = tmp.newFolder("outside-link")
        val outsideFile = File(outside, "target").apply { writeText("outside") }
        val target = tmp.newFolder("rootfs-link")
        File(target, "usr/bin").mkdirs()
        fs.symlink(outsideFile.absolutePath, File(target, "usr/bin/tool"))

        overlay(
            TarBuilder().file("usr/bin/tool", "local"),
            target,
            owns = listOf("/usr/bin/tool"),
        )
        assertEquals("local", File(target, "usr/bin/tool").readText())
        assertEquals(FileKind.FILE, fs.lstat(File(target, "usr/bin/tool")))
        assertEquals("outside", outsideFile.readText())
    }

    @Test
    fun `entries outside owns or inside excludes are refused before target changes`() {
        val target = tmp.newFolder("rootfs-owns")
        File(target, "etc").mkdirs()
        File(target, "etc/passwd").writeText("old")
        assertRefused(
            TarBuilder()
                .file("usr/share/desktop/ok", "1")
                .file("etc/passwd", "new"),
            target = target,
            owns = listOf("/usr/share/desktop"),
            expect = "owns",
        )
        assertEquals("old", File(target, "etc/passwd").readText())
        assertFalse(File(target, "usr/share/desktop/ok").exists())

        val excluded = tmp.newFolder("rootfs-exclude")
        assertRefused(
            TarBuilder().file("usr/share/desktop/secret", "x"),
            target = excluded,
            owns = listOf("/usr/share/desktop"),
            excludes = listOf("/usr/share/desktop/secret"),
            expect = "excluded",
        )
        assertFalse(File(excluded, "usr/share/desktop/secret").exists())
    }

    @Test
    fun `an empty owns list and malformed owns or excludes are refused`() {
        assertRefused(
            TarBuilder().file("usr/share/desktop/x", "x"),
            target = tmp.newFolder(),
            owns = emptyList(),
            expect = "owns",
        )
        for (bad in listOf("usr/share/desktop", "/usr/../desktop", "/usr/share/desktop:x", "/usr/share/desktop\nx")) {
            assertRefused(
                TarBuilder().file("usr/share/desktop/x", "x"),
                target = tmp.newFolder(),
                owns = listOf(bad),
                expect = "invalid overlay path",
            )
            assertRefused(
                TarBuilder().file("usr/share/desktop/x", "x"),
                target = tmp.newFolder(),
                owns = listOf("/usr/share/desktop"),
                excludes = listOf(bad),
                expect = "invalid overlay path",
            )
        }
    }

    @Test
    fun `absolute and dot-dot entry names are refused`() {
        val absolute = tmp.newFolder("rootfs-abs")
        assertRefused(
            TarBuilder().file("/etc/evil", "x"),
            target = absolute,
            owns = listOf("/"),
            expect = "absolute",
        )
        val climbing = tmp.newFolder("rootfs-dotdot")
        assertRefused(
            TarBuilder().file("usr/share/desktop/../../../evade", "x"),
            target = climbing,
            owns = listOf("/"),
            expect = "..",
        )
        assertFalse(File(climbing.parentFile, "evade").exists())
    }

    @Test
    fun `reserved guest paths are refused even when owns covers them`() {
        for (path in listOf(
            "opt/dsh/layer.js",
            "opt/node/bin/node",
            "opt/dsh-runtime/proc/stat",
            "usr/local/bin/dsh",
            "root/.bashrc",
            "workspaces/payload",
            "proc/stat",
            "sys/kernel",
            "dev/null",
            "etc/hosts",
            "etc/resolv.conf",
        )) {
            val target = tmp.newFolder()
            assertRefused(
                TarBuilder().file(path, "x"),
                target = target,
                owns = listOf("/"),
                expect = "reserved",
            )
            assertFalse(File(target, path).exists())
        }
    }

    @Test
    fun `a symlink in the target parent path is refused`() {
        val outside = tmp.newFolder("outside-parent")
        val target = tmp.newFolder("rootfs-parent")
        File(target, "usr").mkdirs()
        fs.symlink(outside.absolutePath, File(target, "usr/lib"))
        assertRefused(
            TarBuilder().file("usr/lib/payload", "x"),
            target = target,
            owns = listOf("/usr/lib/payload"),
            expect = "symlink",
        )
        assertFalse(File(outside, "payload").exists())
        assertEquals(FileKind.SYMLINK, fs.lstat(File(target, "usr/lib")))
    }

    @Test
    fun `an archive symlink parent is refused before the target is touched`() {
        val outside = tmp.newFolder("outside-archive")
        val target = tmp.newFolder("rootfs-archive-link")
        assertRefused(
            TarBuilder()
                .symlink("usr/share/desktop/link", outside.absolutePath)
                .file("usr/share/desktop/link/payload", "x"),
            target = target,
            owns = listOf("/usr/share/desktop"),
            expect = "symlink",
        )
        assertFalse(File(outside, "payload").exists())
        assertFalse(File(target, "usr/share/desktop/link").exists())
    }

    @Test
    fun `a file entry cannot replace an existing directory`() {
        val target = tmp.newFolder("rootfs-dir")
        File(target, "usr/share/desktop/dir").mkdirs()
        assertRefused(
            TarBuilder().file("usr/share/desktop/dir", "x"),
            target = target,
            owns = listOf("/usr/share/desktop"),
            expect = "directory",
        )
        assertTrue(File(target, "usr/share/desktop/dir").isDirectory)
    }

    @Test
    fun `a read-only target directory is temporarily writable and its mode restored`() {
        assumeTrue(File.separatorChar == '/')
        val target = tmp.newFolder("rootfs-readonly")
        val dir = File(target, "usr/share/app")
        assertTrue(dir.mkdirs())
        File(dir, "keep").writeText("old")
        val readOnly = "555".toInt(8)
        NioFsOps.chmod(dir, readOnly)
        try {
            val stats = TarExtractor(NioFsOps).extractOverlay(
                ByteArrayInputStream(
                    TarBuilder()
                        .file("usr/share/app/new.txt", "x", "644".toInt(8))
                        .file("usr/share/app/keep", "replaced")
                        .bytes(),
                ),
                target,
                owns = listOf("/usr/share/app"),
            )
            assertEquals(2, stats.files)
            assertEquals("x", File(dir, "new.txt").readText())
            assertEquals("replaced", File(dir, "keep").readText())
            assertEquals("r-xr-xr-x", PosixFilePermissions.toString(Files.getPosixFilePermissions(dir.toPath())))
            assertEquals("rw-r--r--", PosixFilePermissions.toString(Files.getPosixFilePermissions(File(dir, "new.txt").toPath())))
        } finally {
            NioFsOps.chmod(dir, "777".toInt(8))
        }
    }
}
