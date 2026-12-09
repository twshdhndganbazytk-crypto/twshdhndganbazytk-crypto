package com.example.domain.activation

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.util.Base64
import com.example.BuildConfig
import ir.myket.billingclient.IabHelper
import ir.myket.billingclient.util.Purchase
import ir.myket.billingclient.util.Security
import ir.myket.billingclient.util.SkuDetails
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.security.KeyFactory
import java.security.spec.X509EncodedKeySpec

data class Tak1MyketConfigResult(
    val productId: String,
    val base64PublicKey: String,
    val isProductIdValid: Boolean,
    val isPublicKeyValid: Boolean,
    val issues: List<String>
) {
    val isValid: Boolean get() = isProductIdValid && isPublicKeyValid
}

object Tak1MyketConfig {
    const val MYKET_PACKAGE_NAME = "ir.mservices.market"

    private val invalidExactPlaceholders = setOf(
        "unconfigured",
        "none",
        "null",
        "placeholder",
        "placeholder_key",
        "tak1.license",
        "test",
        "sample"
    )

    fun readBuildProductId(): String =
        runCatching { BuildConfig.TAK1_MYKET_PRODUCT_ID }.getOrDefault("").trim()

    fun readBuildPublicKey(): String =
        runCatching { BuildConfig.TAK1_MYKET_PUBLIC_KEY }.getOrDefault("").trim()

    fun validate(
        productId: String = readBuildProductId(),
        base64PublicKey: String = readBuildPublicKey()
    ): Tak1MyketConfigResult {
        val cleanId = productId.trim()
        val cleanKey = base64PublicKey.trim().replace("\\s+".toRegex(), "")
        val issues = mutableListOf<String>()

        val idValid = isValidProductId(cleanId)
        if (!idValid) {
            issues += "شناسه محصول مایکت (TAK1_MYKET_PRODUCT_ID) تنظیم نشده است. لطفاً شناسه محصول غیرمصرفی را از پنل توسعه‌دهندگان مایکت وارد کنید."
        }

        val keyValid = isValidRsaPublicKey(cleanKey)
        if (!keyValid) {
            issues += "کلید عمومی RSA مایکت (TAK1_MYKET_PUBLIC_KEY) تنظیم نشده یا نامعتبر است. لطفاً کلید X.509 Base64 اختصاصی برنامه را از پنل مایکت وارد کنید."
        }

        return Tak1MyketConfigResult(
            productId = cleanId,
            base64PublicKey = cleanKey,
            isProductIdValid = idValid,
            isPublicKeyValid = keyValid,
            issues = issues
        )
    }

    private fun isValidProductId(value: String): Boolean {
        if (value.isBlank()) return false
        val lower = value.lowercase()
        if (lower in invalidExactPlaceholders) return false
        if (lower.startsWith("your_") || lower.startsWith("sample_") || lower.contains("placeholder")) {
            return false
        }
        return value.length >= 2 && !value.any { it.isWhitespace() }
    }

    fun isValidRsaPublicKey(base64Key: String): Boolean {
        val clean = base64Key.trim().replace("\\s+".toRegex(), "")
        if (clean.isBlank()) return false
        val lower = clean.lowercase()
        if (lower in invalidExactPlaceholders || lower.startsWith("your_") || lower.contains("placeholder")) {
            return false
        }
        return runCatching {
            val decoded = Base64.decode(clean, Base64.DEFAULT)
            if (decoded.size < 96) return@runCatching false
            val spec = X509EncodedKeySpec(decoded)
            KeyFactory.getInstance("RSA").generatePublic(spec)
            Security.generatePublicKey(clean)
            true
        }.getOrDefault(false)
    }
}

object Tak1MyketPurchaseVerifier {

    fun verifyPurchase(
        purchase: Purchase?,
        expectedProductId: String,
        base64PublicKey: String,
        skuDetails: SkuDetails? = null,
        cachedDetailsFallback: Tak1ProductDetails? = null,
        expectedPackageName: String? = null,
        isRestored: Boolean = false
    ): Tak1PurchaseOutcome {
        if (purchase == null) {
            return Tak1PurchaseOutcome.Failed(
                kind = Tak1BillingErrorKind.FAILED,
                errorMessage = "پرداخت انجام نشد. لطفاً دوباره تلاش کنید."
            )
        }

        val actualSku = purchase.sku?.trim().orEmpty()
        if (actualSku != expectedProductId.trim()) {
            return Tak1PurchaseOutcome.Failed(
                kind = Tak1BillingErrorKind.SKU_MISMATCH,
                errorMessage = "شناسه محصول دریافت‌شده از مایکت ($actualSku) با محصول رسمی همراه تک۱ مطابقت ندارد."
            )
        }

        val purchasePkg = purchase.packageName?.trim().orEmpty()
        if (!expectedPackageName.isNullOrBlank() && purchasePkg.isNotBlank() && purchasePkg != expectedPackageName.trim()) {
            return Tak1PurchaseOutcome.Failed(
                kind = Tak1BillingErrorKind.FAILED,
                errorMessage = "اطلاعات بسته برنامه با خرید مایکت مطابقت ندارد و دسترسی دائمی فعال نشد."
            )
        }

        when (purchase.purchaseState) {
            4 -> return Tak1PurchaseOutcome.PendingVerification(Tak1BillingGateway.MSG_PURCHASE_PENDING)
            0 -> Unit // Purchased
            else -> return Tak1PurchaseOutcome.Failed(
                kind = Tak1BillingErrorKind.FAILED,
                errorMessage = "پرداخت انجام نشد. لطفاً دوباره تلاش کنید."
            )
        }

        val originalJson = purchase.originalJson.orEmpty()
        val signature = purchase.signature.orEmpty()
        if (originalJson.isBlank() || signature.isBlank()) {
            return Tak1PurchaseOutcome.Failed(
                kind = Tak1BillingErrorKind.SIGNATURE_INVALID,
                errorMessage = "امضای دیجیتال تراکنش مایکت کامل نیست و خرید تأیید نشد."
            )
        }

        val signatureValid = runCatching {
            Security.verifyPurchase(base64PublicKey, originalJson, signature)
        }.getOrDefault(false)

        if (!signatureValid) {
            return Tak1PurchaseOutcome.Failed(
                kind = Tak1BillingErrorKind.SIGNATURE_INVALID,
                errorMessage = "اعتبارسنجی امضای RSA خرید مایکت با خطا مواجه شد؛ دسترسی دائمی فعال نشد."
            )
        }

        val productDetails = skuDetails?.let { extractProductDetails(it, expectedProductId) }
            ?: cachedDetailsFallback
        val purchaseTimeMs = purchase.purchaseTime.takeIf { it > 0L }
        val orderId = purchase.orderId?.trim()?.takeIf { it.isNotBlank() }
        val purchaseToken = purchase.token?.trim()?.takeIf { it.isNotBlank() }
        val verifiedNow = System.currentTimeMillis()
        val uniqueKey = purchaseToken ?: orderId ?: "${actualSku}_${purchaseTimeMs ?: verifiedNow}"
        val receipt = Tak1VerifiedPurchaseReceipt(
            internalReceiptId = Tak1VerifiedPurchaseReceipt.generateInternalReceiptId(uniqueKey, verifiedNow),
            productName = productDetails?.title?.takeIf { it.isNotBlank() }
                ?: Tak1VerifiedPurchaseReceipt.DEFAULT_PRODUCT_NAME,
            purchaseTypeLabel = Tak1VerifiedPurchaseReceipt.DEFAULT_PURCHASE_TYPE,
            productId = actualSku,
            orderId = orderId,
            purchaseToken = purchaseToken,
            purchaseTimeMillis = purchaseTimeMs,
            amountDisplay = productDetails?.priceFormatted,
            currencyDisplay = productDetails?.currencyCode,
            storeName = Tak1VerifiedPurchaseReceipt.DEFAULT_STORE_NAME,
            statusLabel = Tak1VerifiedPurchaseReceipt.DEFAULT_STATUS_LABEL,
            accessStatusLabel = Tak1VerifiedPurchaseReceipt.DEFAULT_ACCESS_STATUS_LABEL,
            developerPayload = purchase.developerPayload?.trim()?.takeIf { it.isNotBlank() },
            originalJson = originalJson,
            signature = signature,
            verifiedAtMillis = verifiedNow
        )

        return if (isRestored) {
            Tak1PurchaseOutcome.AlreadyOwnedRestored(receipt)
        } else {
            Tak1PurchaseOutcome.VerifiedSuccess(receipt)
        }
    }

    fun extractProductDetails(
        skuDetails: SkuDetails,
        fallbackProductId: String
    ): Tak1ProductDetails {
        val rawPrice = skuDetails.price?.trim()?.takeIf { it.isNotBlank() }
        val jsonCurrency = runCatching {
            val obj = skuDetails.toJson()
            val code = obj?.optString("price_currency_code")?.trim().orEmpty()
            when {
                code.equals("IRT", ignoreCase = true) -> "تومان"
                code.equals("IRR", ignoreCase = true) -> "ریال"
                code.isNotBlank() -> code
                rawPrice?.contains("تومان") == true -> "تومان"
                rawPrice?.contains("ریال") == true -> "ریال"
                else -> null
            }
        }.getOrNull()

        val cleanedTitle = skuDetails.title?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: Tak1VerifiedPurchaseReceipt.DEFAULT_PRODUCT_NAME
        val cleanedDesc = skuDetails.description?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: "با خرید دائمی، قابلیت‌های ویژه هوش مصنوعی همراه تک۱ را برای همیشه فعال کنید."

        return Tak1ProductDetails(
            productId = skuDetails.sku?.trim()?.takeIf { it.isNotBlank() } ?: fallbackProductId,
            title = cleanedTitle,
            description = cleanedDesc,
            priceFormatted = rawPrice,
            currencyCode = jsonCurrency
        )
    }
}

/**
 * Official Myket Billing SDK (`ir.myket:billing`) gateway for Non-Consumable permanent purchase.
 *
 * Permanent non-consumable invariant: once purchased, the item is never consumed so ownership remains
 * permanently restorable via Myket inventory queries.
 */
class MyketTak1BillingGateway(
    private val context: Context,
    private val activityProvider: () -> Activity? = { null },
    private val configuredProductId: String = Tak1MyketConfig.readBuildProductId(),
    private val configuredPublicKey: String = Tak1MyketConfig.readBuildPublicKey()
) : Tak1BillingGateway {

    private val billingMutex = Mutex()
    private val configResult: Tak1MyketConfigResult =
        Tak1MyketConfig.validate(configuredProductId, configuredPublicKey)

    @Volatile
    private var cachedProductDetails: Tak1ProductDetails? = null

    private fun isInternetAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val activeNetwork = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun isMyketAppInstalled(): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    Tak1MyketConfig.MYKET_PACKAGE_NAME,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(Tak1MyketConfig.MYKET_PACKAGE_NAME, 0)
            }
            true
        }.getOrDefault(false)
    }

    override fun inspectAvailability(): Tak1BillingAvailability {
        if (!configResult.isValid) {
            return Tak1BillingAvailability(
                isConfigured = false,
                isReady = false,
                productDetails = null,
                statusMessage = Tak1BillingGateway.MSG_GATEWAY_NOT_READY,
                errorKind = Tak1BillingErrorKind.NOT_CONFIGURED,
                configurationIssues = configResult.issues
            )
        }
        if (!isMyketAppInstalled()) {
            return Tak1BillingAvailability(
                isConfigured = true,
                isReady = false,
                productDetails = cachedProductDetails,
                statusMessage = "برنامه مایکت روی دستگاه نصب نیست یا سرویس پرداخت آن در دسترس نیست. لطفاً مایکت را نصب و به‌روزرسانی کنید.",
                errorKind = Tak1BillingErrorKind.MYKET_UNAVAILABLE
            )
        }
        if (!isInternetAvailable()) {
            return Tak1BillingAvailability(
                isConfigured = true,
                isReady = false,
                productDetails = cachedProductDetails,
                statusMessage = "اتصال اینترنت برقرار نیست. برای بررسی قیمت و پرداخت در مایکت به اینترنت متصل شوید.",
                errorKind = Tak1BillingErrorKind.NO_INTERNET
            )
        }
        return Tak1BillingAvailability(
            isConfigured = true,
            isReady = true,
            productDetails = cachedProductDetails,
            statusMessage = if (cachedProductDetails?.priceFormatted != null) {
                "قیمت رسمی محصول از مایکت دریافت شد."
            } else {
                "متصل به درگاه پرداخت رسمی مایکت"
            }
        )
    }

    override suspend fun fetchProductDetails(): Tak1ProductFetchOutcome = billingMutex.withLock {
        val currentAvailability = inspectAvailability()
        if (!configResult.isValid) {
            return@withLock Tak1ProductFetchOutcome.NotConfigured(
                message = currentAvailability.statusMessage,
                availability = currentAvailability
            )
        }
        if (currentAvailability.errorKind != null && !currentAvailability.isReady) {
            return@withLock Tak1ProductFetchOutcome.Failed(
                kind = currentAvailability.errorKind,
                message = currentAvailability.statusMessage,
                availability = currentAvailability
            )
        }

        val outcome = queryMyketInventoryInternal(querySkuDetails = true)
        return@withLock when (outcome) {
            is InventoryQueryInternalResult.Success -> {
                val skuDetails = outcome.skuDetails
                if (skuDetails != null) {
                    val extracted = Tak1MyketPurchaseVerifier.extractProductDetails(skuDetails, configResult.productId)
                    cachedProductDetails = extracted
                    val readyAvailability = Tak1BillingAvailability(
                        isConfigured = true,
                        isReady = true,
                        productDetails = extracted,
                        statusMessage = "اطلاعات محصول از مایکت دریافت شد."
                    )
                    Tak1ProductFetchOutcome.Loaded(extracted, readyAvailability)
                } else {
                    val msg = "محصول دائمی (${configResult.productId}) در پنل مایکت یافت نشد یا هنوز منتشر نشده است."
                    Tak1ProductFetchOutcome.Failed(
                        kind = Tak1BillingErrorKind.PRODUCT_UNAVAILABLE,
                        message = msg,
                        availability = currentAvailability.copy(
                            isReady = false,
                            errorKind = Tak1BillingErrorKind.PRODUCT_UNAVAILABLE,
                            statusMessage = msg
                        )
                    )
                }
            }

            is InventoryQueryInternalResult.Error -> {
                Tak1ProductFetchOutcome.Failed(
                    kind = outcome.kind,
                    message = outcome.message,
                    availability = currentAvailability.copy(
                        isReady = false,
                        errorKind = outcome.kind,
                        statusMessage = outcome.message
                    )
                )
            }
        }
    }

    override suspend fun startPermanentPurchase(phoneOrReference: String): Tak1PurchaseOutcome =
        billingMutex.withLock {
            val availability = inspectAvailability()
            if (!configResult.isValid) {
                return@withLock Tak1PurchaseOutcome.NotConfigured(availability.statusMessage)
            }
            if (!availability.isReady && availability.errorKind != null) {
                return@withLock Tak1PurchaseOutcome.Failed(availability.errorKind, availability.statusMessage)
            }

            val activity = activityProvider()
                ?: return@withLock Tak1PurchaseOutcome.Failed(
                    kind = Tak1BillingErrorKind.FAILED,
                    errorMessage = "صفحه فعال برنامه برای باز کردن درگاه مایکت آماده نیست."
                )

            withContext(Dispatchers.Main) {
                val deferred = CompletableDeferred<Tak1PurchaseOutcome>()
                val helper = runCatching {
                    IabHelper(activity, configResult.base64PublicKey).apply {
                        enableDebugLogging(false)
                    }
                }.getOrElse { ex ->
                    return@withContext Tak1PurchaseOutcome.Failed(
                        kind = Tak1BillingErrorKind.BILLING_DISCONNECTED,
                        errorMessage = "خطا در آماده‌سازی سرویس پرداخت مایکت: ${ex.localizedMessage ?: "نامشخص"}"
                    )
                }

                fun safeDispose() {
                    runCatching { helper.dispose() }
                }

                runCatching {
                    helper.startSetup { setupResult ->
                        if (!setupResult.isSuccess) {
                            val (kind, msg) = mapBillingResponse(setupResult.response, setupResult.message)
                            deferred.complete(Tak1PurchaseOutcome.Failed(kind, msg))
                            safeDispose()
                            return@startSetup
                        }

                        helper.queryInventoryAsync(true, listOf(configResult.productId)) { queryRes, inventory ->
                            if (queryRes.isSuccess && inventory != null) {
                                val sku = inventory.getSkuDetails(configResult.productId)
                                if (sku != null) {
                                    cachedProductDetails = Tak1MyketPurchaseVerifier.extractProductDetails(
                                        skuDetails = sku,
                                        fallbackProductId = configResult.productId
                                    )
                                }
                                val existingPurchase = inventory.getPurchase(configResult.productId)
                                if (existingPurchase != null) {
                                    val verifiedExisting = Tak1MyketPurchaseVerifier.verifyPurchase(
                                        purchase = existingPurchase,
                                        expectedProductId = configResult.productId,
                                        base64PublicKey = configResult.base64PublicKey,
                                        skuDetails = sku,
                                        cachedDetailsFallback = cachedProductDetails,
                                        expectedPackageName = context.packageName,
                                        isRestored = true
                                    )
                                    deferred.complete(verifiedExisting)
                                    safeDispose()
                                    return@queryInventoryAsync
                                }
                                if (sku == null) {
                                    deferred.complete(
                                        Tak1PurchaseOutcome.Failed(
                                            kind = Tak1BillingErrorKind.PRODUCT_UNAVAILABLE,
                                            errorMessage = "محصول در مایکت یافت نشد. لطفاً شناسه محصول را در پنل مایکت بررسی کنید."
                                        )
                                    )
                                    safeDispose()
                                    return@queryInventoryAsync
                                }
                            }

                            val attemptPayload = phoneOrReference.trim().ifBlank {
                                "tak1_${java.util.UUID.randomUUID()}"
                            }
                            runCatching {
                                helper.launchPurchaseFlow(
                                    activity,
                                    configResult.productId,
                                    IabHelper.ITEM_TYPE_INAPP,
                                    { purchaseResult, purchase ->
                                        when {
                                            purchaseResult.isSuccess && purchase != null -> {
                                                val verified = Tak1MyketPurchaseVerifier.verifyPurchase(
                                                    purchase = purchase,
                                                    expectedProductId = configResult.productId,
                                                    base64PublicKey = configResult.base64PublicKey,
                                                    skuDetails = inventory?.getSkuDetails(configResult.productId),
                                                    cachedDetailsFallback = cachedProductDetails,
                                                    expectedPackageName = context.packageName,
                                                    isRestored = false
                                                )
                                                deferred.complete(verified)
                                                safeDispose()
                                            }

                                            purchaseResult.response == IabHelper.BILLING_RESPONSE_RESULT_USER_CANCELED ||
                                                purchaseResult.response == IabHelper.IABHELPER_USER_CANCELLED -> {
                                                deferred.complete(
                                                    Tak1PurchaseOutcome.Cancelled("پرداخت توسط شما لغو شد.")
                                                )
                                                safeDispose()
                                            }

                                            purchaseResult.response == IabHelper.BILLING_RESPONSE_RESULT_ITEM_ALREADY_OWNED -> {
                                                helper.queryInventoryAsync(true, listOf(configResult.productId)) { ownedRes, ownedInv ->
                                                    val ownedPurchase = if (ownedRes.isSuccess) ownedInv?.getPurchase(configResult.productId) else null
                                                    if (ownedPurchase != null) {
                                                        deferred.complete(
                                                            Tak1MyketPurchaseVerifier.verifyPurchase(
                                                                purchase = ownedPurchase,
                                                                expectedProductId = configResult.productId,
                                                                base64PublicKey = configResult.base64PublicKey,
                                                                skuDetails = ownedInv?.getSkuDetails(configResult.productId),
                                                                cachedDetailsFallback = cachedProductDetails,
                                                                expectedPackageName = context.packageName,
                                                                isRestored = true
                                                            )
                                                        )
                                                    } else {
                                                        deferred.complete(
                                                            Tak1PurchaseOutcome.Failed(
                                                                kind = Tak1BillingErrorKind.FAILED,
                                                                errorMessage = "این خرید قبلاً در مایکت ثبت شده است، اما دریافت اطلاعات تأییدشده آن از مایکت ممکن نشد."
                                                            )
                                                        )
                                                    }
                                                    safeDispose()
                                                }
                                            }

                                            else -> {
                                                val (kind, msg) = mapBillingResponse(purchaseResult.response, purchaseResult.message)
                                                deferred.complete(Tak1PurchaseOutcome.Failed(kind, msg))
                                                safeDispose()
                                            }
                                        }
                                    },
                                    attemptPayload
                                )
                            }.onFailure { launchErr ->
                                deferred.complete(
                                    Tak1PurchaseOutcome.Failed(
                                        kind = Tak1BillingErrorKind.BILLING_DISCONNECTED,
                                        errorMessage = "اجرای صفحه پرداخت مایکت با خطا روبه‌رو شد: ${launchErr.localizedMessage ?: "نامشخص"}"
                                    )
                                )
                                safeDispose()
                            }
                        }
                    }
                }.onFailure { setupErr ->
                    deferred.complete(
                        Tak1PurchaseOutcome.Failed(
                            kind = Tak1BillingErrorKind.BILLING_DISCONNECTED,
                            errorMessage = "اتصال به سرویس مایکت برقرار نشد: ${setupErr.localizedMessage ?: "نامشخص"}"
                        )
                    )
                    safeDispose()
                }

                deferred.await()
            }
        }

    override suspend fun restoreExistingPurchases(): Tak1PurchaseOutcome? = billingMutex.withLock {
        val availability = inspectAvailability()
        if (!configResult.isValid) return@withLock null
        if (!availability.isReady && availability.errorKind != null) {
            return@withLock Tak1PurchaseOutcome.Failed(availability.errorKind, availability.statusMessage)
        }

        return@withLock when (val res = queryMyketInventoryInternal(querySkuDetails = true)) {
            is InventoryQueryInternalResult.Success -> {
                val purchase = res.purchase ?: return@withLock null
                Tak1MyketPurchaseVerifier.verifyPurchase(
                    purchase = purchase,
                    expectedProductId = configResult.productId,
                    base64PublicKey = configResult.base64PublicKey,
                    skuDetails = res.skuDetails,
                    cachedDetailsFallback = cachedProductDetails,
                    expectedPackageName = context.packageName,
                    isRestored = true
                )
            }

            is InventoryQueryInternalResult.Error -> {
                Tak1PurchaseOutcome.Failed(res.kind, res.message)
            }
        }
    }

    private sealed interface InventoryQueryInternalResult {
        data class Success(
            val purchase: Purchase?,
            val skuDetails: SkuDetails?
        ) : InventoryQueryInternalResult

        data class Error(
            val kind: Tak1BillingErrorKind,
            val message: String
        ) : InventoryQueryInternalResult
    }

    private suspend fun queryMyketInventoryInternal(querySkuDetails: Boolean): InventoryQueryInternalResult =
        withContext(Dispatchers.Main) {
            val deferred = CompletableDeferred<InventoryQueryInternalResult>()
            val helper = runCatching {
                IabHelper(context, configResult.base64PublicKey).apply {
                    enableDebugLogging(false)
                }
            }.getOrElse { ex ->
                return@withContext InventoryQueryInternalResult.Error(
                    kind = Tak1BillingErrorKind.BILLING_DISCONNECTED,
                    message = "ساخت رابط پرداخت مایکت ناموفق بود: ${ex.localizedMessage ?: "نامشخص"}"
                )
            }

            fun safeDispose() {
                runCatching { helper.dispose() }
            }

            runCatching {
                helper.startSetup { setupResult ->
                    if (!setupResult.isSuccess) {
                        val (kind, msg) = mapBillingResponse(setupResult.response, setupResult.message)
                        deferred.complete(InventoryQueryInternalResult.Error(kind, msg))
                        safeDispose()
                        return@startSetup
                    }

                    helper.queryInventoryAsync(querySkuDetails, listOf(configResult.productId)) { queryResult, inventory ->
                        try {
                            if (queryResult.isSuccess && inventory != null) {
                                val sku = inventory.getSkuDetails(configResult.productId)
                                val purchase = inventory.getPurchase(configResult.productId)
                                if (sku != null) {
                                    cachedProductDetails = Tak1MyketPurchaseVerifier.extractProductDetails(
                                        skuDetails = sku,
                                        fallbackProductId = configResult.productId
                                    )
                                }
                                deferred.complete(InventoryQueryInternalResult.Success(purchase, sku))
                            } else {
                                val (kind, msg) = mapBillingResponse(queryResult.response, queryResult.message)
                                deferred.complete(InventoryQueryInternalResult.Error(kind, msg))
                            }
                        } finally {
                            safeDispose()
                        }
                    }
                }
            }.onFailure { ex ->
                deferred.complete(
                    InventoryQueryInternalResult.Error(
                        kind = Tak1BillingErrorKind.BILLING_DISCONNECTED,
                        message = "ارتباط با سرویس مایکت قطع شد: ${ex.localizedMessage ?: "نامشخص"}"
                    )
                )
                safeDispose()
            }

            deferred.await()
        }

    private fun cachedSkuToSyntheticOrNull(sku: SkuDetails?): SkuDetails? = sku

    private fun mapBillingResponse(responseCode: Int, rawMessage: String?): Pair<Tak1BillingErrorKind, String> {
        return when (responseCode) {
            IabHelper.BILLING_RESPONSE_RESULT_BILLING_UNAVAILABLE -> {
                Tak1BillingErrorKind.MYKET_UNAVAILABLE to
                    "سرویس پرداخت مایکت در دسترس نیست. مطمئن شوید برنامه مایکت نصب و به‌روز بوده و به حساب مایکت خود وارد شده‌اید."
            }

            IabHelper.BILLING_RESPONSE_RESULT_ITEM_UNAVAILABLE -> {
                Tak1BillingErrorKind.PRODUCT_UNAVAILABLE to
                    "محصول خرید دائمی در مایکت یافت نشد یا در حال حاضر قابل خرید نیست."
            }

            IabHelper.BILLING_RESPONSE_RESULT_DEVELOPER_ERROR -> {
                Tak1BillingErrorKind.NOT_CONFIGURED to
                    "خطای پیکربندی پرداخت در پنل مایکت (شناسه محصول، کلید عمومی یا نسخه امضاشده را بررسی کنید)."
            }

            IabHelper.IABHELPER_VERIFICATION_FAILED -> {
                Tak1BillingErrorKind.SIGNATURE_INVALID to
                    "تأیید امضای دیجیتال خرید توسط کلید عمومی RSA ناموفق بود."
            }

            IabHelper.IABHELPER_IPC_CONNECT_FAILED,
            IabHelper.IABHELPER_BROADCAST_RECEIVER_CONNECT_FAILED -> {
                Tak1BillingErrorKind.BILLING_DISCONNECTED to
                    "ارتباط با سرویس پرداخت مایکت قطع شد. لطفاً مجدداً تلاش کنید."
            }

            IabHelper.BILLING_RESPONSE_RESULT_TIMEOUT -> {
                Tak1BillingErrorKind.NO_INTERNET to
                    "زمان پاسخ‌گویی درگاه مایکت به پایان رسید. اتصال اینترنت خود را بررسی و دوباره تلاش کنید."
            }

            else -> {
                val detail = rawMessage?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                Tak1BillingErrorKind.FAILED to "پرداخت انجام نشد. لطفاً دوباره تلاش کنید.$detail"
            }
        }
    }
}
