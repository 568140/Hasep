package com.calculator.vault.core

import android.util.Base64
import com.calculator.vault.data.AppLimits
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class IdentityKeyPairData(
    val privateKey: PrivateKey,
    val publicKeySpki: String,
    val keyFingerprint: String
)

data class WrappedKeyData(
    val wrappedPrivateKey: String,
    val wrapIv: String,
    val wrapSalt: String
)

data class PinHashData(
    val hash: String,
    val salt: String,
    val iterations: Int
)

data class EncryptedEnvelope(
    val ciphertext: String,
    val iv: String
)

/**
 * 100% wire-compatible with src/crypto/e2ee.ts (Web Crypto API):
 * - ECDH P-256 (secp256r1) SPKI/PKCS#8 keys
 * - PBKDF2-HMAC-SHA256 (210,000 iterations) secret code hashing & wrapping
 * - HKDF-SHA256 ("calc_e2ee_v1:$convId", "message-encryption-key")
 * - AES-GCM-256 (12-byte IV, 128-bit auth tag)
 */
object E2eeCrypto {
    private const val FACTORY_DIGEST = "NABexo9QupcKcN/YTQjWQPfb9dfZSjt73lq6AaWhCHw="
    private const val FACTORY_PREFIX = "cv_factory_v1:"
    private const val GCM_TAG_BITS = 128
    private const val IV_LEN = 12
    private const val SALT_LEN = 16
    private val secureRandom = SecureRandom()
    private val secretExprRegex = Regex("^[0-9+\\-*/.%]+$")

    private fun toB64(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)
    private fun fromB64(b64: String): ByteArray = Base64.decode(b64, Base64.DEFAULT)

    private fun randomBytes(len: Int): ByteArray = ByteArray(len).also { secureRandom.nextBytes(it) }

    private fun constantTimeEqual(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) diff = diff or (a[i].code xor b[i].code)
        return diff == 0
    }

    fun normalizeSecretExpression(raw: String): String =
        raw.trim()
            .replace("÷", "/")
            .replace("×", "*")
            .replace("−", "-")
            .replace("=", "")
            .replace(Regex("\\s+"), "")

    fun formatExpressionDisplay(raw: String): String =
        normalizeSecretExpression(raw)
            .replace("/", "÷")
            .replace("*", "×")
            .replace("-", "−")

    fun isValidSecretExpression(raw: String): Boolean {
        val normalized = normalizeSecretExpression(raw)
        return normalized.length in 3..32 && secretExprRegex.matches(normalized)
    }

    fun matchesFactoryDefaultCode(rawExpr: String): Boolean {
        val normalized = normalizeSecretExpression(rawExpr)
        if (normalized.isEmpty()) return false
        val digest = MessageDigest.getInstance("SHA-256")
            .digest((FACTORY_PREFIX + normalized).toByteArray(StandardCharsets.UTF_8))
        return constantTimeEqual(toB64(digest), FACTORY_DIGEST)
    }

    private fun derivePbkdf2Bits(secretExpr: String, salt: ByteArray, iterations: Int): ByteArray {
        val normalized = normalizeSecretExpression(secretExpr)
        val spec = PBEKeySpec(normalized.toCharArray(), salt, iterations, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    fun hashSecretCode(
        secretExpr: String,
        existingSalt: String? = null,
        iterations: Int = AppLimits.PBKDF2_ROUNDS
    ): PinHashData {
        val saltBytes = existingSalt?.let { fromB64(it) } ?: randomBytes(SALT_LEN)
        val bits = derivePbkdf2Bits(secretExpr, saltBytes, iterations)
        return PinHashData(
            hash = toB64(bits),
            salt = toB64(saltBytes),
            iterations = iterations
        )
    }

    fun verifySecretCode(
        secretExpr: String,
        expectedHash: String,
        salt: String,
        iterations: Int
    ): Boolean {
        if (normalizeSecretExpression(secretExpr).isEmpty()) return false
        val computed = hashSecretCode(secretExpr, salt, iterations)
        return constantTimeEqual(computed.hash, expectedHash)
    }

    private fun digestToBlocks(bytes: ByteArray, blockCount: Int): String {
        val parts = mutableListOf<String>()
        for (i in 0 until blockCount) {
            val offset = (i * 2) % (bytes.size - 1).coerceAtLeast(1)
            val b0 = bytes[offset].toInt() and 0xFF
            val b1 = bytes[offset + 1].toInt() and 0xFF
            val num = ((b0 shl 8) or b1) % 10000
            parts.add("%04d".format(num))
        }
        return parts.joinToString(" ")
    }

    fun computePublicFingerprint(publicKeySpki: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(fromB64(publicKeySpki))
        return digestToBlocks(digest, 4)
    }

    fun computeSafetyNumber(myPubSpki: String, peerPubSpki: String): String {
        val pair = listOf(myPubSpki, peerPubSpki).sorted().joinToString("|")
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(pair.toByteArray(StandardCharsets.UTF_8))
        return digestToBlocks(digest, 6)
    }

    fun generateIdentityKeyPair(): IdentityKeyPairData {
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"), secureRandom)
        val pair: KeyPair = kpg.generateKeyPair()
        val spki = toB64(pair.public.encoded)
        val fp = computePublicFingerprint(spki)
        return IdentityKeyPairData(pair.private, spki, fp)
    }

    fun wrapPrivateKey(
        privateKey: PrivateKey,
        secretExpr: String,
        iterations: Int = AppLimits.PBKDF2_ROUNDS
    ): WrappedKeyData {
        val pkcs8 = privateKey.encoded
        val salt = randomBytes(SALT_LEN)
        val iv = randomBytes(IV_LEN)
        val keyBytes = derivePbkdf2Bits(secretExpr, salt, iterations)
        val key = SecretKeySpec(keyBytes, "AES")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val encrypted = cipher.doFinal(pkcs8)
        return WrappedKeyData(
            wrappedPrivateKey = toB64(encrypted),
            wrapIv = toB64(iv),
            wrapSalt = toB64(salt)
        )
    }

    fun unwrapPrivateKey(
        wrappedPrivateKey: String,
        wrapIv: String,
        wrapSalt: String,
        secretExpr: String,
        iterations: Int = AppLimits.PBKDF2_ROUNDS
    ): PrivateKey {
        val keyBytes = derivePbkdf2Bits(secretExpr, fromB64(wrapSalt), iterations)
        val key = SecretKeySpec(keyBytes, "AES")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, fromB64(wrapIv)))
        val pkcs8 = cipher.doFinal(fromB64(wrappedPrivateKey))
        val kf = KeyFactory.getInstance("EC")
        return kf.generatePrivate(PKCS8EncodedKeySpec(pkcs8))
    }

    private fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int = 32): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(if (salt.isEmpty()) ByteArray(32) else salt, "HmacSHA256"))
        val prk = mac.doFinal(ikm)

        val result = ByteArray(length)
        var t = ByteArray(0)
        var offset = 0
        var counter = 1
        while (offset < length) {
            val expandMac = Mac.getInstance("HmacSHA256")
            expandMac.init(SecretKeySpec(prk, "HmacSHA256"))
            expandMac.update(t)
            expandMac.update(info)
            expandMac.update(counter.toByte())
            t = expandMac.doFinal()
            val copyLen = (length - offset).coerceAtMost(t.size)
            System.arraycopy(t, 0, result, offset, copyLen)
            offset += copyLen
            counter++
        }
        return result
    }

    fun deriveConversationKey(
        myPrivateKey: PrivateKey,
        peerPublicKeySpki: String,
        conversationId: String
    ): SecretKey {
        val kf = KeyFactory.getInstance("EC")
        val peerPub = kf.generatePublic(X509EncodedKeySpec(fromB64(peerPublicKeySpki)))
        val ka = KeyAgreement.getInstance("ECDH")
        ka.init(myPrivateKey)
        ka.doPhase(peerPub, true)
        val shared = ka.generateSecret()

        val salt = "calc_e2ee_v1:$conversationId".toByteArray(StandardCharsets.UTF_8)
        val info = "message-encryption-key".toByteArray(StandardCharsets.UTF_8)
        val derived = hkdfSha256(shared, salt, info, 32)
        return SecretKeySpec(derived, "AES")
    }

    fun encryptMessageText(aesKey: SecretKey, plaintext: String): EncryptedEnvelope {
        val iv = randomBytes(IV_LEN)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, aesKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        val encrypted = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
        return EncryptedEnvelope(toB64(encrypted), toB64(iv))
    }

    fun decryptMessageText(aesKey: SecretKey, ciphertext: String, iv: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, aesKey, GCMParameterSpec(GCM_TAG_BITS, fromB64(iv)))
        val decrypted = cipher.doFinal(fromB64(ciphertext))
        return String(decrypted, StandardCharsets.UTF_8)
    }

    fun packEncryptedReaction(aesKey: SecretKey, emoji: String): String {
        val env = encryptMessageText(aesKey, emoji)
        return "${env.iv}:${env.ciphertext}"
    }

    fun unpackEncryptedReaction(aesKey: SecretKey, packed: String): String? {
        val idx = packed.indexOf(':')
        if (idx <= 0 || idx >= packed.lastIndex) return null
        val iv = packed.substring(0, idx)
        val ct = packed.substring(idx + 1)
        return runCatching { decryptMessageText(aesKey, ct, iv) }.getOrNull()
    }
}
