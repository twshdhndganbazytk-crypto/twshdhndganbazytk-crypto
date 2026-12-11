package com.example

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.components.PersianExactTimePickerDialog
import com.example.data.local.AppDatabase
import com.example.data.local.entity.ActivityTaskEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.GoalEntity
import com.example.data.local.entity.HabitEntity
import com.example.data.local.entity.ReminderEntity
import com.example.data.local.entity.RoutineEntity
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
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
import com.example.features.activities.ActivityFormScreen
import com.example.features.drawer.SettingsScreen
import com.example.features.goals.GoalFormScreen
import com.example.features.habits.HabitFormScreen
import com.example.navigation.PlanYarApp
import com.example.notifications.AlarmPlaybackStateStore
import com.example.notifications.AlarmReceiver
import com.example.notifications.AlarmSoundOption
import com.example.notifications.AlarmSoundService
import com.example.notifications.BootReceiver
import com.example.notifications.ReminderScheduler
import com.example.notifications.Tak1AlarmCoordinator
import com.example.presentation.ActionFeedback
import com.example.presentation.PlannerViewModel
import com.example.ui.theme.PlanYarTheme
import com.example.utilities.JalaliCalendar
import com.example.utilities.ServiceAvailabilityProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.util.DataSource
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Tak1UniversalAlarmSystemTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: PlannerRepository
    private lateinit var reminderScheduler: ReminderScheduler
    private lateinit var alarmCoordinator: Tak1AlarmCoordinator
    private lateinit var toolRouter: ToolRouter
    private lateinit var conversationEngine: ConversationEngine
    private val tempDbFiles = mutableListOf<File>()

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        AlarmPlaybackStateStore.clearAllForTesting(context)
        AlarmSoundService.activeInstance = null
        Shadows.shadowOf(context.applicationContext as Application)
            .grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = PlannerRepository(db)
        reminderScheduler = ReminderScheduler(context)
        alarmCoordinator = Tak1AlarmCoordinator(context, repository, reminderScheduler)
        toolRouter = ToolRouter(repository, reminderScheduler, alarmCoordinator)

        val fakeAvailability = object : ServiceAvailabilityProvider {
            override val isAvailable: StateFlow<Boolean> = MutableStateFlow(true)
            override fun refresh(): Boolean = true
        }
        val provider = UnconfiguredAiProvider()
        val historyRepo = RoomConversationHistoryRepository(db)
        val memMgr = MemoryManager(repository)
        val goalEngine = GoalManagementEngine(repository, reminderScheduler, alarmCoordinator)
        val taskEngine = TaskManagementEngine(repository, reminderScheduler, alarmCoordinator)
        val habitEngine = HabitEngine(repository, reminderScheduler, alarmCoordinator)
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
            reminderScheduler = reminderScheduler,
            alarmCoordinator = alarmCoordinator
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
            reminderScheduler = reminderScheduler,
            alarmCoordinator = alarmCoordinator
        )
    }

    @After
    fun tearDown() {
        AlarmSoundService.activeInstance = null
        AlarmPlaybackStateStore.clearAllForTesting(context)
        db.close()
        tempDbFiles.forEach { it.delete() }
    }

    @Test
    fun roomMigration10To11_addsExactAlarmAndSoundColumnsPreservingExistingRecords() {
        val dbFile = File(context.cacheDir, "migration_10_11_${System.nanoTime()}.db")
        tempDbFiles.add(dbFile)

        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbFile.absolutePath)
            .callback(object : SupportSQLiteOpenHelper.Callback(10) {
                override fun onCreate(sqlite: SupportSQLiteDatabase) {
                    sqlite.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `reminders` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `targetType` TEXT NOT NULL,
                            `targetId` INTEGER NOT NULL,
                            `title` TEXT NOT NULL,
                            `message` TEXT NOT NULL,
                            `hour` INTEGER NOT NULL,
                            `minute` INTEGER NOT NULL,
                            `second` INTEGER NOT NULL DEFAULT 0,
                            `epochDay` INTEGER NOT NULL,
                            `isRepeatingDaily` INTEGER NOT NULL,
                            `isEnabled` INTEGER NOT NULL,
                            `workRequestUuid` TEXT
                        )
                        """.trimIndent()
                    )
                    sqlite.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `goals` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `title` TEXT NOT NULL,
                            `description` TEXT NOT NULL,
                            `categoryId` INTEGER,
                            `startEpochDay` INTEGER NOT NULL,
                            `endEpochDay` INTEGER,
                            `status` TEXT NOT NULL,
                            `progress` INTEGER NOT NULL,
                            `priority` INTEGER NOT NULL,
                            `reminderEnabled` INTEGER NOT NULL,
                            `reminderHour` INTEGER NOT NULL,
                            `reminderMinute` INTEGER NOT NULL,
                            `targetAmount` REAL,
                            `currentAmount` REAL NOT NULL DEFAULT 0.0,
                            `amountUnit` TEXT NOT NULL DEFAULT '',
                            `createdAt` INTEGER NOT NULL,
                            `completedAt` INTEGER
                        )
                        """.trimIndent()
                    )
                    sqlite.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `habits` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `title` TEXT NOT NULL,
                            `description` TEXT NOT NULL,
                            `categoryId` INTEGER,
                            `frequencyType` TEXT NOT NULL,
                            `targetDaysPerWeek` INTEGER NOT NULL,
                            `startEpochDay` INTEGER NOT NULL,
                            `status` TEXT NOT NULL,
                            `currentStreak` INTEGER NOT NULL,
                            `bestStreak` INTEGER NOT NULL,
                            `reminderEnabled` INTEGER NOT NULL,
                            `reminderHour` INTEGER NOT NULL,
                            `reminderMinute` INTEGER NOT NULL,
                            `createdAt` INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                    sqlite.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `activities` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `title` TEXT NOT NULL,
                            `description` TEXT NOT NULL,
                            `categoryId` INTEGER,
                            `goalId` INTEGER,
                            `dateEpochDay` INTEGER NOT NULL,
                            `startTimeMinutes` INTEGER,
                            `durationMinutes` INTEGER NOT NULL,
                            `priority` INTEGER NOT NULL,
                            `isCompleted` INTEGER NOT NULL,
                            `isArchived` INTEGER NOT NULL,
                            `reminderEnabled` INTEGER NOT NULL,
                            `reminderHour` INTEGER NOT NULL,
                            `reminderMinute` INTEGER NOT NULL,
                            `createdAt` INTEGER NOT NULL,
                            `completedAt` INTEGER
                        )
                        """.trimIndent()
                    )
                    sqlite.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `routines` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `title` TEXT NOT NULL,
                            `description` TEXT NOT NULL,
                            `executionHour` INTEGER NOT NULL,
                            `executionMinute` INTEGER NOT NULL,
                            `isActive` INTEGER NOT NULL,
                            `reminderEnabled` INTEGER NOT NULL,
                            `completionCount` INTEGER NOT NULL,
                            `createdAt` INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )

                    sqlite.execSQL(
                        "INSERT INTO `goals` (`id`, `title`, `description`, `categoryId`, `startEpochDay`, `endEpochDay`, `status`, `progress`, `priority`, `reminderEnabled`, `reminderHour`, `reminderMinute`, `createdAt`) VALUES (7, 'هدف قدیمی', 'توضیح', NULL, 20100, NULL, 'ACTIVE', 25, 2, 1, 13, 30, 1000)"
                    )
                    sqlite.execSQL(
                        "INSERT INTO `reminders` (`id`, `targetType`, `targetId`, `title`, `message`, `hour`, `minute`, `second`, `epochDay`, `isRepeatingDaily`, `isEnabled`, `workRequestUuid`) VALUES (3, 'GOAL', 7, 'هدف قدیمی', 'پیام قدیمی', 13, 30, 0, 20100, 1, 1, 'alarm_daily:goal_7')"
                    )
                }

                override fun onUpgrade(sqlite: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        val sqliteDb = helper.writableDatabase
        AppDatabase.MIGRATION_10_11.migrate(sqliteDb)

        sqliteDb.query(
            "SELECT title, reminderSecond, reminderRepeatingDaily, alarmSoundKey, alarmSoundUri FROM goals WHERE id = 7"
        ).use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("هدف قدیمی", c.getString(0))
            assertEquals(0, c.getInt(1))
            assertEquals(1, c.getInt(2))
            assertEquals("DEFAULT_ALARM", c.getString(3))
            assertTrue(c.isNull(4))
        }

        sqliteDb.query(
            "SELECT title, alarmSoundKey, alarmSoundUri FROM reminders WHERE id = 3"
        ).use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("هدف قدیمی", c.getString(0))
            assertEquals("DEFAULT_ALARM", c.getString(1))
            assertTrue(c.isNull(2))
        }

        val tableExpectedCols = mapOf(
            "habits" to listOf("reminderSecond", "alarmSoundKey", "alarmSoundUri"),
            "activities" to listOf("reminderSecond", "reminderEpochDay", "alarmSoundKey", "alarmSoundUri"),
            "routines" to listOf("executionSecond", "alarmSoundKey", "alarmSoundUri")
        )
        for ((table, expectedCols) in tableExpectedCols) {
            val foundCols = mutableSetOf<String>()
            sqliteDb.query("PRAGMA table_info(`$table`)").use { c ->
                val nameIdx = c.getColumnIndexOrThrow("name")
                while (c.moveToNext()) {
                    foundCols.add(c.getString(nameIdx))
                }
            }
            expectedCols.forEach { col ->
                assertTrue("Expected $col in $table after MIGRATION_10_11", foundCols.contains(col))
            }
        }
        helper.close()
    }

    @Test
    fun alarmCoordinator_schedulesCollisionFreePendingIntentsAcrossHoursMinutesSecondsAndCancelsSelectively() = runBlocking {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarm = Shadows.shadowOf(alarmManager)
        val futureDay = JalaliCalendar.todayEpochDay() + 3L

        val goalId = repository.saveGoal(
            GoalEntity(
                id = 101L,
                title = "هدف ساعت ۰۱:۳۰",
                startEpochDay = futureDay,
                reminderEnabled = true,
                reminderHour = 1,
                reminderMinute = 30,
                reminderSecond = 0,
                reminderEpochDay = futureDay,
                reminderRepeatingDaily = false
            )
        )
        val activityId = repository.saveActivity(
            ActivityTaskEntity(
                id = 202L,
                title = "فعالیت ۰۱:۴۲",
                dateEpochDay = futureDay,
                reminderEnabled = true,
                reminderHour = 1,
                reminderMinute = 42,
                reminderSecond = 0,
                reminderEpochDay = futureDay
            )
        )
        val habitId = repository.saveHabit(
            HabitEntity(
                id = 303L,
                title = "عادت ۱۳:۳۰",
                startEpochDay = futureDay,
                reminderEnabled = true,
                reminderHour = 13,
                reminderMinute = 30,
                reminderSecond = 0
            )
        )

        val oGoal = alarmCoordinator.scheduleGoalReminder(repository.getGoalById(goalId)!!)!!
        val oActivity = alarmCoordinator.scheduleActivityReminder(repository.getActivityById(activityId)!!)!!
        val oHabit = alarmCoordinator.scheduleHabitReminder(repository.getHabitById(habitId)!!)!!
        val oSeconds = alarmCoordinator.scheduleCustomReminder(
            title = "تست ثانیه دقیق",
            message = "ساعت ۲۳:۵۹:۴۵",
            epochDay = futureDay,
            hour = 23,
            minute = 59,
            second = 45,
            isRepeatingDaily = false,
            soundKey = AlarmSoundOption.RINGTONE.key
        )

        assertEquals(4, shadowAlarm.scheduledAlarms.size)
        val dataUris = shadowAlarm.scheduledAlarms.mapNotNull { alarm ->
            Shadows.shadowOf(alarm.operation).savedIntent.data?.toString()
        }.toSet()
        assertEquals(4, dataUris.size)
        assertTrue(dataUris.contains("tak1://alarm/${oGoal.uniqueTag}"))
        assertTrue(dataUris.contains("tak1://alarm/${oActivity.uniqueTag}"))
        assertTrue(dataUris.contains("tak1://alarm/${oHabit.uniqueTag}"))
        assertTrue(dataUris.contains("tak1://alarm/${oSeconds.uniqueTag}"))

        val exactSecondsTrigger = JalaliCalendar.millisAtDateAndTime(futureDay, 23, 59, 45)
        val secondsScheduledAlarm = shadowAlarm.scheduledAlarms.first {
            Shadows.shadowOf(it.operation).savedIntent.data?.toString() == "tak1://alarm/${oSeconds.uniqueTag}"
        }
        assertEquals(exactSecondsTrigger, secondsScheduledAlarm.triggerAtTime)

        // Cancel only the Activity alarm -> 3 remaining alarms must stay intact
        alarmCoordinator.cancelForTarget(Tak1AlarmCoordinator.TARGET_ACTIVITY, activityId)
        assertEquals(3, shadowAlarm.scheduledAlarms.size)
        assertFalse(
            shadowAlarm.scheduledAlarms.any {
                Shadows.shadowOf(it.operation).savedIntent.data?.toString() == "tak1://alarm/${oActivity.uniqueTag}"
            }
        )
    }

    @Test
    fun exactTimePicker_rejectsInvalid2430OffersNextDayMidnightAndAcceptsSeconds() {
        var pickedHour = -1
        var pickedMinute = -1
        var pickedSecond = -1
        var pickedShiftNextDay = false

        composeTestRule.setContent {
            PlanYarTheme {
                PersianExactTimePickerDialog(
                    initialHour = 9,
                    initialMinute = 0,
                    initialSecond = 0,
                    showSeconds = true,
                    usePersianDigits = true,
                    onExactTimeSelected = { h, m, s, shift ->
                        pickedHour = h
                        pickedMinute = m
                        pickedSecond = s
                        pickedShiftNextDay = shift
                    },
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("time_picker_direct_input").performTextReplacement("24:30")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("time_picker_validation_error").assertIsDisplayed()
        composeTestRule.onNodeWithTag("time_picker_confirm_button").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("time_picker_midnight_next_day_button")
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("time_picker_validation_error").assertDoesNotExist()
        composeTestRule.onNodeWithTag("time_picker_confirm_button").assertIsEnabled().performClick()
        composeTestRule.waitForIdle()

        assertEquals(0, pickedHour)
        assertEquals(30, pickedMinute)
        assertEquals(0, pickedSecond)
        assertTrue(pickedShiftNextDay)

        // Also validate HH:mm:ss seconds entry ("23:59:45")
        composeTestRule.onNodeWithTag("time_picker_direct_input").performTextReplacement("۲۳:۵۹:۴۵")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("time_picker_confirm_button").assertIsEnabled().performClick()
        composeTestRule.waitForIdle()

        assertEquals(23, pickedHour)
        assertEquals(59, pickedMinute)
        assertEquals(45, pickedSecond)
        assertFalse(pickedShiftNextDay)
    }

    @Test
    fun formsAndSettings_revealExactReminderControlsAndConfirmPastTodayTime() {
        var savedGoalHour = -1
        var savedGoalEpochDay: Long? = null
        val today = JalaliCalendar.todayEpochDay()

        composeTestRule.setContent {
            PlanYarTheme {
                GoalFormScreen(
                    existingGoal = null,
                    categories = listOf(CategoryEntity(id = 1L, name = "کار", colorHex = 0xFF7B74F2)),
                    usePersianDigits = true,
                    onSave = { _, _, _, _, _, _, _, _, _, _, h, _, _, epochDay, _, _, _, _, _, _ ->
                        savedGoalHour = h
                        savedGoalEpochDay = epochDay
                    },
                    onCancel = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("goal_title_input").performTextInput("ورزش صبحگاهی")
        composeTestRule.onNodeWithTag("goal_more_settings_switch").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("goal_reminder_switch").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("goal_reminder_details_panel").assertIsDisplayed()
        composeTestRule.onNodeWithTag("goal_alarm_sound_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("goal_repeat_once_chip").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("goal_pick_exact_time_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // Enter 00:01 on today -> past unless system clock is at 00:00
        composeTestRule.onNodeWithTag("time_picker_direct_input").performTextReplacement("00:01:15")
        composeTestRule.onNodeWithTag("time_picker_confirm_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("ثبت").performClick()
        composeTestRule.waitForIdle()

        val pastMillis = JalaliCalendar.millisAtDateAndTime(today, 0, 1, 15)
        if (pastMillis <= System.currentTimeMillis()) {
            composeTestRule.onNodeWithText("آیا منظورتان فرداست؟").assertIsDisplayed()
            composeTestRule.onNodeWithTag("past_time_move_tomorrow_button").performClick()
            composeTestRule.waitForIdle()
            assertEquals(today + 1L, savedGoalEpochDay)
        } else {
            assertEquals(today, savedGoalEpochDay)
        }
        assertEquals(0, savedGoalHour)
    }

    @Test
    fun activityForm_revealsUniversalExactAlarmControlsAndSavesDateAndSeconds() {
        var activitySavedEpoch: Long? = null
        val today = JalaliCalendar.todayEpochDay()

        composeTestRule.setContent {
            PlanYarTheme {
                ActivityFormScreen(
                    existingActivity = null,
                    initialEpochDay = today,
                    initialGoalId = null,
                    categories = emptyList(),
                    goals = emptyList(),
                    usePersianDigits = true,
                    onSave = { _, _, _, _, _, _, _, _, _, _, _, _, _, remEpoch, _, _ ->
                        activitySavedEpoch = remEpoch
                    },
                    onCancel = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("activity_title_input").performTextInput("تماس با پزشک")
        composeTestRule.onNodeWithTag("activity_reminder_switch").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("activity_reminder_details_panel").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("activity_pick_exact_time_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("time_picker_direct_input").performTextReplacement("23:59:59")
        composeTestRule.onNodeWithTag("time_picker_confirm_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("ثبت").performClick()
        composeTestRule.waitForIdle()
        assertEquals(today, activitySavedEpoch)
    }

    @Test
    fun habitForm_revealsUniversalExactAlarmControlsAndSavesAlarm() {
        var habitSaved = false
        var savedSecond = -1

        composeTestRule.setContent {
            PlanYarTheme {
                HabitFormScreen(
                    existingHabit = null,
                    categories = emptyList(),
                    usePersianDigits = true,
                    onSave = { _, _, _, _, _, _, _, _, enabled, _, _, sec, _, _ ->
                        habitSaved = enabled
                        savedSecond = sec
                    },
                    onCancel = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("habit_title_input").performTextInput("نوشیدن آب")
        composeTestRule.onNodeWithTag("habit_reminder_switch").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("habit_reminder_details_panel").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("habit_pick_exact_time_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("time_picker_direct_input").performTextReplacement("07:15:30")
        composeTestRule.onNodeWithTag("time_picker_confirm_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("ثبت").performClick()
        composeTestRule.waitForIdle()
        assertTrue(habitSaved)
        assertEquals(30, savedSecond)
    }

    @Test
    fun settingsScreen_displaysDailySummaryAlarmAndDefaultSoundControls() {
        composeTestRule.setContent {
            PlanYarTheme {
                SettingsScreen(
                    categories = emptyList(),
                    preferences = UserPreferences(dailySummaryEnabled = true, dailySummaryHour = 21, dailySummaryMinute = 15, dailySummarySecond = 30),
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("settings_daily_alarm_card"))
        composeTestRule.onNodeWithTag("settings_daily_alarm_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_daily_summary_switch").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_daily_summary_time_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_daily_summary_sound_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_default_sound_button").assertIsDisplayed()
    }

    @Test
    fun alarmReceiverAndSoundService_postCategoryAlarmNotificationWithStopAndSnoozeAndRescheduleSnooze(): Unit = runBlocking {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarm = Shadows.shadowOf(alarmManager)
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNotifManager = Shadows.shadowOf(notificationManager)

        val triggerIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_TRIGGER_REMINDER
            putExtra(AlarmReceiver.EXTRA_TITLE, "جلسه مهم فردا")
            putExtra(AlarmReceiver.EXTRA_MESSAGE, "زمان انجام یادآوری «جلسه مهم فردا» فرا رسیده است.")
            putExtra(AlarmReceiver.EXTRA_NOTIFICATION_ID, 51_234)
            putExtra(AlarmReceiver.EXTRA_UNIQUE_TAG, "reminder_1234")
            putExtra(AlarmReceiver.EXTRA_IS_DAILY, true)
            putExtra(AlarmReceiver.EXTRA_HOUR, 9)
            putExtra(AlarmReceiver.EXTRA_MINUTE, 15)
            putExtra(AlarmReceiver.EXTRA_SECOND, 30)
            putExtra(AlarmReceiver.EXTRA_SOUND_KEY, AlarmSoundOption.DEFAULT_ALARM.key)
        }

        AlarmReceiver().onReceive(context, triggerIntent)

        val appShadow = Shadows.shadowOf(context.applicationContext as Application)
        var capturedServiceIntent: Intent? = null
        repeat(80) {
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            if (capturedServiceIntent == null) {
                capturedServiceIntent = appShadow.nextStartedService
            }
            if (capturedServiceIntent != null && shadowAlarm.scheduledAlarms.isNotEmpty()) return@repeat
            delay(25)
        }
        assertNotNull("Expected AlarmReceiver to start AlarmSoundService directly", capturedServiceIntent)
        assertEquals(AlarmSoundService::class.java.name, capturedServiceIntent!!.component?.className)
        assertEquals("جلسه مهم فردا", capturedServiceIntent!!.getStringExtra(AlarmSoundService.EXTRA_TITLE))
        assertEquals(51_234, capturedServiceIntent!!.getIntExtra(AlarmSoundService.EXTRA_NOTIFICATION_ID, -1))
        assertTrue(
            shadowAlarm.scheduledAlarms.any {
                Shadows.shadowOf(it.operation).savedIntent.data?.toString() == "tak1://alarm/reminder_1234"
            }
        )

        val serviceIntent = capturedServiceIntent!!
        val serviceController = Robolectric.buildService(AlarmSoundService::class.java, serviceIntent)
            .create()
        serviceController.startCommand(0, 1)

        val notif = shadowNotifManager.getNotification(51_234)
        assertNotNull(notif)
        assertEquals(Notification.CATEGORY_ALARM, notif.category)
        assertEquals("جلسه مهم فردا", notif.extras.getString(Notification.EXTRA_TITLE))
        val actionTitles = notif.actions?.map { it.title.toString() }.orEmpty()
        assertTrue(actionTitles.contains("توقف"))
        assertTrue(actionTitles.contains("تعویق ۵ دقیقه‌ای"))

        // Trigger Snooze action -> stops sound, clears notification, schedules 5m snooze alarm
        val snoozeIntent = Intent(context, AlarmSoundService::class.java).apply {
            action = AlarmSoundService.ACTION_SNOOZE_ALARM
            putExtras(serviceIntent)
        }
        val beforeSnooze = System.currentTimeMillis()
        Robolectric.buildService(AlarmSoundService::class.java, snoozeIntent).startCommand(0, 2)

        val snoozeAlarm = shadowAlarm.scheduledAlarms.firstOrNull {
            Shadows.shadowOf(it.operation).savedIntent.data?.toString() == "tak1://alarm/snooze_reminder_1234"
        }
        assertNotNull("Expected 5-minute snooze alarm in AlarmManager", snoozeAlarm)
        val delta = snoozeAlarm!!.triggerAtTime - beforeSnooze
        assertTrue("Expected ~5 minute snooze delay, got $delta ms", delta in 240_000L..360_000L)

        // Trigger Stop action -> ensures clean stop
        val stopIntent = Intent(context, AlarmSoundService::class.java).apply {
            action = AlarmSoundService.ACTION_STOP_ALARM
            putExtra(AlarmSoundService.EXTRA_NOTIFICATION_ID, 51_234)
        }
        Robolectric.buildService(AlarmSoundService::class.java, stopIntent).startCommand(0, 3)
        Unit
    }

    @Test
    fun bootTimezoneAndDateChange_restoreFutureAndDailyAlarmsWhileDisablingExpiredOneTime() = runBlocking {
        val diskDb = AppDatabase.getInstance(context)
        diskDb.reminderDao().getAllOnce().forEach { diskDb.reminderDao().deleteById(it.id) }

        val today = JalaliCalendar.todayEpochDay()
        val futureId = diskDb.reminderDao().insert(
            ReminderEntity(
                targetType = "GOAL",
                targetId = 55L,
                title = "هدف آینده",
                message = "یادآور آینده",
                epochDay = today + 2L,
                hour = 11,
                minute = 20,
                second = 15,
                isRepeatingDaily = false,
                isEnabled = true
            )
        )
        val dailyId = diskDb.reminderDao().insert(
            ReminderEntity(
                targetType = "ROUTINE",
                targetId = 66L,
                title = "روتین روزانه",
                message = "یادآور روزانه",
                epochDay = today - 5L,
                hour = 7,
                minute = 30,
                second = 0,
                isRepeatingDaily = true,
                isEnabled = true
            )
        )
        val expiredId = diskDb.reminderDao().insert(
            ReminderEntity(
                targetType = "ACTIVITY",
                targetId = 77L,
                title = "فعالیت منقضی",
                message = "منقضی",
                epochDay = today - 1L,
                hour = 8,
                minute = 0,
                isRepeatingDaily = false,
                isEnabled = true
            )
        )

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarm = Shadows.shadowOf(alarmManager)

        listOf(
            Intent.ACTION_BOOT_COMPLETED,
            "android.intent.action.QUICKBOOT_POWERON",
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
        ).forEach { action ->
            BootReceiver().onReceive(context, Intent(action))
            repeat(30) {
                val past = diskDb.reminderDao().getAllOnce().firstOrNull { it.id == expiredId }
                if (past != null && !past.isEnabled) return@repeat
                delay(25)
            }
        }

        val all = diskDb.reminderDao().getAllOnce()
        assertTrue(all.first { it.id == futureId }.isEnabled)
        assertTrue(all.first { it.id == dailyId }.isEnabled)
        assertFalse(all.first { it.id == expiredId }.isEnabled)

        val scheduledUris = shadowAlarm.scheduledAlarms.mapNotNull {
            Shadows.shadowOf(it.operation).savedIntent.data?.toString()
        }
        assertTrue(scheduledUris.contains("tak1://alarm/goal_55"))
        assertTrue(scheduledUris.contains("tak1://alarm/routine_66"))
    }

    @Test
    fun completingOrDeletingItems_cancelsScheduledAlarmAndRemovesReminderRow() = runBlocking {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarm = Shadows.shadowOf(alarmManager)
        val futureDay = JalaliCalendar.todayEpochDay() + 2L

        val goal = GoalEntity(
            id = 401L,
            title = "تکمیل هدف",
            startEpochDay = futureDay,
            reminderEnabled = true,
            reminderHour = 10,
            reminderMinute = 0,
            reminderEpochDay = futureDay,
            reminderRepeatingDaily = false
        )
        repository.saveGoal(goal)
        alarmCoordinator.scheduleGoalReminder(goal)
        assertTrue(shadowAlarm.scheduledAlarms.any {
            Shadows.shadowOf(it.operation).savedIntent.data?.toString() == "tak1://alarm/goal_401"
        })

        // Completing goal cancels alarm & deletes reminder row
        val completedGoal = goal.copy(status = "COMPLETED", progress = 100)
        repository.updateGoal(completedGoal)
        alarmCoordinator.scheduleGoalReminder(completedGoal)
        assertFalse(shadowAlarm.scheduledAlarms.any {
            Shadows.shadowOf(it.operation).savedIntent.data?.toString() == "tak1://alarm/goal_401"
        })
        assertTrue(db.reminderDao().getForTarget(Tak1AlarmCoordinator.TARGET_GOAL, 401L).isEmpty())

        val routine = RoutineEntity(
            id = 402L,
            title = "روتین حذف‌شدنی",
            executionHour = 6,
            executionMinute = 45,
            reminderEnabled = true
        )
        repository.saveRoutine(routine)
        alarmCoordinator.scheduleRoutineReminder(routine)
        assertTrue(shadowAlarm.scheduledAlarms.any {
            Shadows.shadowOf(it.operation).savedIntent.data?.toString() == "tak1://alarm/routine_402"
        })

        alarmCoordinator.cancelForTarget(Tak1AlarmCoordinator.TARGET_ROUTINE, 402L)
        repository.deleteRoutine(402L)
        assertFalse(shadowAlarm.scheduledAlarms.any {
            Shadows.shadowOf(it.operation).savedIntent.data?.toString() == "tak1://alarm/routine_402"
        })
        assertTrue(db.reminderDao().getForTarget(Tak1AlarmCoordinator.TARGET_ROUTINE, 402L).isEmpty())
    }

    @Test
    fun offlineAiEngine_handlesAll7UniversalPersianAlarmPromptsSafelyAndAccurately() = runBlocking {
        // Pre-seed Goal "ورزش" for Prompt 3
        repository.saveGoal(
            GoalEntity(
                title = "ورزش",
                startEpochDay = JalaliCalendar.todayEpochDay()
            )
        )

        // 1. "فردا ساعت یک و نیم یادآوری کن برم جلسه" -> 01:30 + offers 13:30 clarification
        val r1 = conversationEngine.processMessage("فردا ساعت یک و نیم یادآوری کن برم جلسه")
        assertTrue(r1.text.contains("۱۳:۳۰"))
        val rem1 = db.reminderDao().getAllOnce()
        assertTrue(rem1.any { it.hour == 1 && it.minute == 30 && it.title.contains("جلسه") })

        // 2. "فردا ساعت ۲۴:۳۰ یادآور بذار" -> rejected safely, offers 00:30 confirmation; "تایید" schedules 00:30
        val countBefore2430 = db.reminderDao().getAllOnce().size
        val r2 = conversationEngine.processMessage("فردا ساعت ۲۴:۳۰ یادآور بذار")
        assertEquals(countBefore2430, db.reminderDao().getAllOnce().size)
        assertTrue(r2.text.contains("۰۰:۳۰"))
        val r2Confirm = conversationEngine.processMessage("تایید")
        assertTrue(r2Confirm.text.contains("۰۰:۳۰"))
        assertTrue(db.reminderDao().getAllOnce().any { it.hour == 0 && it.minute == 30 })

        // 3. "برای هدف ورزش امروز ساعت ۱۳:۳۰ زنگ بگذار"
        val r3 = conversationEngine.processMessage("برای هدف ورزش امروز ساعت ۱۳:۳۰ زنگ بگذار")
        assertTrue(r3.text.contains("۱۳:۳۰"))
        val updatedSportsGoal = repository.getGoalsOnce().first { it.title == "ورزش" }
        assertTrue(updatedSportsGoal.reminderEnabled)
        assertEquals(13, updatedSportsGoal.reminderHour)
        assertEquals(30, updatedSportsGoal.reminderMinute)
        assertTrue(
            db.reminderDao().getAllOnce().any {
                it.targetType == Tak1AlarmCoordinator.TARGET_GOAL &&
                    it.targetId == updatedSportsGoal.id &&
                    it.hour == 13 &&
                    it.minute == 30
            }
        )

        // 4. "هر روز ساعت ۸ صبح یادآوری کن آب بخورم"
        val r4 = conversationEngine.processMessage("هر روز ساعت ۸ صبح یادآوری کن آب بخورم")
        assertTrue(r4.text.isNotBlank())
        assertTrue(
            db.reminderDao().getAllOnce().any {
                it.isRepeatingDaily && it.hour == 8 && it.minute == 0
            }
        )

        // 5. "ساعت ۲۳:۵۹:۴۵ یادآور تست ثانیه بذار"
        val r5 = conversationEngine.processMessage("ساعت ۲۳:۵۹:۴۵ یادآور تست ثانیه بذار")
        assertTrue(r5.text.contains("۲۳:۵۹:۴۵"))
        assertTrue(
            db.reminderDao().getAllOnce().any {
                it.hour == 23 && it.minute == 59 && it.second == 45
            }
        )

        // 6 & 7. Incomplete / missing-title reminders MUST NOT create broken empty reminders
        val countBeforeInvalid = db.reminderDao().getAllOnce().size
        val r6 = conversationEngine.processMessage("یادآور بذار")
        assertTrue(r6.text.isNotBlank())
        assertEquals(countBeforeInvalid, db.reminderDao().getAllOnce().size)

        val r7 = conversationEngine.processMessage("ساعت ۸ زنگ بگذار")
        assertTrue(r7.text.isNotBlank())
        assertEquals(countBeforeInvalid, db.reminderDao().getAllOnce().size)
    }

    @Test
    fun offlineAiPrompts_motaleZabanAt1330AndTomorrow0130_persistInRoomAndScheduleRealAlarm() = runBlocking {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarm = Shadows.shadowOf(alarmManager)
        val today = JalaliCalendar.todayEpochDay()

        val resp1 = conversationEngine.processMessage("ساعت ۱۳:۳۰ یادآوری کن مطالعه زبان")
        assertTrue(resp1.text.isNotBlank())
        val saved1330 = db.reminderDao().getAllOnce().firstOrNull {
            it.hour == 13 && it.minute == 30 && it.title.contains("مطالعه زبان")
        }
        assertNotNull("Expected 'مطالعه زبان' at 13:30 saved in Room", saved1330)
        assertTrue(
            shadowAlarm.scheduledAlarms.any {
                Shadows.shadowOf(it.operation).savedIntent.data?.toString() == "tak1://alarm/reminder_${saved1330!!.id}"
            }
        )

        val resp2 = conversationEngine.processMessage("فردا ساعت ۱:۳۰ یادآوری کن مطالعه کنم.")
        assertTrue(resp2.text.isNotBlank())
        val savedTomorrow0130 = db.reminderDao().getAllOnce().firstOrNull {
            it.hour == 1 && it.minute == 30 && it.epochDay == today + 1L && it.title.contains("مطالعه")
        }
        assertNotNull("Expected tomorrow 01:30 'مطالعه' reminder saved in Room", savedTomorrow0130)
        assertTrue(
            shadowAlarm.scheduledAlarms.any {
                Shadows.shadowOf(it.operation).savedIntent.data?.toString() == "tak1://alarm/reminder_${savedTomorrow0130!!.id}"
            }
        )
    }

    @Test
    fun missingNotificationPermission_neverClaimsExactAlarmSuccessInToolRouterOrViewModel() = runBlocking {
        Shadows.shadowOf(context.applicationContext as Application)
            .denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

        val toolRes = toolRouter.executeAction(
            "CREATE_REMINDER",
            mapOf(
                "title" to "داروی شب",
                "hour" to 22,
                "minute" to 0,
                "days_offset" to 1
            )
        )
        assertTrue(toolRes.executed)
        assertTrue(
            "Expected missing POST_NOTIFICATIONS notice, got: ${toolRes.summaryText}",
            toolRes.summaryText.contains("POST_NOTIFICATIONS")
        )
        assertFalse(
            "Must NOT falsely claim exact scheduling succeeded when POST_NOTIFICATIONS is denied",
            toolRes.summaryText.contains("در AlarmManager به‌صورت دقیق زمان‌بندی شد")
        )

        val prefsRepo = UserPreferencesRepository(context)
        val fakeAvailability = object : ServiceAvailabilityProvider {
            override val isAvailable: StateFlow<Boolean> = MutableStateFlow(false)
            override fun refresh(): Boolean = false
        }
        val vm = PlannerViewModel(
            repository = repository,
            preferencesRepository = prefsRepo,
            reminderScheduler = reminderScheduler,
            conversationEngine = conversationEngine,
            availabilityProvider = fakeAvailability,
            appContext = context,
            alarmCoordinator = alarmCoordinator
        )
        var capturedFeedback: ActionFeedback? = null
        val collectorJob = CoroutineScope(Dispatchers.Unconfined).launch {
            vm.feedback.collect { fb ->
                if (capturedFeedback == null) {
                    capturedFeedback = fb
                }
            }
        }
        val futureDay = JalaliCalendar.todayEpochDay() + 1L
        var onSavedCalled = false
        vm.saveActivity(
            activityId = null,
            title = "مطالعه زبان",
            description = "",
            categoryId = null,
            goalId = null,
            dateEpochDay = futureDay,
            startTimeMinutes = 13 * 60 + 30,
            durationMinutes = 30,
            priority = 2,
            reminderEnabled = true,
            reminderHour = 13,
            reminderMinute = 30,
            reminderSecond = 0,
            reminderEpochDay = futureDay,
            onSaved = { onSavedCalled = true }
        )
        repeat(80) {
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            if (capturedFeedback != null && onSavedCalled) return@repeat
            delay(25)
        }
        collectorJob.cancel()

        assertTrue("Expected activity saved locally in Room even without permission", onSavedCalled)
        assertTrue(
            "Expected ActionFeedback.Error when POST_NOTIFICATIONS is denied, got: $capturedFeedback",
            capturedFeedback is ActionFeedback.Error
        )
        val errMsg = (capturedFeedback as ActionFeedback.Error).message
        assertTrue(errMsg.contains("POST_NOTIFICATIONS"))
        assertTrue(db.activityDao().getAllOnce().any { it.title == "مطالعه زبان" && it.reminderEnabled })
        assertTrue(db.reminderDao().getAllOnce().any { it.title == "مطالعه زبان" && it.hour == 13 && it.minute == 30 })
    }

    private fun registerPlayableTestAlarmUri(): Uri {
        val uri = Uri.parse("content://media/internal/audio/media/tak1_test_alarm_${System.nanoTime()}")
        RingtoneManager.setActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM, uri)
        ShadowMediaPlayer.addMediaInfo(
            DataSource.toDataSource(context, uri),
            ShadowMediaPlayer.MediaInfo(10_000, 10)
        )
        return uri
    }

    @Test
    fun notificationTap_stopsMediaPlayerReleasesAudioStopsServiceCancelsNotificationAndIsIdempotent(): Unit = runBlocking {
        val testUri = registerPlayableTestAlarmUri()
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarm = Shadows.shadowOf(alarmManager)
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNotifManager = Shadows.shadowOf(notificationManager)
        val today = JalaliCalendar.todayEpochDay()

        val activityId = db.activityDao().insert(
            ActivityTaskEntity(
                title = "مطالعه زبان",
                dateEpochDay = today,
                reminderEnabled = true,
                reminderHour = 13,
                reminderMinute = 30,
                reminderSecond = 0,
                reminderEpochDay = today,
                alarmSoundKey = AlarmSoundOption.CUSTOM_URI.key,
                alarmSoundUri = testUri.toString()
            )
        )
        val futureActivityId = db.activityDao().insert(
            ActivityTaskEntity(
                title = "ورزش عصر",
                dateEpochDay = today + 1L,
                reminderEnabled = true,
                reminderHour = 18,
                reminderMinute = 0,
                reminderEpochDay = today + 1L
            )
        )
        val activity = db.activityDao().getByIdOnce(activityId)!!
        val futureActivity = db.activityDao().getByIdOnce(futureActivityId)!!
        alarmCoordinator.scheduleActivityReminder(activity)
        alarmCoordinator.scheduleActivityReminder(futureActivity)

        val expectedNotifId = Tak1AlarmCoordinator.notificationIdFor(
            Tak1AlarmCoordinator.TARGET_ACTIVITY,
            activityId,
            0L
        )
        val futureUniqueTag = Tak1AlarmCoordinator.uniqueTagFor(
            Tak1AlarmCoordinator.TARGET_ACTIVITY,
            futureActivityId,
            0L
        )

        val triggerIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_TRIGGER_REMINDER
            putExtra(AlarmReceiver.EXTRA_TITLE, "مطالعه زبان")
            putExtra(AlarmReceiver.EXTRA_MESSAGE, "زمان انجام فعالیت مطالعه زبان")
            putExtra(AlarmReceiver.EXTRA_NOTIFICATION_ID, expectedNotifId)
            putExtra(AlarmReceiver.EXTRA_UNIQUE_TAG, "activity_$activityId")
            putExtra(AlarmReceiver.EXTRA_TARGET_TYPE, Tak1AlarmCoordinator.TARGET_ACTIVITY)
            putExtra(AlarmReceiver.EXTRA_TARGET_ID, activityId)
            putExtra(AlarmReceiver.EXTRA_EPOCH_DAY, today)
            putExtra(AlarmReceiver.EXTRA_SOUND_KEY, AlarmSoundOption.CUSTOM_URI.key)
            putExtra(AlarmReceiver.EXTRA_SOUND_URI, testUri.toString())
        }
        AlarmReceiver().onReceive(context, triggerIntent)

        val appShadow = Shadows.shadowOf(context.applicationContext as Application)
        var capturedServiceIntent: Intent? = null
        repeat(80) {
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            if (capturedServiceIntent == null) {
                capturedServiceIntent = appShadow.nextStartedService
            }
            if (capturedServiceIntent != null) return@repeat
            delay(20)
        }
        val serviceIntent = capturedServiceIntent!!
        val serviceController = Robolectric.buildService(AlarmSoundService::class.java, serviceIntent)
            .create()
        serviceController.startCommand(0, 1)
        val service = serviceController.get()
        val player = service.currentMediaPlayerForTesting()
        assertNotNull("Expected active MediaPlayer while alarm is ringing", player)
        assertTrue("Expected MediaPlayer to be actively playing", service.isAudioPlayingForTesting())
        assertEquals(ShadowMediaPlayer.State.STARTED, Shadows.shadowOf(player).state)

        val notif = shadowNotifManager.getNotification(expectedNotifId)
        assertNotNull("Expected alarm notification to be displayed", notif)
        assertEquals("مطالعه زبان", notif.extras.getString(Notification.EXTRA_TITLE))
        val actionTitles = notif.actions?.map { it.title.toString() }.orEmpty()
        assertTrue(actionTitles.contains("توقف"))
        assertTrue(actionTitles.contains("تعویق ۵ دقیقه‌ای"))

        val tapIntent = Shadows.shadowOf(notif.contentIntent).savedIntent
        assertEquals(AlarmSoundService.ACTION_NOTIFICATION_TAP, tapIntent.action)
        assertEquals(Tak1AlarmCoordinator.TARGET_ACTIVITY, tapIntent.getStringExtra(AlarmSoundService.EXTRA_TARGET_TYPE))
        assertEquals(activityId, tapIntent.getLongExtra(AlarmSoundService.EXTRA_TARGET_ID, -1L))

        // Tapping notification launches MainActivity -> immediately stops & releases audio, stops service, cancels notification
        val activityController = Robolectric.buildActivity(MainActivity::class.java, tapIntent)
            .create()
            .start()
            .resume()
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

        assertFalse("Expected audio playback stopped on notification tap", service.isAudioPlayingForTesting())
        assertFalse("Expected MediaPlayer not playing after notification tap", player!!.isPlaying)
        assertEquals(ShadowMediaPlayer.State.END, Shadows.shadowOf(player).state)
        assertTrue(Shadows.shadowOf(service).isForegroundStopped)
        assertTrue(Shadows.shadowOf(service).isStoppedBySelf)
        assertEquals(null, shadowNotifManager.getNotification(expectedNotifId))
        assertEquals(null, AlarmSoundService.activeInstance)

        // Saved activity and future independent alarms MUST remain intact
        assertNotNull(db.activityDao().getByIdOnce(activityId))
        assertTrue(
            shadowAlarm.scheduledAlarms.any {
                Shadows.shadowOf(it.operation).savedIntent.data?.toString() == "tak1://alarm/$futureUniqueTag"
            }
        )

        // Repeated tap & accidental service redelivery of same dismissed instance MUST be idempotent
        activityController.newIntent(tapIntent)
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        val replayController = Robolectric.buildService(AlarmSoundService::class.java, serviceIntent).create()
        replayController.startCommand(0, 2)
        val replayedService = replayController.get()
        assertFalse("Already-tapped alarm must NEVER restart playback", replayedService.isAudioPlayingForTesting())
        assertEquals(null, shadowNotifManager.getNotification(expectedNotifId))
        activityController.pause().stop().destroy()
    }

    @Test
    fun notificationTap_opensCorrectActivityDetailsAndGoalDetailsInComposeWithoutDeletingRecords(): Unit = runBlocking {
        val today = JalaliCalendar.todayEpochDay()
        val prefsRepo = UserPreferencesRepository(context)
        prefsRepo.setOnboardingCompleted(true)

        val activityId = db.activityDao().insert(
            ActivityTaskEntity(
                title = "مطالعه زبان آلمانی",
                description = "فصل سوم کتاب",
                dateEpochDay = today,
                reminderEnabled = true,
                reminderHour = 13,
                reminderMinute = 30,
                reminderEpochDay = today
            )
        )
        val goalId = db.goalDao().insert(
            GoalEntity(
                title = "یادگیری زبان انگلیسی",
                description = "رسیدن به سطح پیشرفته",
                startEpochDay = today,
                reminderEnabled = true,
                reminderHour = 19,
                reminderMinute = 0,
                reminderEpochDay = today
            )
        )

        val fakeAvailability = object : ServiceAvailabilityProvider {
            override val isAvailable: StateFlow<Boolean> = MutableStateFlow(false)
            override fun refresh(): Boolean = false
        }
        val vm = PlannerViewModel(
            repository = repository,
            preferencesRepository = prefsRepo,
            reminderScheduler = reminderScheduler,
            conversationEngine = conversationEngine,
            availabilityProvider = fakeAvailability,
            appContext = context,
            alarmCoordinator = alarmCoordinator
        )

        composeTestRule.setContent {
            val uiState by vm.uiState.collectAsStateWithLifecycle()
            PlanYarTheme {
                PlanYarApp(
                    viewModel = vm,
                    state = uiState,
                    onExitApp = {}
                )
            }
        }
        repeat(40) {
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            if (!vm.uiState.value.isLoading && vm.uiState.value.activities.isNotEmpty()) return@repeat
            delay(25)
        }
        composeTestRule.waitForIdle()

        val actNotifId = Tak1AlarmCoordinator.notificationIdFor(Tak1AlarmCoordinator.TARGET_ACTIVITY, activityId, 0L)
        val actTapIntent = Shadows.shadowOf(
            com.example.notifications.NotificationHelper.createAlarmNotificationTapPendingIntent(
                context = context,
                notificationId = actNotifId,
                uniqueTag = "activity_$activityId",
                triggerInstanceId = "activity_$activityId:1",
                targetType = Tak1AlarmCoordinator.TARGET_ACTIVITY,
                targetId = activityId,
                epochDay = today
            )
        ).savedIntent
        vm.handleAlarmNotificationIntent(actTapIntent)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("ویرایش فعالیت").assertIsDisplayed()
        composeTestRule.onNodeWithText("مطالعه زبان آلمانی").assertIsDisplayed()

        val goalNotifId = Tak1AlarmCoordinator.notificationIdFor(Tak1AlarmCoordinator.TARGET_GOAL, goalId, 0L)
        val goalTapIntent = Shadows.shadowOf(
            com.example.notifications.NotificationHelper.createAlarmNotificationTapPendingIntent(
                context = context,
                notificationId = goalNotifId,
                uniqueTag = "goal_$goalId",
                triggerInstanceId = "goal_$goalId:2",
                targetType = Tak1AlarmCoordinator.TARGET_GOAL,
                targetId = goalId,
                epochDay = today
            )
        ).savedIntent
        vm.handleAlarmNotificationIntent(goalTapIntent)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("جزئیات هدف").assertIsDisplayed()
        composeTestRule.onNodeWithText("یادگیری زبان انگلیسی").assertIsDisplayed()

        // Verify records were preserved
        assertNotNull(db.activityDao().getByIdOnce(activityId))
        assertNotNull(db.goalDao().getByIdOnce(goalId))
    }

    @Test
    fun notificationTap_whenProcessWasClosed_marksDismissedCancelsNotificationAndBlocksRestart() {
        val testUri = registerPlayableTestAlarmUri()
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNotifManager = Shadows.shadowOf(notificationManager)
        val notifId = 30_444
        val instanceId = "activity_444:closed_process"

        val serviceIntent = Intent(context, AlarmSoundService::class.java).apply {
            putExtra(AlarmSoundService.EXTRA_TITLE, "جلسه تیم")
            putExtra(AlarmSoundService.EXTRA_MESSAGE, "زمان جلسه تیم")
            putExtra(AlarmSoundService.EXTRA_NOTIFICATION_ID, notifId)
            putExtra(AlarmSoundService.EXTRA_UNIQUE_TAG, "activity_444")
            putExtra(AlarmSoundService.EXTRA_TRIGGER_INSTANCE_ID, instanceId)
            putExtra(AlarmSoundService.EXTRA_TARGET_TYPE, Tak1AlarmCoordinator.TARGET_ACTIVITY)
            putExtra(AlarmSoundService.EXTRA_TARGET_ID, 444L)
            putExtra(AlarmSoundService.EXTRA_SOUND_KEY, AlarmSoundOption.CUSTOM_URI.key)
            putExtra(AlarmSoundService.EXTRA_SOUND_URI, testUri.toString())
        }
        val firstService = Robolectric.buildService(AlarmSoundService::class.java, serviceIntent).create()
        firstService.startCommand(0, 1)
        assertTrue(firstService.get().isAudioPlayingForTesting())
        val notif = shadowNotifManager.getNotification(notifId)
        assertNotNull(notif)
        val tapIntent = Shadows.shadowOf(notif.contentIntent).savedIntent

        // Simulate app process / service reference lost before notification tap
        firstService.get().currentMediaPlayerForTesting()?.release()
        AlarmSoundService.activeInstance = null

        val activityController = Robolectric.buildActivity(MainActivity::class.java, tapIntent)
            .create()
            .start()
            .resume()
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

        assertEquals(null, shadowNotifManager.getNotification(notifId))
        assertTrue(AlarmPlaybackStateStore.isDismissed(context, instanceId))

        // Even if Android attempts to recreate the service with the same alarm intent, it stays silent
        val recreatedService = Robolectric.buildService(AlarmSoundService::class.java, serviceIntent).create()
        recreatedService.startCommand(0, 1)
        assertFalse(recreatedService.get().isAudioPlayingForTesting())
        assertEquals(null, shadowNotifManager.getNotification(notifId))
        activityController.pause().stop().destroy()
    }

    @Test
    fun multipleActiveAlarms_tappingOneNotificationOnlyStopsThatAlarmAndKeepsSecondAlarmRinging() {
        val testUri = registerPlayableTestAlarmUri()
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNotifManager = Shadows.shadowOf(notificationManager)

        val intentA = Intent(context, AlarmSoundService::class.java).apply {
            putExtra(AlarmSoundService.EXTRA_TITLE, "یادآور اول")
            putExtra(AlarmSoundService.EXTRA_MESSAGE, "پیام یادآور اول")
            putExtra(AlarmSoundService.EXTRA_NOTIFICATION_ID, 30_001)
            putExtra(AlarmSoundService.EXTRA_UNIQUE_TAG, "activity_1")
            putExtra(AlarmSoundService.EXTRA_TRIGGER_INSTANCE_ID, "activity_1:100")
            putExtra(AlarmSoundService.EXTRA_TARGET_TYPE, Tak1AlarmCoordinator.TARGET_ACTIVITY)
            putExtra(AlarmSoundService.EXTRA_TARGET_ID, 1L)
            putExtra(AlarmSoundService.EXTRA_SOUND_KEY, AlarmSoundOption.CUSTOM_URI.key)
            putExtra(AlarmSoundService.EXTRA_SOUND_URI, testUri.toString())
        }
        val intentB = Intent(context, AlarmSoundService::class.java).apply {
            putExtra(AlarmSoundService.EXTRA_TITLE, "یادآور دوم")
            putExtra(AlarmSoundService.EXTRA_MESSAGE, "پیام یادآور دوم")
            putExtra(AlarmSoundService.EXTRA_NOTIFICATION_ID, 30_002)
            putExtra(AlarmSoundService.EXTRA_UNIQUE_TAG, "activity_2")
            putExtra(AlarmSoundService.EXTRA_TRIGGER_INSTANCE_ID, "activity_2:200")
            putExtra(AlarmSoundService.EXTRA_TARGET_TYPE, Tak1AlarmCoordinator.TARGET_ACTIVITY)
            putExtra(AlarmSoundService.EXTRA_TARGET_ID, 2L)
            putExtra(AlarmSoundService.EXTRA_SOUND_KEY, AlarmSoundOption.CUSTOM_URI.key)
            putExtra(AlarmSoundService.EXTRA_SOUND_URI, testUri.toString())
        }

        val controller = Robolectric.buildService(AlarmSoundService::class.java, intentA).create()
        controller.startCommand(0, 1)
        controller.withIntent(intentB).startCommand(0, 2)

        val service = controller.get()
        assertEquals(setOf(30_001, 30_002), service.activeAlarmIds())
        assertTrue(service.isAudioPlayingForTesting())
        val notifA = shadowNotifManager.getNotification(30_001)
        val notifB = shadowNotifManager.getNotification(30_002)
        assertNotNull(notifA)
        assertNotNull(notifB)

        // Tap notification A -> cancels A only, keeps B ringing & foreground service alive!
        val tapA = Shadows.shadowOf(notifA.contentIntent).savedIntent
        AlarmSoundService.dismissAlarmFromNotificationTap(context, tapA)
        assertEquals(null, shadowNotifManager.getNotification(30_001))
        assertNotNull(shadowNotifManager.getNotification(30_002))
        assertEquals(setOf(30_002), service.activeAlarmIds())
        assertTrue("Second active alarm must keep ringing", service.isAudioPlayingForTesting())
        assertFalse("Service must not stop while second alarm is active", Shadows.shadowOf(service).isStoppedBySelf)

        // Tap notification B -> stops audio, releases player, cancels B, stops service!
        val tapB = Shadows.shadowOf(notifB.contentIntent).savedIntent
        AlarmSoundService.dismissAlarmFromNotificationTap(context, tapB)
        assertEquals(null, shadowNotifManager.getNotification(30_002))
        assertTrue(service.activeAlarmIds().isEmpty())
        assertFalse(service.isAudioPlayingForTesting())
        assertTrue(Shadows.shadowOf(service).isForegroundStopped)
        assertTrue(Shadows.shadowOf(service).isStoppedBySelf)
    }
}
