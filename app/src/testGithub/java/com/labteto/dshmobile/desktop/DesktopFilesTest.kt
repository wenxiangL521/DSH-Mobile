package com.labteto.dshmobile.desktop

import com.labteto.dshmobile.runtime.InstalledRecord
import com.labteto.dshmobile.runtime.LayerRecord
import com.labteto.dshmobile.runtime.RuntimeLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.SecureRandom

class DesktopFilesTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun layout(name: String = "runtime"): RuntimeLayout =
        RuntimeLayout(File(tmp.root, name), File(tmp.root, name + "-cache"))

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

    private class FixedSecureRandom(
        private val patternBytes: ByteArray = ByteArray(0),
        private val intValues: List<Int> = emptyList(),
    ) : SecureRandom() {
        var byteCalls = 0
        var intCalls = 0

        override fun nextBytes(bytes: ByteArray) {
            byteCalls++
            check(patternBytes.isNotEmpty()) { "unexpected nextBytes" }
            for (i in bytes.indices) bytes[i] = patternBytes[i % patternBytes.size]
        }

        override fun nextInt(bound: Int): Int {
            check(intValues.isNotEmpty()) { "unexpected nextInt" }
            val value = intValues[intCalls % intValues.size]
            intCalls++
            return value % bound
        }
    }

    private fun file(layout: RuntimeLayout, relative: String) = File(layout.home, relative)

    private fun withDesktop(raw: String): String =
        raw.trimEnd() + "\n\n" + DesktopFiles.PCMANFM_DESKTOP_DEFAULTS

    // ---- writeDesktopConfigs / QuickExec ----

    @Test
    fun `first desktop config write seeds every managed file`() {
        val layout = layout()
        DesktopFiles.writeDesktopConfigs(layout)
        val home = layout.home
        assertEquals(
            DesktopFiles.AUTOSTART_HIDDEN_TEMPLATE.format("lxqt-policykit-agent"),
            File(home, ".config/autostart/lxqt-policykit-agent.desktop").readText(),
        )
        assertEquals(
            DesktopFiles.AUTOSTART_HIDDEN_TEMPLATE.format("lxqt-xscreensaver-autostart"),
            File(home, ".config/autostart/lxqt-xscreensaver-autostart.desktop").readText(),
        )
        assertEquals(DesktopFiles.CLEANUP_SCRIPT, File(home, ".dshm/cleanup-desktop.sh").readText())
        assertEquals(DesktopFiles.CLEANUP_DESKTOP, File(home, ".config/autostart/zz-cleanup-desktop.desktop").readText())
        assertEquals(DesktopFiles.OPENBOX_MENU, File(home, ".config/openbox/menu.xml").readText())
        assertEquals(DesktopFiles.QTERMINAL_DESKTOP, File(home, "Desktop/QTerminal.desktop").readText())
        assertEquals(DesktopFiles.LXQT_CONF, File(home, ".config/lxqt/lxqt.conf").readText())
        assertEquals(DesktopFiles.PANEL_CONF, File(home, ".config/lxqt/panel.conf").readText())
        assertEquals(
            withDesktop("[Behavior]\nQuickExec=true\n"),
            File(home, ".config/pcmanfm-qt/lxqt/settings.conf").readText(),
        )
    }

    @Test
    fun `existing non empty menu and lxqt configs are preserved while managed files are rewritten`() {
        val layout = layout()
        val home = layout.home
        val menu = File(home, ".config/openbox/menu.xml").apply { parentFile.mkdirs(); writeText("<openbox_menu/>\n") }
        val lxqt = File(home, ".config/lxqt/lxqt.conf").apply { parentFile.mkdirs(); writeText("[General]\ntheme=custom\n") }
        val panel = File(home, ".config/lxqt/panel.conf").apply { parentFile.mkdirs(); writeText("[panel1]\ncustom=true\n") }
        val cleanup = File(home, ".dshm/cleanup-desktop.sh").apply { parentFile.mkdirs(); writeText("#!/bin/sh\necho custom\n") }
        val qterminal = File(home, "Desktop/QTerminal.desktop").apply { parentFile.mkdirs(); writeText("custom terminal\n") }
        val autostart = File(home, ".config/autostart/lxqt-policykit-agent.desktop").apply {
            parentFile.mkdirs()
            writeText("custom autostart\n")
        }

        DesktopFiles.writeDesktopConfigs(layout)

        assertEquals("<openbox_menu/>\n", menu.readText())
        assertEquals("[General]\ntheme=custom\n", lxqt.readText())
        assertEquals("[panel1]\ncustom=true\n", panel.readText())
        assertEquals(DesktopFiles.CLEANUP_SCRIPT, cleanup.readText())
        assertEquals(DesktopFiles.QTERMINAL_DESKTOP, qterminal.readText())
        assertEquals(
            DesktopFiles.AUTOSTART_HIDDEN_TEMPLATE.format("lxqt-policykit-agent"),
            autostart.readText(),
        )
    }

    @Test
    fun `empty locked desktop config files are seeded again`() {
        val layout = layout()
        val home = layout.home
        val menu = File(home, ".config/openbox/menu.xml").apply { parentFile.mkdirs(); writeText("") }
        val lxqt = File(home, ".config/lxqt/lxqt.conf").apply { parentFile.mkdirs(); writeText("") }
        val panel = File(home, ".config/lxqt/panel.conf").apply { parentFile.mkdirs(); writeText("") }

        DesktopFiles.writeDesktopConfigs(layout)

        assertEquals(DesktopFiles.OPENBOX_MENU, menu.readText())
        assertEquals(DesktopFiles.LXQT_CONF, lxqt.readText())
        assertEquals(DesktopFiles.PANEL_CONF, panel.readText())
    }

    @Test
    fun `explicit desktop config texts are used when seeding`() {
        val layout = layout()
        DesktopFiles.writeDesktopConfigs(
            layout,
            menuText = "<custom-menu/>\n",
            lxqtConf = "[General]\ncustom=1\n",
            panelConf = "[panel1]\ncustom=2\n",
        )
        assertEquals("<custom-menu/>\n", file(layout, ".config/openbox/menu.xml").readText())
        assertEquals("[General]\ncustom=1\n", file(layout, ".config/lxqt/lxqt.conf").readText())
        assertEquals("[panel1]\ncustom=2\n", file(layout, ".config/lxqt/panel.conf").readText())
    }

    @Test
    fun `cleanup script and terminal desktop are readable and executable`() {
        assumeFalse(System.getProperty("os.name").orEmpty().startsWith("Windows", ignoreCase = true))
        val layout = layout()
        DesktopFiles.writeDesktopConfigs(layout)
        val cleanup = file(layout, ".dshm/cleanup-desktop.sh")
        val qterminal = file(layout, "Desktop/QTerminal.desktop")
        assertTrue(cleanup.canRead())
        assertTrue(cleanup.canExecute())
        assertTrue(qterminal.canRead())
        assertTrue(qterminal.canExecute())
    }

    @Test
    fun `quick exec merges each settings shape and stays idempotent`() {
        val layout = layout()
        val settings = file(layout, ".config/pcmanfm-qt/lxqt/settings.conf")
        settings.parentFile.mkdirs()

        fun apply(old: String): String {
            settings.writeText(old)
            DesktopFiles.writeDesktopConfigs(layout)
            val first = settings.readText()
            DesktopFiles.writeDesktopConfigs(layout)
            assertEquals(first, settings.readText())
            return first
        }

        assertEquals(withDesktop("[Behavior]\nQuickExec=true\n"), apply(""))
        assertEquals(withDesktop("[Behavior]\nQuickExec=true\n"), apply("  \n"))
        assertEquals(
            withDesktop("[General]\nQuickExec=true\nfoo=bar\n"),
            apply("[General]\nQuickExec=false\nfoo=bar\n"),
        )
        assertEquals(
            withDesktop("[Behavior]\nQuickExec=true\nOpenOnClick=true\n"),
            apply("[Behavior]\nOpenOnClick=true\n"),
        )
        assertEquals(
            withDesktop("[General]\ntheme=x\n\n[Behavior]\nQuickExec=true\n"),
            apply("[General]\ntheme=x\n\n"),
        )
        assertEquals(
            withDesktop("[Behavior]\nQuickExec=true\n"),
            apply("[Behavior]\nQuickExec=true\n"),
        )
        // A settings file that already has a desktop section keeps its own wallpaper.
        assertEquals(
            "[Desktop]\nWallpaper=/root/me.png\nWallpaperMode=fit\n\n[Behavior]\nQuickExec=true\n",
            apply("[Desktop]\nWallpaper=/root/me.png\nWallpaperMode=fit\n\n[Behavior]\nQuickExec=true\n"),
        )
    }

    // ---- prepareGuestFiles: machine-id, menu, bind order ----

    @Test
    fun `prepare guest files creates persistent machine id and returns five binds in order`() {
        val layout = layout()
        val record = record()
        val random = FixedSecureRandom(patternBytes = byteArrayOf(0x0a, 0x1b, 0x2c, 0x3d))
        val binds = DesktopFiles.prepareGuestFiles(layout, record, 1000, 1000, random)

        val run = File(layout.run, "desktop")
        val expectedId = "0a1b2c3d".repeat(4)
        assertEquals(expectedId, File(run, "machine-id").readText())
        assertEquals(expectedId, File(run, "dbus/machine-id").readText())
        assertTrue(expectedId.matches(Regex("[0-9a-f]{32}")))
        assertEquals(1, random.byteCalls)

        assertEquals(DesktopFiles.OPENBOX_MENU, File(run, "openbox/debian-menu.xml").readText())
        assertEquals("dshmobile:x:1000:1000:DSH Mobile:/root:/bin/sh\n", File(run, "passwd").readText())
        assertEquals("dshmobile:x:1000:\n", File(run, "group").readText())

        assertEquals(
            listOf("/etc/machine-id", "/var/lib/dbus", "/var/lib/openbox", "/etc/passwd", "/etc/group"),
            binds.map { it.target },
        )
        assertEquals(
            listOf(
                File(run, "machine-id"),
                File(run, "dbus"),
                File(run, "openbox"),
                File(run, "passwd"),
                File(run, "group"),
            ),
            binds.map { it.source },
        )
        assertTrue(File(run, "dbus").isDirectory)
        assertTrue(File(run, "openbox").isDirectory)
    }

    @Test
    fun `prepared state files are readable`() {
        val layout = layout()
        val record = record()
        File(File(layout.root, record.base.dir), "etc").mkdirs()
        DesktopFiles.prepareGuestFiles(layout, record, 1000, 2000, FixedSecureRandom(patternBytes = byteArrayOf(1)))
        val run = File(layout.run, "desktop")
        for (path in listOf(
            "machine-id",
            "dbus/machine-id",
            "openbox/debian-menu.xml",
            "passwd",
            "group",
        )) {
            val file = File(run, path)
            assertTrue("$path should exist", file.isFile)
            assertTrue("$path should be readable", file.canRead())
        }
    }

    @Test
    fun `existing valid machine id is persisted and copied to dbus without consuming random`() {
        val layout = layout()
        val record = record()
        val run = File(layout.run, "desktop")
        val valid = "0123456789abcdef0123456789abcdef"
        val machine = File(run, "machine-id").apply { parentFile.mkdirs(); writeText(valid + "\n") }
        val dbusMachine = File(run, "dbus/machine-id").apply { parentFile.mkdirs(); writeText("stale") }
        val random = FixedSecureRandom()

        DesktopFiles.prepareGuestFiles(layout, record, 1000, 1000, random)

        assertEquals(valid + "\n", machine.readText())
        assertEquals(valid, dbusMachine.readText())
        assertEquals(0, random.byteCalls)
    }

    @Test
    fun `uppercase machine id is normalized to lowercase`() {
        val layout = layout()
        val record = record()
        val run = File(layout.run, "desktop")
        val upper = "ABCDEF0123456789ABCDEF0123456789"
        val machine = File(run, "machine-id").apply { parentFile.mkdirs(); writeText(upper + "\n") }
        val dbusMachine = File(run, "dbus/machine-id")
        val random = FixedSecureRandom()

        DesktopFiles.prepareGuestFiles(layout, record, 1000, 1000, random)

        val lower = upper.lowercase()
        assertEquals(lower, machine.readText())
        assertEquals(lower, dbusMachine.readText())
        assertEquals(0, random.byteCalls)
    }

    @Test
    fun `invalid machine ids are rebuilt and copied to dbus`() {
        val invalidIds = listOf(
            "",
            "1234",
            "0".repeat(31),
            "0".repeat(33),
            "g".repeat(32),
            "0123456789abcdef0123456789abcdeZ",
        )
        for ((index, invalid) in invalidIds.withIndex()) {
            val layout = layout("runtime-$index")
            val record = record()
            val run = File(layout.run, "desktop")
            val machine = File(run, "machine-id").apply { parentFile.mkdirs(); writeText(invalid) }
            val dbusMachine = File(run, "dbus/machine-id")
            val random = FixedSecureRandom(patternBytes = byteArrayOf(0x7f, 0x00))

            DesktopFiles.prepareGuestFiles(layout, record, 1000, 1000, random)

            val expected = "7f00".repeat(8)
            assertEquals("invalid=$invalid", expected, machine.readText())
            assertEquals("invalid=$invalid", expected, dbusMachine.readText())
            assertEquals(1, random.byteCalls)
        }
    }

    @Test
    fun `openbox debian menu is always repaired to the managed menu`() {
        val layout = layout()
        val record = record()
        val run = File(layout.run, "desktop")
        val menu = File(run, "openbox/debian-menu.xml").apply { parentFile.mkdirs(); writeText("<old/>") }
        DesktopFiles.prepareGuestFiles(layout, record, 1000, 1000, FixedSecureRandom(patternBytes = byteArrayOf(1)))
        assertEquals(DesktopFiles.OPENBOX_MENU, menu.readText())
    }

    // ---- prepareGuestFiles: passwd / group ----

    private fun writeBaseAccounts(layout: RuntimeLayout, record: InstalledRecord, passwd: String?, group: String?) {
        val etc = File(File(layout.root, record.base.dir), "etc")
        etc.mkdirs()
        if (passwd != null) File(etc, "passwd").writeText(passwd)
        if (group != null) File(etc, "group").writeText(group)
    }

    @Test
    fun `passwd and group append canonical dshmobile entries without touching the base`() {
        val layout = layout()
        val record = record()
        val basePasswd = "root:x:0:0:root:/root:/bin/sh\nnobody:x:65534:65534:nobody:/nonexistent:/usr/sbin/nologin\n"
        val baseGroup = "root:x:0:\nnogroup:x:65534:\n"
        writeBaseAccounts(layout, record, basePasswd, baseGroup)
        val base = File(layout.root, record.base.dir)

        DesktopFiles.prepareGuestFiles(layout, record, 10123, 20123, FixedSecureRandom(patternBytes = byteArrayOf(1)))

        val run = File(layout.run, "desktop")
        assertEquals(
            basePasswd + "dshmobile:x:10123:20123:DSH Mobile:/root:/bin/sh\n",
            File(run, "passwd").readText(),
        )
        assertEquals(baseGroup + "dshmobile:x:20123:\n", File(run, "group").readText())
        assertEquals(basePasswd, File(base, "etc/passwd").readText())
        assertEquals(baseGroup, File(base, "etc/group").readText())
    }

    @Test
    fun `existing canonical dshmobile entries are kept once without duplicates`() {
        val layout = layout()
        val record = record()
        val canonicalPasswd = "dshmobile:x:10123:20123:DSH Mobile:/root:/bin/sh"
        val canonicalGroup = "dshmobile:x:20123:"
        val basePasswd = "root:x:0:0:root:/root:/bin/sh\n$canonicalPasswd\n"
        val baseGroup = "root:x:0:\n$canonicalGroup\n"
        writeBaseAccounts(layout, record, basePasswd, baseGroup)

        DesktopFiles.prepareGuestFiles(layout, record, 10123, 20123, FixedSecureRandom(patternBytes = byteArrayOf(1)))

        val run = File(layout.run, "desktop")
        val passwd = File(run, "passwd").readText()
        val group = File(run, "group").readText()
        assertEquals(basePasswd, passwd)
        assertEquals(baseGroup, group)
        assertEquals(1, passwd.lines().count { it.startsWith("dshmobile:") })
        assertEquals(1, group.lines().count { it.startsWith("dshmobile:") })
    }

    @Test
    fun `old dshmobile uid entries with wrong format or gid are repaired`() {
        val layout = layout()
        val record = record()
        val basePasswd = "root:x:0:0:root:/root:/bin/sh\n" +
            "dshmobile:x:10123:10123:old home:/home/dsh:/bin/bash\n" +
            "nobody:x:65534:65534:nobody:/nonexistent:/usr/sbin/nologin\n"
        val baseGroup = "root:x:0:\ndshmobile:x:10123:\nnogroup:x:65534:\n"
        writeBaseAccounts(layout, record, basePasswd, baseGroup)

        DesktopFiles.prepareGuestFiles(layout, record, 10123, 20123, FixedSecureRandom(patternBytes = byteArrayOf(1)))

        val run = File(layout.run, "desktop")
        val expectedPasswd = basePasswd.replace(
            "dshmobile:x:10123:10123:old home:/home/dsh:/bin/bash",
            "dshmobile:x:10123:20123:DSH Mobile:/root:/bin/sh",
        )
        val expectedGroup = baseGroup.replace("dshmobile:x:10123:", "dshmobile:x:20123:")
        assertEquals(expectedPasswd, File(run, "passwd").readText())
        assertEquals(expectedGroup, File(run, "group").readText())
        assertEquals(1, File(run, "passwd").readText().lines().count { it.startsWith("dshmobile:") })
        assertEquals(1, File(run, "group").readText().lines().count { it.startsWith("dshmobile:") })
    }

    @Test
    fun `existing uid entry under another name is replaced by the canonical dshmobile entry`() {
        val layout = layout()
        val record = record()
        val basePasswd = "root:x:0:0:root:/root:/bin/sh\nlegacy:x:10123:10123:Legacy:/home/legacy:/bin/sh\n"
        val baseGroup = "root:x:0:\nlegacy:x:20123:\n"
        writeBaseAccounts(layout, record, basePasswd, baseGroup)

        DesktopFiles.prepareGuestFiles(layout, record, 10123, 20123, FixedSecureRandom(patternBytes = byteArrayOf(1)))

        val run = File(layout.run, "desktop")
        assertEquals(
            "root:x:0:0:root:/root:/bin/sh\ndshmobile:x:10123:20123:DSH Mobile:/root:/bin/sh\n",
            File(run, "passwd").readText(),
        )
        assertEquals("root:x:0:\ndshmobile:x:20123:\n", File(run, "group").readText())
    }

    @Test
    fun `group entry with same gid but partially formatted line is repaired`() {
        val layout = layout()
        val record = record()
        val baseGroup = "root:x:0:\ndshmobile:x:20123\n"
        writeBaseAccounts(layout, record, null, baseGroup)
        DesktopFiles.prepareGuestFiles(layout, record, 10123, 20123, FixedSecureRandom(patternBytes = byteArrayOf(1)))
        assertEquals(
            "root:x:0:\ndshmobile:x:20123:\n",
            File(layout.run, "desktop/group").readText(),
        )
    }

    @Test
    fun `missing base files still produce canonical account entries`() {
        val layout = layout()
        val record = record()
        DesktopFiles.prepareGuestFiles(layout, record, 10123, 20123, FixedSecureRandom(patternBytes = byteArrayOf(1)))
        val run = File(layout.run, "desktop")
        assertEquals("dshmobile:x:10123:20123:DSH Mobile:/root:/bin/sh\n", File(run, "passwd").readText())
        assertEquals("dshmobile:x:20123:\n", File(run, "group").readText())
    }

    // ---- geometry ----

    @Test
    fun `geometry for aspect clamps, rounds to even and handles portrait`() {
        assertEquals("720x2048", DesktopFiles.geometryForAspect(0.3f))
        assertEquals("720x1440", DesktopFiles.geometryForAspect(0.5f))
        assertEquals("960x720", DesktopFiles.geometryForAspect(1f))
        assertEquals("1080x720", DesktopFiles.geometryForAspect(1.5f))
        assertEquals("2048x720", DesktopFiles.geometryForAspect(3.5f))
        assertEquals("720x2048", DesktopFiles.geometryForAspect(0.1f))
        assertEquals("2048x720", DesktopFiles.geometryForAspect(10f))
        assertEquals("960x720", DesktopFiles.geometryForAspect(1.2f))
        assertEquals("720x960", DesktopFiles.geometryForAspect(0.8f))
        assertEquals("1442x720", DesktopFiles.geometryForAspect(2.001f))
        assertEquals("720x1310", DesktopFiles.geometryForAspect(0.55f))
        for (aspect in listOf(0.3f, 0.5f, 0.8f, 1f, 1.5f, 2.001f, 3.5f, 0.55f)) {
            val parts = DesktopFiles.geometryForAspect(aspect).split("x").map { it.toInt() }
            assertEquals(2, parts.size)
            assertTrue("$aspect width should be even", parts[0] % 2 == 0)
            assertTrue("$aspect height should be even", parts[1] % 2 == 0)
            assertTrue("$aspect long side should be bounded", parts.max() in 960..2048)
        }
    }

    @Test
    fun `vnc geometry accounts for density chrome and invalid dimensions`() {
        assertEquals("1280x720", DesktopFiles.vncGeometryFor(0, 100, 1f))
        assertEquals("1280x720", DesktopFiles.vncGeometryFor(100, 0, 1f))
        assertEquals("1280x720", DesktopFiles.vncGeometryFor(-5, -5, 2f))
        // Height 860 with density 1 leaves 720 after the 140px chrome.
        assertEquals("960x720", DesktopFiles.vncGeometryFor(720, 860, 1f))
        assertEquals("1080x720", DesktopFiles.vncGeometryFor(1080, 860, 1f))
        assertEquals("720x1440", DesktopFiles.vncGeometryFor(360, 860, 1f))
        // Height 1000 with density 2 leaves 720 after 280px of chrome.
        assertEquals("1080x720", DesktopFiles.vncGeometryFor(1080, 1000, 2f))
        assertEquals("960x720", DesktopFiles.vncGeometryFor(1080, 1000, 1f))
        // Non-positive and NaN density fall back to 1f.
        val baseline = DesktopFiles.vncGeometryFor(1080, 860, 1f)
        assertEquals(baseline, DesktopFiles.vncGeometryFor(1080, 860, 0f))
        assertEquals(baseline, DesktopFiles.vncGeometryFor(1080, 860, -2f))
        assertEquals(baseline, DesktopFiles.vncGeometryFor(1080, 860, Float.NaN))
        // Chrome is capped at height / 3.
        assertEquals("960x720", DesktopFiles.vncGeometryFor(200, 300, 10f))
    }

    // ---- password / hex ----

    @Test
    fun `random passwords have length eight, the fixed alphabet and reproduce with a fixed random`() {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghjkmnpqrstuvwxyz23456789"
        val random = FixedSecureRandom(intValues = listOf(0, 1, 2, 3, 4, 5, 6, 7))
        val first = DesktopFiles.randomPassword(random)
        assertEquals(8, first.length)
        assertEquals("ABCDEFGH", first)
        assertEquals(8, random.intCalls)
        assertEquals(first, DesktopFiles.randomPassword(random))
        assertEquals(16, random.intCalls)
        assertEquals(
            first,
            DesktopFiles.randomPassword(FixedSecureRandom(intValues = listOf(0, 1, 2, 3, 4, 5, 6, 7))),
        )
        val live = DesktopFiles.randomPassword()
        assertEquals(8, live.length)
        assertTrue(live.all { alphabet.contains(it) })
    }

    @Test
    fun `random hex masks bytes to lowercase two digit hex and reproduces with a fixed random`() {
        val pattern = byteArrayOf(0x00, 0x0f, 0x10, -1)
        val random = FixedSecureRandom(patternBytes = pattern)
        assertEquals("000f10ff", DesktopFiles.randomHex(4, random))
        assertEquals("000f10ff000f10ff", DesktopFiles.randomHex(8, random))
        assertEquals(2, random.byteCalls)
        assertEquals(
            "000f10ff",
            DesktopFiles.randomHex(4, FixedSecureRandom(patternBytes = byteArrayOf(0x00, 0x0f, 0x10, -1))),
        )
        val live = DesktopFiles.randomHex(16)
        assertEquals(32, live.length)
        assertTrue(live.matches(Regex("[0-9a-f]{32}")))
        assertFalse(live.any { it !in "0123456789abcdef" })
    }
}
