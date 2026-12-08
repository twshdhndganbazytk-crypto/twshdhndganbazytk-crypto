package com.example.domain.activation

import java.security.Signature
import java.security.interfaces.ECPublicKey

enum class Tak1VerificationError {
    FORMAT_ERROR,
    INVALID_OR_MISMATCHED_CODE,
    COOLDOWN_ACTIVE
}

sealed interface Tak1VerificationResult {
    data class Valid(
        val normalizedPhone: String,
        val canonicalCode: String,
        val payload: Tak1ActivationPayload
    ) : Tak1VerificationResult

    data class Invalid(
        val error: Tak1VerificationError,
        val userMessage: String
    ) : Tak1VerificationResult
}

/**
 * Offline cryptographic verifier for TAK1 AI permanent activation tokens.
 * Uses ECDSA with P-256 (secp256r1 / SHA256withECDSA) across all Android API levels >= 24.
 */
class Tak1ActivationVerifier(
    private val publicKeysByVersion: Map<Int, ECPublicKey> = Tak1PublicKeyRegistry.defaultPublicKeys(),
    private val nowEpochSecondsProvider: () -> Long = { System.currentTimeMillis() / 1000L }
) {

    fun verify(rawPhone: String, rawCode: String): Tak1VerificationResult {
        val normalizedPhone = Tak1PhoneNormalizer.normalize(rawPhone)
        val trimmedCode = rawCode.trim()
        if (normalizedPhone == null || trimmedCode.isEmpty()) {
            return Tak1VerificationResult.Invalid(
                error = Tak1VerificationError.FORMAT_ERROR,
                userMessage = MSG_FORMAT_ERROR
            )
        }

        val parsed = Tak1ActivationTokenCodec.parse(trimmedCode)
            ?: return Tak1VerificationResult.Invalid(
                error = Tak1VerificationError.FORMAT_ERROR,
                userMessage = MSG_FORMAT_ERROR
            )

        val payload = parsed.payload
        val publicKey = publicKeysByVersion[payload.keyVersion]
            ?: return Tak1VerificationResult.Invalid(
                error = Tak1VerificationError.INVALID_OR_MISMATCHED_CODE,
                userMessage = MSG_INVALID_OR_MISMATCHED
            )

        val signatureValid = try {
            val verifier = Signature.getInstance(SIGNATURE_ALGORITHM)
            verifier.initVerify(publicKey)
            verifier.update(parsed.payloadBytes)
            verifier.verify(parsed.signatureBytes)
        } catch (_: Throwable) {
            false
        }

        if (!signatureValid) {
            return Tak1VerificationResult.Invalid(
                error = Tak1VerificationError.INVALID_OR_MISMATCHED_CODE,
                userMessage = MSG_INVALID_OR_MISMATCHED
            )
        }

        // Strict claim checks after cryptographic signature verification
        if (payload.product != Tak1ActivationTokenCodec.PRODUCT_ID ||
            payload.access != Tak1ActivationTokenCodec.ACCESS_PERMANENT_AI ||
            payload.phone != normalizedPhone
        ) {
            return Tak1VerificationResult.Invalid(
                error = Tak1VerificationError.INVALID_OR_MISMATCHED_CODE,
                userMessage = MSG_INVALID_OR_MISMATCHED
            )
        }

        // Sanity bound on issuance timestamp (allow up to +48h clock skew; reject invalid epoch <= 2024)
        val nowEpoch = nowEpochSecondsProvider()
        if (payload.issuedAtEpochSeconds < MIN_VALID_ISSUED_EPOCH_SECONDS ||
            payload.issuedAtEpochSeconds > nowEpoch + MAX_CLOCK_SKEW_SECONDS
        ) {
            return Tak1VerificationResult.Invalid(
                error = Tak1VerificationError.INVALID_OR_MISMATCHED_CODE,
                userMessage = MSG_INVALID_OR_MISMATCHED
            )
        }

        return Tak1VerificationResult.Valid(
            normalizedPhone = normalizedPhone,
            canonicalCode = parsed.canonicalCode,
            payload = payload
        )
    }

    companion object {
        const val SIGNATURE_ALGORITHM = "SHA256withECDSA"
        private const val MIN_VALID_ISSUED_EPOCH_SECONDS = 1_704_067_200L // 2024-01-01T00:00:00Z
        private const val MAX_CLOCK_SKEW_SECONDS = 48L * 3600L

        const val MSG_SUCCESS =
            "فعال‌سازی هوش مصنوعی TAK1 با موفقیت انجام شد. دسترسی دائمی شما فعال است."
        const val MSG_INVALID_OR_MISMATCHED =
            "کد فعال‌سازی معتبر نیست یا برای این شماره تلفن صادر نشده است."
        const val MSG_COOLDOWN_ACTIVE =
            "برای تلاش مجدد، لطفاً تا پایان زمان شمارش معکوس صبر کنید."
        const val MSG_FORMAT_ERROR =
            "شماره تلفن یا کد واردشده صحیح نیست."
    }
}
