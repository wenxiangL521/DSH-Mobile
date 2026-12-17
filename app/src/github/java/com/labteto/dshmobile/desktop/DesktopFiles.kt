package com.labteto.dshmobile.desktop

import com.labteto.dshmobile.runtime.GuestBind
import com.labteto.dshmobile.runtime.InstalledRecord
import com.labteto.dshmobile.runtime.RuntimeLayout
import java.io.File
import java.security.SecureRandom
import kotlin.math.roundToInt

/**
 * Pure-JVM desktop file and geometry helpers, kept out of [DesktopManager] so they can be unit
 * tested without an Android runtime. No Android classes may be referenced here.
 */
object DesktopFiles {
    const val AUTOSTART_HIDDEN_TEMPLATE = """[Desktop Entry]
Type=Application
Name=%s
Hidden=true
"""
    const val CLEANUP_SCRIPT = """#!/bin/sh
# PCManFM-Qt creates Computer/Network shortcuts that need GVFS/udisks; the mobile runtime
# has neither, and clicking them only raises "Operation not supported". Remove them after
# the session starts, repeatedly for a few seconds in case PCManFM creates them late.
i=0
while [ "${'$'}i" -lt 12 ]; do
  sleep 0.5
  rm -f /root/Desktop/computer.desktop /root/Desktop/network.desktop
  i=${'$'}((i + 1))
done
"""
    const val CLEANUP_DESKTOP = """[Desktop Entry]
Type=Application
Name=Clean dead desktop icons
Exec=/root/.dshm/cleanup-desktop.sh
"""
    const val QTERMINAL_DESKTOP = """[Desktop Entry]
Type=Application
Name=Terminal
Exec=qterminal
Icon=utilities-terminal
Terminal=false
"""
    const val OPENBOX_MENU = """<?xml version="1.0" encoding="utf-8"?>
<openbox_menu xmlns="http://openbox.org/3.4/menu">
  <menu id="root-menu" label="DSH Desktop">
    <item label="Terminal">
      <action name="Execute"><command>qterminal</command></action>
    </item>
    <item label="File Manager">
      <action name="Execute"><command>pcmanfm-qt /root</command></action>
    </item>
    <item label="LXQt Settings">
      <action name="Execute"><command>lxqt-config</command></action>
    </item>
    <separator/>
    <item label="Reconfigure Openbox"><action name="Reconfigure"/></item>
  </menu>
</openbox_menu>
"""
    const val LXQT_CONF = """[General]
__userfile__=true
theme=KDE-Plasma
icon_theme=breeze
single_click_activate=false
tool_button_style=ToolButtonTextBesideIcon
palette_override=true

[Qt]
font="Sans,11,-1,5,50,0,0,0,0,0"
doubleClickInterval=400
style=Fusion
wheelScrollLines=3
"""
    const val PANEL_CONF = """[General]
__userfile__=true

[panel1]
alignment=-1
animation-duration=0
desktop=0
hidable=false
hide-on-overlap=false
iconSize=22
lineCount=1
lockPanel=false
opacity=100
panelSize=32
position=Bottom
reserve-space=true
show-delay=0
visible-margin=true
width=100
width-percent=true

[fancymenu]
alignment=Left
type=fancymenu

[desktopswitch]
alignment=Left
type=desktopswitch

[taskbar]
alignment=Left
type=taskbar

[statusnotifier]
alignment=Right
type=statusnotifier

[volume]
alignment=Right
type=volume

[worldclock]
alignment=Right
type=worldclock

[showdesktop]
alignment=Right
type=showdesktop
"""
    val SCRIPT: String = listOf(
        "#!/bin/sh",
        "set -eu",
        ": \"\${DSHM_VNC_PASSWORD:?missing VNC password}\"",
        "GEOMETRY=\"\${DSHM_VNC_GEOMETRY:-1280x720}\"",
        "export HOME=/root",
        "export USER=root",
        "export LOGNAME=root",
        "export PATH=\"\${PATH:-/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin:/opt/node/bin}\"",
        "export LANG=\"\${LANG:-C.UTF-8}\"",
        "export TERM=\"\${TERM:-dumb}\"",
        "export TMPDIR=/tmp",
        "export XDG_RUNTIME_DIR=/tmp/runtime-root",
        "mkdir -p /root/.dshm /root/.config/openbox /tmp/.X11-unix \"\$XDG_RUNTIME_DIR\"",
        "if [ ! -s /root/.config/openbox/rc.xml ] && [ -f /etc/xdg/openbox/rc.xml ]; then sed '0,/<name>Clearlooks<\\/name>/s//<name>Breeze-ob<\\/name>/' /etc/xdg/openbox/rc.xml > /root/.config/openbox/rc.xml; fi",
        "rm -f /root/Desktop/computer.desktop /root/Desktop/network.desktop",
        "pkill -KILL -f 'Xtigervnc :1' 2>/dev/null || true",
        "pkill -KILL -f 'lxqt-session' 2>/dev/null || true",
        "pkill -KILL -f 'startlxqt' 2>/dev/null || true",
        "pkill -KILL -f 'openbox' 2>/dev/null || true",
        "pkill -KILL -f 'pcmanfm-qt' 2>/dev/null || true",
        "pkill -KILL -f 'lxqt-' 2>/dev/null || true",
        "pkill -KILL -f 'qterminal' 2>/dev/null || true",
        "sleep 0.2",
        "chmod 700 \"\$XDG_RUNTIME_DIR\"",
        "chmod 1777 /tmp/.X11-unix 2>/dev/null || true",
        "rm -f /tmp/.X11-unix/X1 /tmp/.X1-lock",
        "printf '%s\\n' \"\$DSHM_VNC_PASSWORD\" | /usr/bin/tigervncpasswd -f > /root/.dshm/vncpasswd",
        "chmod 600 /root/.dshm/vncpasswd",
        "unset DSHM_VNC_PASSWORD",
        "export DISPLAY=:1",
        "/usr/bin/Xtigervnc :1 -geometry \"\$GEOMETRY\" -depth 16 -rfbport 5901 -localhost yes -SecurityTypes VncAuth -PasswordFile /root/.dshm/vncpasswd -nolisten tcp -alwaysshared -desktop \"DSH Desktop\" > /root/.dshm/vnc.log 2>&1 &",
        "XVNC_PID=\$!",
        "cleanup() {",
        "  kill \"\$XVNC_PID\" 2>/dev/null || true",
        "}",
        "trap cleanup EXIT HUP INT TERM",
        "i=0",
        "while [ ! -S /tmp/.X11-unix/X1 ] && [ \"\$i\" -lt 100 ]; do",
        "  kill -0 \"\$XVNC_PID\" 2>/dev/null || { cat /root/.dshm/vnc.log >&2; exit 1; }",
        "  sleep 0.1",
        "  i=\$((i + 1))",
        "done",
        "if [ ! -S /tmp/.X11-unix/X1 ]; then",
        "  echo \"LXQt display did not start\" >&2",
        "  cat /root/.dshm/vnc.log >&2",
        "  exit 1",
        "fi",
        "/usr/bin/dbus-launch --exit-with-session /usr/bin/startlxqt",
    ).joinToString("\n") + "\n"

    private val MACHINE_ID = Regex("[0-9a-fA-F]{32}")

    /** Write the fixed start script, returning true when the file was created or changed. */
    fun writeScript(layout: RuntimeLayout): Boolean {
        val dir = File(layout.home, ".dshm")
        dir.mkdirs()
        val file = File(dir, "start-desktop.sh")
        if (!file.isFile || file.readText() != SCRIPT) {
            file.writeText(SCRIPT)
            return true
        }
        return false
    }

    /**
     * User-level LXQt/Openbox files that make the mobile desktop usable without GVFS/udisks/polkit:
     * hide unsupported autostarts, remove the dead Computer/Network shortcuts PCManFM recreates,
     * add a local Terminal shortcut, and give Openbox a root menu.
     */
    fun writeDesktopConfigs(
        layout: RuntimeLayout,
        menuText: String = OPENBOX_MENU,
        lxqtConf: String = LXQT_CONF,
        panelConf: String = PANEL_CONF,
        autostartTemplate: String = AUTOSTART_HIDDEN_TEMPLATE,
        cleanupScript: String = CLEANUP_SCRIPT,
        cleanupDesktop: String = CLEANUP_DESKTOP,
        qterminalDesktop: String = QTERMINAL_DESKTOP,
    ) {
        val home = layout.home
        fun put(
            relative: String,
            content: String,
            executable: Boolean = false,
            overwrite: Boolean = true,
        ) {
            val file = File(home, relative)
            file.parentFile?.mkdirs()
            val absent = !file.isFile || file.length() == 0L
            if ((overwrite || absent) && (!file.isFile || file.readText() != content)) file.writeText(content)
            if (executable) {
                file.setReadable(true, false)
                file.setExecutable(true, false)
            }
        }
        put(".config/autostart/lxqt-policykit-agent.desktop", autostartTemplate.format("lxqt-policykit-agent"))
        put(".config/autostart/lxqt-xscreensaver-autostart.desktop", autostartTemplate.format("lxqt-xscreensaver-autostart"))
        put(".dshm/cleanup-desktop.sh", cleanupScript, executable = true)
        put(".config/autostart/zz-cleanup-desktop.desktop", cleanupDesktop)
        // Preserve the person's own Openbox/LXQt configuration once it exists; only seed defaults.
        put(".config/openbox/menu.xml", menuText, overwrite = false)
        put("Desktop/QTerminal.desktop", qterminalDesktop, executable = true)
        put(".config/lxqt/lxqt.conf", lxqtConf, overwrite = false)
        put(".config/lxqt/panel.conf", panelConf, overwrite = false)
        enablePcmanfmQuickExec(layout)
    }

    /**
     * Per-device runtime state that D-Bus and the chroot UID drop need: machine-id, /var/lib/dbus,
     * passwd and group. They live under the app's run directory and are bind-mounted into the guest,
     * never written into the immutable base layer (which runtime updates replace).
     */
    fun prepareGuestFiles(
        layout: RuntimeLayout,
        record: InstalledRecord,
        uid: Int,
        gid: Int,
    ): List<GuestBind> = prepareGuestFiles(layout, record, uid, gid, SecureRandom())

    fun prepareGuestFiles(
        layout: RuntimeLayout,
        record: InstalledRecord,
        uid: Int,
        gid: Int,
        random: SecureRandom,
    ): List<GuestBind> {
        val base = File(layout.root, record.base.dir)
        val run = File(layout.run, "desktop")
        val dbus = File(run, "dbus")
        val openbox = File(run, "openbox")
        run.mkdirs()
        dbus.mkdirs()
        openbox.mkdirs()
        val machine = File(run, "machine-id")
        val existing = if (machine.isFile) machine.readText().trim() else ""
        val id = if (MACHINE_ID.matches(existing)) existing.lowercase() else randomHex(16, random)
        if (existing != id) machine.writeText(id)
        val dbusMachine = File(dbus, "machine-id")
        if (!dbusMachine.isFile || dbusMachine.readText() != id) dbusMachine.writeText(id)
        readableAll(machine)
        readableAll(dbusMachine)
        val basePasswd = File(base, "etc/passwd").takeIf { it.isFile }?.readText().orEmpty()
        val baseGroup = File(base, "etc/group").takeIf { it.isFile }?.readText().orEmpty()
        val menu = File(openbox, "debian-menu.xml")
        if (!menu.isFile || menu.readText() != OPENBOX_MENU) menu.writeText(OPENBOX_MENU)
        readableAll(menu)
        val passwd = File(run, "passwd")
        val passwdText = ensureEntry(
            basePasswd,
            2,
            uid,
            "dshmobile",
            "dshmobile:x:" + uid + ":" + gid + ":DSH Mobile:/root:/bin/sh",
        )
        if (!passwd.isFile || passwd.readText() != passwdText) passwd.writeText(passwdText)
        val group = File(run, "group")
        val groupText = ensureEntry(baseGroup, 2, gid, "dshmobile", "dshmobile:x:" + gid + ":")
        if (!group.isFile || group.readText() != groupText) group.writeText(groupText)
        readableAll(passwd)
        readableAll(group)
        return listOf(
            GuestBind(machine, "/etc/machine-id"),
            GuestBind(dbus, "/var/lib/dbus"),
            GuestBind(openbox, "/var/lib/openbox"),
            GuestBind(passwd, "/etc/passwd"),
            GuestBind(group, "/etc/group"),
        )
    }

    /**
     * Keep an existing canonical dshmobile line (or compatible base line for the same id) once,
     * repairing any older/partial form in place; otherwise append the canonical entry.
     */
    private fun ensureEntry(baseText: String, idIndex: Int, id: Int, name: String, entry: String): String {
        var found = false
        val out = ArrayList<String>()
        for (line in baseText.split('\n')) {
            val fields = line.split(':')
            val sameId = line.isNotBlank() && fields.getOrNull(idIndex)?.toIntOrNull() == id
            val sameName = fields.firstOrNull() == name
            if (sameId || sameName) {
                if (!found) {
                    out.add(entry)
                    found = true
                }
            } else {
                out.add(line)
            }
        }
        if (found) return out.joinToString("\n")
        val prefix = if (baseText.isBlank()) "" else baseText.trimEnd('\n') + "\n"
        return prefix + entry + "\n"
    }

    private fun readableAll(file: File) {
        file.setReadable(true, false)
    }

    /**
     * PCManFM-Qt refuses to launch a desktop entry without a GVFS metadata::trust attribute and
     * asks Open/Execute/Cancel instead. The mobile runtime has no gvfsd-metadata, so enable its
     * QuickExec option (same as Preferences -> Behavior -> Quick executable launch).
     */
    private fun enablePcmanfmQuickExec(layout: RuntimeLayout) {
        val file = File(layout.home, ".config/pcmanfm-qt/lxqt/settings.conf")
        val old = if (file.isFile) file.readText() else ""
        val updated = mergeQuickExec(old)
        if (updated != old) {
            file.parentFile?.mkdirs()
            file.writeText(updated)
        }
    }

    private fun mergeQuickExec(old: String): String {
        val quick = Regex("(?m)^QuickExec=.*$")
        val withQuick = when {
            quick.containsMatchIn(old) -> old.replace(quick, "QuickExec=true")
            old.contains("[Behavior]") -> old.replace("[Behavior]", "[Behavior]\nQuickExec=true")
            old.isBlank() -> "[Behavior]\nQuickExec=true\n"
            else -> old.trimEnd() + "\n\n[Behavior]\nQuickExec=true\n"
        }
        return ensurePcmanfmDesktop(withQuick)
    }

    /**
     * Keep the desktop wallpaper/defaults in the user's PCManFM settings.
     *
     * PCManFM-Qt reads the user's settings.conf instead of merging it with the system file
     * under /etc/xdg. Creating this file for QuickExec with only [Behavior] therefore hid the
     * system wallpaper and left a black desktop. Preserve a person's existing desktop section,
     * but restore the defaults (including the wallpaper) when the section or its wallpaper keys
     * are missing; the old buggy config had no [Desktop] section at all.
     */
    private fun ensurePcmanfmDesktop(text: String): String {
        val lines = text.lines().toMutableList()
        val header = lines.indexOfFirst { it.trim() == "[Desktop]" }
        if (header < 0) {
            val base = text.trimEnd()
            return (if (base.isEmpty()) "" else base + "\n\n") + PCMANFM_DESKTOP_DEFAULTS
        }
        var end = header + 1
        while (end < lines.size && !lines[end].trim().startsWith("[")) end++
        val section = lines.subList(header + 1, end)
        val missing = buildList {
            if (section.none { it.trim().startsWith("Wallpaper=") }) add("Wallpaper=" + PCMANFM_WALLPAPER)
            if (section.none { it.trim().startsWith("WallpaperMode=") }) add("WallpaperMode=stretch")
        }
        if (missing.isNotEmpty()) lines.addAll(header + 1, missing)
        return lines.joinToString("\n")
    }

    private const val PCMANFM_WALLPAPER = "/usr/share/lxqt/wallpapers/waves-logo.png"
    const val PCMANFM_DESKTOP_DEFAULTS = """[Desktop]
DesktopShortcuts=Home, Trash, Computer, Network
WallpaperMode=stretch
Wallpaper=/usr/share/lxqt/wallpapers/waves-logo.png
BgColor=#000000
FgColor=#ffffff
ShadowColor=#000000
ShowHidden=false
SortOrder=ascending
SortColumn=name
Font="Sans Serif,12,-1,5,50,0,0,0,0,0"
"""

    fun randomHex(bytes: Int): String = randomHex(bytes, SecureRandom())

    fun randomHex(bytes: Int, random: SecureRandom): String {
        val data = ByteArray(bytes)
        random.nextBytes(data)
        return data.joinToString("") { "%02x".format(it.toInt() and 0xFF) }
    }

    fun randomPassword(): String = randomPassword(SecureRandom())

    fun randomPassword(random: SecureRandom): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghjkmnpqrstuvwxyz23456789"
        return buildString(8) {
            repeat(8) { append(alphabet[random.nextInt(alphabet.length)]) }
        }
    }

    /** Pure display-size calculation; Android metrics/bounds are read in [DesktopManager]. */
    fun vncGeometryFor(width: Int, height: Int, density: Float): String {
        if (width <= 0 || height <= 0) return "1280x720"
        val d = density.takeIf { it > 0f } ?: 1f
        // Header row plus the key toolbar around the canvas; the VNC image then matches the area.
        val chrome = (140f * d).roundToInt().coerceAtMost(height / 3)
        val viewHeight = (height - chrome).coerceAtLeast(1)
        val aspect = width.toFloat() / viewHeight.toFloat()
        return geometryForAspect(aspect)
    }

    /**
     * Pick the Xtigervnc framebuffer size so the remote desktop fills the viewer's aspect ratio
     * instead of pillarboxing a fixed 1280x720 image on wide screens (or portrait phones).
     */
    fun geometryForAspect(aspect: Float): String {
        val a = aspect.coerceIn(0.3f, 3.5f)
        val shortSide = 720
        val rawLong = if (a >= 1f) shortSide * a else shortSide / a
        val longSide = rawLong.roundToInt().coerceIn(960, 2048).let { if (it % 2 == 0) it else it + 1 }
        return if (a >= 1f) longSide.toString() + "x" + shortSide else shortSide.toString() + "x" + longSide
    }
}
