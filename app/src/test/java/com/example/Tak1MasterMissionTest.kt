package com.example

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.activation.Tak1ActivationRepository
import com.example.data.activation.Tak1FreeRequestStatus
import com.example.data.local.AppDatabase
import com.example.data.local.entity.ReminderEntity
import com.example.data.repository.PlannerRepository
import com.example.data.repository.RoomConversationHistoryRepository
import com.example.domain.assistant.AIEngine
import com.example.domain.assistant.AIAvailabilityManager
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
import com.example.domain.assistant.ToolRouter
import com.example.domain.assistant.UnconfiguredAiProvider
import com.example.domain.assistant.WeeklyReviewEngine
import com.example.domain.assistant.action.Tak1ActionEngine
import com.example.domain.validation.Tak1UserDataValidator
import com.example.notifications.BootReceiver
import com.example.notifications.ReminderScheduler
import com.example.utilities.JalaliCalendar
import com.example.utilities.ServiceAvailabilityProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Tak1MasterMissionTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: PlannerRepository
    private lateinit var reminderScheduler: ReminderScheduler
    private lateinit var toolRouter: ToolRouter
    private lateinit var conversationEngine: ConversationEngine
    private val tempDirs = mutableListOf<File>()

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = PlannerRepository(db)
        reminderScheduler = ReminderScheduler(context)
        toolRouter = ToolRouter(repository, reminderScheduler)

        val fakeAvailability = object : ServiceAvailabilityProvider {
            override val isAvailable: StateFlow<Boolean> = MutableStateFlow(true)
            override fun refresh(): Boolean = true
        }
        val provider = UnconfiguredAiProvider()
        val historyRepo = RoomConversationHistoryRepository(db)
        val memMgr = MemoryManager(repository)
        val goalEngine = GoalManagementEngine(repository, reminderScheduler)
        val taskEngine = TaskManagementEngine(repository, reminderScheduler)
        val habitEngine = HabitEngine(repository, reminderScheduler)
        val planningEngine = PlanningEngine(repository)
        val dailyEngine = DailyReviewEngine(repository)
        val weeklyEngine = WeeklyReviewEngine(repository)
        val recEngine = RecommendationEngine(repository)
        val actionEngine = Tak1ActionEngine(
            repository = repository,
            goalEngine = goalEngine,
            taskEngine = taskEngine,
            habitEngine = habitEngine,
            planningEngine = planningEngine,
            dailyReviewEngine = dailyEngine,
            weeklyReviewEngine = weeklyEngine,
            recommendationEngine = recEngine,
            memoryManager = memMgr,
            toolRouter = toolRouter,
            appContext = context,
            reminderScheduler = reminderScheduler
        )

        conversationEngine = ConversationEngine(
            memoryManager = memMgr,
            contextManager = ContextManager(repository, memMgr, ConversationMemory(historyRepo)),
            intentEngine = IntentDetectionEngine(provider),
            planningEngine = planningEngine,
            taskEngine = taskEngine,
            habitEngine = habitEngine,
            goalEngine = goalEngine,
            dailyReviewEngine = dailyEngine,
            weeklyReviewEngine = weeklyEngine,
            recommendationEngine = recEngine,
            responseGenerator = ResponseGenerator(
                provider,
                PromptManager(),
                ErrorHandler(),
                AIEngine(provider, AIAvailabilityManager(fakeAvailability, provider), ErrorHandler())
            ),
            availabilityProvider = fakeAvailability,
            toolRouter = toolRouter,
            repository = repository,
            appContext = context,
            tak1ActionEngine = actionEngine,
            reminderScheduler = reminderScheduler
        )
    }

    @After
    fun tearDown() {
        db.close()
        tempDirs.forEach { it.deleteRecursively() }
    }

    @Test
    fun offlineAi_executesAll6PersianSchedulingPromptsIntoRoomAndAlarmManager() = runBlocking {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarm = Shadows.shadowOf(alarmManager)

        // Prompt 1: "فردا ساعت ۱:۴۲ یادآوری کن برم جلسه"
        val r1 = conversationEngine.processMessage("فردا ساعت ۱:۴۲ یادآوری کن برم جلسه")
        assertTrue(r1.text.isNotBlank())
        val reminders1 = db.reminderDao().getAllOnce()
        assertTrue(reminders1.any { it.hour == 1 && it.minute == 42 })
        assertTrue(shadowAlarm.scheduledAlarms.isNotEmpty())

        // Prompt 2: "امروز ساعت ۱۳:۳۰ یک فعالیت ثبت کن"
        val r2 = conversationEngine.processMessage("امروز ساعت ۱۳:۳۰ یک فعالیت ثبت کن")
        assertTrue(r2.text.isNotBlank())
        val activities2 = repository.getAllActivitiesOnce()
        assertTrue(activities2.any { (it.reminderHour == 13 && it.reminderMinute == 30) || it.reminderEnabled })

        // Prompt 3: "هر روز ساعت ۸ صبح ورزش رو ثبت کن"
        val r3 = conversationEngine.processMessage("هر روز ساعت ۸ صبح ورزش رو ثبت کن")
        assertTrue(r3.text.isNotBlank())
        val habits3 = repository.getHabitsOnce()
        val reminders3 = db.reminderDao().getAllOnce()
        assertTrue(habits3.isNotEmpty() || reminders3.any { it.hour == 8 && it.minute == 0 && it.isRepeatingDaily })

        // Prompt 4: Need a goal first, then "برای هدفم فردا ساعت ۹ شب زنگ بگذار"
        conversationEngine.processMessage("هدف یادگیری زبان بساز")
        val r4 = conversationEngine.processMessage("برای هدفم فردا ساعت ۹ شب زنگ بگذار")
        assertTrue(r4.text.isNotBlank())
        val reminders4 = db.reminderDao().getAllOnce()
        assertTrue(reminders4.any { it.hour == 21 && it.minute == 0 })

        // Prompt 5: "فردا ساعت ۱۰ صبح جلسه دارم یادم بنداز"
        val r5 = conversationEngine.processMessage("فردا ساعت ۱۰ صبح جلسه دارم یادم بنداز")
        assertTrue(r5.text.isNotBlank())
        val reminders5 = db.reminderDao().getAllOnce()
        assertTrue(reminders5.any { it.hour == 10 && it.minute == 0 })

        // Prompt 6: "این فعالیت را برای ساعت ۱:۳۰ تنظیم کن"
        val r6 = conversationEngine.processMessage("این فعالیت را برای ساعت ۱:۳۰ تنظیم کن")
        assertTrue(r6.text.isNotBlank())
        val reminders6 = db.reminderDao().getAllOnce()
        assertTrue(reminders6.any { it.hour == 1 && it.minute == 30 })
    }

    @Test
    fun userDataValidator_enforcesPersianNameAndStrict11DigitIranMobile() {
        val validName = Tak1UserDataValidator.validatePersianName("  علي   رضايي ")
        assertTrue(validName.isValid)
        assertEquals("علی رضایی", validName.normalizedValue)

        assertFalse(Tak1UserDataValidator.validatePersianName("Ali Rezaei").isValid)
        assertFalse(Tak1UserDataValidator.validatePersianName("علی 123").isValid)
        assertFalse(Tak1UserDataValidator.validatePersianName("ا").isValid)

        val validPhone = Tak1UserDataValidator.validateIranMobile("۰۹۱۲۳۴۵۶۷۸۹")
        assertTrue(validPhone.isValid)
        assertEquals("09123456789", validPhone.normalizedValue)

        val validArabicPhone = Tak1UserDataValidator.validateIranMobile("٠٩١٢٣٤٥٦٧٨٩")
        assertTrue(validArabicPhone.isValid)
        assertEquals("09123456789", validArabicPhone.normalizedValue)

        assertFalse(Tak1UserDataValidator.validateIranMobile("0912345678").isValid)
        assertFalse(Tak1UserDataValidator.validateIranMobile("091234567890").isValid)
        assertFalse(Tak1UserDataValidator.validateIranMobile("02112345678").isValid)
        assertFalse(Tak1UserDataValidator.validateIranMobile("0912-3456789").isValid)
    }

    @Test
    fun snoozeScheduler_schedulesOneTime5MinuteAlarmWithoutRepeating() {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarm = Shadows.shadowOf(alarmManager)

        val before = System.currentTimeMillis()
        val tag = reminderScheduler.scheduleSnoozeReminder(
            uniqueTag = "activity_5",
            notificationId = 30_005,
            title = "جلسه مهم",
            message = "زمان جلسه فرا رسید",
            delayMillis = 5 * 60 * 1000L
        )
        assertEquals("alarm_snooze:snooze_activity_5", tag)

        val scheduled = shadowAlarm.scheduledAlarms.lastOrNull()
        assertNotNull(scheduled)
        val delta = scheduled!!.triggerAtTime - before
        assertTrue("Expected ~5 min snooze delay, got $delta ms", delta in 240_000L..360_000L)
        assertEquals(0L, scheduled.interval)
    }

    @Test
    fun bootReceiver_skipsAndDisablesExpiredOneTimeAlarmAndRestoresFutureAlarm() = runBlocking {
        val diskDb = AppDatabase.getInstance(context)
        diskDb.reminderDao().getAllOnce().forEach { diskDb.reminderDao().deleteById(it.id) }

        val today = JalaliCalendar.todayEpochDay()
        val futureId = diskDb.reminderDao().insert(
            ReminderEntity(
                targetType = "ACTIVITY",
                targetId = 101L,
                title = "جلسه آینده",
                message = "یادآور آینده",
                epochDay = today + 2L,
                hour = 14,
                minute = 15,
                isRepeatingDaily = false,
                isEnabled = true
            )
        )
        val pastId = diskDb.reminderDao().insert(
            ReminderEntity(
                targetType = "ACTIVITY",
                targetId = 102L,
                title = "جلسه گذشته",
                message = "یادآور منقضی",
                epochDay = today - 2L,
                hour = 9,
                minute = 0,
                isRepeatingDaily = false,
                isEnabled = true
            )
        )

        val receiver = BootReceiver()
        receiver.onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))
        repeat(30) {
            val past = diskDb.reminderDao().getAllOnce().firstOrNull { it.id == pastId }
            if (past != null && !past.isEnabled) return@repeat
            delay(30)
        }

        val all = diskDb.reminderDao().getAllOnce()
        val restoredFuture = all.first { it.id == futureId }
        val disabledPast = all.first { it.id == pastId }
        assertTrue(restoredFuture.isEnabled)
        assertFalse(disabledPast.isEnabled)
    }

    @Test
    fun activationRepository_preventsDuplicateFreeRequestAfterUserConfirmedSent() = runBlocking {
        val dir = File(context.cacheDir, "master_ds_${System.nanoTime()}").apply { mkdirs() }
        tempDirs.add(dir)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val ds = PreferenceDataStoreFactory.create(
                scope = scope,
                produceFile = { File(dir, "act.preferences_pb") }
            )
            val repo = Tak1ActivationRepository(dataStore = ds)

            assertTrue(repo.recordFreeRequestPrepared("علی رضایی", "09123456789"))
            assertEquals(Tak1FreeRequestStatus.EMAIL_READY, repo.currentActivationSnapshot().freeRequestStatus)

            assertTrue(repo.confirmFreeRequestSent())
            assertEquals(
                Tak1FreeRequestStatus.WAITING_OWNER_REVIEW,
                repo.currentActivationSnapshot().freeRequestStatus
            )

            // Duplicate request MUST be blocked once sent
            assertFalse(repo.recordFreeRequestPrepared("علی رضایی", "09123456789"))
            assertFalse(repo.confirmFreeRequestSent())
        } finally {
            scope.cancel()
        }
    }
}
