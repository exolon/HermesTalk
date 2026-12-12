package org.hermestalk.aac.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Provides the AES-256 secret key used by [SecureStorageCipher].
 * Decoupled so JVM unit tests can supply a standard JCA AES-256 key without AndroidKeyStore.
 */
fun interface SecretKeyProvider {
    fun getOrCreateKey(): SecretKey
}

/**
 * Hardware/OS-backed AES-256-GCM cipher using strictly standard Android & Java Cryptography
 * APIs (`AndroidKeyStore`, `KeyGenerator`, `Cipher`, `SecureRandom`) with zero third-party
 * crypto dependencies (F75 / Q31).
 */
class SecureStorageCipher private constructor(
    private val keyProvider: SecretKeyProvider,
    private val secureRandom: SecureRandom = SecureRandom()
) {
    fun encrypt(plaintext: ByteArray): ByteArray {
        val iv = ByteArray(GCM_IV_BYTES).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, keyProvider.getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plaintext)

        return ByteBuffer.allocate(ENVELOPE_MAGIC.size + iv.size + ciphertext.size)
            .put(ENVELOPE_MAGIC)
            .put(iv)
            .put(ciphertext)
            .array()
    }

    fun decrypt(envelope: ByteArray): ByteArray {
        if (!isEncryptedEnvelope(envelope)) {
            throw GeneralSecurityException("Invalid or truncated encrypted storage envelope")
        }
        val headerOffset = ENVELOPE_MAGIC.size
        val iv = envelope.copyOfRange(headerOffset, headerOffset + GCM_IV_BYTES)
        val ciphertext = envelope.copyOfRange(headerOffset + GCM_IV_BYTES, envelope.size)

        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, keyProvider.getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(ciphertext)
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val DEFAULT_KEY_ALIAS = "hermestalk_history_aes_gcm_v1"
        private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val AES_KEY_SIZE_BITS = 256
        private const val GCM_IV_BYTES = 12
        private const val GCM_TAG_BITS = 128
        private const val GCM_TAG_BYTES = GCM_TAG_BITS / 8

        // Magic header "HTE1" distinguishing encrypted blobs from legacy pre-v0.9.12 JSON
        private val ENVELOPE_MAGIC = byteArrayOf(0x48, 0x54, 0x45, 0x31)

        fun isEncryptedEnvelope(bytes: ByteArray): Boolean {
            if (bytes.size < ENVELOPE_MAGIC.size + GCM_IV_BYTES + GCM_TAG_BYTES) return false
            for (i in ENVELOPE_MAGIC.indices) {
                if (bytes[i] != ENVELOPE_MAGIC[i]) return false
            }
            return true
        }

        fun forAndroidKeyStore(alias: String = DEFAULT_KEY_ALIAS): SecureStorageCipher =
            SecureStorageCipher(AndroidKeyStoreKeyProvider(alias))

        fun forKeyProvider(keyProvider: SecretKeyProvider): SecureStorageCipher =
            SecureStorageCipher(keyProvider)

        fun forTesting(secretKey: SecretKey): SecureStorageCipher =
            SecureStorageCipher(SecretKeyProvider { secretKey })
    }
}

private class AndroidKeyStoreKeyProvider(
    private val alias: String
) : SecretKeyProvider {

    @Synchronized
    override fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(alias, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(AES_KEY_SIZE_BITS)
            // Required when passing explicit 12-byte SecureRandom IVs via GCMParameterSpec
            .setRandomizedEncryptionRequired(false)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val AES_KEY_SIZE_BITS = 256
    }
}
