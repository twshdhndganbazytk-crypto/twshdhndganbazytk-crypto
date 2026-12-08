package com.example.domain.activation

import android.app.Activity
import android.content.Context
import android.util.Log
import com.example.BuildConfig
import ir.myket.billingclient.IabHelper
import ir.myket.billingclient.util.IabResult
import ir.myket.billingclient.util.Inventory
import ir.myket.billingclient.util.Purchase
import ir.myket.billingclient.util.Security
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Official Myket Billing Client Gateway implementation for permanent non-consumable AI access.
 * Uses official Myket IabHelper to query inventory, launch purchase flow, and verify RSA signatures.
 */
class MyketTak1BillingGateway(
    private val context: Context,
    private val activityProvider: () -> Activity? = { null },
    private val productId: String = defaultConfiguredProductId(),
    private val base64PublicKey: String = defaultConfiguredPublicKey()
) : Tak1BillingGateway {

    companion object {
        private const val TAG = "MyketTak1BillingGateway"

        fun defaultConfiguredProductId(): String {
            val candidate = runCatching { BuildConfig.TAK1_MYKET_PRODUCT_ID }.getOrDefault("").trim()
            if (candidate.isEmpty() || candidate.equals("unconfigured", ignoreCase = true) || candidate.equals("none", ignoreCase = true)) {
                return "unconfigured"
            }
            return candidate
        }

        fun defaultConfiguredPublicKey(): String {
            val candidate = runCatching { BuildConfig.TAK1_MYKET_PUBLIC_KEY }.getOrDefault("").trim()
            if (candidate.isEmpty() || candidate.equals("unconfigured", ignoreCase = true) || candidate.equals("none", ignoreCase = true)) {
                return "unconfigured"
            }
            return candidate
        }

        fun isConfigured(): Boolean {
            val pId = defaultConfiguredProductId()
            val pKey = defaultConfiguredPublicKey()
            return pId != "unconfigured" && pKey != "unconfigured" && pId.isNotBlank() && pKey.isNotBlank()
        }
    }

    private val isConfiguredFlag = isConfigured()
    private val isSetupFinished = AtomicBoolean(false)

    private fun createHelper(targetContext: Context): IabHelper? {
        if (!isConfiguredFlag) return null
        return runCatching {
            IabHelper(targetContext, base64PublicKey).apply {
                enableDebugLogging(false)
            }
        }.getOrNull()
    }

    override fun inspectAvailability(): Tak1BillingAvailability {
        if (!isConfiguredFlag) {
            return Tak1BillingAvailability(
                isReady = false,
                statusMessage = "شناسه محصول یا کلید عمومی مایکت در تنظیمات برنامه پیکربندی نشده است."
            )
        }
        return Tak1BillingAvailability(
            isReady = true,
            statusMessage = "درگاه پرداخت رسمی مایکت آماده است."
        )
    }

    override suspend fun startPermanentPurchase(phoneOrReference: String): Tak1PurchaseOutcome = withContext(Dispatchers.Main) {
        if (!isConfiguredFlag) {
            return@withContext Tak1PurchaseOutcome.NotConfigured(
                "درگاه پرداخت مایکت پیکربندی نشده است. لطفاً شناسه محصول و کلید عمومی را در تنظیمات پروژه وارد کنید."
            )
        }

        val activity = activityProvider()
        if (activity == null) {
            return@withContext Tak1PurchaseOutcome.Failed("خطا در دسترسی به صفحه برنامه (Activity) جهت باز کردن درگاه پرداخت مایکت.")
        }

        val deferredResult = CompletableDeferred<Tak1PurchaseOutcome>()
        val helper = createHelper(activity) ?: return@withContext Tak1PurchaseOutcome.Failed("امکان ساخت نمونه IabHelper مایکت وجود ندارد.")

        helper.startSetup { setupResult ->
            if (!setupResult.isSuccess) {
                deferredResult.complete(
                    Tak1PurchaseOutcome.Failed("خطا در اتصال به سرویس پرداخت مایکت: ${setupResult.message}")
                )
                runCatching { helper.dispose() }
                return@startSetup
            }

            // Launch in-app purchase flow for non-consumable product
            runCatching {
                helper.launchPurchaseFlow(activity, productId, { purchaseResult, purchase ->
                    try {
                        if (purchaseResult.isSuccess && purchase != null) {
                            verifyAndDeliverPurchase(purchase, deferredResult)
                        } else if (purchaseResult.response == IabHelper.BILLING_RESPONSE_RESULT_USER_CANCELED ||
                            purchaseResult.response == IabHelper.IABHELPER_USER_CANCELLED) {
                            deferredResult.complete(Tak1PurchaseOutcome.Cancelled("پرداخت توسط کاربر لغو شد."))
                        } else {
                            deferredResult.complete(
                                Tak1PurchaseOutcome.Failed("فرآیند پرداخت ناموفق بود: ${purchaseResult.message}")
                            )
                        }
                    } finally {
                        runCatching { helper.dispose() }
                    }
                }, phoneOrReference)
            }.onFailure { ex ->
                deferredResult.complete(Tak1PurchaseOutcome.Failed("خطا در اجرای درگاه پرداخت: ${ex.message}"))
                runCatching { helper.dispose() }
            }
        }

        return@withContext deferredResult.await()
    }

    private fun verifyAndDeliverPurchase(purchase: Purchase, deferred: CompletableDeferred<Tak1PurchaseOutcome>) {
        val originalJson = purchase.originalJson
        val signature = purchase.signature

        val isValid = runCatching {
            Security.verifyPurchase(base64PublicKey, originalJson, signature)
        }.getOrDefault(false)

        if (!isValid) {
            deferred.complete(Tak1PurchaseOutcome.Failed("اعتبارسنجی امضای دیجیتال خرید مایکت با شکست مواجه شد."))
            return
        }

        if (purchase.sku != productId) {
            deferred.complete(Tak1PurchaseOutcome.Failed("شناسه محصول خریداری‌شده با محصول برنامه مطابقت ندارد."))
            return
        }

        val receiptRef = purchase.orderId ?: purchase.token ?: "MYKET-${System.currentTimeMillis()}"
        deferred.complete(
            Tak1PurchaseOutcome.VerifiedSuccess(
                receiptReference = receiptRef,
                normalizedPhone = purchase.developerPayload ?: "مایکت"
            )
        )
    }

    /**
     * Checks existing permanent purchases on app startup (Restore Purchases).
     */
    suspend fun queryAndRestoreExistingPurchases(): Tak1PurchaseOutcome? = withContext(Dispatchers.IO) {
        if (!isConfiguredFlag) return@withContext null

        val deferred = CompletableDeferred<Tak1PurchaseOutcome?>()
        val helper = createHelper(context) ?: return@withContext null

        helper.startSetup { setupResult ->
            if (!setupResult.isSuccess) {
                deferred.complete(null)
                runCatching { helper.dispose() }
                return@startSetup
            }

            helper.queryInventoryAsync(true, listOf(productId)) { queryResult, inventory ->
                try {
                    if (queryResult.isSuccess && inventory != null) {
                        val purchase = inventory.getPurchase(productId)
                        if (purchase != null) {
                            val isValid = Security.verifyPurchase(base64PublicKey, purchase.originalJson, purchase.signature)
                            if (isValid) {
                                val ref = purchase.orderId ?: purchase.token ?: "RESTORED-${System.currentTimeMillis()}"
                                deferred.complete(Tak1PurchaseOutcome.VerifiedSuccess(ref, "مایکت"))
                                return@queryInventoryAsync
                            }
                        }
                    }
                    deferred.complete(null)
                } finally {
                    runCatching { helper.dispose() }
                }
            }
        }

        return@withContext deferred.await()
    }
}
