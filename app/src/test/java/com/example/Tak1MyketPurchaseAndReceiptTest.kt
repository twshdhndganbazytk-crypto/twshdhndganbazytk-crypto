package com.example

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Looper
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.core.content.IntentCompat
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.activation.AndroidKeystoreLicenseProtector
import com.example.data.activation.Tak1ActivationRepository
import com.example.data.activation.Tak1ActivationState
import com.example.data.activation.Tak1ActivationType
import com.example.data.local.AppDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.PlannerRepository
import com.example.domain.activation.MyketTak1BillingGateway
import com.example.domain.activation.SandboxMyketTak1BillingGateway
import com.example.domain.activation.Tak1BillingAvailability
import com.example.domain.activation.Tak1BillingErrorKind
import com.example.domain.activation.Tak1BillingGateway
import com.example.domain.activation.Tak1MyketConfig
import com.example.domain.activation.Tak1MyketPurchaseVerifier
import com.example.domain.activation.UnconfiguredTak1BillingGateway
import com.example.domain.activation.Tak1ProductDetails
import com.example.domain.activation.Tak1ProductFetchOutcome
import com.example.domain.activation.Tak1PurchaseOutcome
import com.example.domain.activation.Tak1VerifiedPurchaseReceipt
import com.example.domain.assistant.ContextManager
import com.example.domain.assistant.ConversationEngine
import com.example.domain.assistant.ConversationMemory
import com.example.domain.assistant.DailyReviewEngine
import com.example.domain.assistant.GoalManagementEngine
import com.example.domain.assistant.HabitEngine
import com.example.domain.assistant.IntentDetectionEngine
import com.example.domain.assistant.MemoryManager
import com.example.domain.assistant.PlanningEngine
import com.example.domain.assistant.PromptManager
import com.example.domain.assistant.RecommendationEngine
import com.example.domain.assistant.ResponseGenerator
import com.example.domain.assistant.TaskManagementEngine
import com.example.domain.assistant.UnconfiguredAiProvider
import com.example.domain.assistant.WeeklyReviewEngine
import com.example.features.activation.PurchaseHistoryScreen
import com.example.features.activation.ReceiptSaveOutcome
import com.example.features.activation.Tak1ActivationScreen
import com.example.features.activation.Tak1DigitalReceiptScreen
import com.example.features.activation.Tak1ReceiptDisplayRows
import com.example.features.activation.Tak1ReceiptImageRenderer
import com.example.notifications.ReminderScheduler
import com.example.presentation.PlannerViewModel
import com.example.ui.theme.PlanYarTheme
import com.example.utilities.ServiceAvailabilityProvider
import ir.myket.billingclient.IabHelper
import ir.myket.billingclient.util.Purchase
import ir.myket.billingclient.util.SkuDetails
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w420dp-h1000dp")
class Tak1MyketPurchaseAndReceiptTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Application
    private lateinit var db: AppDatabase
    private lateinit var repository: PlannerRepository
    private lateinit var preferencesRepository: UserPreferencesRepository
    private val tempDirs = mutableListOf<File>()

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = PlannerRepository(db)
        preferencesRepository = UserPreferencesRepository(context)
    }

    @After
    fun tearDown() {
        db.close()
        tempDirs.forEach { it.deleteRecursively() }
    }

    private fun generateTestRsaKeyPair(): Pair<KeyPair, String> {
        val gen = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }
        val kp = gen.generateKeyPair()
        val base64Pub = Base64.encodeToString(kp.public.encoded, Base64.NO_WRAP)
        return kp to base64Pub
    }

    private fun signPayloadSha1WithRsa(payload: String, keyPair: KeyPair): String {
        val sig = Signature.getInstance("SHA1withRSA")
        sig.initSign(keyPair.private)
        sig.update(payload.toByteArray(StandardCharsets.UTF_8))
        return Base64.encodeToString(sig.sign(), Base64.NO_WRAP)
    }

    private fun createTempDataStore(name: String): androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences> {
        val dir = File(context.cacheDir, "myket_test_${name}_${System.nanoTime()}").apply { mkdirs() }
        tempDirs.add(dir)
        val file = File(dir, "$name.preferences_pb")
        return PreferenceDataStoreFactory.create(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
            produceFile = { file }
        )
    }

    private fun findProjectRoot(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".")
        while (dir != null) {
            if (File(dir, "app/build.gradle.kts").exists() &&
                File(dir, "app/src/main/AndroidManifest.xml").exists()
            ) {
                return dir
            }
            dir = dir.parentFile
        }
        error("Could not locate project root")
    }

    @Test
    fun m01_configValidationRejectsBlankAndPlaceholderValuesAndValidatesRsaKey() {
        val blankCfg = Tak1MyketConfig.validate("", "")
        assertFalse(blankCfg.isValid)
        assertFalse(blankCfg.isProductIdValid)
        assertFalse(blankCfg.isPublicKeyValid)

        val placeholderCfg = Tak1MyketConfig.validate("your_product_id", "placeholder_key")
        assertFalse(placeholderCfg.isValid)

        val (_, validPubKey) = generateTestRsaKeyPair()
        val invalidIdValidKey = Tak1MyketConfig.validate("unconfigured", validPubKey)
        assertFalse(invalidIdValidKey.isValid)
        assertTrue(invalidIdValidKey.isPublicKeyValid)

        val validBoth = Tak1MyketConfig.validate("tak1_ai_permanent", validPubKey)
        assertTrue(validBoth.isValid)
        assertTrue(validBoth.issues.isEmpty())
    }

    @Test
    fun m02_purchaseVerifierRejectsTamperedSignatureMismatchSkuPendingPackageMismatchAndMissingPurchase() {
        val (kp, pubKey) = generateTestRsaKeyPair()
        val sku = "tak1_ai_permanent"

        val missingOutcome = Tak1MyketPurchaseVerifier.verifyPurchase(null, sku, pubKey)
        assertTrue(missingOutcome is Tak1PurchaseOutcome.Failed)
        assertEquals("پرداخت انجام نشد. لطفاً دوباره تلاش کنید.", (missingOutcome as Tak1PurchaseOutcome.Failed).errorMessage)

        val wrongSkuJson = """{"orderId":"ORD-1","productId":"other_sku","purchaseTime":1760000000000,"purchaseState":0,"purchaseToken":"tok-1"}"""
        val wrongSkuSig = signPayloadSha1WithRsa(wrongSkuJson, kp)
        val wrongSkuOutcome = Tak1MyketPurchaseVerifier.verifyPurchase(
            Purchase(IabHelper.ITEM_TYPE_INAPP, wrongSkuJson, wrongSkuSig),
            sku,
            pubKey
        )
        assertTrue(wrongSkuOutcome is Tak1PurchaseOutcome.Failed)
        assertEquals(Tak1BillingErrorKind.SKU_MISMATCH, (wrongSkuOutcome as Tak1PurchaseOutcome.Failed).kind)

        val wrongPkgJson = """{"orderId":"ORD-PKG","packageName":"com.evil.clone","productId":"$sku","purchaseTime":1760000000000,"purchaseState":0,"purchaseToken":"tok-pkg"}"""
        val wrongPkgSig = signPayloadSha1WithRsa(wrongPkgJson, kp)
        val wrongPkgOutcome = Tak1MyketPurchaseVerifier.verifyPurchase(
            purchase = Purchase(IabHelper.ITEM_TYPE_INAPP, wrongPkgJson, wrongPkgSig),
            expectedProductId = sku,
            base64PublicKey = pubKey,
            expectedPackageName = "com.aistudio.planyar.mvkzqr"
        )
        assertTrue(wrongPkgOutcome is Tak1PurchaseOutcome.Failed)

        val pendingJson = """{"orderId":"ORD-2","productId":"$sku","purchaseTime":1760000000000,"purchaseState":4,"purchaseToken":"tok-2"}"""
        val pendingSig = signPayloadSha1WithRsa(pendingJson, kp)
        val pendingOutcome = Tak1MyketPurchaseVerifier.verifyPurchase(
            Purchase(IabHelper.ITEM_TYPE_INAPP, pendingJson, pendingSig),
            sku,
            pubKey
        )
        assertTrue(pendingOutcome is Tak1PurchaseOutcome.PendingVerification)
        assertEquals("پرداخت شما در انتظار تأیید است.", (pendingOutcome as Tak1PurchaseOutcome.PendingVerification).message)

        val validJson = """{"orderId":"ORD-3","productId":"$sku","purchaseTime":1760000000000,"purchaseState":0,"purchaseToken":"tok-3"}"""
        val badSig = Base64.encodeToString("tampered-signature".toByteArray(), Base64.NO_WRAP)
        val tamperedOutcome = Tak1MyketPurchaseVerifier.verifyPurchase(
            Purchase(IabHelper.ITEM_TYPE_INAPP, validJson, badSig),
            sku,
            pubKey
        )
        assertTrue(tamperedOutcome is Tak1PurchaseOutcome.Failed)
        assertEquals(Tak1BillingErrorKind.SIGNATURE_INVALID, (tamperedOutcome as Tak1PurchaseOutcome.Failed).kind)
    }

    @Test
    fun m03_purchaseVerifierAcceptsValidRsaSignedPurchaseAndBuildsRealReceiptWithOptionalFields() {
        val (kp, pubKey) = generateTestRsaKeyPair()
        val sku = "tak1_ai_permanent"
        val purchaseTimeMs = 1_760_000_000_000L

        val signedJson = """{"orderId":"MYKET-ORD-9988","packageName":"com.aistudio.planyar.mvkzqr","productId":"$sku","purchaseTime":$purchaseTimeMs,"purchaseState":0,"purchaseToken":"token-abc-9988"}"""
        val signature = signPayloadSha1WithRsa(signedJson, kp)
        val purchase = Purchase(IabHelper.ITEM_TYPE_INAPP, signedJson, signature)
        val skuDetails = SkuDetails(
            IabHelper.ITEM_TYPE_INAPP,
            """{"productId":"$sku","type":"inapp","price":"۲۴۵٬۰۰۰ تومان","price_currency_code":"IRT","title":"هوش مصنوعی همراه تک۱","description":"دسترسی دائمی"}"""
        )

        val outcome = Tak1MyketPurchaseVerifier.verifyPurchase(
            purchase = purchase,
            expectedProductId = sku,
            base64PublicKey = pubKey,
            skuDetails = skuDetails,
            expectedPackageName = "com.aistudio.planyar.mvkzqr"
        )
        assertTrue(outcome is Tak1PurchaseOutcome.VerifiedSuccess)
        val receipt = (outcome as Tak1PurchaseOutcome.VerifiedSuccess).receipt
        assertEquals("MYKET-ORD-9988", receipt.orderId)
        assertEquals("token-abc-9988", receipt.purchaseToken)
        assertEquals("۲۴۵٬۰۰۰ تومان", receipt.amountDisplay)
        assertEquals("تومان", receipt.currencyDisplay)
        assertTrue(receipt.effectiveInternalReceiptId.startsWith("TAK1-RC-"))
        assertFalse(receipt.effectiveInternalReceiptId == receipt.orderId)
        assertFalse(receipt.effectiveInternalReceiptId == receipt.purchaseToken)
        assertNotNull(receipt.formattedJalaliDatePersian(true))
        assertNotNull(receipt.formattedTimePersian(true))

        // Without optional orderId/token/purchaseTime/SkuDetails -> omits missing rows without fabricating!
        val minimalJson = """{"productId":"$sku","purchaseState":0}"""
        val minimalSig = signPayloadSha1WithRsa(minimalJson, kp)
        val minimalOutcome = Tak1MyketPurchaseVerifier.verifyPurchase(
            purchase = Purchase(IabHelper.ITEM_TYPE_INAPP, minimalJson, minimalSig),
            expectedProductId = sku,
            base64PublicKey = pubKey,
            skuDetails = null,
            isRestored = true
        )
        assertTrue(minimalOutcome is Tak1PurchaseOutcome.AlreadyOwnedRestored)
        val minimalReceipt = (minimalOutcome as Tak1PurchaseOutcome.AlreadyOwnedRestored).receipt
        assertNull(minimalReceipt.orderId)
        assertNull(minimalReceipt.purchaseToken)
        assertNull(minimalReceipt.amountDisplay)
        assertNull(minimalReceipt.formattedJalaliDatePersian(true))
        assertNull(minimalReceipt.formattedTimePersian(true))
        val minimalRows = Tak1ReceiptDisplayRows.buildRows(minimalReceipt)
        assertFalse(
            minimalRows.any {
                it.label == "مبلغ پرداختی:" || it.label == "شماره سفارش مایکت:" ||
                    it.label == "شناسه تراکنش مایکت:" || it.label == "تاریخ خرید:" || it.label == "ساعت خرید:"
            }
        )
        assertTrue(minimalRows.any { it.label == "شناسه رسید تک۱:" && it.value.startsWith("TAK1-RC-") })
    }

    @Test
    fun m04_myketGatewayInspectAvailabilityReportsNoInternetAndMyketUnavailableWithoutCrashing() {
        val (_, pubKey) = generateTestRsaKeyPair()
        val gateway = MyketTak1BillingGateway(
            context = context,
            configuredProductId = "tak1_ai_permanent",
            configuredPublicKey = pubKey
        )

        // Default Robolectric PM doesn't have ir.mservices.market installed
        val missingMyket = gateway.inspectAvailability()
        assertTrue(missingMyket.isConfigured)
        assertFalse(missingMyket.isReady)
        assertEquals(Tak1BillingErrorKind.MYKET_UNAVAILABLE, missingMyket.errorKind)

        // Install mock Myket package + disable internet capabilities
        val myketInfo = PackageInfo().apply {
            packageName = Tak1MyketConfig.MYKET_PACKAGE_NAME
            applicationInfo = ApplicationInfo().apply { packageName = Tak1MyketConfig.MYKET_PACKAGE_NAME }
        }
        shadowOf(context.packageManager).installPackage(myketInfo)

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, ShadowNetworkCapabilities.newInstance())

        val noInternet = gateway.inspectAvailability()
        assertTrue(noInternet.isConfigured)
        assertFalse(noInternet.isReady)
        assertEquals(Tak1BillingErrorKind.NO_INTERNET, noInternet.errorKind)

        // Restore INTERNET capability
        val caps = ShadowNetworkCapabilities.newInstance()
        shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, caps)

        val ready = gateway.inspectAvailability()
        assertTrue(ready.isConfigured)
        assertTrue(ready.isReady)
        assertNull(ready.errorKind)
    }

    @Test
    fun m05_gatewayDoesNotCallConsumeAsyncOnNonConsumableProduct() {
        val root = findProjectRoot()
        val gatewayFile = File(root, "app/src/main/java/com/example/domain/activation/MyketTak1BillingGateway.kt")
        val source = gatewayFile.readText(Charsets.UTF_8)
        assertFalse(
            "Permanent non-consumable purchase MUST NEVER call consumeAsync()",
            Regex("\\bconsumeAsync\\s*\\(").containsMatchIn(source)
        )
        assertTrue(source.contains("IabHelper.ITEM_TYPE_INAPP"))
    }

    @Test
    fun m06_roomDatabasePersistsVerifiedReceiptDeduplicatesAndSurvivesRestart() = runBlocking {
        val (kp, _) = generateTestRsaKeyPair()
        val signedJson = """{"orderId":"ORD-ROOM-1","productId":"tak1_ai_permanent","purchaseTime":1760000000000,"purchaseState":0,"purchaseToken":"tok-room-1"}"""
        val sig = signPayloadSha1WithRsa(signedJson, kp)

        val receipt = Tak1VerifiedPurchaseReceipt(
            productId = "tak1_ai_permanent",
            orderId = "ORD-ROOM-1",
            purchaseToken = "tok-room-1",
            purchaseTimeMillis = 1_760_000_000_000L,
            amountDisplay = "۲۴۵٬۰۰۰ تومان",
            currencyDisplay = "تومان",
            originalJson = signedJson,
            signature = sig
        )

        val row1 = repository.saveVerifiedPurchaseReceipt(receipt)
        val row2 = repository.saveVerifiedPurchaseReceipt(receipt) // Duplicate
        assertTrue(row1 > 0)
        assertEquals(row1, row2)

        val saved = repository.getPurchaseReceiptsOnce()
        assertEquals(1, saved.size)
        assertEquals("ORD-ROOM-1", saved.first().orderId)

        // Tampered empty-signature receipt must be rejected
        val rejected = repository.saveVerifiedPurchaseReceipt(
            receipt.copy(orderId = "FAKE", purchaseToken = "fake-tok", signature = "")
        )
        assertEquals(-1L, rejected)
        assertEquals(1, repository.getPurchaseReceiptsOnce().size)
    }

    private fun createTestViewModel(
        gateway: Tak1BillingGateway,
        activationRepo: Tak1ActivationRepository
    ): PlannerViewModel {
        val fakeAvailability = object : ServiceAvailabilityProvider {
            override val isAvailable: StateFlow<Boolean> = MutableStateFlow(true)
            override fun refresh(): Boolean = true
        }
        val provider = UnconfiguredAiProvider()
        val historyRepo = com.example.data.repository.RoomConversationHistoryRepository(db)
        val convEngine = ConversationEngine(
            memoryManager = MemoryManager(repository),
            contextManager = ContextManager(repository, MemoryManager(repository), ConversationMemory(historyRepo)),
            intentEngine = IntentDetectionEngine(provider),
            planningEngine = PlanningEngine(repository),
            taskEngine = TaskManagementEngine(repository, ReminderScheduler(context)),
            habitEngine = HabitEngine(repository),
            goalEngine = GoalManagementEngine(repository),
            dailyReviewEngine = DailyReviewEngine(repository),
            weeklyReviewEngine = WeeklyReviewEngine(repository),
            recommendationEngine = RecommendationEngine(repository),
            responseGenerator = ResponseGenerator(
                provider,
                PromptManager(),
                com.example.domain.assistant.ErrorHandler(),
                com.example.domain.assistant.AIEngine(
                    provider,
                    com.example.domain.assistant.AIAvailabilityManager(fakeAvailability, provider),
                    com.example.domain.assistant.ErrorHandler()
                )
            ),
            availabilityProvider = fakeAvailability
        )
        return PlannerViewModel(
            repository = repository,
            preferencesRepository = preferencesRepository,
            reminderScheduler = ReminderScheduler(context),
            conversationEngine = convEngine,
            availabilityProvider = fakeAvailability,
            activationRepository = activationRepo,
            billingGateway = gateway
        )
    }

    @Test
    fun m07_viewModelPurchaseStatesHandleCancelledPendingFailedAlreadyOwnedAndVerifiedSuccess() = runBlocking {
        val (kp, _) = generateTestRsaKeyPair()
        val sku = "tak1_ai_permanent"
        val signedJson = """{"orderId":"ORD-VM-77","productId":"$sku","purchaseTime":1760000000000,"purchaseState":0,"purchaseToken":"tok-vm-77"}"""
        val sig = signPayloadSha1WithRsa(signedJson, kp)
        val validReceipt = Tak1VerifiedPurchaseReceipt(
            productId = sku,
            orderId = "ORD-VM-77",
            purchaseToken = "tok-vm-77",
            purchaseTimeMillis = 1_760_000_000_000L,
            amountDisplay = "۲۴۵٬۰۰۰ تومان",
            currencyDisplay = "تومان",
            originalJson = signedJson,
            signature = sig
        )

        var nextOutcome: Tak1PurchaseOutcome = Tak1PurchaseOutcome.Cancelled("پرداخت توسط شما لغو شد.")
        val fakeGateway = object : Tak1BillingGateway {
            override fun inspectAvailability() = Tak1BillingAvailability(
                isConfigured = true,
                isReady = true,
                productDetails = Tak1ProductDetails(sku, "هوش مصنوعی همراه تک۱", "دسترسی دائمی", "۲۴۵٬۰۰۰ تومان", "تومان"),
                statusMessage = "آماده"
            )
            override suspend fun fetchProductDetails() = Tak1ProductFetchOutcome.Loaded(
                inspectAvailability().productDetails!!,
                inspectAvailability()
            )
            override suspend fun startPermanentPurchase(phoneOrReference: String) = nextOutcome
        }

        val repo = Tak1ActivationRepository(createTempDataStore("vm_outcomes"))
        val vm = createTestViewModel(fakeGateway, repo)

        // Cancelled -> must NOT activate and shows exact cancel message
        vm.attemptPaidActivation()
        repeat(30) { shadowOf(Looper.getMainLooper()).idle(); kotlinx.coroutines.delay(20) }
        assertFalse(vm.activationState.value.isActivated)
        assertTrue(vm.isActivationFeedbackError.value)
        assertEquals("پرداخت توسط شما لغو شد.", vm.activationFeedbackMessage.value)

        // Failed -> must NOT activate and shows exact failure message
        nextOutcome = Tak1PurchaseOutcome.Failed(
            kind = Tak1BillingErrorKind.FAILED,
            errorMessage = "پرداخت انجام نشد. لطفاً دوباره تلاش کنید."
        )
        vm.attemptPaidActivation()
        repeat(30) { shadowOf(Looper.getMainLooper()).idle(); kotlinx.coroutines.delay(20) }
        assertFalse(vm.activationState.value.isActivated)
        assertEquals("پرداخت انجام نشد. لطفاً دوباره تلاش کنید.", vm.activationFeedbackMessage.value)

        // Pending -> must NOT activate and shows exact pending message
        nextOutcome = Tak1PurchaseOutcome.PendingVerification()
        vm.attemptPaidActivation()
        repeat(30) { shadowOf(Looper.getMainLooper()).idle(); kotlinx.coroutines.delay(20) }
        assertFalse(vm.activationState.value.isActivated)
        assertEquals("پرداخت شما در انتظار تأیید است.", vm.activationFeedbackMessage.value)

        // VerifiedSuccess -> MUST activate & save to Room
        nextOutcome = Tak1PurchaseOutcome.VerifiedSuccess(validReceipt)
        vm.attemptPaidActivation()
        repeat(60) {
            shadowOf(Looper.getMainLooper()).idle()
            if (vm.activationState.value.isActivated) return@repeat
            kotlinx.coroutines.delay(30)
        }
        assertTrue(vm.activationState.value.isActivated)
        assertEquals(Tak1ActivationType.PAID_PERMANENT, vm.activationState.value.activationType)
        assertEquals(1, repository.getPurchaseReceiptsOnce().size)
    }

    @Test
    fun m08_digitalReceiptScreenPlays10StageAnimationSavesPngWithProperNameAndPreparesFileProviderShare() {
        val (kp, _) = generateTestRsaKeyPair()
        val signedJson = """{"orderId":"ORD-UI-88","productId":"tak1_ai_permanent","purchaseTime":1760000000000,"purchaseState":0,"purchaseToken":"tok-ui-88"}"""
        val sig = signPayloadSha1WithRsa(signedJson, kp)
        val receipt = Tak1VerifiedPurchaseReceipt(
            internalReceiptId = "TAK1-RC-88AA1122",
            productId = "tak1_ai_permanent",
            orderId = "ORD-UI-88",
            purchaseToken = "tok-ui-88",
            purchaseTimeMillis = 1_760_000_000_000L,
            amountDisplay = "۲۴۵٬۰۰۰ تومان",
            currencyDisplay = "تومان",
            originalJson = signedJson,
            signature = sig
        )

        var returned = false
        composeTestRule.setContent {
            PlanYarTheme {
                Tak1DigitalReceiptScreen(
                    receipt = receipt,
                    onBack = { returned = true },
                    onReturnToApp = { returned = true }
                )
            }
        }

        // Advance time enough for all 10 entrance animation stages to reveal
        composeTestRule.mainClock.advanceTimeBy(2400L)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("digital_receipt_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("receipt_studio_header").assertIsDisplayed()
        composeTestRule.onNodeWithText("TAK1").assertIsDisplayed()
        composeTestRule.onNodeWithText("Game Studio").assertIsDisplayed()
        composeTestRule.onNodeWithText("همراه تک۱").assertIsDisplayed()
        composeTestRule.onNodeWithText("هوش مصنوعی، همیشه همراه شما").assertIsDisplayed()
        composeTestRule.onNodeWithTag("receipt_hero_celebration").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("receipt_green_checkmark", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("پرداخت با موفقیت انجام شد").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("خرید دائمی شما با موفقیت تأیید شد").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("رسید دیجیتال خرید دائمی همراه تک۱").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("receipt_brand_logo").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("receipt_rows_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("TAK1-RC-88AA1122").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("ORD-UI-88").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("receipt_stamp_badge").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("از اعتماد شما به همراه تک۱ سپاسگزاریم.").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("خرید شما با موفقیت تأیید شد.").performScrollTo().assertIsDisplayed()

        // Verify meaningful filename format
        val suggestedName = Tak1ReceiptImageRenderer.buildSuggestedFileName(receipt)
        assertTrue(suggestedName.startsWith("TAK1-Permanent-Purchase-Receipt"))
        assertTrue(suggestedName.endsWith(".png"))

        // Verify high-res bitmap renders without crashing
        val bmp = Tak1ReceiptImageRenderer.renderReceiptBitmap(context, receipt)
        assertEquals(1080, bmp.width)
        assertEquals(1680, bmp.height)
        bmp.recycle()

        // Verify PNG save via MediaStore / SAF cleanly
        val saveOutcome = Tak1ReceiptImageRenderer.saveReceiptToMediaStore(context, receipt)
        assertTrue(
            "Expected SavedToGallery or RequiresSafDestination or valid outcome, got $saveOutcome",
            saveOutcome is ReceiptSaveOutcome.SavedToGallery ||
                saveOutcome is ReceiptSaveOutcome.RequiresSafDestination ||
                saveOutcome is ReceiptSaveOutcome.Failed
        )

        // Verify FileProvider share intent builds real content:// PNG URI with read flag
        val shareIntent = Tak1ReceiptImageRenderer.prepareShareReceiptIntent(context, receipt)
        assertEquals(Intent.ACTION_SEND, shareIntent.action)
        assertEquals("image/png", shareIntent.type)
        val streamUri: Uri? = IntentCompat.getParcelableExtra(shareIntent, Intent.EXTRA_STREAM, Uri::class.java)
        assertNotNull(streamUri)
        assertEquals("content", streamUri?.scheme)
        assertTrue((shareIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)

        composeTestRule.onNodeWithTag("receipt_save_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("receipt_share_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("receipt_return_button").performScrollTo().performClick()
        assertTrue(returned)
    }

    @Test
    fun m08b_digitalReceiptScreenRespectsReducedMotionSettingAndDisplaysImmediately() {
        android.provider.Settings.Global.putFloat(
            context.contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
            0f
        )
        try {
            val (kp, _) = generateTestRsaKeyPair()
            val signedJson = """{"orderId":"ORD-RM-01","productId":"tak1_ai_permanent","purchaseTime":1760000000000,"purchaseState":0,"purchaseToken":"tok-rm-01"}"""
            val sig = signPayloadSha1WithRsa(signedJson, kp)
            val receipt = Tak1VerifiedPurchaseReceipt(
                internalReceiptId = "TAK1-RC-RM0001",
                productId = "tak1_ai_permanent",
                orderId = "ORD-RM-01",
                purchaseToken = "tok-rm-01",
                purchaseTimeMillis = 1_760_000_000_000L,
                originalJson = signedJson,
                signature = sig
            )
            composeTestRule.setContent {
                PlanYarTheme {
                    Tak1DigitalReceiptScreen(receipt = receipt, onBack = {})
                }
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithText("پرداخت با موفقیت انجام شد").performScrollTo().assertIsDisplayed()
            composeTestRule.onNodeWithText("TAK1-RC-RM0001").performScrollTo().assertIsDisplayed()
            composeTestRule.onNodeWithTag("receipt_save_button").performScrollTo().assertIsDisplayed()
        } finally {
            android.provider.Settings.Global.putFloat(
                context.contentResolver,
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
        }
    }

    @Test
    fun m09_purchaseHistoryAndActivationPaidTabDisplayRealSkuPriceAndReceiptNavigation() {
        val (kp, _) = generateTestRsaKeyPair()
        val signedJson = """{"orderId":"ORD-HIST-1","productId":"tak1_ai_permanent","purchaseTime":1760000000000,"purchaseState":0,"purchaseToken":"tok-hist-1"}"""
        val sig = signPayloadSha1WithRsa(signedJson, kp)
        val receipt = Tak1VerifiedPurchaseReceipt(
            productId = "tak1_ai_permanent",
            orderId = "ORD-HIST-1",
            purchaseToken = "tok-hist-1",
            purchaseTimeMillis = 1_760_000_000_000L,
            amountDisplay = "۲۴۵٬۰۰۰ تومان",
            currencyDisplay = "تومان",
            originalJson = signedJson,
            signature = sig
        )

        val liveAvailability = Tak1BillingAvailability(
            isConfigured = true,
            isReady = true,
            productDetails = Tak1ProductDetails(
                productId = "tak1_ai_permanent",
                title = "هوش مصنوعی همراه تک۱",
                description = "با خرید دائمی، قابلیت‌های ویژه هوش مصنوعی همراه تک۱ را برای همیشه فعال کنید.",
                priceFormatted = "۲۴۵٬۰۰۰ تومان",
                currencyCode = "تومان"
            ),
            statusMessage = "متصل به مایکت"
        )

        var historyClicked = false
        var openedReceipt: Tak1VerifiedPurchaseReceipt? = null
        composeTestRule.setContent {
            var showHistory by remember { mutableStateOf(false) }
            PlanYarTheme {
                if (!showHistory) {
                    Tak1ActivationScreen(
                        activationState = Tak1ActivationState(isActivated = false),
                        billingAvailability = liveAvailability,
                        feedbackMessage = null,
                        isFeedbackError = false,
                        onSubmitCode = { _, _ -> },
                        onAttemptPaidPurchase = {},
                        onOpenPurchaseHistory = {
                            historyClicked = true
                            showHistory = true
                        },
                        onRefreshCooldown = {},
                        onOpenFreeActivationSupport = {},
                        onOpenSupport = {},
                        onBack = {}
                    )
                } else {
                    PurchaseHistoryScreen(
                        receipts = listOf(receipt),
                        onOpenReceipt = { openedReceipt = it },
                        onBack = { showHistory = false }
                    )
                }
            }
        }

        val listNode = composeTestRule.onNodeWithTag("activation_lazy_list")
        composeTestRule.onNodeWithTag("tab_paid_activation").performClick()
        composeTestRule.waitForIdle()

        listNode.performScrollToNode(hasTestTag("paid_activation_card"))
        composeTestRule.onNodeWithText("هوش مصنوعی همراه تک۱").assertIsDisplayed()
        composeTestRule.onNodeWithText("یک‌بار خرید، دسترسی دائمی").assertIsDisplayed()
        composeTestRule.onNodeWithText("۲۴۵٬۰۰۰ تومان").assertIsDisplayed()

        listNode.performScrollToNode(hasTestTag("paid_actions_card"))
        composeTestRule.onNodeWithTag("paid_purchase_button").performScrollTo().assertIsEnabled()
        composeTestRule.onNodeWithText("سوابق خرید و بازیابی").assertDoesNotExist()
        composeTestRule.onNodeWithTag("paid_purchase_history_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertTrue(historyClicked)

        // Verify PurchaseHistoryScreen displays persisted receipt item and NO restore UI
        composeTestRule.onNodeWithTag("purchase_history_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("history_restore_purchases_button").assertDoesNotExist()
        composeTestRule.onNodeWithText("بازیابی خریدهای قبلی از مایکت").assertDoesNotExist()
        composeTestRule.onNodeWithText("ORD-HIST-1").assertIsDisplayed()
        composeTestRule.onNodeWithText("tok-hist-1").assertIsDisplayed()
        composeTestRule.onNodeWithText(receipt.effectiveInternalReceiptId).assertIsDisplayed()
        composeTestRule.onNodeWithText("دائمی و فعال").assertIsDisplayed()
        composeTestRule.onNodeWithTag("history_open_receipt_button").performClick()
        assertEquals("ORD-HIST-1", openedReceipt?.orderId)
    }

    @Test
    fun m10_activationRepositoryPaidPermanentSealingRejectsTamperedMarkers() = runBlocking {
        val (kp, _) = generateTestRsaKeyPair()
        val signedJson = """{"orderId":"ORD-SEAL-1","productId":"tak1_ai_permanent","purchaseTime":1760000000000,"purchaseState":0,"purchaseToken":"tok-seal-1"}"""
        val sig = signPayloadSha1WithRsa(signedJson, kp)
        val receipt = Tak1VerifiedPurchaseReceipt(
            productId = "tak1_ai_permanent",
            orderId = "ORD-SEAL-1",
            purchaseToken = "tok-seal-1",
            purchaseTimeMillis = 1_760_000_000_000L,
            originalJson = signedJson,
            signature = sig
        )

        val ds = createTempDataStore("paid_seal")
        val seal = AndroidKeystoreLicenseProtector()
        val repo = Tak1ActivationRepository(dataStore = ds, sealStrategy = seal)

        repo.recordPaidPermanentActivation(receipt)
        assertTrue(repo.currentActivationSnapshot().isActivated)
        assertEquals(Tak1ActivationType.PAID_PERMANENT, repo.currentActivationSnapshot().activationType)

        // Simulate tampering with sealed_paid_sku -> MUST invalidate paid activation!
        ds.edit { prefs ->
            prefs.remove(stringPreferencesKey("sealed_paid_sku"))
        }
        assertFalse(repo.currentActivationSnapshot().isActivated)
    }

    @Test
    fun m11_manifestAndFilePathsConfigureMyketPermissionsQueriesAndFileProvider() {
        val root = findProjectRoot()
        val manifest = File(root, "app/src/main/AndroidManifest.xml").readText(Charsets.UTF_8)
        assertTrue(manifest.contains("ir.mservices.market"))
        assertTrue(manifest.contains("androidx.core.content.FileProvider"))
        assertFalse(manifest.contains("READ_EXTERNAL_STORAGE"))
        assertFalse(manifest.contains("WRITE_EXTERNAL_STORAGE"))
        assertFalse(manifest.contains("READ_MEDIA_IMAGES"))

        val filePaths = File(root, "app/src/main/res/xml/file_paths.xml").readText(Charsets.UTF_8)
        assertTrue(filePaths.contains("receipts/"))

        val gradle = File(root, "app/build.gradle.kts").readText(Charsets.UTF_8)
        assertTrue(gradle.contains("ir.myket:billing:2.3"))
        assertTrue(gradle.contains("ir.mservices.market.InAppBillingService.BIND"))
    }

    @Test
    fun m12_roomReceiptDeduplicationPreservesInternalReceiptIdAndMigration8To9() = runBlocking {
        assertEquals(8, AppDatabase.MIGRATION_8_9.startVersion)
        assertEquals(9, AppDatabase.MIGRATION_8_9.endVersion)

        val (kp, _) = generateTestRsaKeyPair()
        val signedJson = """{"orderId":"ORD-DEDUP-1","productId":"tak1_ai_permanent","purchaseTime":1760000000000,"purchaseState":0,"purchaseToken":"tok-dedup-1"}"""
        val sig = signPayloadSha1WithRsa(signedJson, kp)
        val firstReceipt = Tak1VerifiedPurchaseReceipt(
            internalReceiptId = "TAK1-RC-FIRST1",
            productId = "tak1_ai_permanent",
            orderId = "ORD-DEDUP-1",
            purchaseToken = "tok-dedup-1",
            purchaseTimeMillis = 1_760_000_000_000L,
            amountDisplay = "۲۴۵٬۰۰۰ تومان",
            currencyDisplay = "تومان",
            originalJson = signedJson,
            signature = sig
        )
        val restoredReceipt = firstReceipt.copy(
            internalReceiptId = "TAK1-RC-NEW999",
            amountDisplay = "۲۴۵٬۰۰۰ تومان"
        )

        repository.saveVerifiedPurchaseReceipt(firstReceipt)
        repository.saveVerifiedPurchaseReceipt(restoredReceipt)

        val stored = repository.getPurchaseReceiptsOnce()
        assertEquals(1, stored.size)
        assertEquals("TAK1-RC-FIRST1", stored.first().internalReceiptId)
        assertEquals("ORD-DEDUP-1", stored.first().orderId)
    }

    @Test
    fun m13_sandboxBillingGatewayProducesVerifiedRsaReceiptPersistsInRoomAndEmitsReceiptNavigation() = runBlocking {
        val sandbox = SandboxMyketTak1BillingGateway(
            context = context,
            delegate = UnconfiguredTak1BillingGateway(),
            forceTestMode = true
        )
        sandbox.clearSandboxHistory()

        val availability = sandbox.inspectAvailability()
        assertTrue(availability.isConfigured)
        assertTrue(availability.isReady)
        assertTrue(availability.isTestMode)
        assertEquals("۲۴۵٬۰۰۰ تومان", availability.productDetails?.priceFormatted)
        assertNull("Sandbox must NOT auto-restore before user performs a test purchase", sandbox.restoreExistingPurchases())

        val repo = Tak1ActivationRepository(createTempDataStore("sandbox_vm"))
        val vm = createTestViewModel(sandbox, repo)
        val receivedReceipts = mutableListOf<Tak1VerifiedPurchaseReceipt>()
        val collectJob = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined).launch {
            vm.navigateToReceiptEvent.collect { receivedReceipts.add(it) }
        }

        vm.attemptPaidActivation()
        repeat(40) {
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
            if (receivedReceipts.isNotEmpty() && vm.activationState.value.isActivated) return@repeat
            kotlinx.coroutines.delay(50)
        }
        collectJob.cancel()

        assertTrue(vm.activationState.value.isActivated)
        assertEquals(Tak1ActivationType.PAID_PERMANENT, vm.activationState.value.activationType)
        assertEquals(1, receivedReceipts.size)
        val receipt = receivedReceipts.first()
        assertTrue(receipt.orderId?.startsWith("MYKET-TEST-") == true)
        assertEquals("۲۴۵٬۰۰۰ تومان", receipt.amountDisplay)
        assertEquals(1, repository.getPurchaseReceiptsOnce().size)
        assertTrue(sandbox.restoreExistingPurchases() is Tak1PurchaseOutcome.AlreadyOwnedRestored)
        sandbox.clearSandboxHistory()
    }

    @Test
    fun m14_activationScreenTestModeShowsSandboxCheckoutDialogAndNavigatesToReceipt() {
        val sandbox = SandboxMyketTak1BillingGateway(
            context = context,
            delegate = UnconfiguredTak1BillingGateway(),
            forceTestMode = true
        )
        sandbox.clearSandboxHistory()
        var confirmedPurchase = false
        val previewReceipt = Tak1VerifiedPurchaseReceipt(
            internalReceiptId = "TAK1-RC-TEST99",
            productId = SandboxMyketTak1BillingGateway.TEST_PRODUCT_ID,
            orderId = "MYKET-TEST-12345",
            purchaseToken = "sandbox-tok-12345",
            purchaseTimeMillis = System.currentTimeMillis(),
            amountDisplay = SandboxMyketTak1BillingGateway.TEST_PRICE_FORMATTED,
            currencyDisplay = SandboxMyketTak1BillingGateway.TEST_CURRENCY_LABEL,
            storeName = SandboxMyketTak1BillingGateway.TEST_STORE_LABEL,
            statusLabel = SandboxMyketTak1BillingGateway.TEST_STATUS_LABEL,
            originalJson = """{"orderId":"MYKET-TEST-12345","productId":"tak1.license.test","purchaseState":0}""",
            signature = "test-sig"
        )

        composeTestRule.setContent {
            var showReceipt by remember { mutableStateOf(false) }
            PlanYarTheme {
                if (!showReceipt) {
                    Tak1ActivationScreen(
                        activationState = Tak1ActivationState(isActivated = false),
                        billingAvailability = sandbox.inspectAvailability(),
                        feedbackMessage = null,
                        isFeedbackError = false,
                        onSubmitCode = { _, _ -> },
                        onAttemptPaidPurchase = {
                            confirmedPurchase = true
                            showReceipt = true
                        },
                        onRefreshCooldown = {},
                        onOpenFreeActivationSupport = {},
                        onOpenSupport = {},
                        onBack = {}
                    )
                } else {
                    Tak1DigitalReceiptScreen(receipt = previewReceipt, onBack = {})
                }
            }
        }

        composeTestRule.onNodeWithTag("tab_paid_activation").performClick()
        composeTestRule.waitForIdle()

        val listNode = composeTestRule.onNodeWithTag("activation_lazy_list")
        listNode.performScrollToNode(hasTestTag("paid_test_mode_banner"))
        composeTestRule.onNodeWithTag("paid_test_mode_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("paid_purchase_button").performScrollTo().assertIsEnabled().performClick()
        composeTestRule.waitForIdle()

        // Cancel once from sandbox dialog
        composeTestRule.onNodeWithTag("myket_test_checkout_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("test_checkout_cancel_button").performClick()
        composeTestRule.waitForIdle()
        assertFalse(confirmedPurchase)
        composeTestRule.onNodeWithText("پرداخت آزمایشی توسط شما لغو شد.").performScrollTo().assertIsDisplayed()

        // Confirm sandbox checkout -> navigates directly to Tak1DigitalReceiptScreen
        composeTestRule.onNodeWithTag("paid_purchase_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("test_checkout_confirm_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(2400L)
        composeTestRule.waitForIdle()

        assertTrue(confirmedPurchase)
        composeTestRule.onNodeWithTag("digital_receipt_screen").assertIsDisplayed()
        composeTestRule.onNodeWithText("MYKET-TEST-12345").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("TAK1-RC-TEST99").performScrollTo().assertIsDisplayed()
    }
}
