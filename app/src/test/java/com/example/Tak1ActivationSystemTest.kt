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
import com.example.domain.activation.Tak1ActivationCodeGenerator
import com.example.domain.activation.Tak1ActivationVerifier
import com.example.domain.activation.Tak1BillingAvailability
import com.example.domain.activation.Tak1BillingGateway
import com.example.domain.activation.Tak1PurchaseOutcome
import com.example.domain.activation.Tak1VerificationError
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
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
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
            if (File(dir, "TAK1-Owner-Tool.bat").exists() &&
                File(dir, "tools/tak1-owner-tool/tak1-owner-tool.ps1").exists()
            ) {
                return dir
            }
            dir = dir.parentFile
        }
        error("Could not locate project root containing TAK1-Owner-Tool.bat")
    }

    @Test
    fun t01_exactExample09339509691Produces803906196918AndPreservesLeadingZero() {
        // Phone: 09339509691
        // Odd positions (1,3,5,7,9,11): 039061
        // Last 4 digits: 9691
        // Final code (12 digits, 8 at start and end): 803906196918
        val code = Tak1ActivationCodeGenerator.generateCodeForPhone("09339509691")
        assertEquals("803906196918", code)
        assertEquals(12, code?.length)
        assertTrue(code!!.startsWith("8"))
        assertTrue(code.endsWith("8"))

        // Leading zero preserved in odd/last4 even when wrapped in 8...8
        val zeroHeavy = Tak1ActivationCodeGenerator.generateCodeForPhone("09001122334")
        assertEquals("800123423348", zeroHeavy)
        assertEquals(12, zeroHeavy?.length)
        assertTrue(zeroHeavy!!.startsWith("8"))
    }

    @Test
    fun t02_dynamicAlgorithmProducesExact12DigitCodeForMultipleValidPhones() {
        val cases = listOf(
            "09339509691" to "803906196918",
            "09123456789" to "801357967898",
            "09191112233" to "801112322338",
            "09012345678" to "800246856788",
            "09901020304" to "809123403048",
            "09111111111" to "801111111118",
            "۰۹۳۳۹۵۰۹۶۹۱" to "803906196918"
        )
        val verifier = Tak1ActivationVerifier()
        for ((phone, expectedCode) in cases) {
            val generated = Tak1ActivationCodeGenerator.generateCodeForPhone(phone)
            assertEquals("Code mismatch for $phone", expectedCode, generated)
            val result = verifier.verify(phone, expectedCode)
            assertTrue("Expected valid verification for $phone", result is Tak1VerificationResult.Valid)
            assertEquals(expectedCode, (result as Tak1VerificationResult.Valid).canonicalCode)
        }
    }

    @Test
    fun t03_rejects10Digit12DigitLettersAndExtraCharactersInPhone() {
        val verifier = Tak1ActivationVerifier()

        // 10-digit phone numbers rejected
        assertNull(Tak1ActivationCodeGenerator.generateCodeForPhone("9339509691"))
        assertNull(Tak1ActivationCodeGenerator.generateCodeForPhone("0933950969"))
        assertTrue(verifier.verify("9339509691", "803906196918") is Tak1VerificationResult.Invalid)
        assertTrue(verifier.verify("0933950969", "803906196918") is Tak1VerificationResult.Invalid)

        // 12-digit phone numbers rejected
        assertNull(Tak1ActivationCodeGenerator.generateCodeForPhone("093395096910"))
        assertNull(Tak1ActivationCodeGenerator.generateCodeForPhone("989339509691"))
        assertNull(Tak1ActivationCodeGenerator.generateCodeForPhone("009339509691"))
        assertTrue(verifier.verify("093395096910", "803906196918") is Tak1VerificationResult.Invalid)

        // Letters rejected
        assertNull(Tak1ActivationCodeGenerator.generateCodeForPhone("0933950969a"))
        assertNull(Tak1ActivationCodeGenerator.generateCodeForPhone("a9339509691"))
        assertTrue(verifier.verify("0933950969a", "803906196918") is Tak1VerificationResult.Invalid)

        // Extra symbols, spaces, dashes, +, #* rejected
        val badWithSymbols = listOf(
            "+989339509691",
            "0933-9509691",
            "0933 950 9691",
            " 09339509691",
            "09339509691 ",
            "09339509691#",
            "09339509691*"
        )
        for (badPhone in badWithSymbols) {
            assertNull("Must reject extra symbols/spaces: '$badPhone'", Tak1ActivationCodeGenerator.generateCodeForPhone(badPhone))
            val res = verifier.verify(badPhone, "803906196918")
            assertTrue(res is Tak1VerificationResult.Invalid)
            assertEquals(Tak1VerificationError.FORMAT_ERROR, (res as Tak1VerificationResult.Invalid).error)
        }
    }

    @Test
    fun t04_rejectsWrongCodeAndAnyCodeWithSymbolsSpacesOrWrongLength() {
        val verifier = Tak1ActivationVerifier()

        // Valid phone + exact valid 12-digit code accepted
        assertTrue(verifier.verify("09339509691", "803906196918") is Tak1VerificationResult.Valid)

        // Wrong 12-digit code rejected
        val wrongCode = verifier.verify("09339509691", "803906196908")
        assertTrue(wrongCode is Tak1VerificationResult.Invalid)
        assertEquals(Tak1VerificationError.INVALID_OR_MISMATCHED_CODE, (wrongCode as Tak1VerificationResult.Invalid).error)

        // Code from another phone rejected
        val wrongPhone = verifier.verify("09123456789", "803906196918")
        assertTrue(wrongPhone is Tak1VerificationResult.Invalid)
        assertEquals(Tak1VerificationError.INVALID_OR_MISMATCHED_CODE, (wrongPhone as Tak1VerificationResult.Invalid).error)

        // Code with symbols, spaces, letters, or wrong length rejected
        val invalidFormatCodes = listOf(
            "803906196918#*",
            "803906196918#",
            "803906196918*",
            "803906 196918",
            " 803906196918",
            "803906196918 ",
            "803906-196918",
            "80390619691",
            "8039061969180",
            "80390619691a",
            "3906196918"
        )
        for (badCode in invalidFormatCodes) {
            val res = verifier.verify("09339509691", badCode)
            assertTrue("Must reject malformed code '$badCode'", res is Tak1VerificationResult.Invalid)
            assertEquals(Tak1VerificationError.FORMAT_ERROR, (res as Tak1VerificationResult.Invalid).error)
        }
    }

    @Test
    fun t05_activationPersistsAcrossAppRestartAndReverifiesOnTamper() = runBlocking {
        val verifier = Tak1ActivationVerifier()
        val dir = createTempDirCompat("persist_repo")
        val dsFile = File(dir, "activation.preferences_pb")
        val seal = AndroidKeystoreLicenseProtector()

        val scope1 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val ds1 = PreferenceDataStoreFactory.create(scope = scope1, produceFile = { dsFile })
        val repo1 = Tak1ActivationRepository(dataStore = ds1, verifier = verifier, sealStrategy = seal)

        val attempt = repo1.attemptActivation("09339509691", "803906196918")
        assertTrue(attempt is Tak1ActivationAttemptResult.Activated)
        assertTrue(repo1.currentActivationSnapshot().isActivated)
        scope1.cancel()

        // Simulate closing and reopening the app with a fresh DataStore instance on the same file
        val scope2 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val ds2 = PreferenceDataStoreFactory.create(scope = scope2, produceFile = { dsFile })
        val repo2 = Tak1ActivationRepository(dataStore = ds2, verifier = verifier, sealStrategy = seal)

        val reopenedState = repo2.currentActivationSnapshot()
        assertTrue("Activation must persist across app restart", reopenedState.isActivated)
        assertEquals("989339509691", reopenedState.activatedPhone)

        // Simulate tampering with stored sealed_code in DataStore
        ds2.edit { prefs ->
            prefs[stringPreferencesKey("sealed_code")] = seal.seal("000000000000")
        }
        val tamperedSnapshot = repo2.currentActivationSnapshot()
        assertFalse(tamperedSnapshot.isActivated)
        scope2.cancel()
    }

    @Test
    fun t06_cooldownEnforces60SecondsAfterBothSuccessAndFailureAcrossRestartAndClockRewind() = runBlocking {
        val verifier = Tak1ActivationVerifier()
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
        val r1 = repo.attemptActivation("09339509691", "111111111111")
        assertTrue(r1 is Tak1ActivationAttemptResult.Failed)
        assertEquals(60, repo.currentActivationSnapshot().cooldownRemainingSeconds)

        // 20s later: still blocked even with the valid code!
        elapsedMs += 20_000L
        wallMs += 20_000L
        val r2 = repo.attemptActivation("09339509691", "803906196918")
        assertTrue(r2 is Tak1ActivationAttemptResult.CooldownActive)
        assertEquals(40, (r2 as Tak1ActivationAttemptResult.CooldownActive).remainingSeconds)
        assertEquals(Tak1ActivationVerifier.MSG_COOLDOWN_ACTIVE, r2.message)

        // App restart / reboot + clock rewind behind cooldown start: STILL blocked!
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
        val r3 = repoAfterRestart.attemptActivation("09339509691", "803906196918")
        assertTrue(r3 is Tak1ActivationAttemptResult.Activated)
        assertEquals(60, repoAfterRestart.currentActivationSnapshot().cooldownRemainingSeconds)
    }

    @Test
    fun t07_billingGatewayAndFreeRequestStatesRemainIntact() = runBlocking {
        val gateway: Tak1BillingGateway = UnconfiguredTak1BillingGateway()
        val availability = gateway.inspectAvailability()
        assertFalse(availability.isConfigured)
        assertFalse(availability.isReady)
        assertNull(availability.productDetails)
        assertTrue(gateway.fetchProductDetails() is com.example.domain.activation.Tak1ProductFetchOutcome.NotConfigured)
        assertTrue(gateway.startPermanentPurchase("09339509691") is Tak1PurchaseOutcome.NotConfigured)

        val verifier = Tak1ActivationVerifier()
        val (ds, _) = createTempDataStore("free_states")
        val repo = Tak1ActivationRepository(dataStore = ds, verifier = verifier)
        repo.recordFreeRequestPrepared("علی رضایی", "09339509691")
        assertEquals(Tak1FreeRequestStatus.EMAIL_READY, repo.currentActivationSnapshot().freeRequestStatus)
        repo.updateFreeRequestStatus(Tak1FreeRequestStatus.ACTIVATED)
        assertFalse(repo.currentActivationSnapshot().isActivated)
    }

    @Test
    fun t08_plannerViewModelGatesAiMessagesUntilValid10DigitActivation() = runBlocking {
        val verifier = Tak1ActivationVerifier()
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
        assertTrue(repository.getRecentAssistantMessagesOnce(10).isEmpty())

        vm.submitActivationCode("09339509691", "803906196918")
        repeat(80) {
            shadowOf(Looper.getMainLooper()).idle()
            if (vm.activationState.value.isActivated) return@repeat
            kotlinx.coroutines.delay(50)
        }
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(vm.activationState.value.isActivated)
        assertEquals(Tak1ActivationVerifier.MSG_SUCCESS, vm.activationFeedbackMessage.value)
    }

    @Test
    fun t09_activationScreenUiDisplaysFormAndRespects60sCooldown() {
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
        composeTestRule.onNodeWithTag("tak1_activation_screen").assertIsDisplayed()
        composeTestRule.onNodeWithText("رایگان").assertIsDisplayed()
        composeTestRule.onNodeWithText("رایگان (ردبانک)").assertDoesNotExist()
        composeTestRule.onNodeWithTag("free_redbank_activation_card").assertIsDisplayed()

        // Collapsible steps inside Free card
        composeTestRule.onNodeWithTag("free_steps_toggle").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("۱. دانلود و نصب برنامه ردبانک").assertIsDisplayed()

        // Code accordion is present on Free Tab and auto-expanded during cooldown
        listNode.performScrollToNode(hasTestTag("activation_code_accordion_card"))
        composeTestRule.onNodeWithTag("activation_code_accordion_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("activation_cooldown_banner").assertIsDisplayed()
        listNode.performScrollToNode(hasTestTag("activate_submit_button"))
        composeTestRule.onNodeWithTag("activate_submit_button").assertIsNotEnabled()

        // Collapsible FAQ group drawer
        listNode.performScrollToNode(hasTestTag("activation_faq_section"))
        composeTestRule.onNodeWithTag("activation_faq_header").performClick()
        composeTestRule.waitForIdle()
        listNode.performScrollToNode(hasTestTag("faq_item_faq_offline"))
        composeTestRule.onNodeWithTag("faq_item_faq_offline").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("بررسی کد کاملاً آفلاین", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("تطبیق", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("شماره موبایل ۱۱", substring = true).assertDoesNotExist()

        // Switch segmented tab to Paid Showcase Card -> 10-digit code card MUST NOT exist there
        composeTestRule.onNodeWithTag("tab_paid_activation").performClick()
        composeTestRule.waitForIdle()
        listNode.performScrollToNode(hasTestTag("paid_activation_card"))
        composeTestRule.onNodeWithTag("paid_activation_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("activation_code_accordion_card").assertDoesNotExist()
        composeTestRule.onNodeWithTag("activation_code_form_card").assertDoesNotExist()
        composeTestRule.onNodeWithText("هوش مصنوعی همراه تک۱").assertIsDisplayed()
        composeTestRule.onNodeWithText("یک‌بار خرید، دسترسی دائمی").assertIsDisplayed()
        composeTestRule.onNodeWithText("۱۵۰٬۰۰۰ تومان").assertDoesNotExist()
        composeTestRule.onNodeWithTag("paid_features_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("برنامه‌ریزی و پاسخ‌گویی هوشمند دستیار TAK1").performScrollTo().assertIsDisplayed()
        listNode.performScrollToNode(hasTestTag("paid_actions_card"))
        composeTestRule.onNodeWithTag("paid_purchase_button").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun t10_drawerSupportFreeActivationTabValidatesManualInputs() {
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
        composeTestRule.onNodeWithTag("unlock_phone_input").performTextInput("09339509691")
        composeTestRule.onNodeWithTag("unlock_submit_button").performScrollTo().performClick()

        assertEquals("مهدی حسینی", recordedName)
        assertEquals("09339509691", recordedPhone)
    }

    @Test
    fun t11_windowsOwnerToolUsesBuiltInWindowsCapabilitiesAndMatchesAndroidAlgorithmSpec() {
        val projectRoot = findProjectRoot()
        val batFile = File(projectRoot, "TAK1-Owner-Tool.bat")
        val ps1File = File(projectRoot, "tools/tak1-owner-tool/tak1-owner-tool.ps1")
        assertTrue(batFile.exists())
        assertTrue(ps1File.exists())

        val batText = batFile.readText(Charsets.UTF_8)
        assertTrue("Batch launcher must use built-in powershell.exe", batText.contains("powershell.exe"))
        assertFalse("Batch launcher must NOT require JDK/javac", batText.contains("javac"))

        val ps1Text = ps1File.readText(Charsets.UTF_8)
        assertFalse("PowerShell script must NOT add #* suffix", ps1Text.contains("#*"))
        assertFalse("PowerShell script must NOT use ECDSA", ps1Text.contains("ECDSA"))
        assertTrue(ps1Text.contains("^09\\d{9}$"))
        assertTrue(ps1Text.contains("\$digits[0]"))
        assertTrue(ps1Text.contains("\$digits[2]"))
        assertTrue(ps1Text.contains("\$digits[4]"))
        assertTrue(ps1Text.contains("\$digits[6]"))
        assertTrue(ps1Text.contains("\$digits[8]"))
        assertTrue(ps1Text.contains("\$digits[10]"))
        assertTrue(ps1Text.contains("\$digits.Substring(7, 4)"))
        assertTrue(ps1Text.contains("09339509691"))
    }
}
