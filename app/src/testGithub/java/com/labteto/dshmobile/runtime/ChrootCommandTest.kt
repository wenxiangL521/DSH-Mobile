package com.labteto.dshmobile.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Renders the chroot guest scripts and mount lines without running a root helper. */
class ChrootCommandTest {

    @Test
    fun `chroot guest binds extra mounts and keeps secrets out of scripts and argv`() {
        val temp = File(System.getProperty("java.io.tmpdir"), "dshm-chroot-" + System.nanoTime())
        try {
            val layout = RuntimeLayout(File(temp, "root"), File(temp, "cache"))
            val record = InstalledRecord(
                releaseId = "r", sequence = 1, abi = "x86_64", harnessVersion = "1", nodeVersion = "24",
                base = LayerRecord("b", "base-b", "1"), harness = LayerRecord("h", "harness-h", "2"),
                entrypoint = "/usr/local/bin/dsh", readinessPrefix = "dsh web:",
                fakeProc = emptyList(), resolvConf = "/etc/resolv.conf",
            )
            val source = File(layout.run, "desktop/passwd").apply {
                parentFile?.mkdirs()
                writeText("dshmobile:x:10123:10123:DSH Mobile:/root:/bin/sh\n")
            }
            val secret = "clone-secret-token"
            val command = GuestCommand(
                argv = listOf("/usr/bin/git", "clone", "https://example.com/r", "/workspaces/x"),
                environment = mapOf("GIT_TERMINAL_PROMPT" to "0"),
                secretEnvironment = mapOf("GIT_CONFIG_VALUE_0" to secret),
                workingDirectory = "/workspaces",
                redact = listOf(secret),
                extraBinds = listOf(GuestBind(source, "/etc/passwd")),
            )
            val proot = ChrootCommand.buildGuest(
                layout, record, command, uid = 10123, gid = 10123,
                groups = listOf(3003), su = "/system/bin/su",
            )
            val inner = File(layout.run, ChrootCommand.GUEST_INNER).readText()
            val outer = File(layout.run, ChrootCommand.GUEST_OUTER).readText()
            val rootfs = File(layout.root, record.base.dir).path
            assertTrue(inner.contains("mount --bind '" + source.path + "' '" + rootfs + "/etc/passwd'"))
            assertTrue(inner.contains(rootfs + "/etc/resolv.conf"))
            assertTrue(inner.contains("'--groups' '3003'"))
            assertFalse(inner.contains(secret))
            assertFalse(outer.contains(secret))
            assertFalse(proot.argv.joinToString(" ").contains(secret))
            assertEquals(secret, proot.environment["GIT_CONFIG_VALUE_0"])
            assertEquals(LaunchMode.CHROOT, proot.mode)
            assertTrue(outer.contains(ChrootCommand.GUEST_INNER))
        } finally {
            temp.deleteRecursively()
        }
    }

    @Test
    fun `desktop cleanup script anchors patterns to the desktop command paths`() {
        val patterns = ChrootCommand.desktopKillPatterns
        assertTrue(patterns.all { it.startsWith("^") })
        val script = ChrootCommand.desktopCleanupScript()
        assertTrue(script.contains("pkill -KILL -u \"\$uid\" -f \"\$pat\""))
        patterns.forEach { assertTrue("script must quote $it", script.contains(ChrootCommand.quote(it))) }

        val regexes = patterns.map { Regex(it) }
        fun matches(commandLine: String) = regexes.any { it.containsMatchIn(commandLine) }
        val expected = listOf(
            "/bin/sh /root/.dshm/start-desktop.sh",
            "/usr/bin/Xtigervnc :1 -geometry 1080x1920 -depth 16",
            "/usr/bin/lxqt-session",
            "/bin/sh /usr/bin/startlxqt",
            "/usr/bin/lxqt-panel",
            "/usr/bin/lxqt-globalkeysd",
            "/usr/bin/lxqt-notificationd",
            "/usr/bin/lxqt-runner",
            "/usr/bin/lxqt-policykit-agent",
            "/usr/bin/openbox --config-file /root/.config/openbox/rc.xml",
            "/usr/bin/pcmanfm-qt --desktop",
            "/usr/bin/qterminal",
            "/usr/bin/dbus-launch --exit-with-session /usr/bin/startlxqt",
            "/usr/bin/dbus-daemon --syslog --fork --print-address 1 --print-pid 5 --session",
        )
        expected.forEach { assertTrue("expected desktop process: $it", matches(it)) }

        val unrelated = listOf(
            "/bin/bash -c echo openbox",
            "/usr/bin/git commit -m openbox",
            "/bin/sh -c /usr/bin/Xtigervnc :1",
            "/usr/bin/Xtigervnc :10 -geometry 1280x720",
            "/usr/bin/openbox-something",
            "/usr/bin/lxqt-session-helper",
            "/usr/bin/dbus-launch --exit-with-session /usr/bin/other",
        )
        unrelated.forEach { assertFalse("must not match: $it", matches(it)) }
    }
}
