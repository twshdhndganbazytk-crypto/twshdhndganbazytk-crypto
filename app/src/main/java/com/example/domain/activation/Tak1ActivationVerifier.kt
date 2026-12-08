package com.example.domain.activation

enum class Tak1VerificationError {
    FORMAT_ERROR,
    INVALID_OR_MISMATCHED_CODE,
    COOLDOWN_ACTIVE
}

sealed interface Tak1VerificationResult {
    data class Valid(
        val normalizedPhone: String,
        val localPhone11: String,
        val canonicalCode: String
    ) : Tak1VerificationResult

    data class Invalid(
        val error: Tak1VerificationError,
        val userMessage: String
    ) : Tak1VerificationResult
}

/**
 * Offline verifier for TAK1 AI permanent activation codes.
 * Strictly requires an 11-digit mobile number (`09xxxxxxxxx`) and a 10-digit code
 * (odd positions 1,3,5,7,9,11 + last 4 digits, no prefix/suffix/symbols).
 */
class Tak1ActivationVerifier {

    fun verify(rawPhone: String, rawCode: String): Tak1VerificationResult {
        val localPhone11 = Tak1ActivationCodeGenerator.normalizeMobile11Digits(rawPhone)
        val normalizedEnteredCode = Tak1ActivationCodeGenerator.normalizeEnteredCode(rawCode)

        if (localPhone11 == null || normalizedEnteredCode == null) {
            return Tak1VerificationResult.Invalid(
                error = Tak1VerificationError.FORMAT_ERROR,
                userMessage = MSG_FORMAT_ERROR
            )
        }

        val expectedCode = Tak1ActivationCodeGenerator.generateCodeForPhone(localPhone11)
            ?: return Tak1VerificationResult.Invalid(
                error = Tak1VerificationError.FORMAT_ERROR,
                userMessage = MSG_FORMAT_ERROR
            )

        if (!Tak1ActivationCodeGenerator.constantTimeEquals(expectedCode, normalizedEnteredCode)) {
            return Tak1VerificationResult.Invalid(
                error = Tak1VerificationError.INVALID_OR_MISMATCHED_CODE,
                userMessage = MSG_INVALID_OR_MISMATCHED
            )
        }

        val canonical98 = "98${localPhone11.substring(1)}"
        return Tak1VerificationResult.Valid(
            normalizedPhone = canonical98,
            localPhone11 = localPhone11,
            canonicalCode = expectedCode
        )
    }

    companion object {
        const val MSG_SUCCESS =
            "فعال‌سازی هوش مصنوعی TAK1 با موفقیت انجام شد. دسترسی دائمی شما فعال است."
        const val MSG_INVALID_OR_MISMATCHED =
            "کد فعال‌سازی معتبر نیست یا برای این شماره تلفن صادر نشده است."
        const val MSG_COOLDOWN_ACTIVE =
            "برای تلاش مجدد، لطفاً تا پایان زمان شمارش معکوس صبر کنید."
        const val MSG_FORMAT_ERROR =
            "شماره موبایل باید دقیقاً ۱۱ رقم و کد فعال‌سازی دقیقاً ۱۰ رقم (بدون فاصله یا علامت) باشد."
    }
}
