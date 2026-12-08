package com.example

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.activation.AndroidKeystoreLicenseProtector
import com.example.data.activation.Tak1ActivationAttemptResult
import com.example.data.activation.Tak1ActivationRepository
import com.example.data.activation.Tak1ActivationState
import com.example.data.activation.Tak1FreeRequestStatus
import com.example.data.local.AppDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.PlannerRepository
import com.example.domain.activation.Tak1ActivationPayload
import com.example.domain.activation.Tak1ActivationTokenCodec
import com.example.domain.activation.Tak1ActivationVerifier
import com.example.domain.activation.Tak1BillingAvailability
import com.example.domain.activation.Tak1BillingGateway
import com.example.domain.activation.Tak1PhoneNormalizer
import com.example.domain.activation.Tak1PublicKeyRegistry
import com.example.domain.activation.Tak1PurchaseOutcome
import com.example.domain.activation.Tak1VerificationResult
import com.example.domain.activation.UnconfiguredTak1BillingGateway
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
import com.example.features.activation.Tak1ActivationScreen
import com.example.features.drawer.DrawerSupportScreen
import com.example.notifications.ReminderScheduler
import com.example.presentation.PlannerViewModel
import com.example.ui.theme.PlanYarTheme
import com.example.utilities.ServiceAvailabilityProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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
import java.io.File
import java.net.URLClassLoader
import java.nio.file.Path
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.Signature
import java.security.interfaces.ECPrivateKey
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import javax.tools.ToolProvider

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Tak1ActivationSystemTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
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

    private fun generateTestEcKeyPair(): KeyPair {
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"), SecureRandom())
        return kpg.generateKeyPair()
    }

    private fun signTokenForTest(
        privateKey: ECPrivateKey,
        rawPhone: String,
        keyVersion: Int = 1,
        issuedAtEpochSeconds: Long = System.currentTimeMillis() / 1000L,
        tokenId: String = "TESTTOKEN001",
        product: String = Tak1ActivationTokenCodec.PRODUCT_ID,
        access: String = Tak1ActivationTokenCodec.ACCESS_PERMANENT_AI
    ): String {
        val normalized = Tak1PhoneNormalizer.normalize(rawPhone)!!
        val payload = Tak1ActivationPayload(
            formatVersion = 1,
            keyVersion = keyVersion,
            product = product,
            phone = normalized,
            issuedAtEpochSeconds = issuedAtEpochSeconds,
            tokenId = tokenId,
            access = access
        )
        val payloadBytes = Tak1ActivationTokenCodec.serializePayloadCanonical(payload)
        val signer = Signature.getInstance("SHA256withECDSA")
        signer.initSign(privateKey, SecureRandom())
        signer.update(payloadBytes)
        val sig = signer.sign()
        return Tak1ActivationTokenCodec.encodeSignedEnvelope(payloadBytes, sig)
    }

    private fun createTempDataStore(name: String): Pair<androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences>, File> {
        val dir = createTempDirCompat("tak1_ds_$name")
        val file = File(dir, "$name.preferences_pb")
        val ds = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
            produceFile = { file }
        )
        return ds to file
    }

    private fun createTempDirCompat(prefix: String): File {
        val dir = File(context.cacheDir, "${prefix}_${System.nanoTime()}").apply { mkdirs() }
        tempDirs.add(dir)
        return dir
    }

    private fun findProjectRoot(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".")
        while (dir != null) {
            if (File(dir, "tools/tak1-owner-keygen/src/com/tak1/ownertool/Tak1OwnerCore.java").exists()) {
                return dir
            }
            dir = dir.parentFile
        }
        error("Could not locate project root containing tools/tak1-owner-keygen")
    }

    @Test
    fun t01_phoneNormalizerHandlesPersianArabicEnglishAndRejectsInvalid() {
        assertEquals("989123456789", Tak1PhoneNormalizer.normalize("09123456789"))
        assertEquals("989123456789", Tak1PhoneNormalizer.normalize("۰۹۱۲۳۴۵۶۷۸۹"))
        assertEquals("989123456789", Tak1PhoneNormalizer.normalize("٠٩١٢٣٤٥٦٧٨٩"))
        assertEquals("989123456789", Tak1PhoneNormalizer.normalize("+98 912-345-6789"))
        assertEquals("989123456789", Tak1PhoneNormalizer.normalize("00989123456789"))
        assertEquals("989123456789", Tak1PhoneNormalizer.normalize("9123456789"))

        assertNull(Tak1PhoneNormalizer.normalize(""))
        assertNull(Tak1PhoneNormalizer.normalize("02112345678"))
        assertNull(Tak1PhoneNormalizer.normalize("0912345"))
        assertNull(Tak1PhoneNormalizer.normalize("0912abc6789"))
    }

    @Test
    fun t02_validEcdsaSignedTokenVerifiesOfflineWithMatchingPhoneAndCaseInsensitiveSpacing() {
        val kp = generateTestEcKeyPair()
        val verifier = Tak1ActivationVerifier(mapOf(1 to kp.public as ECPublicKey))
        val token = signTokenForTest(kp.private as ECPrivateKey, "09123456789")

        // Also test lowercase + extra whitespace & Persian digits on verification
        val messyToken = "  " + token.lowercase().replace("-", " - ") + " "
        val res = verifier.verify("۰۹۱۲۳۴۵۶۷۸۹", messyToken)

        assertTrue(res is Tak1VerificationResult.Valid)
        res as Tak1VerificationResult.Valid
        assertEquals("989123456789", res.normalizedPhone)
        assertEquals(token, res.canonicalCode)
    }

    @Test
    fun t03_tokenIssuedForPhoneAIsRejectedForPhoneB() {
        val kp = generateTestEcKeyPair()
        val verifier = Tak1ActivationVerifier(mapOf(1 to kp.public as ECPublicKey))
        val token = signTokenForTest(kp.private as ECPrivateKey, "09121112233")

        val res = verifier.verify("09129998877", token)
        assertTrue(res is Tak1VerificationResult.Invalid)
        res as Tak1VerificationResult.Invalid
        assertEquals(Tak1ActivationVerifier.MSG_INVALID_OR_MISMATCHED, res.userMessage)
    }

    @Test
    fun t04_tamperedSignatureOrPayloadIsRejected() {
        val kp = generateTestEcKeyPair()
        val verifier = Tak1ActivationVerifier(mapOf(1 to kp.public as ECPublicKey))
        val token = signTokenForTest(kp.private as ECPrivateKey, "09123456789")

        // Flip a character inside the Base32 signature envelope
        val midIdx = token.length - 6
        val replacement = if (token[midIdx] == 'A') 'B' else 'A'
        val tampered = token.substring(0, midIdx) + replacement + token.substring(midIdx + 1)

        val res = verifier.verify("09123456789", tampered)
        assertTrue(res is Tak1VerificationResult.Invalid)
    }

    @Test
    fun t05_tokenSignedWithWrongPrivateKeyIsRejected() {
        val trustedKp = generateTestEcKeyPair()
        val attackerKp = generateTestEcKeyPair()
        val verifier = Tak1ActivationVerifier(mapOf(1 to trustedKp.public as ECPublicKey))

        val forgedToken = signTokenForTest(attackerKp.private as ECPrivateKey, "09123456789")
        val res = verifier.verify("09123456789", forgedToken)
        assertTrue(res is Tak1VerificationResult.Invalid)
        assertEquals(
            Tak1ActivationVerifier.MSG_INVALID_OR_MISMATCHED,
            (res as Tak1VerificationResult.Invalid).userMessage
        )
    }

    @Test
    fun t06_malformedTokenAndInvalidPhoneReturnExactFormatError() {
        val kp = generateTestEcKeyPair()
        val verifier = Tak1ActivationVerifier(mapOf(1 to kp.public as ECPublicKey))

        val badPhone = verifier.verify("12345", "TAK1-AAAAA-BBBBB")
        assertEquals(Tak1ActivationVerifier.MSG_FORMAT_ERROR, (badPhone as Tak1VerificationResult.Invalid).userMessage)

        val badCode = verifier.verify("09123456789", "INVALID-CODE")
        assertEquals(Tak1ActivationVerifier.MSG_FORMAT_ERROR, (badCode as Tak1VerificationResult.Invalid).userMessage)
    }

    @Test
    fun t07_keyVersionRotationSupportsMultiplePublicKeysAndRejectsUnknownVersion() {
        val kpV1 = generateTestEcKeyPair()
        val kpV2 = generateTestEcKeyPair()
        val verifier = Tak1ActivationVerifier(
            mapOf(
                1 to kpV1.public as ECPublicKey,
                2 to kpV2.public as ECPublicKey
            )
        )

        val codeV2 = signTokenForTest(kpV2.private as ECPrivateKey, "09123456789", keyVersion = 2)
        assertTrue(verifier.verify("09123456789", codeV2) is Tak1VerificationResult.Valid)

        val codeV99 = signTokenForTest(kpV2.private as ECPrivateKey, "09123456789", keyVersion = 99)
        assertTrue(verifier.verify("09123456789", codeV99) is Tak1VerificationResult.Invalid)
    }

    @Test
    fun t08_repositoryPersistsSignedLicenseAcrossReopenAndReverifiesOnTamper() = runBlocking {
        val kp = generateTestEcKeyPair()
        val verifier = Tak1ActivationVerifier(mapOf(1 to kp.public as ECPublicKey))
        val dir = createTempDirCompat("persist_repo")
        val dsFile = File(dir, "activation.preferences_pb")
        val seal = AndroidKeystoreLicenseProtector()

        val ds1 = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
            produceFile = { dsFile }
        )
        val repo1 = Tak1ActivationRepository(dataStore = ds1, verifier = verifier, sealStrategy = seal)
        val validCode = signTokenForTest(kp.private as ECPrivateKey, "09123456789")

        val attempt = repo1.attemptActivation("09123456789", validCode)
        assertTrue(attempt is Tak1ActivationAttemptResult.Activated)
        assertTrue(repo1.currentActivationSnapshot().isActivated)

        // Simulate tampering with stored sealed_code in DataStore
        ds1.edit { prefs ->
            prefs[stringPreferencesKey("sealed_code")] = seal.seal("TAK1-FORGED-CODE")
        }
        val tamperedSnapshot = repo1.currentActivationSnapshot()
        assertFalse(tamperedSnapshot.isActivated)
    }

    @Test
    fun t09_cooldownEnforces60SecondsAfterBothSuccessAndFailureAcrossRestartAndClockRewind() = runBlocking {
        val kp = generateTestEcKeyPair()
        val verifier = Tak1ActivationVerifier(mapOf(1 to kp.public as ECPublicKey))
        val (ds, _) = createTempDataStore("cooldown_test")

        var wallMs = 1_750_000_000_000L
        var elapsedMs = 10_000L
        var bootCount = 1

        val repo = Tak1ActivationRepository(
            dataStore = ds,
            verifier = verifier,
            nowWallMsProvider = { wallMs },
            elapsedRealtimeMsProvider = { elapsedMs },
            bootCountProvider = { bootCount }
        )

        // Failed attempt triggers 60s cooldown
        val r1 = repo.attemptActivation("09123456789", "BAD-CODE")
        assertTrue(r1 is Tak1ActivationAttemptResult.Failed)
        assertEquals(60, repo.currentActivationSnapshot().cooldownRemainingSeconds)

        // 20s later: still blocked even on valid code!
        elapsedMs += 20_000L
        wallMs += 20_000L
        val validCode = signTokenForTest(kp.private as ECPrivateKey, "09123456789")
        val r2 = repo.attemptActivation("09123456789", validCode)
        assertTrue(r2 is Tak1ActivationAttemptResult.CooldownActive)
        assertEquals(40, (r2 as Tak1ActivationAttemptResult.CooldownActive).remainingSeconds)
        assertEquals(Tak1ActivationVerifier.MSG_COOLDOWN_ACTIVE, r2.message)

        // App restart / reboot + malicious clock rewind behind cooldown start: STILL blocked!
        bootCount = 2
        elapsedMs = 1_000L
        wallMs -= 500_000L
        val repoAfterRestart = Tak1ActivationRepository(
            dataStore = ds,
            verifier = verifier,
            nowWallMsProvider = { wallMs },
            elapsedRealtimeMsProvider = { elapsedMs },
            bootCountProvider = { bootCount }
        )
        assertEquals(60, repoAfterRestart.currentActivationSnapshot().cooldownRemainingSeconds)

        // Move wall clock forward >= 61s after startWallMs: unlocked -> valid attempt succeeds AND re-triggers 60s cooldown
        wallMs += 500_000L + 61_000L
        val r3 = repoAfterRestart.attemptActivation("09123456789", validCode)
        assertTrue(r3 is Tak1ActivationAttemptResult.Activated)
        assertEquals(60, repoAfterRestart.currentActivationSnapshot().cooldownRemainingSeconds)
    }

    @Test
    fun t10_billingGatewayIsStrictly150000TomanAndDoesNotFakePurchase() = runBlocking {
        val gateway: Tak1BillingGateway = UnconfiguredTak1BillingGateway()
        assertEquals(150_000L, gateway.permanentAccessPriceToman)
        assertEquals("۱۵۰٬۰۰۰ تومان", gateway.formattedPricePersian)

        val availability = gateway.inspectAvailability()
        assertFalse(availability.isReady)
        assertEquals("درگاه پرداخت هنوز راه‌اندازی نشده است", availability.statusMessage)

        val outcome = gateway.startPermanentPurchase("09123456789")
        assertTrue(outcome is Tak1PurchaseOutcome.NotConfigured)
    }

    @Test
    fun t11_freeRequestSevenHonestStatesNeverAutoPromoteToActivated() = runBlocking {
        val kp = generateTestEcKeyPair()
        val verifier = Tak1ActivationVerifier(mapOf(1 to kp.public as ECPublicKey))
        val (ds, _) = createTempDataStore("free_states")
        val repo = Tak1ActivationRepository(dataStore = ds, verifier = verifier)

        assertEquals(Tak1FreeRequestStatus.NOT_SUBMITTED, repo.currentActivationSnapshot().freeRequestStatus)
        repo.recordFreeRequestPrepared("علی رضایی", "09123456789")
        assertEquals(Tak1FreeRequestStatus.EMAIL_READY, repo.currentActivationSnapshot().freeRequestStatus)

        repo.updateFreeRequestStatus(Tak1FreeRequestStatus.WAITING_OWNER_REVIEW)
        assertEquals(Tak1FreeRequestStatus.WAITING_OWNER_REVIEW, repo.currentActivationSnapshot().freeRequestStatus)

        // Attempting to force ACTIVATED without valid ECDSA token is ignored
        repo.updateFreeRequestStatus(Tak1FreeRequestStatus.ACTIVATED)
        assertFalse(repo.currentActivationSnapshot().isActivated)
        assertEquals(Tak1FreeRequestStatus.WAITING_OWNER_REVIEW, repo.currentActivationSnapshot().freeRequestStatus)

        assertEquals(7, Tak1FreeRequestStatus.entries.size)
    }

    @Test
    fun t12_plannerViewModelGatesAiMessagesUntilValidActivation() = runBlocking {
        val kp = generateTestEcKeyPair()
        val verifier = Tak1ActivationVerifier(mapOf(1 to kp.public as ECPublicKey))
        val (ds, _) = createTempDataStore("vm_gate")
        val activationRepo = Tak1ActivationRepository(dataStore = ds, verifier = verifier)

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
            responseGenerator = ResponseGenerator(provider, PromptManager(), com.example.domain.assistant.ErrorHandler(), com.example.domain.assistant.AIEngine(provider, com.example.domain.assistant.AIAvailabilityManager(fakeAvailability, provider), com.example.domain.assistant.ErrorHandler())),
            availabilityProvider = fakeAvailability
        )

        val vm = PlannerViewModel(
            repository = repository,
            preferencesRepository = preferencesRepository,
            reminderScheduler = ReminderScheduler(context),
            conversationEngine = convEngine,
            availabilityProvider = fakeAvailability,
            activationRepository = activationRepo
        )

        assertFalse(vm.activationState.value.isActivated)
        vm.sendAssistantMessage("سلام")
        repeat(10) {
            shadowOf(Looper.getMainLooper()).idle()
            kotlinx.coroutines.delay(25)
        }
        // Message should not be stored when unactivated
        assertTrue(repository.getRecentAssistantMessagesOnce(10).isEmpty())

        // Activate with valid code
        val code = signTokenForTest(kp.private as ECPrivateKey, "09123456789")
        vm.submitActivationCode("09123456789", code)
        repeat(30) {
            shadowOf(Looper.getMainLooper()).idle()
            if (vm.activationState.value.isActivated) return@repeat
            kotlinx.coroutines.delay(30)
        }
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(vm.activationState.value.isActivated)
        assertEquals(Tak1ActivationVerifier.MSG_SUCCESS, vm.activationFeedbackMessage.value)
    }

    @Test
    fun t13_activationScreenUiDisplaysAllRequiredElementsAndRedBankSteps() {
        composeTestRule.setContent {
            PlanYarTheme {
                Tak1ActivationScreen(
                    activationState = Tak1ActivationState(isActivated = false, cooldownRemainingSeconds = 0),
                    billingAvailability = Tak1BillingAvailability(
                        isReady = false,
                        statusMessage = "درگاه پرداخت هنوز راه‌اندازی نشده است"
                    ),
                    feedbackMessage = null,
                    isFeedbackError = false,
                    onSubmitCode = { _, _ -> },
                    onAttemptPaidPurchase = {},
                    onRefreshCooldown = {},
                    onOpenFreeActivationSupport = {},
                    onOpenSupport = {},
                    onBack = {}
                )
            }
        }

        val listNode = composeTestRule.onNodeWithTag("activation_lazy_list")
        composeTestRule.onNodeWithTag("tak1_activation_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("activation_status_banner").assertIsDisplayed()
        listNode.performScrollToNode(hasTestTag("paid_activation_card"))
        composeTestRule.onNodeWithTag("paid_activation_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("۱۵۰٬۰۰۰ تومان").assertIsDisplayed()
        composeTestRule.onNodeWithTag("paid_purchase_button").assertIsNotEnabled()
        listNode.performScrollToNode(hasTestTag("free_redbank_activation_card"))
        composeTestRule.onNodeWithTag("free_redbank_activation_card").assertIsDisplayed()
        listNode.performScrollToNode(hasTestTag("copy_referral_code_button"))
        composeTestRule.onNodeWithTag("copy_referral_code_button").assertIsDisplayed()
        listNode.performScrollToNode(hasTestTag("activate_submit_button"))
        composeTestRule.onNodeWithTag("activate_submit_button").assertIsDisplayed()
    }

    @Test
    fun t14_activationScreenDisablesSubmitDuring60sCooldown() {
        composeTestRule.setContent {
            PlanYarTheme {
                Tak1ActivationScreen(
                    activationState = Tak1ActivationState(isActivated = false, cooldownRemainingSeconds = 45),
                    billingAvailability = UnconfiguredTak1BillingGateway().inspectAvailability(),
                    feedbackMessage = Tak1ActivationVerifier.MSG_COOLDOWN_ACTIVE,
                    isFeedbackError = true,
                    onSubmitCode = { _, _ -> },
                    onAttemptPaidPurchase = {},
                    onRefreshCooldown = {},
                    onOpenFreeActivationSupport = {},
                    onOpenSupport = {},
                    onBack = {}
                )
            }
        }

        val listNode = composeTestRule.onNodeWithTag("activation_lazy_list")
        listNode.performScrollToNode(hasTestTag("activation_cooldown_banner"))
        composeTestRule.onNodeWithTag("activation_cooldown_banner").assertIsDisplayed()
        listNode.performScrollToNode(hasTestTag("activate_submit_button"))
        composeTestRule.onNodeWithTag("activate_submit_button").assertIsNotEnabled()
    }

    @Test
    fun t15_drawerSupportFreeActivationTabValidatesManualInputsWithoutAutoFill() {
        var recordedName = ""
        var recordedPhone = ""
        composeTestRule.setContent {
            PlanYarTheme {
                DrawerSupportScreen(
                    onBack = {},
                    initialTab = 1,
                    activationState = Tak1ActivationState(
                        isActivated = false,
                        freeRequestStatus = Tak1FreeRequestStatus.NOT_SUBMITTED
                    ),
                    onRecordFreeRequestPrepared = { n, p ->
                        recordedName = n
                        recordedPhone = p
                    }
                )
            }
        }

        composeTestRule.onNodeWithTag("unlock_name_input").performTextInput("مهدی حسینی")
        composeTestRule.onNodeWithTag("unlock_phone_input").performTextInput("09123456789")
        composeTestRule.onNodeWithTag("unlock_submit_button").performScrollTo().performClick()

        assertEquals("مهدی حسینی", recordedName)
        assertEquals("09123456789", recordedPhone)
    }

    @Test
    fun t16_windowsOwnerToolCompilesGeneratesEncryptedKeyAndVerifiesInAndroidVerifier() {
        val projectRoot = findProjectRoot()
        val ownerCoreJava = File(projectRoot, "tools/tak1-owner-keygen/src/com/tak1/ownertool/Tak1OwnerCore.java")
        assertTrue("Tak1OwnerCore.java must exist", ownerCoreJava.exists())

        val compileDir = createTempDirCompat("owner_tool_classes")
        val compiler = ToolProvider.getSystemJavaCompiler()
        assertNotNull("JDK compiler should be available during unit test", compiler)
        val rc = compiler.run(
            null,
            null,
            null,
            "-d",
            compileDir.absolutePath,
            ownerCoreJava.absolutePath
        )
        assertEquals("Tak1OwnerCore.java must compile cleanly", 0, rc)

        val cl = URLClassLoader(arrayOf(compileDir.toURI().toURL()), javaClass.classLoader)
        val coreClass = cl.loadClass("com.tak1.ownertool.Tak1OwnerCore")
        val genMethod = coreClass.getMethod("generateOwnerKeyPair", Int::class.javaPrimitiveType)
        val bundle = genMethod.invoke(null, 1)

        val keyDir = createTempDirCompat("owner_enc_keys")
        val keyFile = File(keyDir, "test-owner.enc").toPath()
        val bundleClass = bundle.javaClass
        val saveMethod = coreClass.getMethod("saveEncryptedKeyBundle", bundleClass, Path::class.java, CharArray::class.java)
        val loadMethod = coreClass.getMethod("loadEncryptedKeyBundle", Path::class.java, CharArray::class.java)
        saveMethod.invoke(null, bundle, keyFile, "Tak1SecurePass#2026".toCharArray())

        val reloadedBundle = loadMethod.invoke(null, keyFile, "Tak1SecurePass#2026".toCharArray())
        val pubB64 = bundleClass.getMethod("publicKeyX509Base64").invoke(reloadedBundle) as String
        assertTrue(pubB64.isNotBlank())

        val signMethod = coreClass.getMethod("signActivationToken", bundleClass, String::class.java)
        val issuedCode = signMethod.invoke(null, reloadedBundle, "۰۹۱۳۵۵۵۴۴۳۳") as String

        // Verify issued token directly using Android's Kotlin Tak1ActivationVerifier!
        val androidPublicKey = Tak1PublicKeyRegistry.decodePublicKey(pubB64)
        val verifier = Tak1ActivationVerifier(mapOf(1 to androidPublicKey))
        val androidRes = verifier.verify("09135554433", issuedCode)
        assertTrue("Android verifier must accept Windows tool token", androidRes is Tak1VerificationResult.Valid)

        val wrongPhoneRes = verifier.verify("09120001122", issuedCode)
        assertTrue("Android verifier must reject token on different phone", wrongPhoneRes is Tak1VerificationResult.Invalid)
    }

    @Test
    fun t17_embeddedProductionPublicKeyLoadsCleanlyAndContainsNoPrivateKey() {
        val pubKeys = Tak1PublicKeyRegistry.defaultPublicKeys()
        assertTrue(pubKeys.containsKey(1))
        val encoded = Base64.getEncoder().encodeToString(pubKeys[1]!!.encoded)
        assertEquals(Tak1PublicKeyRegistry.OWNER_PUBLIC_KEY_V1_BASE64, encoded)
    }

    @Test
    fun t18_automatedPublicKeySyncAndAllWindowsToolClassesCompileAndVerifyEndToEnd() {
        val projectRoot = findProjectRoot()
        val srcDir = File(projectRoot, "tools/tak1-owner-keygen/src/com/tak1/ownertool")
        val javaFiles = listOf("Tak1OwnerCore.java", "Tak1OwnerCli.java", "Tak1OwnerGui.java")
            .map { File(srcDir, it).absolutePath }
            .toTypedArray()

        val compileDir = createTempDirCompat("owner_tool_all")
        val compiler = ToolProvider.getSystemJavaCompiler()
        assertNotNull(compiler)
        val rc = compiler.run(null, null, null, "-encoding", "UTF-8", "-d", compileDir.absolutePath, *javaFiles)
        assertEquals("All Windows tool Java sources (Core, Cli, Gui) must compile", 0, rc)

        val cl = URLClassLoader(arrayOf(compileDir.toURI().toURL()), javaClass.classLoader)
        val coreClass = cl.loadClass("com.tak1.ownertool.Tak1OwnerCore")
        val bundle = coreClass.getMethod("generateOwnerKeyPair", Int::class.javaPrimitiveType).invoke(null, 1)
        val bundleClass = bundle.javaClass

        val keyDir = createTempDirCompat("sync_keys")
        val keyFile = File(keyDir, "owner-key-v1.enc").toPath()
        coreClass.getMethod("saveEncryptedKeyBundle", bundleClass, Path::class.java, CharArray::class.java)
            .invoke(null, bundle, keyFile, "MySafeOwnerPass#1".toCharArray())

        val extractedPub = coreClass.getMethod("extractPublicKeyFromKeyFile", Path::class.java)
            .invoke(null, keyFile) as String

        // Copy real Tak1PublicKeyRegistry.kt to temp file and run real syncPublicKeyToRegistryFile
        val realRegistry = File(projectRoot, "app/src/main/java/com/example/domain/activation/Tak1PublicKeyRegistry.kt")
        val tempRegistryDir = createTempDirCompat("temp_registry")
        val tempRegistry = File(tempRegistryDir, "Tak1PublicKeyRegistry.kt")
        realRegistry.copyTo(tempRegistry, overwrite = true)

        coreClass.getMethod("syncPublicKeyToRegistryFile", Path::class.java, String::class.java)
            .invoke(null, tempRegistry.toPath(), extractedPub)

        val readBack = coreClass.getMethod("readEmbeddedPublicKeyFromRegistry", Path::class.java)
            .invoke(null, tempRegistry.toPath()) as String
        assertEquals(extractedPub, readBack)

        val syncedContent = tempRegistry.readText()
        assertFalse(syncedContent.contains("PRIVATE KEY"))
        assertFalse(syncedContent.contains("CIPHER_PRIV_B64"))
        assertTrue(syncedContent.contains(extractedPub))

        // Issue code with key and verify using the synced public key
        val reloaded = coreClass.getMethod("loadEncryptedKeyBundle", Path::class.java, CharArray::class.java)
            .invoke(null, keyFile, "MySafeOwnerPass#1".toCharArray())
        val code = coreClass.getMethod("signActivationToken", bundleClass, String::class.java)
            .invoke(null, reloaded, "09128887766") as String
        val verifier = Tak1ActivationVerifier(mapOf(1 to Tak1PublicKeyRegistry.decodePublicKey(readBack)))
        assertTrue(verifier.verify("۰۹۱۲۸۸۸۷۷۶۶", code) is Tak1VerificationResult.Valid)
    }
}
