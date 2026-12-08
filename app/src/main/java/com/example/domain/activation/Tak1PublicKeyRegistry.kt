package com.example.domain.activation

import android.util.Base64
import java.security.KeyFactory
import java.security.interfaces.ECPublicKey
import java.security.spec.X509EncodedKeySpec

/**
 * Embedded TAK1 public key registry used exclusively for offline ECDSA P-256 signature verification.
 *
 * SECURITY INVARIANT:
 * - Only X.509 SubjectPublicKeyInfo public keys belong in this file.
 * - The Owner's ECDSA private signing key MUST remain strictly offline on the Owner's Windows workstation
 *   and MUST NEVER be stored in this repository, APK, AAB, resources, assets, or logs.
 */
object Tak1PublicKeyRegistry {

    const val ACTIVE_KEY_VERSION: Int = 1

    /**
     * X.509 DER SubjectPublicKeyInfo (EC secp256r1) encoded as Base64 for keyVersion = 1.
     * Replace with the public key exported from `tools/tak1-owner-keygen` before building release APKs/AABs.
     */
    // BEGIN_TAK1_PUBLIC_KEY_V1
    const val OWNER_PUBLIC_KEY_V1_BASE64: String =
        "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAES3mxOsbI+PXE0kIvLDUdBBwedwISR/84h+o4fh1z6RcN/ZulrMfXSWgGcq2KxbqnztHp9wO/bhBg10YTLBotPw=="
    // END_TAK1_PUBLIC_KEY_V1

    fun decodePublicKey(base64X509: String): ECPublicKey {
        val raw = try {
            Base64.decode(base64X509.trim(), Base64.DEFAULT)
        } catch (_: Throwable) {
            java.util.Base64.getDecoder().decode(base64X509.trim())
        }
        val keySpec = X509EncodedKeySpec(raw)
        val kf = KeyFactory.getInstance("EC")
        return kf.generatePublic(keySpec) as ECPublicKey
    }

    fun fromBase64Map(base64ByVersion: Map<Int, String>): Map<Int, ECPublicKey> =
        base64ByVersion.mapValues { (_, b64) -> decodePublicKey(b64) }

    fun defaultPublicKeys(): Map<Int, ECPublicKey> =
        fromBase64Map(
            mapOf(
                1 to OWNER_PUBLIC_KEY_V1_BASE64
            )
        )
}
