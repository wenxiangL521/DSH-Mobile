package com.labteto.dshmobile.runtime

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import net.i2p.crypto.eddsa.EdDSAEngine
import net.i2p.crypto.eddsa.EdDSAPublicKey
import net.i2p.crypto.eddsa.spec.EdDSANamedCurveTable
import net.i2p.crypto.eddsa.spec.EdDSAPublicKeySpec
import java.math.BigInteger
import java.security.MessageDigest
import java.util.Base64

/**
 * Checks a release manifest's Ed25519 signature against a key compiled into the app.
 *
 * `java.security.Signature("Ed25519")` exists only from API 33 and the app supports 26, so the
 * check runs on EdDSA-Java (`net.i2p.crypto:eddsa`, 63 KB, no dependencies). That library accepts
 * a signature whose scalar `S` is not reduced (CVE-2020-36843: a second valid signature for an
 * already signed message, not a forgery). The check below refuses those itself, so a signature is
 * valid here exactly when RFC 8032 says it is.
 *
 * This runs on the raw bytes of `manifest.json`. Only `signing.keyId` is read from those
 * untrusted bytes, to choose among the pinned public keys; trust comes solely from the Ed25519
 * signature over the exact bytes.
 */
class ManifestVerifier private constructor(
    /** keyId -> raw public key, or null when [fixedPublicKey] is used. */
    private val pinnedKeys: Map<String, ByteArray>?,
    /** One explicit public key that bypasses keyId lookup (existing test/injection path). */
    private val fixedPublicKey: ByteArray?,
) {

    init {
        fixedPublicKey?.let { require(it.size == 32) { "an Ed25519 public key is 32 bytes" } }
    }

    /** The production verifier: selects the public key by `manifest.signing.keyId`. */
    constructor() : this(PINNED_PUBLIC_KEYS, null)

    /**
     * A verifier over one explicit public key that ignores `manifest.signing.keyId`. Kept for
     * tests and injected fixtures; production uses the no-argument verifier over [PINNED_KEYS].
     */
    constructor(publicKey: ByteArray) : this(null, publicKey)

    /**
     * A verifier over an explicit keyId -> base64 raw public key map. Each keyId must match
     * [keyId] of its decoded key. For tests and rotation tooling; the app's own set is
     * [PINNED_KEYS].
     */
    constructor(keys: Map<String, String>) : this(parsePinnedKeys(keys), null)

    /** [signatureFile] is the content of `manifest.json.sig`: base64, surrounding whitespace allowed. */
    fun verify(manifest: ByteArray, signatureFile: ByteArray): Boolean {
        val signature = decodeSignature(signatureFile) ?: return false
        if (!isCanonicalScalar(signature)) return false
        val publicKey = fixedPublicKey ?: pinnedKeyFor(manifest) ?: return false
        return try {
            val spec = EdDSANamedCurveTable.getByName(EdDSANamedCurveTable.ED_25519)
            val key = EdDSAPublicKey(EdDSAPublicKeySpec(publicKey, spec))
            val engine = EdDSAEngine(MessageDigest.getInstance(spec.hashAlgorithm))
            engine.initVerify(key)
            engine.verifyOneShot(manifest, signature)
        } catch (e: Exception) {
            // A malformed point or a library complaint is a failed check, never a crash.
            false
        }
    }

    /** The pinned key named by the manifest, or null for an unknown keyId or malformed bytes. */
    private fun pinnedKeyFor(manifest: ByteArray): ByteArray? {
        val keyId = manifestKeyId(manifest) ?: return null
        return pinnedKeys?.get(keyId)
    }

    /** Reads only `signing.keyId` from the untrusted bytes; the signature still decides trust. */
    private fun manifestKeyId(manifest: ByteArray): String? {
        return try {
            val root = Json.parseToJsonElement(manifest.decodeToString(throwOnInvalidSequence = true))
            val signing = root.jsonObject["signing"]?.jsonObject ?: return null
            val keyId = signing["keyId"]?.jsonPrimitive ?: return null
            if (keyId.isString) keyId.content else null
        } catch (e: Exception) {
            null
        }
    }

    companion object {
        /**
         * The runtime signing key, raw 32 bytes, from `keys/runtime-signing-ed25519.pub.pem` in the
         * runtime repository. Replacing it means shipping an app with the new key before the first
         * release signed by it; see docs/SECURITY.md, "Key rotation".
         */
        const val PINNED_PUBLIC_KEY_BASE64 = "SfG5tiOw7qTzaJD7/Dd/sI/7uLb+2sMqT22VLDrpY6c="

        /** First 16 hex digits of SHA-256 of the raw key, as the manifest's `signing.keyId` states it. */
        const val PINNED_KEY_ID = "c4ef8ec975b78dea"

        /**
         * Every runtime signing public key this app trusts, keyId -> base64 raw 32-byte key.
         *
         * Lookup is by `manifest.signing.keyId`, so map order does not matter. Today it contains
         * only the existing key; a rotation first adds the new key here in an app release, then
         * runtime releases switch to it and raise `minAppVersion`, and a later app release removes
         * the old one. See docs/SECURITY.md, "Key rotation".
         */
        val PINNED_KEYS: Map<String, String> = mapOf(PINNED_KEY_ID to PINNED_PUBLIC_KEY_BASE64)

        val PINNED_PUBLIC_KEY: ByteArray get() = Base64.getDecoder().decode(PINNED_PUBLIC_KEY_BASE64)

        /** The key ids [PINNED_KEYS] trusts; [ManifestPolicy] checks a parsed manifest against it. */
        val trustedKeyIds: Set<String> get() = PINNED_KEYS.keys

        /** Whether [keyId] names a pinned, trusted runtime signing key. */
        fun isPinnedKeyId(keyId: String): Boolean = keyId in PINNED_KEYS

        /** Decoded [PINNED_KEYS], shared by every default [ManifestVerifier]. */
        private val PINNED_PUBLIC_KEYS: Map<String, ByteArray> = parsePinnedKeys(PINNED_KEYS)

        /** The group order of Ed25519, `2^252 + 27742317777372353535851937790883648493`. */
        private val L = BigInteger.ONE.shiftLeft(252).add(BigInteger("27742317777372353535851937790883648493"))

        fun keyId(publicKey: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(publicKey).joinToString("") { "%02x".format(it) }.take(16)

        internal fun decodeSignature(file: ByteArray): ByteArray? {
            val text = file.decodeToString().filterNot { it.isWhitespace() }
            val bytes = try {
                Base64.getDecoder().decode(text)
            } catch (e: IllegalArgumentException) {
                return null
            }
            return bytes.takeIf { it.size == 64 }
        }

        /** RFC 8032 5.1.7: the second half of the signature, little-endian, must be below L. */
        internal fun isCanonicalScalar(signature: ByteArray): Boolean {
            val s = BigInteger(1, signature.copyOfRange(32, 64).reversedArray())
            return s < L
        }
    }
}

private fun parsePinnedKeys(keys: Map<String, String>): Map<String, ByteArray> {
    require(keys.isNotEmpty()) { "at least one pinned public key is required" }
    val decoded = LinkedHashMap<String, ByteArray>(keys.size)
    for ((keyId, base64) in keys) {
        val bytes = Base64.getDecoder().decode(base64)
        require(bytes.size == 32) { "an Ed25519 public key is 32 bytes" }
        require(ManifestVerifier.keyId(bytes) == keyId) {
            "keyId $keyId does not match public key (${ManifestVerifier.keyId(bytes)})"
        }
        decoded[keyId] = bytes
    }
    return decoded
}
