package com.example.domain.activation

/**
 * Payment gateway abstraction for one-time permanent AI access (150,000 Toman).
 *
 * When a verified Iranian payment gateway + server transaction verification endpoint is integrated,
 * replace [UnconfiguredTak1BillingGateway] with the live verified implementation.
 */
interface Tak1BillingGateway {
    val permanentAccessPriceToman: Long
        get() = PERMANENT_PRICE_TOMAN

    val formattedPricePersian: String
        get() = FORMATTED_PRICE_PERSIAN

    fun inspectAvailability(): Tak1BillingAvailability

    suspend fun startPermanentPurchase(phoneOrReference: String): Tak1PurchaseOutcome

    companion object {
        const val PERMANENT_PRICE_TOMAN = 150_000L
        const val FORMATTED_PRICE_PERSIAN = "۱۵۰٬۰۰۰ تومان"
        const val MSG_GATEWAY_NOT_READY = "درگاه پرداخت هنوز راه‌اندازی نشده است"
    }
}

data class Tak1BillingAvailability(
    val isReady: Boolean,
    val priceToman: Long = Tak1BillingGateway.PERMANENT_PRICE_TOMAN,
    val formattedPricePersian: String = Tak1BillingGateway.FORMATTED_PRICE_PERSIAN,
    val statusMessage: String
)

sealed interface Tak1PurchaseOutcome {
    data class NotConfigured(
        val message: String = Tak1BillingGateway.MSG_GATEWAY_NOT_READY
    ) : Tak1PurchaseOutcome

    data class PendingGatewayVerification(
        val authorityOrToken: String,
        val gatewayUrl: String
    ) : Tak1PurchaseOutcome

    data class VerifiedSuccess(
        val receiptReference: String,
        val normalizedPhone: String
    ) : Tak1PurchaseOutcome

    data class Cancelled(val reason: String) : Tak1PurchaseOutcome
    data class Failed(val errorMessage: String) : Tak1PurchaseOutcome
}

class UnconfiguredTak1BillingGateway : Tak1BillingGateway {
    override fun inspectAvailability(): Tak1BillingAvailability =
        Tak1BillingAvailability(
            isReady = false,
            statusMessage = Tak1BillingGateway.MSG_GATEWAY_NOT_READY
        )

    override suspend fun startPermanentPurchase(phoneOrReference: String): Tak1PurchaseOutcome =
        Tak1PurchaseOutcome.NotConfigured(Tak1BillingGateway.MSG_GATEWAY_NOT_READY)
}
