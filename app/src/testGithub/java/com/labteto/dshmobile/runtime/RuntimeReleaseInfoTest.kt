package com.labteto.dshmobile.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Sizes and desktop availability read from a feature or legacy desktop manifest. */
class RuntimeReleaseInfoTest {
    private fun layer(name: String, id: String = name, size: Long, unpackedSize: Long = size * 2, entries: Int = 10) =
        RuntimeManifest.Layer(
            file = "$id.tar.zst",
            size = size,
            sha256 = "a".repeat(64),
            name = name,
            id = id,
            compression = "zstd",
            unpackedSize = unpackedSize,
            entries = entries,
        )

    private fun manifest(
        minimal: RuntimeManifest.Layer,
        harness: RuntimeManifest.Layer,
        desktopBase: RuntimeManifest.Layer? = null,
        features: List<RuntimeManifest.Feature> = emptyList(),
    ) = RuntimeManifest(
        schemaVersion = 1,
        releaseId = "test-1",
        sequence = 1,
        minAppVersion = "0.22.0",
        signing = RuntimeManifest.Signing("Ed25519", ManifestVerifier.PINNED_KEY_ID),
        assetBaseUrl = "https://example.com/",
        harness = RuntimeManifest.Harness(version = "1.0.0"),
        runtime = RuntimeManifest.Runtime(entrypoint = "/usr/local/bin/dsh", readinessPrefix = "dsh web: "),
        archs = mapOf(
            "x86_64" to RuntimeManifest.Arch(
                layers = listOf(minimal, harness),
                desktopBase = desktopBase,
                features = features,
            ),
        ),
    )

    private fun decision(layers: List<RuntimeManifest.Layer>) =
        ManifestPolicy.Decision.Install("x86_64", layers)

    @Test
    fun `a desktop feature manifest totals minimal base plus feature layers plus harness`() {
        val base = layer(LAYER_BASE, size = 100)
        val harness = layer(LAYER_HARNESS, size = 50)
        val featureA = layer("desktop-core", id = "desktop-core", size = 30)
        val featureB = layer("desktop-fonts", id = "desktop-fonts", size = 20)
        val feature = RuntimeManifest.Feature("desktop", base.id, listOf(featureA, featureB))
        val info = runtimeReleaseInfo(
            manifest(base, harness, features = listOf(feature)),
            decision(listOf(base, featureA, featureB, harness)),
        )
        assertTrue(info.desktopAvailable)
        assertEquals(150L, info.minimalDownloadBytes)
        assertEquals(200L, info.desktopDownloadBytes)
        assertEquals(listOf("base", "desktop-core", "desktop-fonts", "harness"), info.layers.map { it.name })
    }

    @Test
    fun `an old desktopBase manifest keeps the desktopBase plus harness total`() {
        val base = layer(LAYER_BASE, size = 100)
        val harness = layer(LAYER_HARNESS, size = 50)
        val desktopBase = layer(LAYER_BASE, id = "desktop-base", size = 180)
        val info = runtimeReleaseInfo(
            manifest(base, harness, desktopBase = desktopBase),
            decision(listOf(base, harness)),
        )
        assertTrue(info.desktopAvailable)
        assertEquals(150L, info.minimalDownloadBytes)
        assertEquals(230L, info.desktopDownloadBytes)
    }

    @Test
    fun `a manifest with both a desktop feature and a desktopBase prefers the feature total`() {
        val base = layer(LAYER_BASE, size = 100)
        val harness = layer(LAYER_HARNESS, size = 50)
        val desktopBase = layer(LAYER_BASE, id = "desktop-base", size = 900)
        val featureLayer = layer("desktop", id = "desktop-1", size = 50)
        val feature = RuntimeManifest.Feature("desktop", base.id, listOf(featureLayer))
        val info = runtimeReleaseInfo(
            manifest(base, harness, desktopBase = desktopBase, features = listOf(feature)),
            decision(listOf(base, featureLayer, harness)),
        )
        assertTrue(info.desktopAvailable)
        assertEquals(150L, info.minimalDownloadBytes)
        assertEquals(200L, info.desktopDownloadBytes)
    }

    @Test
    fun `a manifest without desktop support reports no desktop download`() {
        val base = layer(LAYER_BASE, size = 100)
        val harness = layer(LAYER_HARNESS, size = 50)
        val info = runtimeReleaseInfo(manifest(base, harness), decision(listOf(base, harness)))
        assertFalse(info.desktopAvailable)
        assertEquals(150L, info.minimalDownloadBytes)
        assertEquals(0L, info.desktopDownloadBytes)
    }
}
