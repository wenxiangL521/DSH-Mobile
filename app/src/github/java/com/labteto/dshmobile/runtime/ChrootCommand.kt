package com.labteto.dshmobile.runtime

import java.io.File
import java.util.concurrent.TimeUnit

/** How [HarnessSupervisor] starts and stops a command. */
enum class LaunchMode {
    /** The bundled proot; its own pid is the first output line and its guest is its child. */
    PROOT,

    /**
     * Root-assisted chroot fast launch. The process is a session leader and its pid (printed with
     * its /proc start time) is the guest main process itself; stop signals the whole process group
     * through the root helper in [RootShell].
     */
    CHROOT,
}

/**
 * Writes and launches the chroot fast-launch scripts of the built-in runtime.
 *
 * The app cannot chroot as itself on Android, so an explicitly enabled, user-granted root shell
 * (KernelSU or Magisk) enters a private mount namespace, binds the runtime mounts into the base
 * rootfs, chroots, drops back to the app's UID/GID with an empty capability bounding set and
 * no_new_privs, and execs the same dsh entrypoint proot would run. The process itself remains in
 * the app's own data directory and shares the app's UID, so its files and workspace have the same
 * ownership as with proot.
 *
 * Android refuses to execute binaries from an app's private data directory in the untrusted_app
 * SELinux domain, so the dropped process keeps the root manager's SELinux domain (it is what can
 * exec the Debian Node binary); it has no capabilities, is inside the mount namespace and chroot,
 * and has the app's UID. That is a deliberate trade-off of this opt-in mode, documented on the
 * setting.
 *
 * The scripts are written under the app's private run directory and run with /system/bin/sh:
 *  - outer prints "<pid> <starttime>" as its first line and execs unshare, preserving the pid
 *    through the whole exec chain (unshare, inner script, chroot, setpriv, env, bash, dsh, node);
 *  - inner sets up the mounts and execs the chrooted process.
 */
internal object ChrootCommand {
    const val OUTER = "chroot-outer.sh"
    const val INNER = "chroot-inner.sh"
    const val GUEST_OUTER = "chroot-guest-outer.sh"
    const val GUEST_INNER = "chroot-guest-inner.sh"
    const val KILL = "chroot-kill.sh"
    const val PID_FILE = "chroot.pid"

    private val scriptLock = Any()

    /** Shell-quote one argument. */
    fun quote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

    /** Write a script once: unchanged content is left alone so a running script is never truncated. */
    private fun writeScript(file: File, text: String) {
        synchronized(scriptLock) {
            val current = if (file.isFile) runCatching { file.readText() }.getOrNull() else null
            if (current != text) file.writeText(text)
        }
    }

    fun build(inputs: ProotCommand.Inputs, uid: Int, gid: Int, groups: List<Int>, su: String): ProotCommand {
        val layout = inputs.layout
        val record = inputs.record
        val rootfs = File(layout.root, record.base.dir).path
        val harness = File(layout.root, record.harness.dir).path
        layout.run.mkdirs()
        writeKillScript(layout)

        val inner = File(layout.run, INNER)
        val outer = File(layout.run, OUTER)

        val mounts = ArrayList<String>()
        fun bind(source: String, target: String) {
            mounts += "mount --bind " + quote(source) + " " + quote(target)
        }
        bind("/dev", "$rootfs/dev")
        bind("/proc", "$rootfs/proc")
        bind("/sys", "$rootfs/sys")
        bind("$rootfs/tmp", "$rootfs/dev/shm")
        for (fake in record.fakeProc) {
            val source = if (fake.target == "/proc/stat") {
                File(layout.run, ProotCommand.GENERATED_PROC_STAT).path
            } else {
                File(rootfs, fake.source.removePrefix("/")).path
            }
            bind(source, rootfs + "/" + fake.target.trimStart('/'))
        }
        bind(File(layout.run, ProotCommand.GENERATED_RESOLV).path, rootfs + "/" + record.resolvConf.trimStart('/'))
        bind(layout.home.path, "$rootfs/root")
        bind(layout.workspaces.path, "$rootfs/workspaces")
        bind("$harness/opt/dsh", "$rootfs/opt/dsh")
        bind("$harness/usr/local/bin/dsh", "$rootfs/usr/local/bin/dsh")

        val env = ArrayList<String>()
        env += "HOME=/root"
        env += "USER=root"
        env += "LOGNAME=root"
        env += "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin:/opt/node/bin"
        env += "LANG=C.UTF-8"
        env += "TERM=dumb"
        env += "TMPDIR=/tmp"
        if (!inputs.modulePack) env += "${ProotCommand.MODULE_PACK_ENV}=0"
        commandPermissionEnvironment(record.permissions, inputs.commandPermission)?.let { (name, value) ->
            env += "$name=$value"
        }
        inputs.extraEnvironment.forEach { (name, value) -> env += "$name=$value" }

        val workdir = "/root/work"
        val bashCommand = "umask 022; mkdir -p " + quote(workdir) + " && cd " + quote(workdir) +
            " && exec " + quote(record.entrypoint) + " web --no-open --port " + inputs.port
        val exec = ArrayList<String>()
        exec += "/system/bin/chroot"
        exec += rootfs
        exec += "/usr/bin/setpriv"
        exec += "--reuid"
        exec += uid.toString()
        exec += "--regid"
        exec += gid.toString()
        if (groups.isEmpty()) {
            exec += "--clear-groups"
        } else {
            exec += "--groups"
            exec += groups.joinToString(",")
        }
        exec += "--no-new-privs"
        exec += "--securebits"
        exec += "+noroot,+noroot_locked"
        exec += "--bounding-set"
        exec += "-all"
        exec += "--inh-caps"
        exec += "-all"
        exec += "--ambient-caps"
        exec += "-all"
        exec += "/usr/bin/env"
        exec += "-i"
        exec += env
        exec += "/bin/bash"
        exec += "-c"
        exec += bashCommand
        val innerText = buildString {
            append("#!/system/bin/sh\n")
            append("set -e\n")
            mounts.forEach { append(it).append('\n') }
            append("exec ")
            append(exec.joinToString(" ") { quote(it) })
            append('\n')
        }
        writeScript(inner, innerText)

        val outerText = buildString {
            append("#!/system/bin/sh\n")
            append("set -- \$(cut -d' ' -f1,22 /proc/\$\$/stat 2>/dev/null)\n")
            append("echo \"\$1 \$2\"\n")
            append("exec /system/bin/unshare -m /system/bin/sh ")
            append(quote(inner.path))
            append('\n')
        }
        writeScript(outer, outerText)

        val command = "/system/bin/setsid /system/bin/sh " + quote(outer.path)
        return ProotCommand(
            argv = listOf(su, "-c", command),
            environment = mapOf("PATH" to "/system/bin:/system/xbin:/sbin"),
            removeFromEnvironment = setOf("LD_PRELOAD", "PROOT_NO_SECCOMP", "NODE_OPTIONS", "PROOT_LOADER", "PROOT_TMP_DIR"),
            mode = LaunchMode.CHROOT,
            pidFile = File(layout.run, PID_FILE),
        )
    }

    /**
     * The same runtime and mounts, for one app guest command (a git clone) under chroot.
     *
     * Fixed outer/inner scripts take the guest working directory and argv as positional arguments
     * (never secrets); environment values travel only through the process environment of the root
     * shell, so a clone token written to [GuestCommand.secretEnvironment] is never in the script
     * text or on a command line. The fixed base variables su overwrites are carried under private
     * names and restored before setpriv drops to the app's UID and supplementary groups.
     */
    fun buildGuest(
        layout: RuntimeLayout,
        record: InstalledRecord,
        command: GuestCommand,
        uid: Int,
        gid: Int,
        groups: List<Int>,
        su: String,
    ): ProotCommand {
        val rootfs = File(layout.root, record.base.dir).path
        val harness = File(layout.root, record.harness.dir).path
        layout.run.mkdirs()
        val inner = File(layout.run, GUEST_INNER)
        val outer = File(layout.run, GUEST_OUTER)

        val mounts = ArrayList<String>()
        fun bind(source: String, target: String) {
            mounts += "mount --bind " + quote(source) + " " + quote(target)
        }
        bind("/dev", "$rootfs/dev")
        bind("/proc", "$rootfs/proc")
        bind("/sys", "$rootfs/sys")
        bind("$rootfs/tmp", "$rootfs/dev/shm")
        for (fake in record.fakeProc) {
            val source = if (fake.target == "/proc/stat") {
                File(layout.run, ProotCommand.GENERATED_PROC_STAT).path
            } else {
                File(rootfs, fake.source.removePrefix("/")).path
            }
            bind(source, rootfs + "/" + fake.target.trimStart('/'))
        }
        bind(File(layout.run, ProotCommand.GENERATED_RESOLV).path, rootfs + "/" + record.resolvConf.trimStart('/'))
        bind(layout.home.path, "$rootfs/root")
        bind(layout.workspaces.path, "$rootfs/workspaces")
        bind("$harness/opt/dsh", "$rootfs/opt/dsh")
        for (extra in command.extraBinds) {
            bind(extra.source.path, rootfs + extra.target)
        }

        val baseKeys = listOf("HOME", "USER", "LOGNAME", "PATH", "LANG", "TERM", "TMPDIR")
        fun stashKey(name: String) = "DSHM_CHROOT_ENV_$name"

        val exec = ArrayList<String>()
        exec += "/system/bin/chroot"
        exec += rootfs
        exec += "/usr/bin/setpriv"
        exec += "--reuid"
        exec += uid.toString()
        exec += "--regid"
        exec += gid.toString()
        if (groups.isEmpty()) {
            exec += "--clear-groups"
        } else {
            exec += "--groups"
            exec += groups.joinToString(",")
        }
        exec += "--no-new-privs"
        exec += "--securebits"
        exec += "+noroot,+noroot_locked"
        exec += "--bounding-set"
        exec += "-all"
        exec += "--inh-caps"
        exec += "-all"
        exec += "--ambient-caps"
        exec += "-all"
        exec += "/bin/sh"
        exec += "-c"
        exec += "umask 022; cd \"\$1\" || exit 1; shift; exec \"\$@\""
        exec += "sh"

        val innerText = buildString {
            append("#!/system/bin/sh\n")
            append("set -e\n")
            append("wd=\"\$1\"\n")
            append("shift\n")
            mounts.forEach { append(it).append('\n') }
            append("unset _ SHELL PWD OLDPWD\n")
            for (name in baseKeys) {
                append("export ").append(name).append("=\"\$").append(stashKey(name)).append("\"\n")
            }
            for (name in baseKeys) {
                append("unset ").append(stashKey(name)).append('\n')
            }
            append("exec ")
            append(exec.joinToString(" ") { quote(it) })
            append(" \"\$wd\" \"\$@\"\n")
        }
        writeScript(inner, innerText)

        val outerText = buildString {
            append("#!/system/bin/sh\n")
            append("stat=\"\$(cut -d' ' -f1,22 /proc/\$\$/stat 2>/dev/null)\"\n")
            append("echo \"\$stat\"\n")
            append("exec /system/bin/unshare -m /system/bin/sh ")
            append(quote(inner.path))
            append(" \"\$@\"\n")
        }
        writeScript(outer, outerText)

        val args = listOf(command.workingDirectory) + command.argv
        val shellCommand = "/system/bin/setsid /system/bin/sh " + quote(outer.path) + " " +
            args.joinToString(" ") { quote(it) }

        val baseEnv = linkedMapOf(
            "HOME" to "/root",
            "USER" to "root",
            "LOGNAME" to "root",
            "PATH" to "/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin:/opt/node/bin",
            "LANG" to "C.UTF-8",
            "TERM" to "dumb",
            "TMPDIR" to "/tmp",
        )
        baseEnv.putAll(command.environment)
        baseEnv.putAll(command.secretEnvironment)
        val environment = LinkedHashMap(baseEnv)
        for (name in baseKeys) environment[stashKey(name)] = baseEnv[name] ?: ""
        // The root shell needs Android's own mount/cut; the guest PATH is restored from the stash.
        environment["PATH"] = "/system/bin:/system/xbin:/sbin"
        return ProotCommand(
            argv = listOf(su, "-c", shellCommand),
            environment = environment,
            removeFromEnvironment = setOf("PROOT_NO_SECCOMP", "LD_PRELOAD"),
            mode = LaunchMode.CHROOT,
        )
    }

    fun writeKillScript(layout: RuntimeLayout) {
        layout.run.mkdirs()
        val text = listOf(
            "#!/system/bin/sh",
            "pid=\"\$1\"; start=\"\$2\"; sig=\"\$3\"",
            "actual=\"\$(cut -d' ' -f22 \"/proc/\$pid/stat\" 2>/dev/null)\"",
            "if [ -n \"\$actual\" ] && [ \"\$actual\" != \"\$start\" ]; then exit 0; fi",
            "if [ -z \"\$actual\" ] && [ \"\$sig\" != \"KILL\" ]; then exit 0; fi",
            "kill -\"\$sig\" \"-\$pid\" 2>/dev/null",
            "exit 0",
        ).joinToString("\n")
        writeScript(File(layout.run, KILL), text + "\n")
    }

    /**
     * Anchored /proc command-line patterns for the desktop components [RootShell.killDesktop]
     * stops as a fallback. Matching from the start of argv0 (with the guest command paths from
     * [DesktopManager]'s start-desktop.sh) keeps a shell, editor or git command that merely
     * mentions "openbox" or "qterminal" in its arguments from being killed; these all run as the
     * same app UID inside the chroot.
     */
    internal val desktopKillPatterns: List<String> = listOf(
        "^(/bin/sh )?/root/\\.dshm/start-desktop\\.sh( |\$)",
        "^(/usr/bin/)?Xtigervnc :1( |\$)",
        "^(/usr/bin/)?lxqt-session( |\$)",
        "^(/bin/sh )?(/usr/bin/)?startlxqt( |\$)",
        "^(/usr/bin/)?lxqt-panel( |\$)",
        "^(/usr/bin/)?lxqt-globalkeysd( |\$)",
        "^(/usr/bin/)?lxqt-notificationd( |\$)",
        "^(/usr/bin/)?lxqt-runner( |\$)",
        "^(/usr/bin/)?lxqt-policykit-agent( |\$)",
        "^(/usr/bin/)?openbox( |\$)",
        "^(/usr/bin/)?pcmanfm-qt( |\$)",
        "^(/usr/bin/)?qterminal( |\$)",
        "^(/usr/bin/)?dbus-launch --exit-with-session /usr/bin/startlxqt( |\$)",
        "^(/usr/bin/)?dbus-daemon --syslog --fork( |\$)",
    )

    /** The fallback desktop cleanup script; [RootShell.killDesktop] runs it with the app UID. */
    internal fun desktopCleanupScript(): String {
        val patterns = desktopKillPatterns.joinToString(" ") { quote(it) }
        return listOf(
            "#!/system/bin/sh",
            "uid=\"\$1\"",
            "for pat in $patterns; do",
            "  pkill -KILL -u \"\$uid\" -f \"\$pat\" 2>/dev/null || true",
            "done",
            "exit 0",
        ).joinToString("\n") + "\n"
    }

    /** What the app needs to drive a root shell for chroot mode. */
    object RootShell {
        private val CANDIDATES = listOf(
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/debug_ramdisk/su",
        )

        @Volatile
        private var granted = false

        fun isGranted(): Boolean = granted

        fun findSu(): String? = CANDIDATES.firstOrNull { File(it).canExecute() }

        /**
         * Ask the root manager for this app once (it may show its grant prompt) and check that
         * the returned UID is 0. Blocking; call off the main thread.
         */
        fun available(timeoutMs: Long = 20_000): Boolean {
            if (granted) return true
            val su = findSu() ?: return false
            val ok = runCatching {
                val process = ProcessBuilder(su, "-c", "/system/bin/id -u")
                    .redirectErrorStream(true)
                    .apply { environment().remove("LD_PRELOAD") }
                    .start()
                runCatching { process.outputStream.close() }
                val finished = process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
                if (!finished) {
                    runCatching { process.destroy() }
                    return@runCatching false
                }
                val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
                process.exitValue() == 0 && output == "0"
            }.getOrDefault(false)
            if (ok) granted = true
            return ok
        }

        /**
         * Send [signal] to the process group led by [pid] if it is still the process recorded in
         * the pid file (its /proc start time still matches [startTime] while it exists). Blocking.
         */
        fun killGroup(layout: RuntimeLayout, pid: Int, startTime: Long, signal: Int) {
            if (pid <= 1) return
            val su = findSu() ?: return
            ChrootCommand.writeKillScript(layout)
            val name = when (signal) {
                ProcessTable.SIGTERM -> "TERM"
                ProcessTable.SIGKILL -> "KILL"
                ProcessTable.SIGQUIT -> "QUIT"
                else -> signal.toString()
            }
            val script = File(layout.run, KILL).path
            val command = "/system/bin/sh " + ChrootCommand.quote(script) + " $pid $startTime $name"
            runCatching {
                val process = ProcessBuilder(su, "-c", command)
                    .redirectErrorStream(true)
                    .apply { environment().remove("LD_PRELOAD") }
                    .start()
                runCatching { process.outputStream.close() }
                if (!process.waitFor(10, TimeUnit.SECONDS)) runCatching { process.destroy() }
                runCatching { process.inputStream.close() }
            }
        }

        /**
         * Kill any desktop/VNC/X/LXQt processes left in this app's UID, e.g. a chroot desktop
         * that survived an app update or a failed stop. The harness itself is not matched.
         */
        fun killDesktop(layout: RuntimeLayout, uid: Int) {
            val su = findSu() ?: return
            layout.run.mkdirs()
            val script = File(layout.run, "desktop-cleanup.sh")
            val text = desktopCleanupScript()
            if (!script.isFile || runCatching { script.readText() }.getOrNull() != text) script.writeText(text)
            val command = "/system/bin/sh " + quote(script.path) + " " + uid
            runCatching {
                val process = ProcessBuilder(su, "-c", command)
                    .redirectErrorStream(true)
                    .apply { environment().remove("LD_PRELOAD") }
                    .start()
                runCatching { process.outputStream.close() }
                if (!process.waitFor(5, TimeUnit.SECONDS)) runCatching { process.destroy() }
                runCatching { process.inputStream.close() }
            }
        }
    }
}
