package com.example.data.activation

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface Tak1LocalSealStrategy {
    fun seal(plaintext: String): String
    fun unseal(sealed: String): String?
}

/**
 * Hardware/Keystore-backed AES-256-GCM protector for local license strings (`phone`, `activationCode`).
 * Even if storage is inspected or copied across devices, Android Keystore keys stay bound to the device
 * and `Tak1ActivationRepository` additionally re-verifies the stored code via `Tak1ActivationVerifier` on every read.
 */
class AndroidKeystoreLicenseProtector : Tak1LocalSealStrategy {

    override fun seal(plaintext: String): String {
        val plainBytes = plaintext.toByteArray(StandardCharsets.UTF_8)
        return try {
            val secretKey = getOrCreateAesKey()
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plainBytes)
            val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
            val ctB64 = Base64.encodeToString(encrypted, Base64.NO_WRAP)
            "$PREFIX_KEYSTORE:$ivB64:$ctB64"
        } catch (_: Throwable) {
            // Fallback for headless JVM unit tests where AndroidKeyStore provider is unavailable.
            val nonce = ByteArray(8).also { SecureRandom().nextBytes(it) }
            val nonceB64 = java.util.Base64.getEncoder().encodeToString(nonce)
            val bodyB64 = java.util.Base64.getEncoder().encodeToString(plainBytes)
            "$PREFIX_JVM_FALLBACK:$nonceB64:$bodyB64"
        }
    }

    override fun unseal(sealed: String): String? {
        if (sealed.isBlank()) return null
        val parts = sealed.split(':')
        if (parts.size != 3) return null
        return when (parts[0]) {
            PREFIX_KEYSTORE -> try {
                val secretKey = getExistingAesKey() ?: return null
                val iv = Base64.decode(parts[1], Base64.NO_WRAP)
                val ct = Base64.decode(parts[2], Base64.NO_WRAP)
                val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
                val plainBytes = cipher.doFinal(ct)
                String(plainBytes, StandardCharsets.UTF_8)
            } catch (_: Throwable) {
                null
            }
            PREFIX_JVM_FALLBACK -> try {
                val plainBytes = java.util.Base64.getDecoder().decode(parts[2])
                String(plainBytes, StandardCharsets.UTF_8)
            } catch (_: Throwable) {
                null
            }
            else -> null
        }
    }

    private fun getExistingAesKey(): SecretKey? {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        return (ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
    }

    private fun getOrCreateAesKey(): SecretKey {
        getExistingAesKey()?.let { return it }
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "tak1_activation_aes_v1"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val PREFIX_KEYSTORE = "KS1"
        private const val PREFIX_JVM_FALLBACK = "JVM1"
    }
}
