package com.labteto.dshmobile.runtime

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * `manifest.json` of a runtime release, schema version 1.
 *
 * The contract is the runtime repository's README ("Manifest schema"). Unknown fields are ignored,
 * as the schema asks. Only fields the app acts on are modelled; the rest of the manifest (Debian
 * snapshot, NDK version, source tarballs) is for people and for the release notes.
 *
 * Never build one of these from bytes whose signature has not been checked: [ManifestVerifier]
 * comes first, then [RuntimeManifest.parse].
 */
@Serializable
data class RuntimeManifest(
    val schemaVersion: Int,
    val releaseId: String,
    val sequence: Long,
    val createdAt: String = "",
    val minAppVersion: String,
    val signing: Signing,
    val assetBaseUrl: String,
    val harness: Harness,
    val node: Node = Node(),
    val runtime: Runtime,
    val archs: Map<String, Arch>,
    /** The release before this one (README "How updates reach the app"); absent in the first release. */
    val previous: Previous? = null,
) {
    /**
     * Where "go back to the previous version" leads. Fetched and verified like any manifest, and
     * installed only when the person asks for it: its `sequence` is lower than this one's.
     */
    @Serializable
    data class Previous(val releaseId: String, val harnessVersion: String = "", val sequence: Long, val manifestUrl: String)

    @Serializable
    data class Signing(val algorithm: String, val keyId: String, val signatureFile: String = "manifest.json.sig")

    @Serializable
    data class Harness(@SerialName("package") val packageName: String = "", val version: String)

    @Serializable
    data class Node(val version: String = "", val home: String = "/opt/node")

    @Serializable
    data class Runtime(
        val entrypoint: String,
        val readinessPrefix: String,
        val fakeProc: List<FakeProc> = emptyList(),
        val resolvConf: String = "/etc/resolv.conf",
        /**
         * The Android permission presets and the switch for their default (release `2026.11.15-1`
         * and later; README "Shell commands and permissions on Android"). Null in older releases,
         * which have neither, so the app passes no `DSH_RUNTIME_*` variable for them.
         */
        val permissions: Permissions? = null,
    )

    @Serializable
    data class FakeProc(val source: String, val target: String)

    /** `runtime.permissions`: the presets this harness layer adds and the variables that steer them. */
    @Serializable
    data class Permissions(
        val version: Int = 1,
        val catalogMethod: String = "permissionPresets/catalog",
        val presets: List<PermissionPreset> = emptyList(),
        /** The guest variable that picks the preset new sessions start on. */
        val defaultEnv: String = "DSH_RUNTIME_DEFAULT_PERMISSION",
        /** The values [defaultEnv] takes (`full`, `ask`). */
        val defaultEnvValues: List<String> = emptyList(),
        val defaultWhenUnset: String = "",
        val disableEnv: String = "DSH_RUNTIME_MOBILE_PATCH",
        val disableValue: String = "0",
    )

    @Serializable
    data class PermissionPreset(
        val id: String,
        val name: String = "",
        val envValue: String = "",
        val asksBeforeCommands: Boolean = false,
    )

    @Serializable
    data class Arch(
        val debianArch: String = "",
        val proot: List<AssetFile> = emptyList(),
        val layers: List<Layer>,
        /** Optional base layer variant that also carries LXQt, TigerVNC and fonts. */
        val desktopBase: Layer? = null,
        /** Optional incremental feature layers on top of the base; absent in older manifests. */
        val features: List<Feature> = emptyList(),
    )

    /**
     * An optional incremental layer stack on top of the ABI's base layer (for example the
     * desktop). Each layer's [Layer.owns] says which guest paths it may write and [Layer.excludes]
     * carves out paths it promises not to touch. [requiresBase] pins the feature to the base layer
     * id it was built against.
     */
    @Serializable
    data class Feature(
        val id: String,
        val requiresBase: String,
        val layers: List<Layer>,
    )

    @Serializable
    data class AssetFile(val file: String, val size: Long, val sha256: String, val installAs: String? = null)

    @Serializable
    data class Layer(
        val file: String,
        val size: Long,
        val sha256: String,
        val name: String,
        val id: String,
        val compression: String,
        val zstdWindowLog: Int = 0,
        val format: String = "",
        val unpackedSize: Long,
        val entries: Int,
        val owns: List<String> = emptyList(),
        val excludes: List<String> = emptyList(),
    )

    companion object {
        /** The highest schema this app understands. */
        const val SCHEMA_VERSION = 1

        private val json = Json {
            ignoreUnknownKeys = true
            isLenient = false
        }

        /** Parse verified manifest bytes. Throws [ManifestException] on anything malformed. */
        fun parse(bytes: ByteArray): RuntimeManifest {
            val manifest = try {
                json.decodeFromString(serializer(), bytes.decodeToString(throwOnInvalidSequence = true))
            } catch (e: Exception) {
                throw ManifestException("not a runtime manifest: ${e.message?.take(200)}")
            }
            manifest.validate()
            return manifest
        }
    }

    /**
     * Shape checks that do not depend on the device or on what is installed.
     *
     * Asset names become URLs and file names here, so they are held to plain names; a manifest is
     * signed, but checking that a signed file says something sensible costs nothing.
     */
    private fun validate() {
        if (schemaVersion > SCHEMA_VERSION) throw ManifestException("schema $schemaVersion is newer than $SCHEMA_VERSION")
        if (schemaVersion < 1) throw ManifestException("schema $schemaVersion")
        if (signing.algorithm != "Ed25519") throw ManifestException("signing algorithm ${signing.algorithm}")
        if (!assetBaseUrl.startsWith("https://") || !assetBaseUrl.endsWith("/")) {
            throw ManifestException("assetBaseUrl must be https and end with /")
        }
        if (!isGuestPath(runtime.entrypoint)) throw ManifestException("entrypoint ${runtime.entrypoint}")
        if (!isGuestPath(runtime.resolvConf)) throw ManifestException("resolvConf ${runtime.resolvConf}")
        if (runtime.readinessPrefix.isBlank()) throw ManifestException("readinessPrefix is empty")
        previous?.let { p ->
            if (!p.manifestUrl.startsWith("https://") || !p.manifestUrl.endsWith("/manifest.json")) {
                throw ManifestException("previous.manifestUrl must be an https URL of a manifest.json")
            }
            if (p.sequence >= sequence) throw ManifestException("previous.sequence ${p.sequence} is not below $sequence")
        }
        // These end up as `NAME=value` words of the guest's `env -i` list: plain names and values only.
        runtime.permissions?.let { p ->
            if (!GUEST_ENV_NAME.matches(p.defaultEnv) || !GUEST_ENV_NAME.matches(p.disableEnv)) {
                throw ManifestException("permissions: variable names ${p.defaultEnv}, ${p.disableEnv}")
            }
            if ((p.defaultEnvValues + p.presets.map { it.envValue } + p.disableValue).any { it.isNotEmpty() && !GUEST_ENV_VALUE.matches(it) }) {
                throw ManifestException("permissions: a variable value is not a plain word")
            }
        }
        for (proc in runtime.fakeProc) {
            if (!isGuestPath(proc.source) || !isGuestPath(proc.target) || !proc.target.startsWith("/proc/")) {
                throw ManifestException("fakeProc ${proc.source} -> ${proc.target}")
            }
        }
        for ((abi, arch) in archs) {
            for (asset in arch.proot) checkAsset(abi, asset.file, asset.size, asset.sha256)
            for (layer in arch.layers) {
                checkAsset(abi, layer.file, layer.size, layer.sha256)
                if (layer.compression != "zstd") throw ManifestException("$abi ${layer.name}: compression ${layer.compression}")
                if (layer.id.isBlank()) throw ManifestException("$abi ${layer.name}: empty id")
                if (layer.unpackedSize < 0 || layer.entries < 0) throw ManifestException("$abi ${layer.name}: negative sizes")
                checkLayerPaths(abi, layer.name, layer)
            }
            arch.desktopBase?.let { layer ->
                checkAsset(abi, layer.file, layer.size, layer.sha256)
                if (layer.name != LAYER_BASE) throw ManifestException("$abi desktopBase name ${layer.name}")
                if (layer.compression != "zstd") throw ManifestException("$abi desktopBase: compression ${layer.compression}")
                if (layer.id.isBlank()) throw ManifestException("$abi desktopBase: empty id")
                if (layer.unpackedSize < 0 || layer.entries < 0) throw ManifestException("$abi desktopBase: negative sizes")
                checkLayerPaths(abi, "desktopBase", layer)
            }
            val names = arch.layers.map { it.name }
            if (names != listOf(LAYER_BASE, LAYER_HARNESS)) throw ManifestException("$abi layers $names")
            val baseId = arch.layers.first { it.name == LAYER_BASE }.id
            val featureIds = HashSet<String>()
            val featureOwns = ArrayList<Pair<String, List<String>>>()
            for (feature in arch.features) {
                if (!FEATURE_ID.matches(feature.id)) throw ManifestException("$abi feature id '${feature.id}'")
                if (!featureIds.add(feature.id)) throw ManifestException("$abi duplicate feature id '${feature.id}'")
                if (feature.requiresBase != baseId) {
                    throw ManifestException("$abi feature '${feature.id}': requiresBase ${feature.requiresBase} is not base $baseId")
                }
                if (feature.layers.isEmpty()) throw ManifestException("$abi feature '${feature.id}': no layers")
                val layerNames = HashSet<String>()
                for (layer in feature.layers) {
                    if (layer.name.isBlank()) throw ManifestException("$abi feature '${feature.id}': empty layer name")
                    if (layer.name == LAYER_BASE || layer.name == LAYER_HARNESS) {
                        throw ManifestException("$abi feature '${feature.id}': layer name ${layer.name}")
                    }
                    if (!layerNames.add(layer.name)) throw ManifestException("$abi feature '${feature.id}': duplicate layer ${layer.name}")
                    checkAsset(abi, layer.file, layer.size, layer.sha256)
                    if (layer.compression != "zstd") throw ManifestException("$abi feature '${feature.id}' ${layer.name}: compression ${layer.compression}")
                    if (layer.id.isBlank()) throw ManifestException("$abi feature '${feature.id}' ${layer.name}: empty id")
                    if (layer.unpackedSize < 0 || layer.entries < 0) throw ManifestException("$abi feature '${feature.id}' ${layer.name}: negative sizes")
                    checkLayerPaths(abi, "feature '${feature.id}' ${layer.name}", layer)
                    checkFeatureReserved(abi, feature.id, layer)
                }
                val owns = feature.layers.flatMap { it.owns }
                for ((otherId, otherOwns) in featureOwns) {
                    for (a in owns) for (b in otherOwns) {
                        if (guestPathCovers(a, b) || guestPathCovers(b, a)) {
                            throw ManifestException("$abi features '$feature.id' and '$otherId' overlap at $a and $b")
                        }
                    }
                }
                featureOwns += feature.id to owns
            }
        }
    }

    private fun checkLayerPaths(abi: String, label: String, layer: Layer) {
        for (path in layer.owns + layer.excludes) {
            if (!isGuestTreePath(path)) throw ManifestException("$abi $label: path '$path'")
        }
    }

    private fun checkFeatureReserved(abi: String, featureId: String, layer: Layer) {
        if (layer.owns.isEmpty()) return
        for (reserved in RESERVED_LAYER_PATHS) {
            if (layer.owns.none { guestPathCovers(it, reserved) }) continue
            if (layer.excludes.any { guestPathCovers(it, reserved) }) continue
            throw ManifestException("$abi feature '$featureId' ${layer.name}: owns reserved $reserved without excluding it")
        }
    }

    private fun checkAsset(abi: String, file: String, size: Long, sha256: String) {
        if (!isPlainFileName(file)) throw ManifestException("$abi: asset name '$file'")
        if (size <= 0) throw ManifestException("$abi: $file has size $size")
        if (!SHA256_HEX.matches(sha256)) throw ManifestException("$abi: $file has a malformed sha256")
    }

    fun layer(abi: String, name: String): Layer? = archs[abi]?.layers?.firstOrNull { it.name == name }

    /** The base layer for [abi], or its optional desktop variant when [desktop] is true. */
    fun baseLayer(abi: String, desktop: Boolean): Layer? {
        val arch = archs[abi] ?: return null
        if (desktop) arch.desktopBase?.let { return it }
        return arch.layers.firstOrNull { it.name == LAYER_BASE }
    }
}

const val LAYER_BASE = "base"
const val LAYER_HARNESS = "harness"

private val SHA256_HEX = Regex("[0-9a-f]{64}")
private val GUEST_ENV_NAME = Regex("[A-Z_][A-Z0-9_]{0,63}")
private val GUEST_ENV_VALUE = Regex("[A-Za-z0-9._-]{1,64}")
private val FEATURE_ID = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,63}")
private val RESERVED_LAYER_PATHS = listOf("/opt/dsh", "/usr/local/bin/dsh")

internal fun isPlainFileName(name: String): Boolean =
    name.isNotEmpty() && name.length <= 200 && name != "." && name != ".." &&
        name.all { it.isLetterOrDigit() || it == '.' || it == '-' || it == '_' } && name.none { it.code > 127 }

private val GUEST_PATH_SEGMENT = Regex("[A-Za-z0-9._+@-]+")

/** Plain absolute guest path: no dot/empty segments, trailing slash, colon or control chars. */
internal fun isGuestPath(path: String): Boolean {
    if (path.length !in 2..512 || !path.startsWith("/")) return false
    if (path.any { it == '\u0000' || it == '\n' || it == '\r' || it == ':' }) return false
    return path.substring(1).split('/').all { segment ->
        segment.isNotEmpty() && segment != "." && segment != ".." && GUEST_PATH_SEGMENT.matches(segment)
    }
}

/**
 * Absolute guest path used by layer `owns`/`excludes` and overlay extraction. It is stricter than
 * [isGuestPath] about control characters and also accepts `/`, the root of the guest tree.
 * A directory prefix is written without a trailing slash: `/usr/share/app` covers itself and
 * everything below it.
 */
internal fun isGuestTreePath(path: String): Boolean {
    if (path.isEmpty() || path.length > 512 || !path.startsWith("/")) return false
    if (path.any { it == ':' || it.code < 0x20 || it.code == 0x7f || it.code in 0x80..0x9f }) return false
    if (path == "/") return true
    if (path.endsWith("/")) return false
    return path.substring(1).split('/').all { segment ->
        segment.isNotEmpty() && segment != "." && segment != ".." && GUEST_PATH_SEGMENT.matches(segment)
    }
}

/** Whether [prefix] names [path] itself or one of its ancestor directories in the guest tree. */
internal fun guestPathCovers(prefix: String, path: String): Boolean =
    prefix == "/" || path == prefix || path.startsWith(prefix + "/")

class ManifestException(message: String) : Exception(message)
