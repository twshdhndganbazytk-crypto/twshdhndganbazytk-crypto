package com.example.domain.activation

import com.example.utilities.JalaliCalendar
import com.example.utilities.PersianTextUtils
import java.util.Calendar

enum class Tak1BillingErrorKind {
    NOT_CONFIGURED,
    NO_INTERNET,
    MYKET_UNAVAILABLE,
    PRODUCT_UNAVAILABLE,
    BILLING_DISCONNECTED,
    SIGNATURE_INVALID,
    SKU_MISMATCH,
    PURCHASE_PENDING,
    FAILED
}

data class Tak1ProductDetails(
    val productId: String,
    val title: String,
    val description: String,
    val priceFormatted: String?,
    val currencyCode: String? = null
)

data class Tak1VerifiedPurchaseReceipt(
    val internalReceiptId: String = "",
    val productName: String = DEFAULT_PRODUCT_NAME,
    val purchaseTypeLabel: String = DEFAULT_PURCHASE_TYPE,
    val productId: String,
    val orderId: String? = null,
    val purchaseToken: String? = null,
    val purchaseTimeMillis: Long? = null,
    val amountDisplay: String? = null,
    val currencyDisplay: String? = null,
    val storeName: String = DEFAULT_STORE_NAME,
    val statusLabel: String = DEFAULT_STATUS_LABEL,
    val accessStatusLabel: String = DEFAULT_ACCESS_STATUS_LABEL,
    val developerPayload: String? = null,
    val originalJson: String = "",
    val signature: String = "",
    val verifiedAtMillis: Long = System.currentTimeMillis()
) {
    val uniquePurchaseKey: String
        get() = purchaseToken?.takeIf { it.isNotBlank() }
            ?: orderId?.takeIf { it.isNotBlank() }
            ?: "${productId}_${purchaseTimeMillis ?: verifiedAtMillis}"

    val effectiveInternalReceiptId: String
        get() = internalReceiptId.takeIf { it.isNotBlank() }
            ?: generateInternalReceiptId(uniquePurchaseKey, verifiedAtMillis)

    val amountWithCurrencyDisplay: String?
        get() {
            val amount = amountDisplay?.trim().orEmpty()
            if (amount.isEmpty()) return null
            val currency = currencyDisplay?.trim().orEmpty()
            return if (currency.isEmpty() || amount.contains(currency)) {
                amount
            } else {
                "$amount $currency"
            }
        }

    fun formattedJalaliDatePersian(usePersianDigits: Boolean = true): String? {
        val ts = purchaseTimeMillis?.takeIf { it > 0L } ?: return null
        val cal = Calendar.getInstance().apply { timeInMillis = ts }
        val jalali = JalaliCalendar.gregorianToJalali(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
        return PersianTextUtils.toPersianDigits(jalali.formatNumeric(persianDigits = false), usePersianDigits)
    }

    fun formattedTimePersian(usePersianDigits: Boolean = true): String? {
        val ts = purchaseTimeMillis?.takeIf { it > 0L } ?: return null
        val cal = Calendar.getInstance().apply { timeInMillis = ts }
        val raw = "%02d:%02d:%02d".format(
            cal.get(Calendar.HOUR_OF_DAY),
            cal.get(Calendar.MINUTE),
            cal.get(Calendar.SECOND)
        )
        return PersianTextUtils.toPersianDigits(raw, usePersianDigits)
    }

    fun formattedJalaliDateTimePersian(usePersianDigits: Boolean = true): String? {
        val ts = purchaseTimeMillis?.takeIf { it > 0L } ?: return null
        val cal = Calendar.getInstance().apply { timeInMillis = ts }
        val jalali = JalaliCalendar.gregorianToJalali(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val raw = "%s - %02d:%02d".format(jalali.formatNumeric(persianDigits = false), hour, minute)
        return PersianTextUtils.toPersianDigits(raw, usePersianDigits)
    }

    companion object {
        const val DEFAULT_PRODUCT_NAME = "هوش مصنوعی همراه تک۱"
        const val DEFAULT_PURCHASE_TYPE = "دائمی و غیرمصرفی"
        const val DEFAULT_STORE_NAME = "مایکت"
        const val DEFAULT_STATUS_LABEL = "پرداخت موفق و تأییدشده"
        const val DEFAULT_ACCESS_STATUS_LABEL = "دائمی و فعال"

        fun generateInternalReceiptId(uniqueKey: String, timestampMillis: Long): String {
            val digest = java.security.MessageDigest.getInstance("SHA-256")
                .digest("$uniqueKey|$timestampMillis".toByteArray(Charsets.UTF_8))
            val hex = digest.take(5).joinToString("") { "%02X".format(it) }
            return "TAK1-RC-$hex"
        }
    }
}

data class Tak1BillingAvailability(
    val isConfigured: Boolean,
    val isReady: Boolean,
    val isLoadingProduct: Boolean = false,
    val isTestMode: Boolean = false,
    val productDetails: Tak1ProductDetails? = null,
    val statusMessage: String,
    val errorKind: Tak1BillingErrorKind? = null,
    val configurationIssues: List<String> = emptyList()
)

sealed interface Tak1ProductFetchOutcome {
    data class Loaded(
        val productDetails: Tak1ProductDetails,
        val availability: Tak1BillingAvailability
    ) : Tak1ProductFetchOutcome

    data class NotConfigured(
        val message: String,
        val availability: Tak1BillingAvailability
    ) : Tak1ProductFetchOutcome

    data class Failed(
        val kind: Tak1BillingErrorKind,
        val message: String,
        val availability: Tak1BillingAvailability
    ) : Tak1ProductFetchOutcome
}

sealed interface Tak1PurchaseOutcome {
    data class NotConfigured(
        val message: String = Tak1BillingGateway.MSG_GATEWAY_NOT_READY
    ) : Tak1PurchaseOutcome

    data class PendingVerification(
        val message: String = Tak1BillingGateway.MSG_PURCHASE_PENDING
    ) : Tak1PurchaseOutcome

    data class VerifiedSuccess(
        val receipt: Tak1VerifiedPurchaseReceipt
    ) : Tak1PurchaseOutcome

    data class AlreadyOwnedRestored(
        val receipt: Tak1VerifiedPurchaseReceipt
    ) : Tak1PurchaseOutcome

    data class Cancelled(val reason: String) : Tak1PurchaseOutcome

    data class Failed(
        val kind: Tak1BillingErrorKind = Tak1BillingErrorKind.FAILED,
        val errorMessage: String
    ) : Tak1PurchaseOutcome
}

/**
 * Payment gateway abstraction for one-time permanent Non-Consumable Myket In-App Purchase.
 * Never invents prices, order IDs, tokens, or unverified purchase approvals.
 */
interface Tak1BillingGateway {
    fun inspectAvailability(): Tak1BillingAvailability

    suspend fun fetchProductDetails(): Tak1ProductFetchOutcome

    suspend fun startPermanentPurchase(phoneOrReference: String = ""): Tak1PurchaseOutcome

    suspend fun restoreExistingPurchases(): Tak1PurchaseOutcome? = null

    companion object {
        const val MSG_GATEWAY_NOT_READY =
            "تنظیمات محصول مایکت (شناسه محصول یا کلید عمومی RSA) در برنامه کامل نشده است."
        const val MSG_PURCHASE_PENDING =
            "پرداخت شما در انتظار تأیید است."
    }
}

class UnconfiguredTak1BillingGateway(
    private val reason: String = Tak1BillingGateway.MSG_GATEWAY_NOT_READY
) : Tak1BillingGateway {
    override fun inspectAvailability(): Tak1BillingAvailability =
        Tak1BillingAvailability(
            isConfigured = false,
            isReady = false,
            productDetails = null,
            statusMessage = reason,
            errorKind = Tak1BillingErrorKind.NOT_CONFIGURED,
            configurationIssues = listOf(
                "شناسه محصول (TAK1_MYKET_PRODUCT_ID) و کلید عمومی RSA برنامه (TAK1_MYKET_PUBLIC_KEY) را از پنل توسعه‌دهندگان مایکت در Secrets یا .env تنظیم کنید."
            )
        )

    override suspend fun fetchProductDetails(): Tak1ProductFetchOutcome {
        val availability = inspectAvailability()
        return Tak1ProductFetchOutcome.NotConfigured(reason, availability)
    }

    override suspend fun startPermanentPurchase(phoneOrReference: String): Tak1PurchaseOutcome =
        Tak1PurchaseOutcome.NotConfigured(reason)
}
