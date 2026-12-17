package com.labteto.dshmobile.runtime

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest

/**
 * Where the runtime lives on disk.
 *
 * Everything persistent is under [root] (the app's `noBackupFilesDir/runtime`), so none of it is
 * ever part of a backup: 1 GB of Debian has no business in a cloud backup, and the harness's
 * state may hold API keys. Downloads and proot's scratch space are in the cache directory.
 *
 * ```
 * runtime/
 *   installed.json          the commit record; a layer directory it does not name is garbage
 *   base-<id>/              the base layer, unpacked (the guest's /)
 *   base-<id>-f<feature>/   minimal base with selected feature overlays applied, unpacked
 *   harness-<id>/           the harness layer, unpacked (opt/dsh, usr/local/bin/dsh)
 *   home/                   bound over the guest's /root: the harness's own state
 *   workspaces/             bound at /workspaces
 *   run/                    files written before each start (resolv.conf, proc-stat), pid record
 *   logs/                   harness output, size-capped, token redacted
 *   archives/<sha256>       verified base/feature archives, reused across installs, oldest evicted past the cap
 *   .staging-*              an unpack in progress; deleted on sight
 * ```
 *
 * The layers are kept in separate directories and the harness is bound into the base at start,
 * rather than unpacked over it, so that an update (harness, base or both) can sit next to the
 * layers it replaces until it has proved it starts, and user data never sits inside a directory an
 * update replaces.
 */
class RuntimeLayout(val root: File, val cache: File) {
    val installedFile = File(root, "installed.json")
    val home = File(root, "home")
    val workspaces = File(root, "workspaces")
    val run = File(root, "run")
    val logs = File(root, "logs")
    /** Persistent cache of verified base/feature archives, keyed by content SHA-256. */
    val archives = File(root, "archives")
    val downloads = File(cache, "downloads")
    val prootTmp = File(cache, "proot-tmp")

    /** The cached archive file for content [sha256]. */
    fun archive(sha256: String) = File(archives, safeName(sha256))

    /** The temporary file used while writing [archive] atomically. */
    fun archiveTemp(sha256: String) = File(archives, safeName(sha256) + ARCHIVE_TEMP_SUFFIX)

    /** Bytes in regular content-addressed archive cache files; temp files and other entries are ignored. */
    fun cachedArchiveBytes(): Long = archives.listFiles().orEmpty()
        .filter { it.isFile && isArchiveName(it.name) }
        .sumOf { it.length() }

    /**
     * A layer's directory: its id and the start of its archive hash, so two archives released
     * under one id (it has happened) never share a directory, and an update can sit next to
     * the layer it replaces.
     */
    fun baseDir(id: String, sha256: String) = File(root, "base-" + safeName(id) + "-" + sha256.take(12))
    /** A composed rootfs directory: minimal base plus selected features, distinguished by fingerprint. */
    fun featureBaseDir(id: String, sha256: String, featureFingerprint: String) =
        File(root, "base-" + safeName(id) + "-" + sha256.take(12) + "-f" + safeName(featureFingerprint.take(24)))
    fun harnessDir(id: String, sha256: String) = File(root, "harness-" + safeName(id) + "-" + sha256.take(12))
    fun staging(name: String) = File(root, STAGING_PREFIX + safeName(name))

    /** Directories under [root] that hold no user data and that [record] does not name. */
    fun orphans(record: InstalledRecord?): List<File> {
        val keep = buildSet {
            add(installedFile.name)
            add(home.name)
            add(workspaces.name)
            add(run.name)
            add(logs.name)
            if (record != null) record.layerDirs().forEach { add(File(it).name) }
        }
        return root.listFiles().orEmpty().filter { it.name !in keep && (it.name.startsWith("base-") || it.name.startsWith("harness-") || it.name.startsWith(STAGING_PREFIX) || it.name.startsWith("installed.json.")) }
    }

    companion object {
        const val STAGING_PREFIX = ".staging-"
        const val ARCHIVE_TEMP_SUFFIX = ".tmp"

        /**
         * Default cap for the persistent archive cache: 1.5 GiB, several minimal base + desktop
         * feature archives, while keeping long-term cache growth bounded. Override through
         * [RuntimeInstaller]'s `archiveCacheLimitBytes` (tests inject a tiny cap).
         */
        const val DEFAULT_ARCHIVE_CACHE_BYTES: Long = 1536L * 1024 * 1024
        private const val ARCHIVE_HASH_HEX_LENGTH = 64

        /** Whether [name] is a content-addressed cache entry (64 lowercase sha256 hex digits). */
        fun isArchiveName(name: String): Boolean =
            name.length == ARCHIVE_HASH_HEX_LENGTH && name.all { it in '0'..'9' || it in 'a'..'f' }

        fun safeName(id: String): String = id.map { if (it.isLetterOrDigit() || it == '.' || it == '-' || it == '_') it else '_' }.joinToString("").take(120)

        /** Short stable fingerprint of the selected feature layers (ids, hashes and overlay scope). */
        fun featureFingerprint(features: List<RuntimeManifest.Feature>): String {
            val digest = MessageDigest.getInstance("SHA-256")
            fun feed(text: String) {
                digest.update(text.toByteArray())
                digest.update(0.toByte())
            }
            for (feature in features) {
                feed(feature.id)
                feed(feature.requiresBase)
                for (layer in feature.layers) {
                    feed(layer.id)
                    feed(layer.sha256)
                    feed(layer.name)
                    layer.owns.forEach { feed(it) }
                    feed("|")
                    layer.excludes.forEach { feed(it) }
                    feed("||")
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }.take(12)
        }
    }
}

/** One unpacked layer: its manifest id and the directory it lives in (a name under the layout root). */
@Serializable
data class LayerRecord(val id: String, val dir: String, val sha256: String)

/**
 * One installed feature: its manifest id and the feature layers it consists of. A layer record's
 * `dir` may point at the composed rootfs directory that contains the overlay (the same directory
 * as the record's base), so orphan cleanup keeps it as long as the record or its trial names it.
 */
@Serializable
data class FeatureRecord(val id: String, val layers: List<LayerRecord> = emptyList())

/**
 * `installed.json`: what is installed, written last and atomically.
 *
 * A runtime is installed exactly when this file exists and parses. It is written only after every
 * layer it names is complete and in its final directory, so no crash leaves a half-unpacked tree
 * that looks installed. The guest command line comes from the manifest that was installed, so a
 * start never needs the network.
 */
@Serializable
data class InstalledRecord(
    val releaseId: String,
    val sequence: Long,
    val abi: String,
    val harnessVersion: String,
    val nodeVersion: String,
    val base: LayerRecord,
    val harness: LayerRecord,
    val entrypoint: String,
    val readinessPrefix: String,
    val fakeProc: List<RuntimeManifest.FakeProc>,
    val resolvConf: String,
    /** The installed manifest's `previous`: the release "Go back" installs. */
    val previousRelease: RuntimeManifest.Previous? = null,
    /** The installed manifest's `runtime.permissions`; null for a release without the presets. */
    val permissions: RuntimeManifest.Permissions? = null,
    /**
     * What was installed before this update, kept (its layer directories included) until this
     * release has been ready once. A start that never gets there puts it back. Null when nothing
     * is on trial.
     */
    val trial: PriorInstall? = null,
    /** Installed optional feature layers; older `installed.json` files have none. */
    val features: List<FeatureRecord> = emptyList(),
) {
    val onTrial: Boolean get() = trial != null

    /** Every layer directory this record needs on disk, the one on trial's predecessor included. */
    fun layerDirs(): Set<String> = buildSet {
        add(base.dir)
        add(harness.dir)
        features.forEach { feature -> feature.layers.forEach { add(it.dir) } }
        trial?.let { prior ->
            add(prior.base.dir)
            add(prior.harness.dir)
            prior.features.forEach { feature -> feature.layers.forEach { add(it.dir) } }
        }
    }

    fun ref() = ReleaseRef(releaseId, harnessVersion, sequence)

    /** This record as the state to come back to if the next one does not start. */
    fun asPrior() = PriorInstall(
        releaseId = releaseId,
        sequence = sequence,
        harnessVersion = harnessVersion,
        nodeVersion = nodeVersion,
        base = base,
        harness = harness,
        entrypoint = entrypoint,
        readinessPrefix = readinessPrefix,
        fakeProc = fakeProc,
        resolvConf = resolvConf,
        previousRelease = previousRelease,
        permissions = permissions,
        features = features,
    )

    fun toInstalledRuntime() = InstalledRuntime(
        releaseId = releaseId,
        sequence = sequence,
        harnessVersion = harnessVersion,
        nodeVersion = nodeVersion,
        baseId = base.id,
        harnessId = harness.id,
        harnessOnTrial = onTrial,
        previousRelease = previousRelease?.let { ReleaseRef(it.releaseId, it.harnessVersion, it.sequence) },
        commandPermissions = permissions != null,
        commandPermissionsVersion = permissions?.version ?: 0,
    )
}

/** An installed release as [InstalledRecord] keeps it while its successor is on trial. */
@Serializable
data class PriorInstall(
    val releaseId: String,
    val sequence: Long,
    val harnessVersion: String,
    val nodeVersion: String,
    val base: LayerRecord,
    val harness: LayerRecord,
    val entrypoint: String,
    val readinessPrefix: String,
    val fakeProc: List<RuntimeManifest.FakeProc>,
    val resolvConf: String,
    val previousRelease: RuntimeManifest.Previous? = null,
    val permissions: RuntimeManifest.Permissions? = null,
    /** Feature layers of this prior release, rolled back with it. */
    val features: List<FeatureRecord> = emptyList(),
) {
    fun ref() = ReleaseRef(releaseId, harnessVersion, sequence)

    fun restore(abi: String) = InstalledRecord(
        releaseId = releaseId,
        sequence = sequence,
        abi = abi,
        harnessVersion = harnessVersion,
        nodeVersion = nodeVersion,
        base = base,
        harness = harness,
        entrypoint = entrypoint,
        readinessPrefix = readinessPrefix,
        fakeProc = fakeProc,
        resolvConf = resolvConf,
        previousRelease = previousRelease,
        permissions = permissions,
        features = features,
    )
}

/** Reads and atomically replaces `installed.json`. */
class InstalledStore(private val layout: RuntimeLayout) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    fun read(): InstalledRecord? {
        val file = layout.installedFile
        if (!file.isFile) return null
        return runCatching { json.decodeFromString(InstalledRecord.serializer(), file.readText()) }.getOrNull()
    }

    /** Write via a temporary file, flushed to disk, then `rename(2)`: readers see old or new, never half. */
    fun write(record: InstalledRecord) {
        layout.root.mkdirs()
        val tmp = File(layout.root, layout.installedFile.name + ".tmp")
        FileOutputStream(tmp).use { out ->
            out.write(json.encodeToString(InstalledRecord.serializer(), record).toByteArray())
            out.flush()
            out.fd.sync()
        }
        if (!tmp.renameTo(layout.installedFile)) {
            // On a JVM test host (Windows) rename does not replace; Android's always does.
            layout.installedFile.delete()
            if (!tmp.renameTo(layout.installedFile)) throw IOException("could not commit ${layout.installedFile}")
        }
    }

    fun clear() {
        layout.installedFile.delete()
    }
}
