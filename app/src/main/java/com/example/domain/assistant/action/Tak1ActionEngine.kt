package com.example.domain.assistant.action

import android.content.Context
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.PlannerRepository
import com.example.domain.assistant.DailyReviewEngine
import com.example.domain.assistant.GoalManagementEngine
import com.example.domain.assistant.HabitEngine
import com.example.domain.assistant.MemoryContext
import com.example.domain.assistant.MemoryManager
import com.example.domain.assistant.PlanningEngine
import com.example.domain.assistant.RecommendationEngine
import com.example.domain.assistant.ReviewEnergyLevel
import com.example.domain.assistant.ReviewObstacle
import com.example.domain.assistant.TaskManagementEngine
import com.example.domain.assistant.ToolExecutionResult
import com.example.domain.assistant.ToolRouter
import com.example.domain.assistant.WeeklyReviewEngine
import com.example.notifications.AlarmPermissionHelper
import com.example.notifications.NotificationHelper
import com.example.notifications.ReminderScheduler
import com.example.notifications.Tak1AlarmCoordinator
import com.example.utilities.PersianTextUtils
import kotlinx.coroutines.flow.first
import org.json.JSONObject

class Tak1ActionEngine(
    private val repository: PlannerRepository,
    private val goalEngine: GoalManagementEngine,
    private val taskEngine: TaskManagementEngine,
    private val habitEngine: HabitEngine,
    private val planningEngine: PlanningEngine,
    private val dailyReviewEngine: DailyReviewEngine,
    private val weeklyReviewEngine: WeeklyReviewEngine,
    private val recommendationEngine: RecommendationEngine,
    private val memoryManager: MemoryManager,
    private val toolRouter: ToolRouter? = null,
    private val preferencesRepository: UserPreferencesRepository? = null,
    private val appContext: Context? = null,
    private val reminderScheduler: ReminderScheduler? = null,
    alarmCoordinator: Tak1AlarmCoordinator? = null
) {
    private val resolvedAlarmCoordinator: Tak1AlarmCoordinator? = alarmCoordinator ?: appContext?.let {
        Tak1AlarmCoordinator(
            context = it,
            repository = repository,
            scheduler = reminderScheduler ?: ReminderScheduler(it),
            prefsRepository = preferencesRepository
        )
    }

    val moduleHandlers = InternalModulesActionHandlers(
        repository = repository,
        preferencesRepository = preferencesRepository,
        reminderScheduler = reminderScheduler,
        alarmCoordinator = resolvedAlarmCoordinator
    )

    suspend fun dispatch(
        rawAction: String,
        params: JSONObject?,
        userMessage: String,
        context: MemoryContext,
        idempotencyKey: String,
        lastReferencedGoalId: Long? = null
    ): ToolExecutionResult? {
        val action = AssistantCapabilityRegistry.normalizeAlias(rawAction)
        if (!AssistantCapabilityRegistry.isSupported(action)) {
            return ToolExecutionResult(
                executed = false,
                actionTag = null,
                summaryText = "عملیات «$rawAction» در قابلیت‌های ثبت‌شده برنامه تعریف نشده است و قابل اجرا نیست."
            )
        }

        return when (action) {
            // Goals
            "CREATE_GOAL" -> goalEngine.createGoal(params, userMessage, idempotencyKey)
            "LIST_GOALS" -> goalEngine.listGoals(params)
            "GET_GOAL_DETAIL" -> goalEngine.getGoalDetail(params, userMessage, lastReferencedGoalId)
            "SEARCH_GOALS" -> goalEngine.searchGoals(params, userMessage)
            "UPDATE_GOAL" -> goalEngine.updateGoal(params, userMessage, lastReferencedGoalId)
            "UPDATE_GOAL_PROGRESS" -> goalEngine.updateGoalProgress(params, userMessage, lastReferencedGoalId)
            "COMPLETE_GOAL" -> goalEngine.completeGoal(params, userMessage, lastReferencedGoalId)
            "CHECK_DELAYED_GOALS" -> goalEngine.checkDelayedGoalsAndSuggest()
            "SUMMARIZE_GOALS" -> goalEngine.summarizeGoals()
            "SPLIT_GOAL" -> goalEngine.splitGoal(params, userMessage)
            "DELETE_GOAL" -> goalEngine.requestDeleteGoal(params, userMessage, lastReferencedGoalId)

            // Tasks
            "CREATE_TASK" -> taskEngine.createTask(params, userMessage, idempotencyKey)
                .copy(actionModule = AssistantModule.TASKS.key)
            "LIST_TASKS" -> toolRouter?.executeAction("LIST_TASKS", emptyMap())
                ?.copy(actionModule = AssistantModule.TASKS.key)
            "EDIT_TASK" -> taskEngine.editTask(params, userMessage)
                .copy(actionModule = AssistantModule.TASKS.key)
            "COMPLETE_TASK" -> taskEngine.completeTask(params, userMessage, idempotencyKey)
                .copy(actionModule = AssistantModule.TASKS.key)
            "DELETE_TASK" -> taskEngine.requestDeleteTask(params, userMessage)
                .copy(actionModule = AssistantModule.TASKS.key)
            "QUERY_HIGH_PRIORITY" -> taskEngine.queryHighPriorityTasks()
                .copy(actionModule = AssistantModule.TASKS.key)
            "QUERY_UNFINISHED" -> recommendationEngine.buildUnfinishedTasksReport()
                .copy(actionModule = AssistantModule.TASKS.key)

            // Planning & Reviews
            "DAILY_PLAN" -> {
                val isLight = userMessage.contains("سبک")
                val targetDayOffset = when {
                    params?.has("daysFromNow") == true -> params.optLong("daysFromNow", 0L).coerceIn(0L, 7L)
                    userMessage.contains("فردا") || userMessage.lowercase().contains("tomorrow") -> 1L
                    else -> 0L
                }
                val avail = extractAvailableMinutes(params, userMessage)
                planningEngine.buildDailyPlan(
                    memories = context.consentedMemories,
                    isLightPlan = isLight,
                    availableMinutesParam = avail,
                    targetDayOffset = targetDayOffset
                ).copy(actionModule = AssistantModule.PLANNING.key)
            }
            "WEEKLY_PLAN" -> planningEngine.buildWeeklyPlan(context.consentedMemories)
                .copy(actionModule = AssistantModule.PLANNING.key)
            "LONG_TERM_PLAN" -> planningEngine.buildLongTermPlan()
                .copy(actionModule = AssistantModule.PLANNING.key)
            "RESCHEDULE_PLAN" -> planningEngine.requestRescheduleOverdueOrToday(userMessage)
                .copy(actionModule = AssistantModule.PLANNING.key)
            "MORNING_REVIEW" -> dailyReviewEngine.runMorningCheckpoint(params, userMessage, idempotencyKey)
                .copy(actionModule = AssistantModule.PLANNING.key)
            "EVENING_REVIEW" -> {
                val energy = ReviewEnergyLevel.fromInput(
                    params?.optString("energyLevel")?.takeIf { it.isNotBlank() } ?: userMessage
                )
                val obstacle = ReviewObstacle.fromInput(
                    params?.optString("mainObstacle")?.takeIf { it.isNotBlank() } ?: userMessage
                )
                val note = params?.optString("note", "")?.trim().orEmpty()
                dailyReviewEngine.submitEveningReview(
                    energyLevel = energy,
                    mainObstacle = obstacle,
                    note = note,
                    idempotencyKey = idempotencyKey
                ).copy(actionModule = AssistantModule.PLANNING.key)
            }
            "WEEKLY_REVIEW" -> weeklyReviewEngine.generateWeeklyReview(idempotencyKey)
                .copy(actionModule = AssistantModule.PLANNING.key)
            "QUERY_SUMMARY" -> {
                val isWeekly = userMessage.contains("هفته")
                recommendationEngine.analyzeAndRecommend(isWeeklyReport = isWeekly)
                    .copy(actionModule = AssistantModule.PLANNING.key)
            }

            // Habits
            "CREATE_HABIT" -> habitEngine.createHabit(params, userMessage, idempotencyKey)
                .copy(actionModule = AssistantModule.HABITS.key)
            "LIST_HABITS" -> moduleHandlers.listHabits()
            "CHECK_HABIT" -> habitEngine.checkInHabit(params, userMessage)
                .copy(actionModule = AssistantModule.HABITS.key)
            "HABIT_REPORT" -> habitEngine.analyzeHabitsReport()
                .copy(actionModule = AssistantModule.HABITS.key)
            "DELETE_HABIT" -> habitEngine.requestDeleteHabit(params, userMessage)
                .copy(actionModule = AssistantModule.HABITS.key)

            // Routines
            "CREATE_ROUTINE" -> moduleHandlers.createRoutine(params, userMessage)
            "LIST_ROUTINES" -> moduleHandlers.listRoutines()
            "COMPLETE_ROUTINE_STEP" -> moduleHandlers.completeRoutineStep(params, userMessage)
            "DELETE_ROUTINE" -> moduleHandlers.requestDeleteRoutine(params, userMessage)

            // Reminders (Permission-aware)
            "CREATE_REMINDER" -> {
                val args = extractReminderArguments(
                    params = params,
                    raw = userMessage,
                    requireExplicitTime = true,
                    lastReferencedGoalId = lastReferencedGoalId
                )
                val result = toolRouter?.executeAction("CREATE_REMINDER", args)
                    ?.copy(actionModule = AssistantModule.REMINDERS.key)
                appendPermissionSafetyNoticeIfNeeded(result)
            }
            "UPDATE_REMINDER" -> {
                val result = toolRouter?.executeAction(
                    "UPDATE_REMINDER",
                    extractReminderArguments(
                        params = params,
                        raw = userMessage,
                        requireExplicitTime = false,
                        lastReferencedGoalId = lastReferencedGoalId
                    )
                )?.copy(actionModule = AssistantModule.REMINDERS.key)
                appendPermissionSafetyNoticeIfNeeded(result)
            }
            "DELETE_REMINDER" -> toolRouter?.executeAction(
                "DELETE_REMINDER",
                extractDeleteReminderArguments(params, userMessage)
            )?.copy(actionModule = AssistantModule.REMINDERS.key)
            "LIST_REMINDERS" -> toolRouter?.executeAction("LIST_REMINDERS", emptyMap())
                ?.copy(actionModule = AssistantModule.REMINDERS.key)

            // Notes
            "CREATE_NOTE" -> moduleHandlers.createNote(params, userMessage)
            "LIST_NOTES" -> moduleHandlers.listNotes()
            "SEARCH_NOTES" -> moduleHandlers.searchNotes(params, userMessage)
            "EDIT_NOTE" -> moduleHandlers.editNote(params, userMessage)
            "DELETE_NOTE" -> moduleHandlers.requestDeleteNote(params, userMessage)

            // Stats & Categories
            "GET_DASHBOARD_STATS" -> moduleHandlers.getDashboardStats()
            "LIST_CATEGORIES" -> moduleHandlers.listCategories()

            // Profile & Safe Settings
            "GET_USER_PROFILE" -> moduleHandlers.getUserProfile()
            "UPDATE_USER_PROFILE" -> moduleHandlers.updateUserProfile(params, userMessage)
            "GET_APP_SETTINGS" -> moduleHandlers.getAppSettings()
            "UPDATE_APP_SETTINGS" -> moduleHandlers.updateAppSettings(params, userMessage)

            // Memory & History
            "SEARCH_MEMORY" -> {
                val q = params?.optString("searchQuery", "")?.takeIf { it.isNotBlank() } ?: userMessage
                memoryManager.searchMemoryTool(q, context.sessionId)
                    .copy(actionModule = AssistantModule.MEMORY_HISTORY.key)
            }
            "CLEAR_SESSION_HISTORY" -> moduleHandlers.requestClearSessionHistory(context.sessionId)
            else -> null
        }
    }

    private suspend fun extractReminderArguments(
        params: JSONObject?,
        raw: String,
        requireExplicitTime: Boolean,
        lastReferencedGoalId: Long? = null
    ): Map<String, Any?> {
        val norm = PersianNumberAndDateParser.normalizeForParsing(raw)
        val parsedMsgTime = PersianNumberAndDateParser.parseTimeExpression(norm)
        val timeParam = params?.optString("time", "")?.trim().orEmpty()
        val parsedParamTime = if (timeParam.isNotBlank()) PersianNumberAndDateParser.parseTimeExpression(timeParam) else null

        var hour = params?.takeIf { it.has("hour") && !it.isNull("hour") }?.optInt("hour", -1)?.takeIf { it in 0..23 }
        var minute = params?.takeIf { it.has("minute") && !it.isNull("minute") }?.optInt("minute", 0)?.takeIf { it in 0..59 }
        var second = params?.takeIf { it.has("second") && !it.isNull("second") }?.optInt("second", 0)?.takeIf { it in 0..59 } ?: 0

        if (parsedMsgTime?.isInvalidOver24 == true || parsedParamTime?.isInvalidOver24 == true) {
            val invalidRes = parsedParamTime?.takeIf { it.isInvalidOver24 } ?: parsedMsgTime!!
            val baseOffset = when {
                params?.has("days_offset") == true -> params.optInt("days_offset", 0)
                params?.has("daysFromNow") == true -> params.optInt("daysFromNow", 0)
                norm.contains("پس فردا") || norm.contains("پس‌فردا") -> 2
                norm.contains("فردا") || norm.lowercase().contains("tomorrow") -> 1
                else -> 0
            }
            val titleHint = PersianNumberAndDateParser.stripTimeExpressions(norm)
                .replace(Regex("(?<![\\p{L}\\p{N}])(فردا|امروز|پس‌فردا|پس فردا|یادآور|یادآوری|یادم بنداز|زنگ بگذار|زنگ بذار|زنگ|آلارم|بذار|بگذار|ثبت کن|تنظیم کن|برام|برای من|کن)(?![\\p{L}\\p{N}])"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
                .takeIf { it.length >= 2 }
            return mapOf(
                "is_invalid_24h" to true,
                "suggested_hour" to invalidRes.suggestedNextDayHour,
                "suggested_minute" to invalidRes.suggestedNextDayMinute,
                "suggested_second" to invalidRes.suggestedNextDaySecond,
                "days_offset" to baseOffset,
                "title" to titleHint
            )
        }

        if (hour == null && parsedParamTime?.hour != null) {
            hour = parsedParamTime.hour
            minute = parsedParamTime.minute ?: 0
            second = parsedParamTime.second
        }
        if (hour == null && parsedMsgTime?.hour != null) {
            hour = parsedMsgTime.hour
            minute = parsedMsgTime.minute ?: 0
            second = parsedMsgTime.second
        }

        val hasExplicitToday = norm.contains("امروز") || norm.lowercase().contains("today")
        val daysOffset = when {
            params?.has("days_offset") == true -> params.optInt("days_offset", 0)
            params?.has("daysFromNow") == true -> params.optInt("daysFromNow", 0)
            norm.contains("پس فردا") || norm.contains("پس‌فردا") -> 2
            norm.contains("فردا") || norm.lowercase().contains("tomorrow") -> 1
            else -> 0
        }
        val isDaily = params?.optBoolean("is_daily", false) == true ||
            norm.contains("هر روز") || norm.contains("روزانه") || norm.lowercase().contains("daily")

        // Check goal linkage (e.g., "برای هدف ورزش امروز ساعت ۱۳:۳۰ زنگ بگذار" or "برای هدفم فردا ساعت ۹ شب زنگ بگذار")
        var linkedTargetType: String? = null
        var linkedTargetId: Long? = null
        var linkedGoalTitle: String? = null
        if (norm.contains("هدف")) {
            val activeGoals = repository.getGoalsOnce().filter { it.status != "ARCHIVED" }
            val matchedGoal = when {
                (norm.contains("هدفم") || norm.contains("این هدف")) && lastReferencedGoalId != null ->
                    activeGoals.firstOrNull { it.id == lastReferencedGoalId }
                else -> activeGoals.firstOrNull { g ->
                    val gNorm = PersianNumberAndDateParser.normalizeForParsing(g.title)
                    gNorm.length >= 2 && norm.contains(gNorm, ignoreCase = true)
                }
            } ?: if (norm.contains("هدفم")) activeGoals.lastOrNull() else null

            if (matchedGoal != null) {
                linkedTargetType = Tak1AlarmCoordinator.TARGET_GOAL
                linkedTargetId = matchedGoal.id
                linkedGoalTitle = matchedGoal.title
            }
        }

        val titleFromParam = params?.optString("title", "")?.trim()?.takeIf { it.isNotBlank() }
        val stripped = PersianNumberAndDateParser.stripTimeExpressions(norm)
            .replace(Regex("(?<![\\p{L}\\p{N}])برای\\s+(?=فردا|امروز|پس‌فردا|پس فردا|ساعت|at\\b|tomorrow|today)"), " ")
            .replace(Regex("(?<![\\p{L}\\p{N}])(فردا|امروز|پس‌فردا|پس فردا|صبح|بامداد|ظهر|بعدازظهر|بعد از ظهر|عصر|شب|هر روز|هرروز|روزانه)(?![\\p{L}\\p{N}])"), " ")
            .replace(Regex("(?<![\\p{L}\\p{N}])(یادآور|یادآوری|یادم بنداز|زنگ بگذار|زنگ بذار|زنگ|آلارم|بذار|بگذار|ثبت کن|تنظیم کن|برام|برای من|تغییر بده|ویرایش کن|لطفاً|لطفا|رو|را|کن|که|به|دارم)(?![\\p{L}\\p{N}])"), " ")
            .replace(Regex("^(?:برای|واسه)\\s+"), " ")
            .replace("،", " ")
            .replace(".", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .takeIf { it.length >= 2 }

        val finalTitle = titleFromParam ?: linkedGoalTitle ?: stripped
        val prefs = runCatching { preferencesRepository?.preferencesFlow?.first() }.getOrNull()

        return mapOf(
            "title" to finalTitle,
            "hour" to hour,
            "minute" to (minute ?: 0),
            "second" to second,
            "days_offset" to daysOffset,
            "has_explicit_today" to hasExplicitToday,
            "is_daily" to isDaily,
            "require_explicit_time" to requireExplicitTime,
            "target_type" to linkedTargetType,
            "target_id" to linkedTargetId,
            "period_clarification" to parsedMsgTime?.periodClarificationNote,
            "sound_key" to prefs?.defaultAlarmSoundKey,
            "sound_uri" to prefs?.defaultAlarmSoundUri
        )
    }

    private fun extractDeleteReminderArguments(params: JSONObject?, raw: String): Map<String, Any?> {
        val titleFromParam = params?.optString("title", "")?.trim()?.takeIf { it.isNotBlank() }
        val query = titleFromParam ?: raw
            .replace(Regex("(?<![\\p{L}\\p{N}])(یادآور|حذف کن|حذف|پاک کن|لطفاً|لطفا|رو|را|کن|برام|برای من)(?![\\p{L}\\p{N}])"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return mapOf("title" to query, "query" to query)
    }

    private fun extractAvailableMinutes(params: JSONObject?, raw: String): Int? {
        val fromParam = params?.takeIf { it.has("availableMinutes") && !it.isNull("availableMinutes") }
            ?.optInt("availableMinutes", -1)?.takeIf { it > 0 }
        if (fromParam != null) return fromParam
        val norm = PersianTextUtils.toEnglishDigits(raw)
        Regex("(\\d+)\\s*(ساعت|hour)").find(norm)?.let {
            return (it.groupValues[1].toIntOrNull() ?: return@let) * 60
        }
        Regex("(\\d+)\\s*(دقیقه|min)").find(norm)?.let {
            return it.groupValues[1].toIntOrNull()
        }
        return null
    }

    private fun appendPermissionSafetyNoticeIfNeeded(result: ToolExecutionResult?): ToolExecutionResult? {
        if (result == null || !result.executed) return result
        val permStatus = resolvedAlarmCoordinator?.inspectPermissions()
            ?: reminderScheduler?.inspectPermissions()
            ?: appContext?.let { AlarmPermissionHelper.inspect(it) }
            ?: return result
        if (!permStatus.hasCriticalIssue) return result
        if (result.summaryText.contains("POST_NOTIFICATIONS") || result.summaryText.contains("SCHEDULE_EXACT_ALARM")) {
            return result
        }
        val missing = buildList {
            if (!permStatus.notificationsAllowed) add("مجوز نمایش اعلان (POST_NOTIFICATIONS)")
            if (!permStatus.exactAlarmAllowed) add("مجوز آلارم دقیق سر ساعت (SCHEDULE_EXACT_ALARM)")
        }
        return result.copy(
            summaryText = result.summaryText + "\n\nتوجه: زمان‌بندی زنگ دقیق به‌دلیل غیرفعال بودن ${missing.joinToString(" و ")} تکمیل نشد؛ لطفاً این مجوزها را در تنظیمات گوشی فعال کنید."
        )
    }
}
