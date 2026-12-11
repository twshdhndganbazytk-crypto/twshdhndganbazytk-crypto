package com.example.domain.activation

import android.content.Context
import android.util.Base64
import ir.myket.billingclient.IabHelper
import ir.myket.billingclient.util.Purchase
import ir.myket.billingclient.util.SkuDetails
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.UUID

/**
 * Sandbox / Test wrapper around [MyketTak1BillingGateway].
 *
 * When [forceTestMode] is enabled, simulates Myket product pricing and an RSA-signed
 * non-consumable purchase locally without launching the Myket app or charging real money,
 * allowing full end-to-end preview of [com.example.features.activation.Tak1DigitalReceiptScreen]
 * and purchase history persistence.
 */
class SandboxMyketTak1BillingGateway(
    context: Context,
    private val delegate: Tak1BillingGateway,
    private val forceTestMode: Boolean = true
) : Tak1BillingGateway {

    private val appContext = context.applicationContext
    private val prefs by lazy {
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val sandboxKeyPair: KeyPair by lazy {
        KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    }

    private val sandboxPublicKeyBase64: String by lazy {
        Base64.encodeToString(sandboxKeyPair.public.encoded, Base64.NO_WRAP)
    }

    private val sandboxProductDetails = Tak1ProductDetails(
        productId = TEST_PRODUCT_ID,
        title = Tak1VerifiedPurchaseReceipt.DEFAULT_PRODUCT_NAME,
        description = "با خرید دائمی، قابلیت‌های ویژه هوش مصنوعی همراه تک۱ را برای همیشه فعال کنید.",
        priceFormatted = TEST_PRICE_FORMATTED,
        currencyCode = TEST_CURRENCY_LABEL
    )

    override fun inspectAvailability(): Tak1BillingAvailability {
        if (!forceTestMode) {
            return delegate.inspectAvailability()
        }
        return Tak1BillingAvailability(
            isConfigured = true,
            isReady = true,
            isLoadingProduct = false,
            isTestMode = true,
            productDetails = sandboxProductDetails,
            statusMessage = "حالت پرداخت آزمایشی مایکت فعال است (بدون کسر وجه واقعی)"
        )
    }

    override suspend fun fetchProductDetails(): Tak1ProductFetchOutcome {
        if (!forceTestMode) {
            return delegate.fetchProductDetails()
        }
        return Tak1ProductFetchOutcome.Loaded(
            productDetails = sandboxProductDetails,
            availability = inspectAvailability()
        )
    }

    override suspend fun startPermanentPurchase(phoneOrReference: String): Tak1PurchaseOutcome {
        if (!forceTestMode) {
            return delegate.startPermanentPurchase(phoneOrReference)
        }
        return withContext(Dispatchers.Default) {
            delay(650L)

            val nowMs = System.currentTimeMillis()
            val suffix = UUID.randomUUID().toString().replace("-", "").take(6).uppercase()
            val orderId = "MYKET-TEST-${(nowMs % 100000L).toString().padStart(5, '0')}-$suffix"
            val purchaseToken = "sandbox-tok-${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val payloadRef = phoneOrReference.trim().ifBlank { "sandbox_preview_$suffix" }

            val purchaseJson = JSONObject().apply {
                put("orderId", orderId)
                put("packageName", appContext.packageName)
                put("productId", TEST_PRODUCT_ID)
                put("purchaseTime", nowMs)
                put("purchaseState", 0)
                put("developerPayload", payloadRef)
                put("purchaseToken", purchaseToken)
            }.toString()

            val signature = signWithSandboxRsa(purchaseJson)
            val purchase = Purchase(IabHelper.ITEM_TYPE_INAPP, purchaseJson, signature)

            val skuJson = JSONObject().apply {
                put("productId", TEST_PRODUCT_ID)
                put("type", IabHelper.ITEM_TYPE_INAPP)
                put("price", TEST_PRICE_FORMATTED)
                put("price_currency_code", "IRT")
                put("title", sandboxProductDetails.title)
                put("description", sandboxProductDetails.description)
            }.toString()
            val skuDetails = SkuDetails(IabHelper.ITEM_TYPE_INAPP, skuJson)

            val verified = Tak1MyketPurchaseVerifier.verifyPurchase(
                purchase = purchase,
                expectedProductId = TEST_PRODUCT_ID,
                base64PublicKey = sandboxPublicKeyBase64,
                skuDetails = skuDetails,
                cachedDetailsFallback = sandboxProductDetails,
                expectedPackageName = appContext.packageName,
                isRestored = false
            )

            when (verified) {
                is Tak1PurchaseOutcome.VerifiedSuccess -> {
                    val labeledReceipt = verified.receipt.copy(
                        storeName = TEST_STORE_LABEL,
                        statusLabel = TEST_STATUS_LABEL
                    )
                    saveLastSandboxReceipt(labeledReceipt)
                    Tak1PurchaseOutcome.VerifiedSuccess(labeledReceipt)
                }
                else -> verified
            }
        }
    }

    override suspend fun restoreExistingPurchases(): Tak1PurchaseOutcome? {
        if (!forceTestMode) {
            return delegate.restoreExistingPurchases()
        }
        val saved = readLastSandboxReceipt() ?: return null
        return Tak1PurchaseOutcome.AlreadyOwnedRestored(saved)
    }

    fun clearSandboxHistory() {
        prefs.edit().clear().apply()
    }

    private fun signWithSandboxRsa(payload: String): String {
        val sig = Signature.getInstance("SHA1withRSA")
        sig.initSign(sandboxKeyPair.private)
        sig.update(payload.toByteArray(StandardCharsets.UTF_8))
        return Base64.encodeToString(sig.sign(), Base64.NO_WRAP)
    }

    private fun saveLastSandboxReceipt(receipt: Tak1VerifiedPurchaseReceipt) {
        val json = JSONObject().apply {
            put("internalReceiptId", receipt.internalReceiptId)
            put("productId", receipt.productId)
            put("orderId", receipt.orderId)
            put("purchaseToken", receipt.purchaseToken)
            put("purchaseTimeMillis", receipt.purchaseTimeMillis ?: System.currentTimeMillis())
            put("amountDisplay", receipt.amountDisplay)
            put("currencyDisplay", receipt.currencyDisplay)
            put("storeName", receipt.storeName)
            put("statusLabel", receipt.statusLabel)
            put("developerPayload", receipt.developerPayload)
            put("originalJson", receipt.originalJson)
            put("signature", receipt.signature)
            put("verifiedAtMillis", receipt.verifiedAtMillis)
        }
        prefs.edit().putString(KEY_LAST_SANDBOX_RECEIPT, json.toString()).apply()
    }

    private fun readLastSandboxReceipt(): Tak1VerifiedPurchaseReceipt? {
        val raw = prefs.getString(KEY_LAST_SANDBOX_RECEIPT, null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            val originalJson = obj.optString("originalJson")
            val signature = obj.optString("signature")
            val productId = obj.optString("productId")
            if (originalJson.isBlank() || signature.isBlank() || productId.isBlank()) {
                return@runCatching null
            }
            Tak1VerifiedPurchaseReceipt(
                internalReceiptId = obj.optString("internalReceiptId"),
                productName = sandboxProductDetails.title,
                purchaseTypeLabel = Tak1VerifiedPurchaseReceipt.DEFAULT_PURCHASE_TYPE,
                productId = productId,
                orderId = obj.optString("orderId").takeIf { it.isNotBlank() },
                purchaseToken = obj.optString("purchaseToken").takeIf { it.isNotBlank() },
                purchaseTimeMillis = obj.optLong("purchaseTimeMillis").takeIf { it > 0L },
                amountDisplay = obj.optString("amountDisplay").takeIf { it.isNotBlank() },
                currencyDisplay = obj.optString("currencyDisplay").takeIf { it.isNotBlank() },
                storeName = obj.optString("storeName").ifBlank { TEST_STORE_LABEL },
                statusLabel = obj.optString("statusLabel").ifBlank { TEST_STATUS_LABEL },
                accessStatusLabel = Tak1VerifiedPurchaseReceipt.DEFAULT_ACCESS_STATUS_LABEL,
                developerPayload = obj.optString("developerPayload").takeIf { it.isNotBlank() },
                originalJson = originalJson,
                signature = signature,
                verifiedAtMillis = obj.optLong("verifiedAtMillis", System.currentTimeMillis())
            )
        }.getOrNull()
    }

    companion object {
        const val TEST_PRODUCT_ID = "tak1.license.test"
        const val TEST_PRICE_FORMATTED = "۲۴۵٬۰۰۰ تومان"
        const val TEST_CURRENCY_LABEL = "تومان"
        const val TEST_STORE_LABEL = "مایکت (آزمایشی)"
        const val TEST_STATUS_LABEL = "پرداخت آزمایشی موفق (تست)"
        private const val PREFS_NAME = "tak1_sandbox_myket_billing"
        private const val KEY_LAST_SANDBOX_RECEIPT = "last_sandbox_receipt"
    }
}
