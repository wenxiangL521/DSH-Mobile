package com.labteto.dshmobile.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class RuntimeManifestFeatureTest {
    private val real: ByteArray =
        requireNotNull(javaClass.getResourceAsStream("/runtime/release-2026.11.14-1.manifest.json")).use { it.readBytes() }

    private fun jsonPaths(vararg paths: String): String = paths.joinToString(",", "[", "]") { path ->
        "\"" + path
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("\t", "\\t")
            .replace("\u0001", "\\u0001") + "\""
    }

    private fun layerJson(
        file: String = "feature-desktop.tar.zst",
        size: Long = 10,
        sha256: String = "b".repeat(64),
        name: String = "desktop",
        id: String = "desktop-1",
        compression: String = "zstd",
        unpackedSize: Long = 100,
        entries: Int = 5,
        owns: String = jsonPaths("/usr/share/desktop"),
        excludes: String = jsonPaths(),
    ): String = """{"file":"$file","size":$size,"sha256":"$sha256","name":"$name","id":"$id","compression":"$compression","unpackedSize":$unpackedSize,"entries":$entries,"owns":$owns,"excludes":$excludes}"""

    private fun featureJson(
        id: String = "desktop",
        requiresBase: String = "base-1",
        layers: String = layerJson(),
    ): String = """{"id":"$id","requiresBase":"$requiresBase","layers":[$layers]}"""

    private fun manifestJson(
        features: String = "",
        baseId: String = "base-1",
    ): String {
        val featureArray = if (features.isEmpty()) "" else ""","features":[$features]"""
        return """
            {
              "schemaVersion": 1,
              "releaseId": "test",
              "sequence": 10,
              "minAppVersion": "0.22.0",
              "signing": {"algorithm": "Ed25519", "keyId": "test-key", "signatureFile": "manifest.json.sig"},
              "assetBaseUrl": "https://example.com/rel/",
              "harness": {"version": "1.0.0"},
              "runtime": {
                "entrypoint": "/usr/local/bin/dsh",
                "readinessPrefix": "dsh web: http://127.0.0.1:",
                "resolvConf": "/etc/resolv.conf"
              },
              "archs": {
                "x86_64": {
                  "debianArch": "amd64",
                  "layers": [
                    {"file":"base-x86_64.tar.zst","size":10,"sha256":"${"a".repeat(64)}","name":"base","id":"$baseId","compression":"zstd","unpackedSize":100,"entries":5,"owns":["/"],"excludes":["/opt/dsh","/usr/local/bin/dsh"]},
                    {"file":"harness-x86_64.tar.zst","size":10,"sha256":"${"c".repeat(64)}","name":"harness","id":"harness-1","compression":"zstd","unpackedSize":100,"entries":5,"owns":["/opt/dsh","/usr/local/bin/dsh"]}
                  ]$featureArray
                }
              }
            }
        """.trimIndent()
    }

    @Test
    fun `features parse with schema version 1 and absent features mean an old manifest`() {
        val old = RuntimeManifest.parse(real)
        assertEquals(1, old.schemaVersion)
        assertTrue(old.archs.values.all { it.features.isEmpty() })

        val manifest = RuntimeManifest.parse(manifestJson(featureJson()).toByteArray())
        val arch = manifest.archs.getValue("x86_64")
        val feature = arch.features.single()
        assertEquals("desktop", feature.id)
        assertEquals("base-1", feature.requiresBase)
        assertEquals(listOf("desktop"), feature.layers.map { it.name })
        assertEquals(listOf("/usr/share/desktop"), feature.layers.single().owns)
        assertTrue(RuntimeManifest.parse(manifestJson().toByteArray()).archs.getValue("x86_64").features.isEmpty())
    }

    @Test
    fun `unknown fields in a feature manifest are ignored`() {
        val text = manifestJson(featureJson())
            .replace("{\"id\":\"desktop\"", "{\"future\":{\"x\":1},\"id\":\"desktop\"")
            .replace("\"owns\":[\"/usr/share/desktop\"]", "\"owns\":[\"/usr/share/desktop\"],\"extra\":true")
        val parsed = RuntimeManifest.parse(text.toByteArray())
        assertEquals("desktop", parsed.archs.getValue("x86_64").features.single().id)
    }

    @Test
    fun `feature ids must be legal characters and unique per ABI`() {
        for (bad in listOf("", "../desktop", "desktop/x", "desktop feature", "desk:top", "-desktop")) {
            expectBad(manifestJson(featureJson(id = bad)), "feature id")
        }
        expectBad(
            manifestJson(
                featureJson(id = "desktop") + "," + featureJson(
                    id = "desktop",
                    layers = layerJson(file = "second.tar.zst", name = "second", id = "second-1", owns = jsonPaths("/usr/share/second")),
                ),
            ),
            "duplicate feature id",
        )
        val two = RuntimeManifest.parse(
            manifestJson(
                featureJson(id = "desktop") + "," + featureJson(
                    id = "fonts",
                    layers = layerJson(file = "fonts.tar.zst", name = "fonts", id = "fonts-1", owns = jsonPaths("/usr/share/fonts")),
                ),
            ).toByteArray(),
        )
        assertEquals(listOf("desktop", "fonts"), two.archs.getValue("x86_64").features.map { it.id })
    }

    @Test
    fun `feature layers must be a non-empty list of unique non-base layers`() {
        expectBad(manifestJson(featureJson(layers = "")), "no layers")
        expectBad(manifestJson(featureJson(layers = layerJson(name = "base"))), "layer name base")
        expectBad(manifestJson(featureJson(layers = layerJson(name = "harness"))), "layer name harness")
        expectBad(manifestJson(featureJson(layers = layerJson(name = " "))), "empty layer name")
        expectBad(
            manifestJson(
                featureJson(
                    layers = layerJson(name = "desktop") + "," +
                        layerJson(file = "second.tar.zst", name = "desktop", id = "desktop-2"),
                ),
            ),
            "duplicate layer",
        )
    }

    @Test
    fun `feature layers reuse asset and layer field checks`() {
        expectBad(manifestJson(featureJson(layers = layerJson(file = "../../evil.tar.zst"))), "asset name")
        expectBad(manifestJson(featureJson(layers = layerJson(size = 0))), "size")
        expectBad(manifestJson(featureJson(layers = layerJson(sha256 = "abc"))), "sha256")
        expectBad(manifestJson(featureJson(layers = layerJson(compression = "xz"))), "compression")
        expectBad(manifestJson(featureJson(layers = layerJson(id = ""))), "empty id")
        expectBad(manifestJson(featureJson(layers = layerJson(unpackedSize = -1))), "negative sizes")
        expectBad(manifestJson(featureJson(layers = layerJson(entries = -1))), "negative sizes")
    }

    @Test
    fun `requiresBase must equal the ABI base layer id`() {
        val ok = RuntimeManifest.parse(
            manifestJson(features = featureJson(requiresBase = "base-9"), baseId = "base-9").toByteArray(),
        )
        assertEquals("base-9", ok.archs.getValue("x86_64").features.single().requiresBase)
        expectBad(manifestJson(features = featureJson(requiresBase = "old-base")), "requiresBase")
    }

    @Test
    fun `owns and excludes must be absolute clean guest paths`() {
        for (bad in listOf(
            "usr/share/desktop", "/usr/../desktop", "/usr/./share", "/usr//share", "/usr/share/desktop/",
            "/usr/share/desktop:x", "/usr/share/desktop\nx", "/usr/share/\u0001x",
        )) {
            expectBad(manifestJson(featureJson(layers = layerJson(owns = jsonPaths(bad)))), "path")
            expectBad(manifestJson(featureJson(layers = layerJson(excludes = jsonPaths(bad)))), "path")
        }
        val root = RuntimeManifest.parse(
            manifestJson(
                featureJson(layers = layerJson(owns = jsonPaths("/"), excludes = jsonPaths("/opt/dsh", "/usr/local/bin/dsh"))),
            ).toByteArray(),
        )
        assertEquals(listOf("/"), root.archs.getValue("x86_64").features.single().layers.single().owns)
        val empty = RuntimeManifest.parse(
            manifestJson(featureJson(layers = layerJson(owns = jsonPaths(), excludes = jsonPaths()))).toByteArray(),
        )
        assertTrue(empty.archs.getValue("x86_64").features.single().layers.single().owns.isEmpty())
    }

    @Test
    fun `feature owns may not cover reserved paths without excluding them`() {
        expectBad(manifestJson(featureJson(layers = layerJson(owns = jsonPaths("/opt/dsh")))), "reserved")
        expectBad(manifestJson(featureJson(layers = layerJson(owns = jsonPaths("/usr/local/bin/dsh")))), "reserved")
        expectBad(manifestJson(featureJson(layers = layerJson(owns = jsonPaths("/usr/local/bin")))), "reserved")
        expectBad(
            manifestJson(featureJson(layers = layerJson(owns = jsonPaths("/"), excludes = jsonPaths("/opt/dsh")))),
            "reserved",
        )
        RuntimeManifest.parse(
            manifestJson(
                featureJson(layers = layerJson(owns = jsonPaths("/"), excludes = jsonPaths("/opt/dsh", "/usr/local/bin/dsh"))),
            ).toByteArray(),
        )
        RuntimeManifest.parse(
            manifestJson(featureJson(layers = layerJson(owns = jsonPaths("/opt/dsh"), excludes = jsonPaths("/opt")))).toByteArray(),
        )
    }

    @Test
    fun `different features on one ABI may not own overlapping paths`() {
        val first = featureJson(id = "desktop", layers = layerJson(owns = jsonPaths("/usr/share")))
        val second = featureJson(
            id = "fonts",
            layers = layerJson(file = "fonts.tar.zst", name = "fonts", id = "fonts-1", owns = jsonPaths("/usr/share/fonts")),
        )
        expectBad(manifestJson("$first,$second"), "overlap")
        val sibling = featureJson(
            id = "fonts",
            layers = layerJson(file = "fonts.tar.zst", name = "fonts", id = "fonts-1", owns = jsonPaths("/usr/share2")),
        )
        RuntimeManifest.parse(manifestJson("$first,$sibling").toByteArray())
        val layers = layerJson(file = "one.tar.zst", name = "one", id = "one-1", owns = jsonPaths("/usr/share/desktop")) + "," +
            layerJson(file = "two.tar.zst", name = "two", id = "two-1", owns = jsonPaths("/usr/share/desktop"))
        RuntimeManifest.parse(manifestJson(featureJson(layers = layers)).toByteArray())
    }

    private fun expectBad(json: String, mention: String) {
        try {
            RuntimeManifest.parse(json.toByteArray())
            fail("expected a refusal mentioning '$mention'")
        } catch (e: ManifestException) {
            assertTrue("'${e.message}' should mention '$mention'", e.message.orEmpty().contains(mention))
        }
    }
}