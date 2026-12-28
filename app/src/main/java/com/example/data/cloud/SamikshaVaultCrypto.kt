package com.example.data.cloud

import android.content.Context
import android.util.Base64
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class VaultKeys(
    val aesKeyBytes: ByteArray,
    val hmacKeyBytes: ByteArray
) {
    fun encodeCombinedBase64(): String {
        val combined = ByteArray(64)
        System.arraycopy(aesKeyBytes, 0, combined, 0, 32)
        System.arraycopy(hmacKeyBytes, 0, combined, 32, 32)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    companion object {
        fun decodeCombinedBase64(encoded: String): VaultKeys? {
            val bytes = runCatching { Base64.decode(encoded, Base64.DEFAULT) }.getOrNull()
                ?: return null
            if (bytes.size != 64) return null
            return VaultKeys(
                aesKeyBytes = bytes.copyOfRange(0, 32),
                hmacKeyBytes = bytes.copyOfRange(32, 64)
            )
        }
    }
}

data class EncryptedEnvelope(
    val ivBase64: String,
    val ciphertextBase64: String
)

data class VaultConfigPayload(
    val version: Int = SamikshaVaultCrypto.VAULT_VERSION,
    val algorithm: String = SamikshaVaultCrypto.VAULT_ALGORITHM,
    val iterations: Int = SamikshaVaultCrypto.DEFAULT_ITERATIONS,
    val saltBase64: String,
    val verifierIvBase64: String,
    val verifierCiphertextBase64: String
)

/**
 * Zero-knowledge client-side cryptography for Samiksha cloud sync.
 *
 * 100% byte-for-byte interoperable with the Web Crypto API implementation in the Samiksha PWA:
 * - Key derivation: RFC 2898 PBKDF2-HMAC-SHA256 (250,000 iterations, 128-bit random salt, 512-bit output)
 *   - Bytes 0..31  -> AES-256-GCM encryption key
 *   - Bytes 32..63 -> HMAC-SHA256 key for opaque 32-hex-char Firestore record IDs
 * - Encryption: AES-256-GCM with random 96-bit IV per write and 128-bit authentication tag.
 */
object SamikshaVaultCrypto {
    const val VAULT_VERSION = 1
    const val VAULT_ALGORITHM = "PBKDF2-SHA256-AES-256-GCM"
    const val DEFAULT_ITERATIONS = 250_000
    const val VERIFIER_PLAINTEXT = "{\"check\":\"samiksha-vault-v1\"}"

    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val PREFS_NAME = "samiksha_e2ee_vault_cache"

    private val secureRandom = SecureRandom()

    fun generateSaltBase64(): String {
        val salt = ByteArray(SALT_BYTES)
        secureRandom.nextBytes(salt)
        return Base64.encodeToString(salt, Base64.NO_WRAP)
    }

    /**
     * Pure RFC 2898 PBKDF2-HMAC-SHA256 implemented over standard JCA HmacSHA256 so it works
     * identically on Android API 24 through API 37+ (avoiding API 26+ PBKDF2WithHmacSHA256 gap).
     */
    fun deriveKeys(passphrase: String, saltBase64: String, iterations: Int): VaultKeys {
        val salt = Base64.decode(saltBase64, Base64.DEFAULT)
        val derived = pbkdf2HmacSha256(
            password = passphrase.toByteArray(Charsets.UTF_8),
            salt = salt,
            iterations = iterations,
            dkLen = 64
        )
        return VaultKeys(
            aesKeyBytes = derived.copyOfRange(0, 32),
            hmacKeyBytes = derived.copyOfRange(32, 64)
        )
    }

    private fun pbkdf2HmacSha256(
        password: ByteArray,
        salt: ByteArray,
        iterations: Int,
        dkLen: Int
    ): ByteArray {
        val hLen = 32
        val blocks = (dkLen + hLen - 1) / hLen
        val out = ByteArray(blocks * hLen)
        val mac = Mac.getInstance("HmacSHA256")
        val keySpec = SecretKeySpec(password, "HmacSHA256")
        mac.init(keySpec)

        val saltPlusIndex = ByteArray(salt.size + 4)
        System.arraycopy(salt, 0, saltPlusIndex, 0, salt.size)

        for (blockIdx in 1..blocks) {
            ByteBuffer.wrap(saltPlusIndex, salt.size, 4).putInt(blockIdx)
            var u = mac.doFinal(saltPlusIndex)
            val t = u.copyOf()
            for (i in 2..iterations) {
                u = mac.doFinal(u)
                for (j in 0 until hLen) {
                    t[j] = (t[j].toInt() xor u[j].toInt()).toByte()
                }
            }
            System.arraycopy(t, 0, out, (blockIdx - 1) * hLen, hLen)
        }
        return out.copyOf(dkLen)
    }

    fun encryptUtf8(aesKeyBytes: ByteArray, plaintext: String): EncryptedEnvelope {
        val iv = ByteArray(IV_BYTES)
        secureRandom.nextBytes(iv)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val keySpec = SecretKeySpec(aesKeyBytes, "AES")
        cipher.init(Cipher.ENCRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return EncryptedEnvelope(
            ivBase64 = Base64.encodeToString(iv, Base64.NO_WRAP),
            ciphertextBase64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        )
    }

    fun decryptUtf8(aesKeyBytes: ByteArray, ivBase64: String, ciphertextBase64: String): String? {
        return try {
            val iv = Base64.decode(ivBase64, Base64.DEFAULT)
            val ciphertext = Base64.decode(ciphertextBase64, Base64.DEFAULT)
            if (iv.size != IV_BYTES || ciphertext.size < 16) return null
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val keySpec = SecretKeySpec(aesKeyBytes, "AES")
            cipher.init(Cipher.DECRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_BITS, iv))
            val plain = cipher.doFinal(ciphertext)
            String(plain, Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    fun verifyKeysAgainstConfig(keys: VaultKeys, config: VaultConfigPayload): Boolean {
        val decrypted = decryptUtf8(
            aesKeyBytes = keys.aesKeyBytes,
            ivBase64 = config.verifierIvBase64,
            ciphertextBase64 = config.verifierCiphertextBase64
        )
        return decrypted == VERIFIER_PLAINTEXT
    }

    /**
     * Produces a deterministic opaque 32-char lowercase hex Firestore document ID using HMAC-SHA256.
     * Prevents Firestore Console admins from learning which dates or categories exist.
     */
    fun deriveOpaqueRecordId(hmacKeyBytes: ByteArray, logicalKey: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(hmacKeyBytes, "HmacSHA256"))
        val digest = mac.doFinal(logicalKey.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(32)
        for (i in 0 until 16) {
            val b = digest[i].toInt() and 0xFF
            sb.append(HEX_CHARS[b ushr 4])
            sb.append(HEX_CHARS[b and 0x0F])
        }
        return sb.toString()
    }

    fun saveCachedKeys(context: Context, uid: String, saltBase64: String, keys: VaultKeys) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString("key_$uid", keys.encodeCombinedBase64())
            .putString("salt_$uid", saltBase64)
            .apply()
    }

    fun loadCachedKeys(context: Context, uid: String, expectedSaltBase64: String): VaultKeys? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val storedSalt = prefs.getString("salt_$uid", null) ?: return null
        if (storedSalt != expectedSaltBase64) return null
        val encoded = prefs.getString("key_$uid", null) ?: return null
        return VaultKeys.decodeCombinedBase64(encoded)
    }

    fun clearCachedKeys(context: Context, uid: String?) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        if (uid != null) {
            editor.remove("key_$uid").remove("salt_$uid")
        } else {
            editor.clear()
        }
        editor.apply()
    }

    private const val HEX_CHARS = "0123456789abcdef"
}
