package com.labteto.dshmobile.runtime

/** The outcome of installing the desktop through the runtime feature layer. */
sealed interface DesktopFeatureInstall {
    /** The runtime now has the desktop feature (or the legacy desktop base). */
    data object Installed : DesktopFeatureInstall

    /** This release offers neither the `desktop` feature nor a legacy desktop base. */
    data object NotAvailable : DesktopFeatureInstall

    /** The install could not be completed; [detail] is a short summary for the desktop page. */
    data class Failed(val detail: String) : DesktopFeatureInstall
}

/** How a release offers the desktop on one ABI, or null when it offers neither. */
internal sealed interface DesktopOffer {
    /** A feature with id [ManifestPolicy.FEATURE_DESKTOP] on top of the minimal base. */
    data object Feature : DesktopOffer

    /** An older manifest's optional full desktop base layer. */
    data class LegacyBase(val layer: RuntimeManifest.Layer) : DesktopOffer
}

/**
 * The desktop path [manifest] offers for [abi]. A `desktop` feature takes precedence over a
 * legacy `desktopBase` when both are present (matching [ManifestPolicy]).
 */
internal fun desktopOffer(manifest: RuntimeManifest, abi: String?): DesktopOffer? {
    val arch = manifest.archs[abi] ?: return null
    if (arch.features.any { it.id == ManifestPolicy.FEATURE_DESKTOP }) return DesktopOffer.Feature
    return arch.desktopBase?.let { DesktopOffer.LegacyBase(it) }
}
