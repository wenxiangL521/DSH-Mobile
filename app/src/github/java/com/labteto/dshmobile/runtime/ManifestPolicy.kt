package com.labteto.dshmobile.runtime

/**
 * Decides whether a verified manifest may be installed on this device, and what it would take.
 *
 * Pure: the device's ABIs, the app's version and the installed record come in as values.
 */
object ManifestPolicy {

    /** The ABIs a runtime is built for, in preference order. */
    val SUPPORTED_ABIS = listOf("arm64-v8a", "x86_64")

    /** The feature id that the desktop preference selects on a feature-carrying manifest. */
    const val FEATURE_DESKTOP = "desktop"

    /** The first of the device's ABIs (most preferred first, like `Build.SUPPORTED_ABIS`) we ship. */
    fun deviceAbi(deviceAbis: List<String>): String? = deviceAbis.firstOrNull { it in SUPPORTED_ABIS }

    /** What an install or update of [manifest] means for this device. */
    sealed interface Decision {
        data class Refused(val failure: RuntimeFailure) : Decision

        /** Nothing to do: the installed layers are the manifest's. */
        data class UpToDate(val abi: String) : Decision

        /**
         * [layers] are the ones to download and unpack, in install order: base, optional feature
         * layers, then harness. Unchanged layers are left out while [targetBase], [targetHarness]
         * and [features] still describe the complete release the record should end up with.
         */
        data class Install(
            val abi: String,
            val layers: List<RuntimeManifest.Layer>,
            /** Selected optional features in manifest order; empty for old manifests or no feature. */
            val features: List<RuntimeManifest.Feature> = emptyList(),
            /** The target base layer, also set when only the harness changes. */
            val targetBase: RuntimeManifest.Layer? = layers.firstOrNull { it.name == LAYER_BASE },
            /** The target harness layer, also set when only the base or features change. */
            val targetHarness: RuntimeManifest.Layer? = layers.firstOrNull { it.name == LAYER_HARNESS },
        ) : Decision {
            val downloadBytes: Long get() = layers.sumOf { it.size }
            val baseChanges: Boolean get() = layers.any { it.name == LAYER_BASE }
            val harnessChanges: Boolean get() = layers.any { it.name == LAYER_HARNESS }
            /** Every layer the selected features add, in feature and layer order. */
            val featureLayers: List<RuntimeManifest.Layer> get() = features.flatMap { it.layers }
        }
    }

    /** What a release asks this device to run: its base, selected features, and harness. */
    private data class Target(
        val base: RuntimeManifest.Layer,
        val harness: RuntimeManifest.Layer,
        val features: List<RuntimeManifest.Feature>,
    )

    private sealed interface TargetResult {
        data class Ok(val target: Target) : TargetResult
        data class Refused(val failure: RuntimeFailure) : TargetResult
    }

    /**
     * [allowOlder] accepts a release with a lower `sequence` than the installed one. Only the
     * person's own "go back to the previous version" passes it; every automatic path and the
     * ordinary update keep refusing a lower sequence (README, "Manifest schema": `sequence`).
     */
    fun decide(
        manifest: RuntimeManifest,
        appVersion: String,
        deviceAbis: List<String>,
        installed: InstalledRecord?,
        allowOlder: Boolean = false,
        desktopRuntime: Boolean = false,
        desiredFeatures: Set<String> = emptySet(),
    ): Decision {
        if (!AppVersion.satisfies(appVersion, manifest.minAppVersion)) {
            return Decision.Refused(RuntimeFailure.AppTooOld(manifest.minAppVersion))
        }
        if (!ManifestVerifier.isPinnedKeyId(manifest.signing.keyId)) {
            // The signature already checked out against a pinned key, so this is a manifest that
            // names a key this app does not trust: a release-tooling bug or an app too old for the
            // rotation, refused rather than guessed about.
            return Decision.Refused(RuntimeFailure.BadManifest("keyId ${manifest.signing.keyId}"))
        }
        if (installed != null && manifest.sequence < installed.sequence && !allowOlder) {
            return Decision.Refused(RuntimeFailure.OlderRelease(installed.sequence, manifest.sequence))
        }
        val abi = deviceAbi(deviceAbis)
            ?: return Decision.Refused(RuntimeFailure.NoBuildForDevice(deviceAbis.firstOrNull() ?: "unknown"))
        val arch = manifest.archs[abi] ?: return Decision.Refused(RuntimeFailure.NoBuildForDevice(abi))
        val target = when (val result = targetFor(arch, desktopRuntime, desiredFeatures)) {
            is TargetResult.Refused -> return Decision.Refused(result.failure)
            is TargetResult.Ok -> result.target
        }
        // The same app data on a different ABI cannot happen on one device; start over cleanly.
        val current = installed?.takeIf { it.abi == abi }
        return installDecision(abi, target, current)
    }

    private fun targetFor(
        arch: RuntimeManifest.Arch,
        desktopRuntime: Boolean,
        desiredFeatures: Set<String>,
    ): TargetResult {
        val minimalBase = arch.layers.firstOrNull { it.name == LAYER_BASE }
            ?: return TargetResult.Refused(RuntimeFailure.BadManifest("no base layer"))
        val harness = arch.layers.firstOrNull { it.name == LAYER_HARNESS }
            ?: return TargetResult.Refused(RuntimeFailure.BadManifest("no harness layer"))
        if (arch.features.isEmpty()) {
            if (desiredFeatures.isNotEmpty()) {
                return TargetResult.Refused(RuntimeFailure.BadManifest("feature '${desiredFeatures.first()}' is not in the manifest"))
            }
            // Old release: the desktop preference still selects the optional desktop base variant.
            val base = if (desktopRuntime) arch.desktopBase ?: minimalBase else minimalBase
            return TargetResult.Ok(Target(base, harness, emptyList()))
        }
        val known = arch.features.map { it.id }.toSet()
        val unknown = desiredFeatures.firstOrNull { it !in known }
        if (unknown != null) {
            return TargetResult.Refused(RuntimeFailure.BadManifest("feature '$unknown' is not in the manifest"))
        }
        val selectedIds = HashSet<String>()
        if (desktopRuntime && FEATURE_DESKTOP in known) selectedIds += FEATURE_DESKTOP
        selectedIds += desiredFeatures
        // Manifest order keeps overlay application and the composed-rootfs identity stable.
        val selected = arch.features.filter { it.id in selectedIds }
        for (feature in selected) {
            if (feature.layers.isEmpty()) {
                return TargetResult.Refused(RuntimeFailure.BadManifest("feature '${feature.id}': no layers"))
            }
            if (feature.requiresBase != minimalBase.id) {
                return TargetResult.Refused(
                    RuntimeFailure.BadManifest("feature '${feature.id}': requiresBase ${feature.requiresBase} is not base ${minimalBase.id}"),
                )
            }
        }
        // A feature-carrying manifest without a desktop feature still keeps the old desktopBase
        // fallback for desktopRuntime=true; otherwise features always build on the minimal base.
        val base = if (desktopRuntime && FEATURE_DESKTOP !in known && selected.isEmpty() && arch.desktopBase != null) {
            arch.desktopBase
        } else {
            minimalBase
        }
        return TargetResult.Ok(Target(base, harness, selected))
    }

    private fun installDecision(abi: String, target: Target, installed: InstalledRecord?): Decision {
        if (target.features.isNotEmpty()) {
            val baseMatches = installed != null && installed.base.isLayer(target.base)
            val featuresMatch = featuresMatch(installed?.features, target.features)
            val rootfsChanges = !baseMatches || !featuresMatch
            val harnessChanges = !(installed != null && installed.harness.isLayer(target.harness))
            val layers = ArrayList<RuntimeManifest.Layer>()
            if (rootfsChanges) {
                // A composed rootfs cannot be patched in place without its own archive cache:
                // rebuild it from the minimal base and all selected feature layers.
                layers += target.base
                target.features.forEach { feature -> layers += feature.layers }
            }
            if (harnessChanges) layers += target.harness
            return if (layers.isEmpty()) {
                Decision.UpToDate(abi)
            } else {
                Decision.Install(abi, layers, target.features, target.base, target.harness)
            }
        }
        val baseChanges = !(installed != null && installed.base.isLayer(target.base))
        // Switching features off needs the plain base unpacked again even when the composed base
        // record still names the minimal base layer id and hash.
        val featuresRemoved = installed != null && installed.features.isNotEmpty()
        val harnessChanges = !(installed != null && installed.harness.isLayer(target.harness))
        val layers = ArrayList<RuntimeManifest.Layer>()
        if (baseChanges || featuresRemoved) layers += target.base
        if (harnessChanges) layers += target.harness
        return if (layers.isEmpty()) {
            Decision.UpToDate(abi)
        } else {
            Decision.Install(abi, layers, emptyList(), target.base, target.harness)
        }
    }

    private fun featuresMatch(installed: List<FeatureRecord>?, features: List<RuntimeManifest.Feature>): Boolean {
        if (installed == null || installed.size != features.size) return false
        return features.indices.all { i ->
            val want = features[i]
            val have = installed[i]
            want.id == have.id && want.layers.size == have.layers.size &&
                want.layers.indices.all { j -> have.layers[j].isLayer(want.layers[j]) }
        }
    }
}

/**
 * Whether this unpacked layer is [layer]: same id *and* same archive hash.
 *
 * The README says the id alone decides, but release 2026.11.14-2 shipped a different harness
 * archive under the same id (`dsh-0.2.2-rc.1`) as 2026.11.14-1. Comparing the hash as well means
 * such a release still reaches devices; the signed manifest vouches for both values.
 */
fun LayerRecord?.isLayer(layer: RuntimeManifest.Layer): Boolean =
    this != null && id == layer.id && sha256 == layer.sha256
