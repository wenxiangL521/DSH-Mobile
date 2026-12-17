package com.labteto.dshmobile.runtime

import java.io.File

/**
 * Persistent record of a chroot desktop session leader (`<pid> <starttime>`), so an app crash or
 * update does not lose track of Xtigervnc/LXQt. The start time guards against pid reuse before
 * [ChrootCommand.RootShell.killGroup].
 */
internal object DesktopPidFile {
    const val NAME = "desktop.pid"

    fun file(layout: RuntimeLayout): File = File(layout.run, NAME)

    fun write(layout: RuntimeLayout, pid: Int, startTime: Long) {
        if (pid <= 1 || startTime <= 0) return
        layout.run.mkdirs()
        val target = file(layout)
        val tmp = File(layout.run, NAME + ".tmp")
        tmp.writeText(pid.toString() + " " + startTime + "\n")
        if (!tmp.renameTo(target)) {
            target.writeText(tmp.readText())
            tmp.delete()
        }
    }

    fun read(layout: RuntimeLayout): Pair<Int, Long>? {
        val source = file(layout)
        if (!source.isFile) return null
        val parts = runCatching { source.readText().trim().split(Regex("\\s+")) }.getOrNull() ?: return null
        if (parts.size != 2) return null
        val pid = parts[0].toIntOrNull() ?: return null
        val start = parts[1].toLongOrNull() ?: return null
        if (pid <= 1 || start <= 0) return null
        return pid to start
    }

    /** Remove the record; when [pid]/[startTime] are given, only if they still match. */
    fun clear(layout: RuntimeLayout, pid: Int? = null, startTime: Long? = null) {
        val target = file(layout)
        if (!target.isFile) return
        if (pid != null && startTime != null) {
            val current = read(layout)
            if (current != null && (current.first != pid || current.second != startTime)) return
        }
        target.delete()
    }
}
