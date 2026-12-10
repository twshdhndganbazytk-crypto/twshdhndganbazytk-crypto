package com.example.data.activation

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.activation.Tak1ActivationVerifier
import com.example.domain.activation.Tak1PhoneNormalizer
import com.example.domain.activation.Tak1VerificationError
import com.example.domain.activation.Tak1VerificationResult
import com.example.domain.activation.Tak1VerifiedPurchaseReceipt
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val Context.tak1ActivationDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "tak1_activation_store"
)

/**
 * Persists TAK1 AI activation records and enforces persistent 60-second rate limiting.
 *
 * Invariants:
 * - Never trusts a simple boolean flag; every read unseals the stored phone/code pair and re-verifies it via `Tak1ActivationVerifier`.
 * - Uses monotonic elapsedRealtime + boot count + wall clock fallback so restarting the app or rewinding clock cannot bypass cooldown.
 * - Enforces 60-second cooldown on EVERY verification attempt (both success and failure).
 */
class Tak1ActivationRepository(
    private val dataStore: DataStore<Preferences>,
    private val verifier: Tak1ActivationVerifier = Tak1ActivationVerifier(),
    private val sealStrategy: Tak1LocalSealStrategy = AndroidKeystoreLicenseProtector(),
    private val nowWallMsProvider: () -> Long = { System.currentTimeMillis() },
    private val elapsedRealtimeMsProvider: () -> Long = { SystemClock.elapsedRealtime() },
    private val bootCountProvider: () -> Int = { 0 }
) {
    constructor(
        context: Context,
        verifier: Tak1ActivationVerifier = Tak1ActivationVerifier(),
        sealStrategy: Tak1LocalSealStrategy = AndroidKeystoreLicenseProtector(),
        nowWallMsProvider: () -> Long = { System.currentTimeMillis() },
        elapsedRealtimeMsProvider: () -> Long = { SystemClock.elapsedRealtime() },
        bootCountProvider: () -> Int = {
            try {
                Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
            } catch (_: Throwable) {
                0
            }
        }
    ) : this(
        dataStore = context.applicationContext.tak1ActivationDataStore,
        verifier = verifier,
        sealStrategy = sealStrategy,
        nowWallMsProvider = nowWallMsProvider,
        elapsedRealtimeMsProvider = elapsedRealtimeMsProvider,
        bootCountProvider = bootCountProvider
    )

    private object Keys {
        val SEALED_PHONE = stringPreferencesKey("sealed_phone")
        val SEALED_CODE = stringPreferencesKey("sealed_code")
        val SEALED_PAID_SKU = stringPreferencesKey("sealed_paid_sku")
        val SEALED_PAID_KEY = stringPreferencesKey("sealed_paid_key")
        val ACTIVATION_TYPE = stringPreferencesKey("activation_type")
        val ACTIVATED_AT_WALL_SEC = longPreferencesKey("activated_at_wall_sec")

        val COOLDOWN_START_ELAPSED_MS = longPreferencesKey("cooldown_start_elapsed_ms")
        val COOLDOWN_START_WALL_MS = longPreferencesKey("cooldown_start_wall_ms")
        val COOLDOWN_BOOT_COUNT = intPreferencesKey("cooldown_boot_count")

        val FREE_REQ_STATUS = stringPreferencesKey("free_req_status")
        val FREE_REQ_NAME = stringPreferencesKey("free_req_name")
        val FREE_REQ_PHONE = stringPreferencesKey("free_req_phone")
        val FREE_REQ_UPDATED_AT = longPreferencesKey("free_req_updated_at")
    }

    private val attemptMutex = Mutex()
    private val freeRequestMutex = Mutex()
    private val cooldownTicker = MutableStateFlow(0L)

    val activationStateFlow: Flow<Tak1ActivationState> = combine(
        dataStore.data,
        cooldownTicker
    ) { prefs, _ ->
        buildVerifiedState(prefs)
    }

    fun refreshCooldown() {
        cooldownTicker.value = cooldownTicker.value + 1L
    }

    suspend fun currentActivationSnapshot(): Tak1ActivationState {
        val prefs = dataStore.data.first()
        return buildVerifiedState(prefs)
    }

    suspend fun attemptActivation(
        rawPhone: String,
        rawCode: String
    ): Tak1ActivationAttemptResult = attemptMutex.withLock {
        val prefs = dataStore.data.first()
        val remainingSec = computeCooldownRemainingSeconds(prefs)
        if (remainingSec > 0) {
            refreshCooldown()
            return@withLock Tak1ActivationAttemptResult.CooldownActive(
                remainingSeconds = remainingSec,
                message = Tak1ActivationVerifier.MSG_COOLDOWN_ACTIVE
            )
        }

        val nowElapsed = elapsedRealtimeMsProvider()
        val nowWall = nowWallMsProvider()
        val currentBootCount = bootCountProvider()

        val result = verifier.verify(rawPhone = rawPhone, rawCode = rawCode)

        // Start 60s cooldown on EVERY attempt (both success and failure)
        dataStore.edit { mutable ->
            mutable[Keys.COOLDOWN_START_ELAPSED_MS] = nowElapsed
            mutable[Keys.COOLDOWN_START_WALL_MS] = nowWall
            mutable[Keys.COOLDOWN_BOOT_COUNT] = currentBootCount

            if (result is Tak1VerificationResult.Valid) {
                mutable[Keys.SEALED_PHONE] = sealStrategy.seal(result.localPhone11)
                mutable[Keys.SEALED_CODE] = sealStrategy.seal(result.canonicalCode)
                mutable[Keys.ACTIVATION_TYPE] = Tak1ActivationType.FREE_REDBANK_REFERRAL.code
                mutable[Keys.ACTIVATED_AT_WALL_SEC] = nowWall / 1000L
                mutable[Keys.FREE_REQ_STATUS] = Tak1FreeRequestStatus.ACTIVATED.code
                if (mutable[Keys.FREE_REQ_PHONE].isNullOrBlank()) {
                    mutable[Keys.FREE_REQ_PHONE] = result.localPhone11
                }
                mutable[Keys.FREE_REQ_UPDATED_AT] = nowWall
            }
        }
        refreshCooldown()

        return@withLock when (result) {
            is Tak1VerificationResult.Valid -> {
                val verifiedState = currentActivationSnapshot()
                Tak1ActivationAttemptResult.Activated(
                    state = verifiedState,
                    message = Tak1ActivationVerifier.MSG_SUCCESS
                )
            }
            is Tak1VerificationResult.Invalid -> {
                Tak1ActivationAttemptResult.Failed(
                    reason = result.userMessage,
                    isFormatError = result.error == Tak1VerificationError.FORMAT_ERROR,
                    cooldownRemainingSeconds = COOLDOWN_SECONDS
                )
            }
        }
    }

    suspend fun recordFreeRequestPrepared(fullName: String, phone: String): Boolean = freeRequestMutex.withLock {
        val current = currentActivationSnapshot()
        if (current.isActivated || current.freeRequestStatus in LOCKED_FREE_REQUEST_STATUSES) {
            return@withLock false
        }
        val now = nowWallMsProvider()
        dataStore.edit { mutable ->
            mutable[Keys.FREE_REQ_NAME] = fullName.trim()
            mutable[Keys.FREE_REQ_PHONE] = phone.trim()
            mutable[Keys.FREE_REQ_STATUS] = Tak1FreeRequestStatus.EMAIL_READY.code
            mutable[Keys.FREE_REQ_UPDATED_AT] = now
        }
        refreshCooldown()
        true
    }

    suspend fun confirmFreeRequestSent(): Boolean = freeRequestMutex.withLock {
        val current = currentActivationSnapshot()
        if (current.isActivated || current.freeRequestPhone.isBlank()) {
            return@withLock false
        }
        if (current.freeRequestStatus in LOCKED_FREE_REQUEST_STATUSES) {
            return@withLock false
        }
        val now = nowWallMsProvider()
        dataStore.edit { mutable ->
            mutable[Keys.FREE_REQ_STATUS] = Tak1FreeRequestStatus.WAITING_OWNER_REVIEW.code
            mutable[Keys.FREE_REQ_UPDATED_AT] = now
        }
        refreshCooldown()
        true
    }

    suspend fun updateFreeRequestStatus(status: Tak1FreeRequestStatus) = freeRequestMutex.withLock {
        val current = currentActivationSnapshot()
        // Never allow manually forcing ACTIVATED status without a verified activation code
        if (status == Tak1FreeRequestStatus.ACTIVATED && !current.isActivated) {
            return@withLock
        }
        val now = nowWallMsProvider()
        dataStore.edit { mutable ->
            mutable[Keys.FREE_REQ_STATUS] = status.code
            mutable[Keys.FREE_REQ_UPDATED_AT] = now
        }
        refreshCooldown()
    }

    suspend fun recordPaidPermanentActivation(receipt: Tak1VerifiedPurchaseReceipt) {
        if (receipt.productId.isBlank() ||
            receipt.originalJson.isBlank() ||
            receipt.signature.isBlank()
        ) {
            return
        }
        val now = nowWallMsProvider()
        val displayRef = receipt.orderId ?: receipt.purchaseToken ?: receipt.productId
        val effectiveTimeMs = receipt.purchaseTimeMillis ?: now
        dataStore.edit { mutable ->
            mutable[Keys.SEALED_PHONE] = sealStrategy.seal(displayRef)
            mutable[Keys.SEALED_CODE] = sealStrategy.seal(PAID_PERMANENT_CODE_MARKER)
            mutable[Keys.SEALED_PAID_SKU] = sealStrategy.seal(receipt.productId)
            mutable[Keys.SEALED_PAID_KEY] = sealStrategy.seal(receipt.uniquePurchaseKey)
            mutable[Keys.ACTIVATION_TYPE] = Tak1ActivationType.PAID_PERMANENT.code
            mutable[Keys.ACTIVATED_AT_WALL_SEC] = effectiveTimeMs / 1000L
        }
        refreshCooldown()
    }

    suspend fun clearActivationForTesting() {
        dataStore.edit { it.clear() }
        refreshCooldown()
    }

    private fun buildVerifiedState(prefs: Preferences): Tak1ActivationState {
        val cooldownSec = computeCooldownRemainingSeconds(prefs)
        val freeStatus = Tak1FreeRequestStatus.fromCode(prefs[Keys.FREE_REQ_STATUS])
        val freeName = prefs[Keys.FREE_REQ_NAME].orEmpty()
        val freePhone = prefs[Keys.FREE_REQ_PHONE].orEmpty()
        val freeUpdatedAt = prefs[Keys.FREE_REQ_UPDATED_AT] ?: 0L

        val sealedPhone = prefs[Keys.SEALED_PHONE]
        val sealedCode = prefs[Keys.SEALED_CODE]
        val sealedPaidSku = prefs[Keys.SEALED_PAID_SKU]
        val sealedPaidKey = prefs[Keys.SEALED_PAID_KEY]
        val actTypeStr = prefs[Keys.ACTIVATION_TYPE]

        val unsealedPhone = sealedPhone?.let { sealStrategy.unseal(it) }
        val unsealedCode = sealedCode?.let { sealStrategy.unseal(it) }
        val unsealedPaidSku = sealedPaidSku?.let { sealStrategy.unseal(it) }
        val unsealedPaidKey = sealedPaidKey?.let { sealStrategy.unseal(it) }

        val isPaidPermanent = actTypeStr == Tak1ActivationType.PAID_PERMANENT.code &&
            unsealedCode == PAID_PERMANENT_CODE_MARKER &&
            !unsealedPaidSku.isNullOrBlank() &&
            !unsealedPaidKey.isNullOrBlank()
        if (isPaidPermanent) {
            return Tak1ActivationState(
                isActivated = true,
                activationType = Tak1ActivationType.PAID_PERMANENT,
                activatedPhone = unsealedPhone,
                maskedPhone = "خرید دائمی مایکت",
                activatedAtEpochSeconds = prefs[Keys.ACTIVATED_AT_WALL_SEC],
                cooldownRemainingSeconds = cooldownSec,
                freeRequestStatus = freeStatus,
                freeRequestName = freeName,
                freeRequestPhone = freePhone,
                freeRequestUpdatedAtMillis = freeUpdatedAt
            )
        }

        val verification = if (!unsealedPhone.isNullOrBlank() && !unsealedCode.isNullOrBlank()) {
            verifier.verify(rawPhone = unsealedPhone, rawCode = unsealedCode)
        } else {
            null
        }

        return if (verification is Tak1VerificationResult.Valid) {
            val type = Tak1ActivationType.fromCode(prefs[Keys.ACTIVATION_TYPE])
                .takeIf { it != Tak1ActivationType.NONE }
                ?: Tak1ActivationType.FREE_REDBANK_REFERRAL
            Tak1ActivationState(
                isActivated = true,
                activationType = type,
                activatedPhone = verification.normalizedPhone,
                maskedPhone = Tak1PhoneNormalizer.maskForDisplay(verification.normalizedPhone),
                activatedAtEpochSeconds = prefs[Keys.ACTIVATED_AT_WALL_SEC],
                cooldownRemainingSeconds = cooldownSec,
                freeRequestStatus = if (freeStatus == Tak1FreeRequestStatus.NOT_SUBMITTED) {
                    Tak1FreeRequestStatus.ACTIVATED
                } else {
                    freeStatus
                },
                freeRequestName = freeName,
                freeRequestPhone = freePhone,
                freeRequestUpdatedAtMillis = freeUpdatedAt
            )
        } else {
            Tak1ActivationState(
                isActivated = false,
                activationType = Tak1ActivationType.NONE,
                cooldownRemainingSeconds = cooldownSec,
                freeRequestStatus = if (freeStatus == Tak1FreeRequestStatus.ACTIVATED) {
                    Tak1FreeRequestStatus.CODE_RECEIVED
                } else {
                    freeStatus
                },
                freeRequestName = freeName,
                freeRequestPhone = freePhone,
                freeRequestUpdatedAtMillis = freeUpdatedAt
            )
        }
    }

    private fun computeCooldownRemainingSeconds(prefs: Preferences): Int {
        val startElapsed = prefs[Keys.COOLDOWN_START_ELAPSED_MS] ?: return 0
        val startWall = prefs[Keys.COOLDOWN_START_WALL_MS] ?: return 0
        val savedBootCount = prefs[Keys.COOLDOWN_BOOT_COUNT] ?: 0

        val nowElapsed = elapsedRealtimeMsProvider()
        val nowWall = nowWallMsProvider()
        val currentBoot = bootCountProvider()

        val elapsedDeltaMs = if (currentBoot == savedBootCount && nowElapsed >= startElapsed) {
            nowElapsed - startElapsed
        } else {
            // Across reboots, fall back conservatively to wall clock; if user rolled clock backwards, keep cooldown locked.
            if (nowWall < startWall) 0L else nowWall - startWall
        }

        val remainingMs = COOLDOWN_MILLIS - elapsedDeltaMs
        return if (remainingMs > 0L) {
            ((remainingMs + 999L) / 1000L).toInt().coerceAtMost(COOLDOWN_SECONDS)
        } else {
            0
        }
    }

    companion object {
        const val COOLDOWN_SECONDS = 60
        const val COOLDOWN_MILLIS = 60_000L
        const val PAID_PERMANENT_CODE_MARKER = "PAID_PERMANENT_VERIFIED"
        val LOCKED_FREE_REQUEST_STATUSES = setOf(
            Tak1FreeRequestStatus.WAITING_OWNER_REVIEW,
            Tak1FreeRequestStatus.APPROVED,
            Tak1FreeRequestStatus.CODE_RECEIVED,
            Tak1FreeRequestStatus.ACTIVATED
        )
    }
}
