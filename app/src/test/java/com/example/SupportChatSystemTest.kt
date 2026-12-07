package com.example

import android.content.Context
import android.os.Looper
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.PlannerRepository
import com.example.data.repository.RoomConversationHistoryRepository
import com.example.domain.assistant.AIAvailabilityManager
import com.example.domain.assistant.AIEngine
import com.example.domain.assistant.ContextManager
import com.example.domain.assistant.ConversationEngine
import com.example.domain.assistant.ConversationMemory
import com.example.domain.assistant.DailyReviewEngine
import com.example.domain.assistant.ErrorHandler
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
import com.example.domain.support.HttpSupportMessagingGateway
import com.example.domain.support.SupabaseConfig
import com.example.domain.support.SupabaseRealtimeClient
import com.example.domain.support.SupportBackendStatus
import com.example.domain.support.SupportConversationStatus
import com.example.domain.support.SupportCustomerIdentity
import com.example.domain.support.SupportDeliveryStatus
import com.example.domain.support.SupportFetchRepliesOutcome
import com.example.domain.support.SupportInputValidator
import com.example.domain.support.SupportMessagingGateway
import com.example.domain.support.SupportRealtimeState
import com.example.domain.support.SupportRemoteReply
import com.example.domain.support.SupportSendOutcome
import com.example.features.drawer.SupportScreen
import com.example.notifications.ReminderScheduler
import com.example.presentation.PlannerViewModel
import com.example.presentation.SupportScreenMode
import com.example.ui.theme.PlanYarTheme
import com.example.utilities.ServiceAvailabilityProvider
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SupportChatSystemTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: PlannerRepository
    private lateinit var preferencesRepository: UserPreferencesRepository
    private val createdStores = mutableListOf<ViewModelStore>()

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
        createdStores.forEach { it.clear() }
        createdStores.clear()
        db.close()
    }

    private fun buildViewModel(
        supportGateway: SupportMessagingGateway = HttpSupportMessagingGateway("unconfigured"),
        realtimeClient: SupabaseRealtimeClient? = null,
        keySuffix: String = createdStores.size.toString()
    ): PlannerViewModel {
        val availability = object : ServiceAvailabilityProvider {
            override val isAvailable: StateFlow<Boolean> = MutableStateFlow(false)
            override fun refresh(): Boolean = false
        }
        val historyRepo = RoomConversationHistoryRepository(db)
        val aiProvider = UnconfiguredAiProvider()
        val errorHandler = ErrorHandler()
        val aiAvailabilityManager = AIAvailabilityManager(availability, aiProvider, null)
        val aiEngine = AIEngine(aiProvider, aiAvailabilityManager, errorHandler)
        val memoryManager = MemoryManager(repository)
        val conversationMemory = ConversationMemory(historyRepo)
        val reminderScheduler = ReminderScheduler(context)
        val engine = ConversationEngine(
            memoryManager = memoryManager,
            contextManager = ContextManager(repository, memoryManager, conversationMemory),
            intentEngine = IntentDetectionEngine(aiProvider),
            planningEngine = PlanningEngine(repository),
            taskEngine = TaskManagementEngine(repository, reminderScheduler),
            habitEngine = HabitEngine(repository),
            goalEngine = GoalManagementEngine(repository),
            dailyReviewEngine = DailyReviewEngine(repository),
            weeklyReviewEngine = WeeklyReviewEngine(repository),
            recommendationEngine = RecommendationEngine(repository),
            responseGenerator = ResponseGenerator(aiProvider, PromptManager(), errorHandler, aiEngine),
            availabilityProvider = availability,
            repository = repository,
            preferencesRepository = preferencesRepository,
            appContext = context
        )

        val store = ViewModelStore()
        createdStores.add(store)
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return PlannerViewModel(
                    repository = repository,
                    preferencesRepository = preferencesRepository,
                    reminderScheduler = reminderScheduler,
                    conversationEngine = engine,
                    availabilityProvider = availability,
                    supportGateway = supportGateway,
                    supabaseRealtimeClient = realtimeClient,
                    appContext = context
                ) as T
            }
        }
        return ViewModelProvider(store, factory)["support_vm_$keySuffix", PlannerViewModel::class.java]
    }

    private fun awaitUntil(timeoutMs: Long = 5_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!predicate()) {
            shadowOf(Looper.getMainLooper()).idle()
            if (System.currentTimeMillis() >= deadline) {
                throw AssertionError("Timed out after ${timeoutMs}ms waiting for expected condition")
            }
            Thread.sleep(25L)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun validator_validatesRequiredFieldsPhoneDigitsAndProblemLength() {
        val emptyResult = SupportInputValidator.validateStartForm("", "", "")
        assertFalse(emptyResult.isValid)
        assertTrue(emptyResult.nameError != null)
        assertTrue(emptyResult.phoneError != null)
        assertTrue(emptyResult.problemError != null)

        val invalidPhone = SupportInputValidator.validateStartForm("علی رضایی", "1234", "مشکل در بخش یادآورها")
        assertFalse(invalidPhone.isValid)
        assertTrue(invalidPhone.phoneError != null)

        val overLimit = "الف".repeat(SupportInputValidator.MAX_PROBLEM_LENGTH + 1)
        val longProblem = SupportInputValidator.validateStartForm("علی رضایی", "۰۹۱۲۳۴۵۶۷۸۹", overLimit)
        assertFalse(longProblem.isValid)
        assertTrue(longProblem.problemError != null)

        val valid = SupportInputValidator.validateStartForm(
            fullName = "  سارا محمدی ",
            contactPhone = "۰۹۱۲۳۴۵۶۷۸۹",
            shortProblem = " یادآورهای روزانه در ساعت مشخص نمایش داده نمی‌شوند. "
        )
        assertTrue(valid.isValid)
        assertEquals("سارا محمدی", valid.normalizedName)
        assertEquals("09123456789", valid.normalizedPhone)

        val masked = SupportInputValidator.maskPhoneForDisplay("09123456789", usePersianDigits = false)
        assertEquals("0912*****89", masked)
    }

    @Test
    fun viewModel_unconfiguredBackendSavesLocallyWithInitialMessageAndZeroFakeReplies() = runBlocking {
        val vm = buildViewModel(HttpSupportMessagingGateway("unconfigured"))
        awaitUntil { !vm.supportUiState.value.isLoading }

        assertEquals(SupportScreenMode.INITIAL_FORM, vm.supportUiState.value.screenMode)
        assertEquals(SupportBackendStatus.NO_BACKEND_CONFIGURED, vm.supportUiState.value.backendStatus)

        vm.startSupportConversation(
            fullName = "مجتبی کریمی",
            contactPhone = "۰۹۱۲۱۱۱۲۲۳۳",
            shortProblem = "هنگام ثبت عادت جدید پیام خطای تاریخ نمایش داده می‌شود."
        )

        awaitUntil {
            vm.supportUiState.value.screenMode == SupportScreenMode.CHAT &&
                vm.supportUiState.value.messages.size == 1 &&
                !vm.supportUiState.value.isSubmitting
        }

        val stateAfterStart = vm.supportUiState.value
        assertEquals(SupportBackendStatus.NO_BACKEND_CONFIGURED, stateAfterStart.backendStatus)
        assertTrue(stateAfterStart.messages.all { it.isFromUser })
        assertEquals(SupportDeliveryStatus.LOCAL_SAVED.code, stateAfterStart.messages.first().deliveryStatus)
        assertEquals(
            "هنگام ثبت عادت جدید پیام خطای تاریخ نمایش داده می‌شود.",
            stateAfterStart.messages.first().text
        )

        vm.sendSupportMessage("نسخه اندروید گوشی من ۱۴ است.")
        awaitUntil { vm.supportUiState.value.messages.size == 2 && !vm.supportUiState.value.isSubmitting }

        val finalState = vm.supportUiState.value
        assertEquals(2, finalState.messages.size)
        assertTrue(finalState.messages.all { it.isFromUser })
        assertTrue(finalState.messages.all { it.deliveryStatus == SupportDeliveryStatus.LOCAL_SAVED.code })
    }

    @Test
    fun viewModel_duplicateClientMessageIdIsRejectedIdempotently() = runBlocking {
        val vm = buildViewModel(HttpSupportMessagingGateway("unconfigured"))
        awaitUntil { !vm.supportUiState.value.isLoading }

        vm.startSupportConversation(
            fullName = "سارا احمدی",
            contactPhone = "09351112233",
            shortProblem = "درخواست راهنمایی درباره پشتیبان‌گیری اطلاعات"
        )
        awaitUntil { vm.supportUiState.value.messages.size == 1 && !vm.supportUiState.value.isSubmitting }

        val clientId = "client-msg-fixed-1"
        vm.sendSupportMessage("پیام تکراری آزمایشی", explicitClientMessageId = clientId)
        awaitUntil { vm.supportUiState.value.messages.size == 2 && !vm.supportUiState.value.isSubmitting }

        vm.sendSupportMessage("پیام تکراری آزمایشی", explicitClientMessageId = clientId)
        awaitUntil { !vm.supportUiState.value.isSubmitting }

        assertEquals(2, vm.supportUiState.value.messages.size)
    }

    @Test
    fun viewModel_backendFailureAndRetryDeliversAndIngestsRemoteReplies() = runBlocking {
        val fakeGateway = FakeSupportGateway(shouldFail = true)
        val vm = buildViewModel(fakeGateway)
        awaitUntil { !vm.supportUiState.value.isLoading }

        vm.startSupportConversation(
            fullName = "امیر حسینی",
            contactPhone = "09120009988",
            shortProblem = "هماهنگ‌سازی وضعیت هدف با صفحه امروز انجام نشد."
        )
        awaitUntil {
            vm.supportUiState.value.messages.size == 1 &&
                vm.supportUiState.value.messages.first().deliveryStatus == SupportDeliveryStatus.FAILED.code &&
                !vm.supportUiState.value.isSubmitting
        }

        assertEquals(SupportBackendStatus.UNAVAILABLE, vm.supportUiState.value.backendStatus)

        fakeGateway.shouldFail = false
        fakeGateway.repliesToReturn = listOf(
            SupportRemoteReply(
                remoteMessageId = "remote-reply-1",
                text = "گزارش شما دریافت شد و در حال بررسی است.",
                timestamp = System.currentTimeMillis() + 500L
            )
        )

        val failedMsgId = vm.supportUiState.value.messages.first().id
        vm.retrySupportMessage(failedMsgId)
        awaitUntil {
            vm.supportUiState.value.messages.first().deliveryStatus == SupportDeliveryStatus.SENT.code &&
                !vm.supportUiState.value.isSubmitting
        }

        assertEquals(SupportBackendStatus.CONNECTED, vm.supportUiState.value.backendStatus)

        vm.refreshSupportReplies()
        awaitUntil { vm.supportUiState.value.messages.size == 2 }

        val reply = vm.supportUiState.value.messages.last()
        assertFalse(reply.isFromUser)
        assertEquals("گزارش شما دریافت شد و در حال بررسی است.", reply.text)
    }

    @Test
    fun viewModel_persistsSupportConversationsAndMessagesAcrossRestart() = runBlocking {
        val vm1 = buildViewModel(HttpSupportMessagingGateway("unconfigured"), keySuffix = "r1")
        awaitUntil { !vm1.supportUiState.value.isLoading }

        vm1.startSupportConversation(
            fullName = "مریم نوری",
            contactPhone = "09198887766",
            shortProblem = "سوال درباره تنظیم یادآور هفتگی روتین‌ها"
        )
        awaitUntil { vm1.supportUiState.value.messages.size == 1 && !vm1.supportUiState.value.isSubmitting }

        vm1.sendSupportMessage("آیا امکان تنظیم چند زنگ در یک روز هست؟")
        awaitUntil { vm1.supportUiState.value.messages.size == 2 && !vm1.supportUiState.value.isSubmitting }

        val vm2 = buildViewModel(HttpSupportMessagingGateway("unconfigured"), keySuffix = "r2")
        awaitUntil { !vm2.supportUiState.value.isLoading && vm2.supportUiState.value.messages.size == 2 }

        val restored = vm2.supportUiState.value
        assertEquals(SupportScreenMode.CHAT, restored.screenMode)
        assertEquals("مریم نوری", restored.activeConversation?.fullName)
        assertEquals(2, restored.messages.size)
        assertEquals("سوال درباره تنظیم یادآور هفتگی روتین‌ها", restored.messages[0].text)
        assertEquals("آیا امکان تنظیم چند زنگ در یک روز هست؟", restored.messages[1].text)
    }

    @Test
    fun composeSupportScreen_formValidationChatFlowAndBackNavigation() {
        val vm = buildViewModel(HttpSupportMessagingGateway("unconfigured"), keySuffix = "ui")
        awaitUntil { !vm.supportUiState.value.isLoading }

        var backCount = 0
        composeTestRule.setContent {
            val state by vm.supportUiState.collectAsState()
            PlanYarTheme {
                SupportScreen(
                    supportState = state,
                    usePersianDigits = true,
                    onStartConversation = { fullName, phone, problem ->
                        vm.startSupportConversation(fullName, phone, problem)
                    },
                    onSendMessage = { vm.sendSupportMessage(it) },
                    onRetryMessage = { vm.retrySupportMessage(it) },
                    onRefreshReplies = { vm.refreshSupportReplies() },
                    onSelectConversation = { vm.selectSupportConversation(it) },
                    onOpenNewForm = { vm.openNewSupportConversationForm() },
                    onResumeChat = { vm.resumeLatestSupportConversation() },
                    onDismissError = { vm.dismissSupportError() },
                    onBack = { backCount++ }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Step 1: Initial form & validation
        composeTestRule.onNodeWithTag("support_initial_form").assertIsDisplayed()
        composeTestRule.onNodeWithText("برای ارتباط با پشتیبانی، لطفاً اطلاعات زیر را وارد کنید.")
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("support_start_chat_button")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("support_name_input").performScrollTo()
        composeTestRule.onNodeWithTag("support_name_error", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("support_phone_input").performScrollTo()
        composeTestRule.onNodeWithTag("support_phone_error", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("support_problem_input").performScrollTo()
        composeTestRule.onNodeWithTag("support_problem_error", useUnmergedTree = true).assertIsDisplayed()

        // Step 2: Fill form & start chat
        composeTestRule.onNodeWithTag("support_name_input").performScrollTo().performTextInput("حسین باقری")
        composeTestRule.onNodeWithTag("support_phone_input").performScrollTo().performTextInput("۰۹۱۲۴۴۴۵۵۶۶")
        composeTestRule.onNodeWithTag("support_problem_input")
            .performScrollTo()
            .performTextInput("دکمه افزودن دسته‌بندی جدید پاسخ نمی‌دهد.")
        composeTestRule.onNodeWithTag("support_start_chat_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            vm.supportUiState.value.screenMode == SupportScreenMode.CHAT &&
                vm.supportUiState.value.messages.size == 1 &&
                !vm.supportUiState.value.isSubmitting
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("support_chat_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("support_chat_header_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("support_backend_status_badge").assertIsDisplayed()
        composeTestRule.onNodeWithTag("support_message_text_1")
            .assertIsDisplayed()
            .assertTextEquals("دکمه افزودن دسته‌بندی جدید پاسخ نمی‌دهد.")
        composeTestRule.onNodeWithText("۰۹۱۲۴۴۴۵۵۶۶").assertDoesNotExist()

        // Step 3: Send a follow-up message
        composeTestRule.onNodeWithTag("support_message_input").performTextInput("لطفاً بررسی کنید.")
        composeTestRule.onNodeWithTag("support_send_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            vm.supportUiState.value.messages.size == 2 && !vm.supportUiState.value.isSubmitting
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("support_message_text_2")
            .assertIsDisplayed()
            .assertTextEquals("لطفاً بررسی کنید.")

        // Step 4: Switch to new form & test back navigation
        composeTestRule.onNodeWithTag("support_new_chat_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("support_initial_form").assertIsDisplayed()
        composeTestRule.onNodeWithTag("support_resume_chat_button").assertIsDisplayed()

        composeTestRule.onNodeWithTag("subscreen_back_button").performClick()
        assertEquals(1, backCount)
    }

    @Test
    fun supabaseConfig_handlesUnconfiguredAndValidUrlsCorrectly() {
        val unconfigured = SupabaseConfig("unconfigured", "unconfigured")
        assertFalse(unconfigured.isConfigured())
        assertNull(unconfigured.edgeFunctionUrl("support-session"))
        assertNull(unconfigured.realtimeWebSocketUrl())

        val configured = SupabaseConfig(
            rawUrl = "https://abcxyz.supabase.co/",
            rawPublishableKey = "sb_publishable_demo_key"
        )
        assertTrue(configured.isConfigured())
        assertEquals(
            "https://abcxyz.supabase.co/functions/v1/support-session",
            configured.edgeFunctionUrl("support-session")
        )
        assertEquals(
            "wss://abcxyz.supabase.co/realtime/v1/websocket?apikey=sb_publishable_demo_key&vsn=1.0.0",
            configured.realtimeWebSocketUrl()
        )
    }

    @Test
    fun migration6To7_preservesExistingSupportRowsAndAddsRemoteColumns() {
        val dbName = "migration_6_7_test.db"
        context.deleteDatabase(dbName)
        val helperConfig = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(6) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    AppDatabase.MIGRATION_5_6.migrate(db)
                    db.execSQL(
                        """
                        INSERT INTO support_conversations (id, fullName, contactPhone, initialProblem, status, backendTicketId, createdAt, updatedAt)
                        VALUES (10, 'نازنین رحیمی', '09123334455', 'مشکل یادآور صبح', 'LOCAL_ONLY', NULL, 1000, 1000)
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        INSERT INTO support_messages (id, conversationId, text, isFromUser, deliveryStatus, clientMessageId, errorMessage, timestamp)
                        VALUES (20, 10, 'مشکل یادآور صبح', 1, 'LOCAL_SAVED', 'cid-20', NULL, 1000)
                        """.trimIndent()
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        val rawHelper = FrameworkSQLiteOpenHelperFactory().create(helperConfig)
        val rawDb = rawHelper.writableDatabase
        AppDatabase.MIGRATION_6_7.migrate(rawDb)

        rawDb.query("SELECT fullName, customerId, clientCreationKey, remoteConversationId, closedAt FROM support_conversations WHERE id = 10").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("نازنین رحیمی", c.getString(0))
            assertEquals("", c.getString(1))
            assertEquals("", c.getString(2))
            assertTrue(c.isNull(3))
            assertTrue(c.isNull(4))
        }
        rawDb.query("SELECT text, remoteMessageId, deliveredAt, readAt FROM support_messages WHERE id = 20").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("مشکل یادآور صبح", c.getString(0))
            assertTrue(c.isNull(1))
            assertTrue(c.isNull(2))
            assertTrue(c.isNull(3))
        }
        rawDb.close()
        rawHelper.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun viewModel_retryCreationPreservesClientCreationKeyAndPreventsDuplicates() = runBlocking {
        val fakeGateway = FakeSupportGateway(shouldFail = true)
        val vm = buildViewModel(fakeGateway, keySuffix = "idempotent_retry")
        awaitUntil { !vm.supportUiState.value.isLoading }

        vm.startSupportConversation(
            fullName = "رضا محمدی",
            contactPhone = "09127778899",
            shortProblem = "خطای ثبت هدف جدید"
        )
        awaitUntil {
            vm.supportUiState.value.messages.firstOrNull()?.deliveryStatus == SupportDeliveryStatus.FAILED.code &&
                !vm.supportUiState.value.isSubmitting
        }

        val failedMsgId = vm.supportUiState.value.messages.first().id
        fakeGateway.shouldFail = false
        vm.retrySupportMessage(failedMsgId)
        awaitUntil {
            vm.supportUiState.value.messages.first().deliveryStatus != SupportDeliveryStatus.FAILED.code &&
                !vm.supportUiState.value.isSubmitting
        }

        assertEquals(2, fakeGateway.recordedCreationKeys.size)
        assertEquals(fakeGateway.recordedCreationKeys[0], fakeGateway.recordedCreationKeys[1])
        assertEquals(1, vm.supportUiState.value.conversations.size)
        assertNotNull(vm.supportUiState.value.activeConversation?.remoteConversationId)
    }

    @Test
    fun realtimeClient_syncsAdminReplyClosesConversationAndIsolatesOtherUsers() = runBlocking {
        val fakeGateway = FakeSupportGateway(shouldFail = false)
        val realtimeClient = SupabaseRealtimeClient(SupabaseConfig("unconfigured", "unconfigured"))
        val vm = buildViewModel(fakeGateway, realtimeClient, keySuffix = "realtime_isolation")
        awaitUntil { !vm.supportUiState.value.isLoading }

        vm.startSupportConversation(
            fullName = "زهرا کریمی",
            contactPhone = "09125556677",
            shortProblem = "پیگیری تیکت همگام‌سازی زنده"
        )
        awaitUntil {
            vm.supportUiState.value.activeConversation?.remoteConversationId == "11111111-1111-4111-8111-111111111111" &&
                !vm.supportUiState.value.isSubmitting
        }

        // Another customer's conversation event must be ignored completely
        realtimeClient.ingestServerPayload(
            """
            {
              "event": "postgres_changes",
              "topic": "realtime:support_conv_11111111-1111-4111-8111-111111111111",
              "payload": {
                "data": {
                  "table": "support_messages",
                  "type": "INSERT",
                  "record": {
                    "id": "msg-other-user",
                    "conversation_id": "22222222-2222-4222-8222-222222222222",
                    "sender_type": "admin",
                    "client_message_id": "admin-other-1",
                    "message_text": "پیام محرمانه کاربر دیگر",
                    "created_at": "2026-12-07T10:00:00Z"
                  }
                }
              }
            }
            """.trimIndent(),
            targetConversationIdOverride = "11111111-1111-4111-8111-111111111111"
        )

        // Matching conversation admin reply arrives in Realtime
        val replyIso = com.example.domain.support.SupportTimestampParser.formatMillisToIso(
            System.currentTimeMillis() + 5_000L
        )
        realtimeClient.ingestServerPayload(
            """
            {
              "event": "postgres_changes",
              "topic": "realtime:support_conv_11111111-1111-4111-8111-111111111111",
              "payload": {
                "data": {
                  "table": "support_messages",
                  "type": "INSERT",
                  "record": {
                    "id": "msg-admin-live-1",
                    "conversation_id": "11111111-1111-4111-8111-111111111111",
                    "sender_type": "admin",
                    "client_message_id": "admin-live-client-1",
                    "message_text": "سلام زهرا جان، مشکل شما در حال بررسی فوری است.",
                    "created_at": "$replyIso"
                  }
                }
              }
            }
            """.trimIndent(),
            targetConversationIdOverride = "11111111-1111-4111-8111-111111111111"
        )

        awaitUntil { vm.supportUiState.value.messages.size == 2 }
        assertTrue(vm.supportUiState.value.messages.none { it.text.contains("محرمانه کاربر دیگر") })
        assertEquals(
            "سلام زهرا جان، مشکل شما در حال بررسی فوری است.",
            vm.supportUiState.value.messages.last().text
        )

        // Conversation status updated to closed remotely
        realtimeClient.ingestServerPayload(
            """
            {
              "event": "postgres_changes",
              "topic": "realtime:support_conv_11111111-1111-4111-8111-111111111111",
              "payload": {
                "data": {
                  "table": "support_conversations",
                  "type": "UPDATE",
                  "record": {
                    "id": "11111111-1111-4111-8111-111111111111",
                    "status": "closed",
                    "closed_at": "2026-12-07T10:05:00Z",
                    "updated_at": "2026-12-07T10:05:00Z"
                  }
                }
              }
            }
            """.trimIndent(),
            targetConversationIdOverride = "11111111-1111-4111-8111-111111111111"
        )

        awaitUntil {
            SupportConversationStatus.fromCode(vm.supportUiState.value.activeConversation?.status) ==
                SupportConversationStatus.CLOSED
        }

        // Closed conversation must block sending further messages without mutating DB
        vm.sendSupportMessage("پیام بعد از بسته شدن")
        awaitUntil { vm.supportUiState.value.errorMessage?.contains("بسته شده است") == true }
        assertEquals(2, vm.supportUiState.value.messages.size)
    }

    @Test
    fun composeSupportScreen_closedConversationDisablesInputAndShowsNewChatAction() {
        val fakeGateway = FakeSupportGateway(shouldFail = false)
        val realtimeClient = SupabaseRealtimeClient(SupabaseConfig("unconfigured", "unconfigured"))
        val vm = buildViewModel(fakeGateway, realtimeClient, keySuffix = "closed_ui")
        awaitUntil { !vm.supportUiState.value.isLoading }

        vm.startSupportConversation(
            fullName = "نیما فرهادی",
            contactPhone = "09128889900",
            shortProblem = "درخواست بستن گفتگو پس از حل مشکل"
        )
        awaitUntil {
            vm.supportUiState.value.activeConversation?.remoteConversationId != null &&
                !vm.supportUiState.value.isSubmitting
        }

        realtimeClient.ingestServerPayload(
            """
            {
              "event": "postgres_changes",
              "payload": {
                "data": {
                  "table": "support_conversations",
                  "type": "UPDATE",
                  "record": {
                    "id": "11111111-1111-4111-8111-111111111111",
                    "status": "closed",
                    "closed_at": "2026-12-07T10:05:00Z",
                    "updated_at": "2026-12-07T10:05:00Z"
                  }
                }
              }
            }
            """.trimIndent(),
            targetConversationIdOverride = "11111111-1111-4111-8111-111111111111"
        )
        awaitUntil { vm.supportUiState.value.activeConversation?.status == "closed" }

        composeTestRule.setContent {
            val state by vm.supportUiState.collectAsState()
            PlanYarTheme {
                SupportScreen(
                    supportState = state,
                    usePersianDigits = true,
                    onStartConversation = { _, _, _ -> },
                    onSendMessage = { vm.sendSupportMessage(it) },
                    onRetryMessage = { vm.retrySupportMessage(it) },
                    onRefreshReplies = { vm.refreshSupportReplies() },
                    onSelectConversation = { vm.selectSupportConversation(it) },
                    onOpenNewForm = { vm.openNewSupportConversationForm() },
                    onResumeChat = { vm.resumeLatestSupportConversation() },
                    onDismissError = { vm.dismissSupportError() },
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("support_conversation_status_badge").assertIsDisplayed()
        composeTestRule.onNodeWithTag("support_closed_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("support_closed_new_chat_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("support_initial_form").assertIsDisplayed()
    }

    private class FakeSupportGateway(
        var shouldFail: Boolean = false,
        var repliesToReturn: List<SupportRemoteReply> = emptyList()
    ) : SupportMessagingGateway {
        val recordedCreationKeys = mutableListOf<String>()

        override fun inspectBackendStatus(): SupportBackendStatus =
            if (shouldFail) SupportBackendStatus.UNAVAILABLE else SupportBackendStatus.CONNECTED

        override suspend fun createConversationAndSend(
            fullName: String,
            contactPhone: String,
            initialMessage: String,
            clientMessageId: String
        ): SupportSendOutcome = createConversationAndSend(
            fullName = fullName,
            contactPhone = contactPhone,
            initialMessage = initialMessage,
            clientMessageId = clientMessageId,
            identity = null,
            clientCreationKey = clientMessageId
        )

        override suspend fun createConversationAndSend(
            fullName: String,
            contactPhone: String,
            initialMessage: String,
            clientMessageId: String,
            identity: SupportCustomerIdentity?,
            clientCreationKey: String
        ): SupportSendOutcome {
            recordedCreationKeys.add(clientCreationKey)
            return if (shouldFail) {
                SupportSendOutcome.Failure("خطای آزمایشی شبکه")
            } else {
                SupportSendOutcome.Delivered(
                    remoteTicketId = "11111111-1111-4111-8111-111111111111",
                    conversationStatus = "new"
                )
            }
        }

        override suspend fun sendFollowUpMessage(
            remoteTicketId: String?,
            messageText: String,
            clientMessageId: String
        ): SupportSendOutcome = if (shouldFail) {
            SupportSendOutcome.Failure("خطای آزمایشی شبکه")
        } else {
            SupportSendOutcome.Delivered(
                remoteTicketId = remoteTicketId ?: "11111111-1111-4111-8111-111111111111"
            )
        }

        override suspend fun fetchReplies(
            remoteTicketId: String,
            sinceTimestamp: Long
        ): SupportFetchRepliesOutcome = if (shouldFail) {
            SupportFetchRepliesOutcome.Failure("خطای آزمایشی شبکه")
        } else {
            SupportFetchRepliesOutcome.Success(repliesToReturn)
        }
    }
}
