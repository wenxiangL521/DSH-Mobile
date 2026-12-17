package com.labteto.dshmobile.runtime

import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream

/** A layer archive broke one of the unpacking rules; nothing it wrote can be trusted. */
class ArchiveException(message: String) : IOException(message)

/**
 * A streaming reader for the GNU tar files the runtime layers are built as.
 *
 * It enforces the runtime repository's unpacking rules rather than trusting that the build did:
 *
 * - Only regular files, directories and symbolic links. A hard link, a device node, a FIFO or a
 *   pax header is refused: the build flattens hard links and produces none of the rest.
 * - Names are relative. An absolute name, a `..` component, or a name whose parent is a symlink is
 *   refused, so nothing can be written outside [extract]'s target, not even through a link an
 *   earlier entry created. Parents are created with `mkdir`, never by following anything.
 * - Symlinks are created exactly as stored. Their targets are guest paths and are not resolved.
 * - File modes are applied (setuid and setgid dropped; they mean nothing here). Directory modes
 *   are applied last, deepest first, because some directories are read-only.
 * - An entry name may not repeat.
 *
 * The caller decompresses (zstd for real layers) and passes the tar stream.
 */
class TarExtractor(private val fs: FsOps) {

    data class Stats(val entries: Int, val files: Int, val directories: Int, val symlinks: Int, val bytes: Long)

    /**
     * Unpack [input] into [target], which must exist and be empty.
     *
     * [onProgress] gets entries and bytes written so far, every few hundred entries and at the end.
     * [checkCancelled] is called between entries and may throw to abandon the unpack.
     */
    fun extract(
        input: InputStream,
        target: File,
        onProgress: (entries: Int, bytes: Long) -> Unit = { _, _ -> },
        checkCancelled: () -> Unit = {},
    ): Stats = unpack(input, target, onProgress, checkCancelled, null)

    /**
     * Merge an overlay archive into the existing tree at [target].
     *
     * Unlike [extract], [target] may already contain files: regular files and symlinks are
     * replaced (the old leaf is unlinked first, never followed) and directories are merged. Only
     * paths covered by [owns] may be written; [excludes] are paths the layer promises not to
     * touch. An empty [owns] list is refused: an overlay must declare its scope.
     *
     * The archive is parsed into a sibling staging directory with all the [extract] rules, then
     * every staged path is checked against [owns], [excludes] and [OVERLAY_RESERVED_PATHS] before
     * anything in [target] changes. Directory entries outside [owns] are accepted only when they
     * are ancestors of an owned path, and their mode is never taken from the archive. Read-only
     * target directories on the way are made owner-writable for the merge and their modes are
     * restored (or the archive's mode applied when the directory itself is owned) at the end.
     */
    fun extractOverlay(
        input: InputStream,
        target: File,
        owns: List<String>,
        excludes: List<String> = emptyList(),
        onProgress: (entries: Int, bytes: Long) -> Unit = { _, _ -> },
        checkCancelled: () -> Unit = {},
    ): Stats {
        if (fs.lstat(target) != FileKind.DIRECTORY) throw IOException("$target is not a directory")
        if (owns.isEmpty()) throw ArchiveException("an overlay needs a non-empty owns list")
        for (path in owns + excludes) {
            if (!isGuestTreePath(path)) throw ArchiveException("invalid overlay path '$path'")
        }
        val scope = OverlayScope(owns, excludes)
        val parent = target.absoluteFile.parentFile ?: throw IOException("$target has no parent directory")
        val staging = createStaging(parent)
        try {
            val dirModes = HashMap<String, Int>()
            val fileModes = HashMap<String, Int>()
            val stats = unpack(
                input = input,
                target = staging,
                onProgress = onProgress,
                checkCancelled = checkCancelled,
                record = { rel, kind, mode ->
                    when (kind) {
                        FileKind.FILE -> fileModes[rel] = mode
                        FileKind.DIRECTORY -> dirModes[rel] = mode
                        else -> Unit
                    }
                },
            )
            // The staging tree is private scratch space: make its directories traversable even if
            // the archive gave them mode 000. Their desired modes stay in [dirModes].
            for (rel in dirModes.keys.sortedBy { it.count { c -> c == '/' } }) {
                runCatching { fs.chmod(resolve(staging, rel.split('/')), 0b111_000_000) }
            }
            mergeOverlay(staging, target, scope, dirModes, fileModes, checkCancelled)
            return stats
        } finally {
            FsTree.delete(fs, staging)
        }
    }

    private fun unpack(
        input: InputStream,
        target: File,
        onProgress: (entries: Int, bytes: Long) -> Unit,
        checkCancelled: () -> Unit,
        record: ((rel: String, kind: FileKind, mode: Int) -> Unit)?,
    ): Stats {
        if (fs.lstat(target) != FileKind.DIRECTORY) throw IOException("$target is not a directory")
        val header = ByteArray(BLOCK)
        val buffer = ByteArray(BUFFER)
        val knownDirs = HashSet<String>()
        val dirModes = ArrayList<Pair<File, Int>>()
        val longs = LongNames()
        var entries = 0
        var files = 0
        var dirs = 0
        var links = 0
        var bytes = 0L

        while (true) {
            val entry = nextEntry(input, header, longs, checkCancelled) ?: break
            when (entry.type) {
                '0', '\u0000', '7' -> {
                    if (entry.parts.isEmpty()) throw ArchiveException("a file entry with no name")
                    val file = prepareLeaf(target, entry.parts, knownDirs)
                    if (fs.lstat(file) != FileKind.NONE) throw ArchiveException("'${entry.name}' appears twice")
                    FileOutputStream(file).use { out -> copyExactly(input, out, entry.size, buffer) }
                    skipPadding(input, entry.size)
                    val fileMode = entry.mode and 0b111_111_111
                    fs.chmod(file, fileMode)
                    record?.invoke(entry.parts.joinToString("/"), FileKind.FILE, fileMode)
                    files++
                    bytes += entry.size
                }
                '5' -> {
                    skipData(input, entry.size)
                    if (entry.parts.isEmpty()) {
                        // The archive's own root: the target directory, whose mode stays ours.
                    } else {
                        val dir = prepareLeaf(target, entry.parts, knownDirs)
                        when (fs.lstat(dir)) {
                            FileKind.NONE -> if (!dir.mkdir()) throw IOException("mkdir $dir failed")
                            FileKind.DIRECTORY -> Unit
                            else -> throw ArchiveException("'${entry.name}' is a directory and something else")
                        }
                        knownDirs += entry.parts.joinToString("/")
                        // Sticky stays (the guest's /tmp is 1777); setuid and setgid go.
                        val dirMode = entry.mode and 0b1_111_111_111
                        dirModes += dir to dirMode
                        record?.invoke(entry.parts.joinToString("/"), FileKind.DIRECTORY, dirMode)
                        dirs++
                    }
                }
                '2' -> {
                    skipData(input, entry.size)
                    if (entry.parts.isEmpty()) throw ArchiveException("a symlink entry with no name")
                    if (entry.linkName.isEmpty() || '\u0000' in entry.linkName) throw ArchiveException("'${entry.name}' has an empty link target")
                    val link = prepareLeaf(target, entry.parts, knownDirs)
                    if (fs.lstat(link) != FileKind.NONE) throw ArchiveException("'${entry.name}' appears twice")
                    fs.symlink(entry.linkName, link)
                    record?.invoke(entry.parts.joinToString("/"), FileKind.SYMLINK, 0)
                    links++
                }
            }
            entries++
            if (entries % PROGRESS_EVERY == 0) onProgress(entries, bytes)
        }
        // Deepest first, so making a parent read-only never blocks setting a child.
        dirModes.sortedByDescending { (dir, _) -> dir.path.count { it == File.separatorChar } }
            .forEach { (dir, mode) -> fs.chmod(dir, mode) }
        onProgress(entries, bytes)
        return Stats(entries, files, dirs, links, bytes)
    }

    private class LongNames(var name: String? = null, var link: String? = null)

    private data class RawEntry(
        val name: String,
        val type: Char,
        val mode: Int,
        val size: Long,
        val linkName: String,
        val parts: List<String>,
    )

    private data class StagedEntry(val rel: String, val parts: List<String>, val file: File, val kind: FileKind)

    private class OverlayScope(private val owns: List<String>, private val excludes: List<String>) {
        fun isReserved(guest: String): Boolean = TarExtractor.OVERLAY_RESERVED_PATHS.any { guestPathCovers(it, guest) }
        fun isExcluded(guest: String): Boolean = excludes.any { guestPathCovers(it, guest) }
        fun isOwned(guest: String): Boolean = owns.any { guestPathCovers(it, guest) }
        fun isAncestorOfOwned(guest: String): Boolean = owns.any { it != guest && guestPathCovers(guest, it) }
        fun allowsDirectory(guest: String): Boolean = isOwned(guest) || isAncestorOfOwned(guest)
    }

    private fun nextEntry(input: InputStream, header: ByteArray, longs: LongNames, checkCancelled: () -> Unit): RawEntry? {
        while (true) {
            checkCancelled()
            if (!readBlock(input, header)) {
                if (longs.name != null || longs.link != null) throw ArchiveException("archive ends inside a long-name entry")
                return null
            }
            if (header.all { it == 0.toByte() }) {
                if (longs.name != null || longs.link != null) throw ArchiveException("archive ends inside a long-name entry")
                return null
            }
            verifyChecksum(header)
            val type = header[156].toInt().toChar()
            val size = parseSize(header)
            when (type) {
                'L' -> {
                    longs.name = readLongText(input, size)
                    continue
                }
                'K' -> {
                    longs.link = readLongText(input, size)
                    continue
                }
            }
            val name = longs.name ?: headerName(header)
            val linkName = longs.link ?: cString(header, 157, 100)
            longs.name = null
            longs.link = null
            val mode = parseOctal(header, 100, 8).toInt()
            val parts = components(name)
            when (type) {
                '0', '\u0000', '7', '5', '2' -> Unit
                '1' -> throw ArchiveException("'$name' is a hard link; layers flatten them")
                'x', 'g' -> throw ArchiveException("pax headers are not part of the layer format")
                else -> throw ArchiveException("'$name' has unsupported entry type '$type'")
            }
            return RawEntry(name, type, mode, size, linkName, parts)
        }
    }

    private fun createStaging(parent: File): File {
        for (attempt in 0 until 32) {
            val candidate = File(parent, RuntimeLayout.STAGING_PREFIX + "overlay-" + System.nanoTime() + "-" + attempt)
            if (fs.lstat(candidate) == FileKind.NONE && candidate.mkdir()) return candidate
        }
        throw IOException("could not create an overlay staging directory in $parent")
    }

    private fun resolve(root: File, parts: List<String>): File {
        var file = root
        for (part in parts) file = File(file, part)
        return file
    }

    private fun collectStaged(dir: File, prefix: List<String>, out: MutableList<StagedEntry>) {
        val names = dir.list()?.sorted() ?: throw IOException("cannot list staged directory $dir")
        for (name in names) {
            val parts = prefix + name
            val file = File(dir, name)
            when (val kind = fs.lstat(file)) {
                FileKind.DIRECTORY -> {
                    out += StagedEntry(parts.joinToString("/"), parts, file, kind)
                    collectStaged(file, parts, out)
                }
                FileKind.FILE, FileKind.SYMLINK -> out += StagedEntry(parts.joinToString("/"), parts, file, kind)
                FileKind.NONE -> throw ArchiveException("staged entry '$name' disappeared")
                else -> throw ArchiveException("staged entry '$name' has an unsupported file kind")
            }
        }
    }

    private fun mergeOverlay(
        staging: File,
        target: File,
        scope: OverlayScope,
        dirModes: Map<String, Int>,
        fileModes: Map<String, Int>,
        checkCancelled: () -> Unit,
    ) {
        val entries = ArrayList<StagedEntry>()
        collectStaged(staging, emptyList(), entries)
        for (entry in entries) {
            val guest = "/" + entry.rel
            if (scope.isReserved(guest)) throw ArchiveException("'$guest' is a reserved path")
            if (scope.isExcluded(guest)) throw ArchiveException("'$guest' is excluded by the feature")
            when (entry.kind) {
                FileKind.DIRECTORY -> if (!scope.allowsDirectory(guest)) {
                    throw ArchiveException("'$guest' is outside the feature's owns")
                }
                FileKind.FILE, FileKind.SYMLINK -> if (!scope.isOwned(guest)) {
                    throw ArchiveException("'$guest' is outside the feature's owns")
                }
                else -> throw ArchiveException("'$guest' has an unsupported file kind")
            }
        }

        val tempModes = LinkedHashMap<File, Int>()
        var merged = false
        try {
            val dirs = entries.filter { it.kind == FileKind.DIRECTORY }.sortedBy { it.parts.size }
            for (entry in dirs) {
                checkCancelled()
                val guest = "/" + entry.rel
                val dir = resolve(target, entry.parts)
                when (fs.lstat(dir)) {
                    FileKind.NONE -> {
                        makeParentsWritable(target, entry.parts, tempModes)
                        if (!dir.mkdir()) throw IOException("mkdir $dir failed (target directory may be read-only)")
                    }
                    FileKind.DIRECTORY -> Unit
                    FileKind.SYMLINK -> throw ArchiveException("'$guest' is a symlink and cannot be merged as a directory")
                    else -> throw ArchiveException("'$guest' is not a directory and cannot be replaced by one")
                }
            }

            val files = entries.filter { it.kind != FileKind.DIRECTORY }.sortedBy { it.rel }
            for (entry in files) {
                checkCancelled()
                val guest = "/" + entry.rel
                val dest = resolve(target, entry.parts)
                makeParentsWritable(target, entry.parts, tempModes)
                when (fs.lstat(dest)) {
                    FileKind.NONE -> Unit
                    FileKind.FILE, FileKind.SYMLINK -> {
                        if (!dest.delete() && fs.lstat(dest) != FileKind.NONE) {
                            throw IOException("could not replace $guest (target directory may be read-only)")
                        }
                    }
                    FileKind.DIRECTORY -> throw ArchiveException("'$guest' is a directory and cannot be replaced by a file")
                    else -> throw ArchiveException("'$guest' is not a regular file or symlink and cannot be replaced")
                }
                when (entry.kind) {
                    FileKind.FILE -> {
                        if (!entry.file.renameTo(dest)) {
                            runCatching { fs.chmod(entry.file, (fileModes[entry.rel] ?: 0) or 0b100_000_000) }
                            copyStagedFile(entry.file, dest)
                        }
                        val mode = fileModes[entry.rel] ?: fs.mode(dest) ?: 0b110_100_100
                        fs.chmod(dest, mode and 0b111_111_111)
                    }
                    FileKind.SYMLINK -> {
                        val link = fs.readlink(entry.file) ?: throw ArchiveException("could not read staged symlink '$guest'")
                        fs.symlink(link, dest)
                    }
                    else -> throw ArchiveException("'$guest' has an unsupported file kind")
                }
            }
            merged = true
        } finally {
            val restore = tempModes.entries.sortedByDescending { (dir, _) -> dir.path.count { it == File.separatorChar } }
            for ((dir, mode) in restore) {
                if (fs.lstat(dir) != FileKind.DIRECTORY) continue
                if (merged) {
                    fs.chmod(dir, mode)
                } else {
                    runCatching { fs.chmod(dir, mode) }
                }
            }
        }

        val finalModes = LinkedHashMap<File, Int>()
        for ((rel, mode) in dirModes) {
            val guest = "/$rel"
            if (!scope.isOwned(guest)) continue
            finalModes[resolve(target, rel.split('/'))] = mode
        }
        finalModes.entries.sortedByDescending { (dir, _) -> dir.path.count { it == File.separatorChar } }
            .forEach { (dir, mode) -> if (fs.lstat(dir) == FileKind.DIRECTORY) fs.chmod(dir, mode) }
    }

    private fun makeParentsWritable(target: File, parts: List<String>, tempModes: MutableMap<File, Int>) {
        makeWritable(target, tempModes)
        var dir = target
        for (i in 0 until parts.size - 1) {
            dir = File(dir, parts[i])
            if (fs.lstat(dir) == FileKind.DIRECTORY) makeWritable(dir, tempModes)
        }
    }

    private fun makeWritable(dir: File, tempModes: MutableMap<File, Int>) {
        if (tempModes.containsKey(dir)) return
        if (fs.lstat(dir) != FileKind.DIRECTORY) return
        val mode = fs.mode(dir) ?: return
        if ((mode and 0b011_000_000) == 0b011_000_000) return
        fs.chmod(dir, mode or 0b111_000_000)
        tempModes[dir] = mode
    }

    private fun copyStagedFile(source: File, dest: File) {
        val buffer = ByteArray(BUFFER)
        FileInputStream(source).use { input ->
            FileOutputStream(dest).use { output ->
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    output.write(buffer, 0, n)
                }
            }
        }
    }

    /**
     * The file for [parts] under [target], with every parent created and checked.
     *
     * Each parent must be a real directory: a symlink there is refused even if it points somewhere
     * harmless, since following it is exactly what a crafted archive would rely on.
     */
    private fun prepareLeaf(target: File, parts: List<String>, knownDirs: MutableSet<String>): File {
        var dir = target
        val path = StringBuilder()
        for (i in 0 until parts.size - 1) {
            if (path.isNotEmpty()) path.append('/')
            path.append(parts[i])
            dir = File(dir, parts[i])
            val key = path.toString()
            if (key in knownDirs) continue
            when (fs.lstat(dir)) {
                FileKind.NONE -> if (!dir.mkdir()) throw IOException("mkdir $dir failed")
                FileKind.DIRECTORY -> Unit
                FileKind.SYMLINK -> throw ArchiveException("'${parts.joinToString("/")}' goes through the symlink '$key'")
                else -> throw ArchiveException("'$key' is not a directory")
            }
            knownDirs += key
        }
        return File(dir, parts.last())
    }

    private fun headerName(header: ByteArray): String {
        val name = cString(header, 0, 100)
        val magic = String(header, 257, 6, Charsets.ISO_8859_1)
        // POSIX ustar splits long names into prefix + name; GNU tar uses that space for other
        // fields and writes an 'L' entry instead, so the prefix is read only for "ustar\0".
        if (magic == "ustar\u0000") {
            val prefix = cString(header, 345, 155)
            if (prefix.isNotEmpty()) return "$prefix/$name"
        }
        return name
    }

    private fun readLongText(input: InputStream, size: Long): String {
        if (size <= 0 || size > MAX_LONG_NAME) throw ArchiveException("long-name entry of $size bytes")
        val data = ByteArray(size.toInt())
        readFully(input, data, 0, data.size)
        skipPadding(input, size)
        val end = data.indexOf(0).let { if (it < 0) data.size else it }
        return String(data, 0, end, Charsets.UTF_8)
    }

    private fun copyExactly(input: InputStream, out: FileOutputStream, size: Long, buffer: ByteArray) {
        var left = size
        while (left > 0) {
            val n = input.read(buffer, 0, minOf(buffer.size.toLong(), left).toInt())
            if (n < 0) throw EOFException("archive ends inside a file")
            out.write(buffer, 0, n)
            left -= n
        }
    }

    private fun skipData(input: InputStream, size: Long) {
        if (size == 0L) return
        skipExactly(input, size)
        skipPadding(input, size)
    }

    private fun skipPadding(input: InputStream, size: Long) {
        val pad = (BLOCK - (size % BLOCK)) % BLOCK
        if (pad > 0) skipExactly(input, pad)
    }

    private fun skipExactly(input: InputStream, count: Long) {
        var left = count
        val scratch = ByteArray(minOf(count, BUFFER.toLong()).toInt())
        while (left > 0) {
            val n = input.read(scratch, 0, minOf(scratch.size.toLong(), left).toInt())
            if (n < 0) throw EOFException("archive ends early")
            left -= n
        }
    }

    companion object {
        private const val BLOCK = 512
        private const val BUFFER = 64 * 1024
        private const val PROGRESS_EVERY = 256
        private const val MAX_LONG_NAME = 64 * 1024L

        /** Guest paths an overlay may never write: harness, node, runtime state, binds and devices. */
        internal val OVERLAY_RESERVED_PATHS = listOf(
            "/opt/dsh",
            "/opt/node",
            "/opt/dsh-runtime",
            "/usr/local/bin/dsh",
            "/root",
            "/workspaces",
            "/proc",
            "/sys",
            "/dev",
            "/etc/hosts",
            "/etc/resolv.conf",
        )

        /** Split a stored name into checked components; empty for the archive root (`./`). */
        internal fun components(name: String): List<String> {
            if (name.isEmpty()) throw ArchiveException("an entry with an empty name")
            if (name.startsWith("/")) throw ArchiveException("'$name' is an absolute path")
            if ('\u0000' in name) throw ArchiveException("'$name' contains a NUL")
            val parts = name.split('/').filter { it.isNotEmpty() && it != "." }
            if (parts.any { it == ".." }) throw ArchiveException("'$name' climbs out with ..")
            return parts
        }

        /** Read one 512-byte block; false at a clean end of stream before it. */
        private fun readBlock(input: InputStream, block: ByteArray): Boolean {
            var read = 0
            while (read < block.size) {
                val n = input.read(block, read, block.size - read)
                if (n < 0) {
                    if (read == 0) return false
                    throw EOFException("archive ends inside a header")
                }
                read += n
            }
            return true
        }

        private fun readFully(input: InputStream, data: ByteArray, offset: Int, length: Int) {
            var read = 0
            while (read < length) {
                val n = input.read(data, offset + read, length - read)
                if (n < 0) throw EOFException("archive ends early")
                read += n
            }
        }

        private fun verifyChecksum(header: ByteArray) {
            val stored = parseOctal(header, 148, 8)
            var unsigned = 0L
            var signed = 0L
            for (i in header.indices) {
                val b = if (i in 148 until 156) 0x20.toByte() else header[i]
                unsigned += b.toInt() and 0xff
                signed += b.toInt()
            }
            if (stored != unsigned && stored != signed) throw ArchiveException("bad header checksum")
        }

        /** Octal or, with the top bit set (GNU), big-endian base-256. */
        private fun parseSize(header: ByteArray): Long {
            if (header[124].toInt() and 0x80 != 0) {
                var value = 0L
                for (i in 125 until 136) value = (value shl 8) or (header[i].toLong() and 0xff)
                if (value < 0) throw ArchiveException("negative entry size")
                return value
            }
            return parseOctal(header, 124, 12)
        }

        private fun parseOctal(header: ByteArray, offset: Int, length: Int): Long {
            var value = 0L
            var i = offset
            val end = offset + length
            while (i < end && (header[i] == ' '.code.toByte() || header[i] == 0.toByte())) i++
            while (i < end) {
                val c = header[i].toInt()
                if (c == 0 || c == ' '.code) break
                if (c < '0'.code || c > '7'.code) throw ArchiveException("bad octal field")
                value = (value shl 3) or (c - '0'.code).toLong()
                i++
            }
            return value
        }

        private fun cString(header: ByteArray, offset: Int, length: Int): String {
            var end = offset
            while (end < offset + length && header[end] != 0.toByte()) end++
            return String(header, offset, end - offset, Charsets.UTF_8)
        }
    }
}
