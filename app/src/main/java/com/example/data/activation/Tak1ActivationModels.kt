package com.example.data.activation

enum class Tak1ActivationType(val code: String, val persianLabel: String) {
    NONE("NONE", "غیرفعال"),
    FREE_REDBANK_REFERRAL("FREE_REDBANK_REFERRAL", "فعال‌سازی رایگان (معرف ردبانک)"),
    PAID_PERMANENT("PAID_PERMANENT", "خرید دائمی");

    companion object {
        fun fromCode(code: String?): Tak1ActivationType =
            entries.firstOrNull { it.code == code } ?: NONE
    }
}

enum class Tak1FreeRequestStatus(val code: String, val persianLabel: String) {
    NOT_SUBMITTED("NOT_SUBMITTED", "درخواست هنوز ثبت نشده است."),
    EMAIL_READY("EMAIL_READY", "ایمیل برای ارسال آماده است."),
    WAITING_OWNER_REVIEW("WAITING_OWNER_REVIEW", "منتظر بررسی مالک TAK1."),
    APPROVED("APPROVED", "درخواست تأیید شد."),
    REJECTED("REJECTED", "درخواست رد شد."),
    CODE_RECEIVED("CODE_RECEIVED", "کد فعال‌سازی دریافت شد."),
    ACTIVATED("ACTIVATED", "فعال‌سازی موفق بود.");

    companion object {
        fun fromCode(code: String?): Tak1FreeRequestStatus =
            entries.firstOrNull { it.code == code } ?: NOT_SUBMITTED
    }
}

data class Tak1ActivationState(
    val isActivated: Boolean = false,
    val activationType: Tak1ActivationType = Tak1ActivationType.NONE,
    val activatedPhone: String? = null,
    val maskedPhone: String? = null,
    val activatedAtEpochSeconds: Long? = null,
    val tokenId: String? = null,
    val keyVersion: Int? = null,
    val cooldownRemainingSeconds: Int = 0,
    val freeRequestStatus: Tak1FreeRequestStatus = Tak1FreeRequestStatus.NOT_SUBMITTED,
    val freeRequestName: String = "",
    val freeRequestPhone: String = "",
    val freeRequestUpdatedAtMillis: Long = 0L
)

sealed interface Tak1ActivationAttemptResult {
    data class Activated(
        val state: Tak1ActivationState,
        val message: String
    ) : Tak1ActivationAttemptResult

    data class CooldownActive(
        val remainingSeconds: Int,
        val message: String
    ) : Tak1ActivationAttemptResult

    data class Failed(
        val reason: String,
        val isFormatError: Boolean,
        val cooldownRemainingSeconds: Int
    ) : Tak1ActivationAttemptResult
}
