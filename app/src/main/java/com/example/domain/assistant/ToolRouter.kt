package com.example.domain.assistant

import com.example.data.local.entity.ActivityTaskEntity
import com.example.data.local.entity.GoalEntity
import com.example.data.local.entity.HabitEntity
import com.example.data.local.entity.ReminderEntity
import com.example.data.repository.PlannerRepository
import com.example.domain.assistant.action.ActionCardPayloadCodec
import com.example.domain.assistant.action.AssistantModule
import com.example.domain.assistant.action.PersianNumberAndDateParser
import com.example.notifications.AlarmPermissionStatus
import com.example.notifications.AlarmSoundOption
import com.example.notifications.ReminderScheduler
import com.example.notifications.Tak1AlarmCoordinator
import com.example.utilities.JalaliCalendar
import com.example.utilities.PersianTextUtils
import org.json.JSONObject

data class ParsedToolCall(
    val action: String,
    val arguments: Map<String, Any?>
)

class ToolRouter(
    private val repository: PlannerRepository,
    private val reminderScheduler: ReminderScheduler? = null,
    private val alarmCoordinator: Tak1AlarmCoordinator? = null
) {

    fun parseToolCallFromJson(raw: String): ParsedToolCall? {
        val cleaned = raw
            .replace("```json", "")
            .replace("```", "")
            .trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start == -1 || end <= start) return null
        val json = runCatching { JSONObject(cleaned.substring(start, end + 1)) }.getOrNull() ?: return null
        val action = json.optString("tool", json.optString("action", "")).trim()
        if (action.isBlank() || action.equals("NONE", ignoreCase = true)) return null

        val argsObj = json.optJSONObject("arguments") ?: json.optJSONObject("params") ?: json
        val map = mutableMapOf<String, Any?>()
        val keys = argsObj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (k != "tool" && k != "action") {
                map[k] = argsObj.opt(k)
            }
        }
        return ParsedToolCall(action = action, arguments = map)
    }

    suspend fun executeAction(action: String, arguments: Map<String, Any?>): ToolExecutionResult {
        val today = JalaliCalendar.todayEpochDay()
        return try {
            when (action.uppercase()) {
                "CREATE_REMINDER" -> handleCreateReminder(arguments, today)
                "UPDATE_REMINDER", "EDIT_REMINDER" -> handleUpdateReminder(arguments, today)
                "DELETE_REMINDER" -> handleDeleteReminder(arguments)
                "LIST_REMINDERS" -> handleListReminders()
                "CREATE_GOAL" -> handleCreateGoal(arguments, today)
                "LIST_GOALS" -> GoalManagementEngine(repository, reminderScheduler, alarmCoordinator).listGoals(JSONObject(arguments))
                "UPDATE_GOAL" -> GoalManagementEngine(repository, reminderScheduler, alarmCoordinator).updateGoal(JSONObject(arguments), arguments["title"]?.toString().orEmpty())
                "UPDATE_GOAL_PROGRESS" -> GoalManagementEngine(repository, reminderScheduler, alarmCoordinator).updateGoalProgress(JSONObject(arguments), arguments["title"]?.toString().orEmpty())
                "SPLIT_GOAL" -> handleSplitGoal(arguments, today)
                "CREATE_TASK", "CREATE_ACTIVITY" -> handleCreateTask(arguments, today)
                "COMPLETE_TASK" -> handleCompleteTask(arguments)
                "LIST_TASKS" -> handleListTasks(today)
                "CREATE_HABIT" -> handleCreateHabit(arguments, today)
                "CHECK_HABIT" -> handleCheckHabit(arguments, today)
                "CREATE_DAILY_PLAN", "DAILY_PLAN" -> handleListTasks(today)
                else -> ToolExecutionResult(
                    executed = false,
                    actionTag = action,
                    summaryText = "دستور نامعتبر یا پشتیبانی‌نشده: $action"
                )
            }
        } catch (e: Exception) {
            ToolExecutionResult(
                executed = false,
                actionTag = action,
                summaryText = "خطا در اجرای عملیات: ${e.localizedMessage ?: "نامشخص"}"
            )
        }
    }

    private suspend fun handleCreateReminder(
        arguments: Map<String, Any?>,
        today: Long
    ): ToolExecutionResult {
        val isInvalid24h = arguments["is_invalid_24h"]?.toString()?.toBooleanStrictOrNull() == true
        if (isInvalid24h) {
            val suggestedHour = arguments["suggested_hour"]?.toString()?.toIntOrNull()
            val suggestedMinute = arguments["suggested_minute"]?.toString()?.toIntOrNull()
            val suggestedSecond = arguments["suggested_second"]?.toString()?.toIntOrNull() ?: 0
            val baseOffset = (arguments["days_offset"]?.toString()?.toIntOrNull()
                ?: arguments["daysFromNow"]?.toString()?.toIntOrNull()
                ?: 0).coerceAtLeast(0)
            val candidateTitle = arguments["title"]?.toString()?.trim()?.takeIf { it.length >= 2 } ?: "یادآور شخصی"
            if (suggestedHour != null && suggestedMinute != null) {
                val nextDay = today + baseOffset + 1L
                val nextDateLabel = JalaliCalendar.formatEpochDayLabel(nextDay, true)
                val nextTimeLabel = PersianTextUtils.formatSmartExactTime(suggestedHour, suggestedMinute, suggestedSecond, true)
                val payload = JSONObject().apply {
                    put("title", candidateTitle)
                    put("epochDay", nextDay)
                    put("hour", suggestedHour)
                    put("minute", suggestedMinute)
                    put("second", suggestedSecond)
                }.toString()
                return ToolExecutionResult(
                    executed = false,
                    actionTag = null,
                    summaryText = "ساعت ۲۴ و بالاتر در قالب ۲۴ ساعته نامعتبر است (بازه مجاز ۰۰ تا ۲۳).\n" +
                        "آیا منظورتان ساعت $nextTimeLabel بامداد ($nextDateLabel) است؟ در صورت تایید، همین ساعت را ثبت می‌کنم.",
                    pendingConfirmationType = "CREATE_REMINDER_NEXT_DAY",
                    pendingConfirmationPayload = payload
                )
            }
            return ToolExecutionResult(
                executed = false,
                actionTag = null,
                summaryText = "ساعت واردشده در قالب ۲۴ ساعته نامعتبر است. لطفاً ساعتی بین ۰۰:۰۰ تا ۲۳:۵۹ بفرمایید."
            )
        }

        val title = arguments["title"]?.toString()?.trim()?.takeIf { it.length >= 2 }
        val (parsedHour, parsedMinute, parsedSecond) = parseHourMinuteSecond(arguments)
        val requireExplicitTime = arguments["require_explicit_time"]?.toString()?.toBooleanStrictOrNull() == true

        if (title == null) {
            val hint = if (parsedHour != null) {
                val timeStr = PersianTextUtils.formatSmartExactTime(parsedHour, parsedMinute ?: 0, parsedSecond, true)
                "برای تنظیم یادآور در ساعت $timeStr، لطفاً عنوان یا موضوع یادآور را مشخص کنید (مثلاً: «ساعت $timeStr یادآوری کن دارو بخورم»)."
            } else {
                "لطفاً عنوان یادآور و ساعت دقیق آن را مشخص کنید تا بتوانم ثبتش کنم."
            }
            return ToolExecutionResult(
                executed = false,
                actionTag = null,
                summaryText = hint
            )
        }

        if (requireExplicitTime && parsedHour == null) {
            return ToolExecutionResult(
                executed = false,
                actionTag = null,
                summaryText = "برای ثبت یادآور «$title»، لطفاً ساعت دقیق (مثلاً ساعت ۱۸:۳۰) را بفرمایید."
            )
        }

        val hour = (parsedHour ?: 9).coerceIn(0, 23)
        val minute = (parsedMinute ?: 0).coerceIn(0, 59)
        val second = parsedSecond.coerceIn(0, 59)
        val daysOffset = arguments["days_offset"]?.toString()?.toIntOrNull()
            ?: arguments["daysFromNow"]?.toString()?.toIntOrNull()
            ?: 0
        val hasExplicitToday = arguments["has_explicit_today"]?.toString()?.toBooleanStrictOrNull() ?: false
        val isDaily = arguments["is_daily"]?.toString()?.toBooleanStrictOrNull() == true
        val soundKey = arguments["sound_key"]?.toString()?.takeIf { it.isNotBlank() } ?: AlarmSoundOption.DEFAULT_ALARM.key
        val soundUri = arguments["sound_uri"]?.toString()?.takeIf { it.isNotBlank() }

        var targetDay = today + daysOffset
        var passedTodayNote = ""
        if (!isDaily && daysOffset == 0) {
            val scheduledMillis = JalaliCalendar.millisAtDateAndTime(targetDay, hour, minute, second)
            if (scheduledMillis <= System.currentTimeMillis()) {
                if (!hasExplicitToday) {
                    targetDay = today + 1L
                } else {
                    passedTodayNote = "\n(توجه: این ساعت برای امروز گذشته است و سیستم آن را برای نزدیک‌ترین زمان قابل اجرا یا فردا تنظیم می‌کند.)"
                }
            }
        }

        val targetType = arguments["target_type"]?.toString()?.trim()?.uppercase().orEmpty()
        val targetId = arguments["target_id"]?.toString()?.toLongOrNull() ?: 0L

        var reminderId: Long
        var exactScheduled = false
        var permStatus: AlarmPermissionStatus? = inspectPermissions()
        if (targetType == Tak1AlarmCoordinator.TARGET_GOAL && targetId > 0L) {
            val goal = repository.getGoalById(targetId)
            if (goal != null) {
                val updatedGoal = goal.copy(
                    reminderEnabled = true,
                    reminderHour = hour,
                    reminderMinute = minute,
                    reminderSecond = second,
                    reminderEpochDay = targetDay,
                    reminderRepeatingDaily = isDaily,
                    alarmSoundKey = soundKey,
                    alarmSoundUri = soundUri
                )
                repository.updateGoal(updatedGoal)
                if (alarmCoordinator != null) {
                    val outcome = alarmCoordinator.scheduleGoalReminder(updatedGoal)
                    reminderId = outcome?.reminderId ?: 0L
                    exactScheduled = outcome?.usedExactAlarm ?: false
                    permStatus = outcome?.permissionStatus ?: permStatus
                } else {
                    val dispatch = if (isDaily) {
                        reminderScheduler?.scheduleDailyReminderWithStatus(
                            uniqueTag = "goal_${goal.id}",
                            notificationId = Tak1AlarmCoordinator.notificationIdFor(Tak1AlarmCoordinator.TARGET_GOAL, goal.id, 0L),
                            title = goal.title,
                            message = "زمان رسیدگی به هدف «${goal.title}» است.",
                            hour = hour,
                            minute = minute,
                            second = second,
                            alarmSoundKey = soundKey,
                            alarmSoundUri = soundUri,
                            targetType = Tak1AlarmCoordinator.TARGET_GOAL
                        )
                    } else {
                        reminderScheduler?.scheduleOneTimeReminderWithStatus(
                            uniqueTag = "goal_${goal.id}",
                            notificationId = Tak1AlarmCoordinator.notificationIdFor(Tak1AlarmCoordinator.TARGET_GOAL, goal.id, 0L),
                            title = goal.title,
                            message = "زمان رسیدگی به هدف «${goal.title}» است.",
                            epochDay = targetDay,
                            hour = hour,
                            minute = minute,
                            second = second,
                            alarmSoundKey = soundKey,
                            alarmSoundUri = soundUri,
                            targetType = Tak1AlarmCoordinator.TARGET_GOAL
                        )
                    }
                    exactScheduled = dispatch?.usedExactAlarm ?: false
                    reminderId = repository.replaceReminderForTarget(
                        ReminderEntity(
                            targetType = Tak1AlarmCoordinator.TARGET_GOAL,
                            targetId = goal.id,
                            title = goal.title,
                            message = "زمان رسیدگی به هدف «${goal.title}» است.",
                            hour = hour,
                            minute = minute,
                            second = second,
                            epochDay = targetDay,
                            isRepeatingDaily = isDaily,
                            isEnabled = true,
                            workRequestUuid = dispatch?.workToken,
                            alarmSoundKey = soundKey,
                            alarmSoundUri = soundUri
                        )
                    )
                }
                val dateLabel = if (isDaily) "هر روز" else JalaliCalendar.formatEpochDayLabel(targetDay, true)
                val timeLabel = PersianTextUtils.formatSmartExactTime(hour, minute, second, true)
                val periodNote = arguments["period_clarification"]?.toString()?.takeIf { it.isNotBlank() }?.let { "\n$it" }.orEmpty()
                reminderScheduler?.sendRegistrationNotification(
                    itemType = "یادآور هدف",
                    title = goal.title,
                    details = "برای $dateLabel ساعت $timeLabel"
                )
                val baseSummary = buildHonestSchedulingSummary(
                    savedLabel = "زنگ یادآور هدف «${goal.title}» برای $dateLabel ساعت $timeLabel",
                    exactScheduled = exactScheduled,
                    permissionStatus = permStatus
                )
                return ToolExecutionResult(
                    executed = true,
                    actionTag = "CREATE_REMINDER",
                    summaryText = "$baseSummary$periodNote$passedTodayNote",
                    createdEntityId = reminderId,
                    actionModule = AssistantModule.REMINDERS.key
                )
            }
        }

        if (alarmCoordinator != null) {
            val outcome = alarmCoordinator.scheduleCustomReminder(
                title = title,
                message = "زمان رسیدگی به «$title» فرا رسیده است.",
                epochDay = targetDay,
                hour = hour,
                minute = minute,
                second = second,
                isRepeatingDaily = isDaily,
                soundKey = soundKey,
                soundUri = soundUri
            )
            reminderId = outcome.reminderId
            exactScheduled = outcome.usedExactAlarm
            permStatus = outcome.permissionStatus
        } else {
            reminderId = repository.replaceReminderForTarget(
                ReminderEntity(
                    targetType = "CUSTOM",
                    targetId = System.currentTimeMillis(),
                    title = title,
                    message = "یادآور: $title",
                    hour = hour,
                    minute = minute,
                    second = second,
                    epochDay = targetDay,
                    isRepeatingDaily = isDaily,
                    isEnabled = true,
                    alarmSoundKey = soundKey,
                    alarmSoundUri = soundUri
                )
            )
            val tag = "reminder_$reminderId"
            val notificationId = 50000 + reminderId.toInt()
            val dispatch = if (isDaily) {
                reminderScheduler?.scheduleDailyReminderWithStatus(
                    uniqueTag = tag,
                    notificationId = notificationId,
                    title = title,
                    message = "زمان رسیدگی به «$title» فرا رسیده است.",
                    hour = hour,
                    minute = minute,
                    second = second,
                    alarmSoundKey = soundKey,
                    alarmSoundUri = soundUri
                )
            } else {
                reminderScheduler?.scheduleOneTimeReminderWithStatus(
                    uniqueTag = tag,
                    notificationId = notificationId,
                    title = title,
                    message = "زمان رسیدگی به «$title» فرا رسیده است.",
                    epochDay = targetDay,
                    hour = hour,
                    minute = minute,
                    second = second,
                    alarmSoundKey = soundKey,
                    alarmSoundUri = soundUri
                )
            }
            exactScheduled = dispatch?.usedExactAlarm ?: false
        }

        val dateLabel = if (isDaily) "هر روز" else JalaliCalendar.formatEpochDayLabel(targetDay, true)
        val timeLabel = PersianTextUtils.formatSmartExactTime(hour, minute, second, true)
        val periodNote = arguments["period_clarification"]?.toString()?.takeIf { it.isNotBlank() }?.let { "\n$it" }.orEmpty()
        reminderScheduler?.sendRegistrationNotification(
            itemType = "یادآور",
            title = title,
            details = "برای $dateLabel ساعت $timeLabel"
        )
        val baseSummary = buildHonestSchedulingSummary(
            savedLabel = "یادآور «$title» برای $dateLabel ساعت $timeLabel",
            exactScheduled = exactScheduled,
            permissionStatus = permStatus
        )
        return ToolExecutionResult(
            executed = true,
            actionTag = "CREATE_REMINDER",
            summaryText = "$baseSummary$periodNote$passedTodayNote",
            createdEntityId = reminderId,
            actionModule = AssistantModule.REMINDERS.key
        )
    }

    private suspend fun handleUpdateReminder(
        arguments: Map<String, Any?>,
        today: Long
    ): ToolExecutionResult {
        if (arguments["is_invalid_24h"]?.toString()?.toBooleanStrictOrNull() == true) {
            return ToolExecutionResult(
                executed = false,
                actionTag = null,
                summaryText = "ساعت واردشده در قالب ۲۴ ساعته نامعتبر است (بازه مجاز ۰۰:۰۰ تا ۲۳:۵۹)."
            )
        }
        val all = repository.getAllRemindersOnce()
        val idArg = arguments["reminder_id"]?.toString()?.toLongOrNull()
        val query = (arguments["query"] ?: arguments["title"])?.toString()?.trim().orEmpty()
        val existing = when {
            idArg != null -> all.firstOrNull { it.id == idArg }
            query.isNotBlank() -> all.firstOrNull { it.title.contains(query, ignoreCase = true) }
            else -> all.lastOrNull()
        } ?: return ToolExecutionResult(
            executed = false,
            actionTag = null,
            summaryText = "یادآوری برای ویرایش یافت نشد."
        )

        val (parsedHour, parsedMinute, parsedSecond) = parseHourMinuteSecond(arguments)
        val newHour = (parsedHour ?: existing.hour).coerceIn(0, 23)
        val newMinute = (parsedMinute ?: existing.minute).coerceIn(0, 59)
        val newSecond = if (parsedHour != null) parsedSecond.coerceIn(0, 59) else existing.second
        val daysOffset = arguments["days_offset"]?.toString()?.toIntOrNull()
            ?: arguments["daysFromNow"]?.toString()?.toIntOrNull()
        val newDay = if (daysOffset != null) today + daysOffset else existing.epochDay
        val newTitle = arguments["new_title"]?.toString()?.trim()?.takeIf { it.isNotBlank() } ?: existing.title

        val normalizedType = existing.targetType.uppercase()
        val tag = Tak1AlarmCoordinator.uniqueTagFor(normalizedType, existing.targetId, existing.id)
        reminderScheduler?.cancelReminder(tag)

        val savedId = repository.replaceReminderForTarget(
            existing.copy(
                title = newTitle,
                hour = newHour,
                minute = newMinute,
                second = newSecond,
                epochDay = newDay,
                isEnabled = true
            )
        )
        if (normalizedType == "ACTIVITY") {
            repository.getActivityById(existing.targetId)?.let { act ->
                repository.updateActivity(
                    act.copy(
                        reminderEnabled = true,
                        reminderHour = newHour,
                        reminderMinute = newMinute,
                        reminderSecond = newSecond,
                        reminderEpochDay = newDay,
                        dateEpochDay = newDay
                    )
                )
            }
        } else if (normalizedType == "GOAL") {
            repository.getGoalById(existing.targetId)?.let { goal ->
                repository.updateGoal(
                    goal.copy(
                        reminderEnabled = true,
                        reminderHour = newHour,
                        reminderMinute = newMinute,
                        reminderSecond = newSecond,
                        reminderEpochDay = newDay
                    )
                )
            }
        }
        val newTag = Tak1AlarmCoordinator.uniqueTagFor(normalizedType, existing.targetId, savedId)
        val notifId = Tak1AlarmCoordinator.notificationIdFor(normalizedType, existing.targetId, savedId)
        val dispatch = if (existing.isRepeatingDaily) {
            reminderScheduler?.scheduleDailyReminderWithStatus(
                uniqueTag = newTag,
                notificationId = notifId,
                title = newTitle,
                message = existing.message,
                hour = newHour,
                minute = newMinute,
                second = newSecond,
                alarmSoundKey = existing.alarmSoundKey,
                alarmSoundUri = existing.alarmSoundUri,
                targetType = normalizedType
            )
        } else {
            reminderScheduler?.scheduleOneTimeReminderWithStatus(
                uniqueTag = newTag,
                notificationId = notifId,
                title = newTitle,
                message = existing.message,
                epochDay = newDay,
                hour = newHour,
                minute = newMinute,
                second = newSecond,
                alarmSoundKey = existing.alarmSoundKey,
                alarmSoundUri = existing.alarmSoundUri,
                targetType = normalizedType
            )
        }
        val timeLabel = PersianTextUtils.formatSmartExactTime(newHour, newMinute, newSecond, true)
        val permStatus = inspectPermissions()
        val summary = buildHonestSchedulingSummary(
            savedLabel = "یادآور «$newTitle» برای ساعت $timeLabel به‌روزرسانی شد و",
            exactScheduled = dispatch?.usedExactAlarm ?: false,
            permissionStatus = permStatus
        )
        return ToolExecutionResult(
            executed = true,
            actionTag = "REMINDER_UPDATED",
            summaryText = summary,
            createdEntityId = savedId
        )
    }

    private suspend fun handleDeleteReminder(arguments: Map<String, Any?>): ToolExecutionResult {
        val all = repository.getAllRemindersOnce()
        val idArg = arguments["reminder_id"]?.toString()?.toLongOrNull()
        val query = (arguments["query"] ?: arguments["title"])?.toString()?.trim().orEmpty()
        val target = when {
            idArg != null -> all.firstOrNull { it.id == idArg }
            query.isNotBlank() -> all.firstOrNull { it.title.contains(query, ignoreCase = true) }
            else -> all.lastOrNull()
        } ?: return ToolExecutionResult(
            executed = false,
            actionTag = null,
            summaryText = "یادآوری برای حذف پیدا نشد."
        )

        val confirmed = arguments["confirmed"]?.toString()?.toBooleanStrictOrNull() == true
        if (!confirmed) {
            val payload = JSONObject().apply {
                put("reminderId", target.id)
                put("title", target.title)
                put("targetType", target.targetType)
                put("targetId", target.targetId)
            }.toString()
            return ToolExecutionResult(
                executed = false,
                actionTag = null,
                summaryText = "آیا مطمئن هستید یادآور «${target.title}» حذف شود؟",
                pendingConfirmationType = "DELETE_REMINDER",
                pendingConfirmationPayload = payload
            )
        }

        val normalizedType = target.targetType.uppercase()
        if (alarmCoordinator != null) {
            if (normalizedType == Tak1AlarmCoordinator.TARGET_CUSTOM) {
                alarmCoordinator.cancelCustomReminder(target.id)
            } else {
                alarmCoordinator.cancelForTarget(normalizedType, target.targetId)
            }
        } else {
            val tag = Tak1AlarmCoordinator.uniqueTagFor(normalizedType, target.targetId, target.id)
            reminderScheduler?.cancelReminder(tag)
            repository.deleteReminderById(target.id)
        }
        if (normalizedType == "ACTIVITY") {
            repository.getActivityById(target.targetId)?.let { act ->
                repository.updateActivity(act.copy(reminderEnabled = false))
            }
        } else if (normalizedType == "GOAL") {
            repository.getGoalById(target.targetId)?.let { goal ->
                repository.updateGoal(goal.copy(reminderEnabled = false))
            }
        }
        return ToolExecutionResult(
            executed = true,
            actionTag = "REMINDER_DELETED",
            summaryText = "یادآور «${target.title}» با موفقیت حذف و زمان‌بندی آن لغو شد."
        )
    }

    private suspend fun handleListReminders(): ToolExecutionResult {
        val reminders = repository.getAllRemindersOnce().filter { it.isEnabled }
        val summary = if (reminders.isEmpty()) {
            "هیچ یادآور فعالی در سیستم ثبت نشده است."
        } else {
            "یادآورهای فعال شما:\n" + reminders.joinToString("\n") { rem ->
                val dateLabel = if (rem.isRepeatingDaily) "هر روز" else JalaliCalendar.formatEpochDayLabel(rem.epochDay, true)
                val timeLabel = PersianTextUtils.formatSmartExactTime(rem.hour, rem.minute, rem.second, true)
                "- ${rem.title} ($dateLabel، ساعت $timeLabel)"
            }
        }
        return ToolExecutionResult(
            executed = true,
            actionTag = "LIST_REMINDERS",
            summaryText = summary
        )
    }

    private suspend fun handleCreateGoal(arguments: Map<String, Any?>, today: Long): ToolExecutionResult {
        val rawTitle = arguments["title"]?.toString()?.trim()?.takeIf { it.isNotBlank() } ?: "هدف جدید"
        val parsedAmount = PersianNumberAndDateParser.parseNumericTarget(
            arguments["targetAmount"]?.toString() ?: rawTitle
        )
        val targetAmount = arguments["targetAmount"]?.toString()?.toDoubleOrNull()?.takeIf { it > 0.0 }
            ?: parsedAmount?.amount
        val amountUnit = arguments["amountUnit"]?.toString()?.trim()?.takeIf { it.isNotBlank() }
            ?: parsedAmount?.unit
            ?: ""
        val days = arguments["days"]?.toString()?.toIntOrNull()?.coerceAtLeast(1)
            ?: arguments["daysFromNow"]?.toString()?.toIntOrNull()?.coerceAtLeast(1)
            ?: 30
        val goalId = repository.saveGoal(
            GoalEntity(
                title = rawTitle,
                startEpochDay = today,
                endEpochDay = today + days,
                status = "ACTIVE",
                priority = arguments["priority"]?.toString()?.toIntOrNull()?.coerceIn(1, 3) ?: 2,
                targetAmount = targetAmount,
                amountUnit = amountUnit
            )
        )
        val verified = repository.getGoalById(goalId)
        reminderScheduler?.sendRegistrationNotification(
            itemType = "هدف",
            title = rawTitle,
            details = "هدف جدید با موفقیت ذخیره شد."
        )
        return ToolExecutionResult(
            executed = true,
            actionTag = "CREATE_GOAL",
            summaryText = "هدف «$rawTitle» با موفقیت در پایگاه‌داده محلی Room ذخیره شد.",
            createdEntityId = goalId,
            actionModule = AssistantModule.GOALS.key,
            actionDataJson = verified?.let { ActionCardPayloadCodec.encodeGoalCard(it) }
        )
    }

    private suspend fun handleSplitGoal(arguments: Map<String, Any?>, today: Long): ToolExecutionResult {
        val goalId = arguments["goal_id"]?.toString()?.toLongOrNull()
        val goals = repository.getGoalsOnce()
        val target = if (goalId != null) goals.firstOrNull { it.id == goalId } else goals.firstOrNull()
        if (target == null) {
            return ToolExecutionResult(false, null, "هدفی برای تقسیم به مراحل کوچک‌تر یافت نشد.")
        }
        val stepTitles = listOf(
            "گام ۱: شروع و آماده‌سازی ${target.title}",
            "گام ۲: پیشبرد بخش اصلی ${target.title}",
            "گام ۳: بررسی و تکمیل ${target.title}"
        )
        stepTitles.forEachIndexed { idx, stepTitle ->
            repository.saveActivity(
                ActivityTaskEntity(
                    title = stepTitle,
                    goalId = target.id,
                    dateEpochDay = today + idx,
                    priority = target.priority
                )
            )
        }
        return ToolExecutionResult(
            executed = true,
            actionTag = "GOAL_SPLIT",
            summaryText = "هدف «${target.title}» به ${stepTitles.size} فعالیت اجرایی تقسیم شد.",
            createdEntityId = target.id
        )
    }

    private suspend fun handleCreateTask(arguments: Map<String, Any?>, today: Long): ToolExecutionResult {
        val title = arguments["title"]?.toString()?.trim()?.takeIf { it.isNotBlank() } ?: "کار جدید"
        val (hour, minute, second) = parseHourMinuteSecond(arguments)
        val minutes = hour?.let { it * 60 + (minute ?: 0) }
        val daysOffset = arguments["days_offset"]?.toString()?.toIntOrNull()
            ?: arguments["daysFromNow"]?.toString()?.toIntOrNull()
            ?: 0
        val hasExplicitToday = arguments["has_explicit_today"]?.toString()?.toBooleanStrictOrNull() ?: false
        var targetDay = today + daysOffset
        if (daysOffset == 0 && !hasExplicitToday && hour != null) {
            val cal = java.util.Calendar.getInstance()
            val currentLocalMinutes = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
            if ((hour * 60 + (minute ?: 0)) <= currentLocalMinutes) {
                targetDay = today + 1L
            }
        }
        val withReminder = arguments["reminder"]?.toString()?.toBooleanStrictOrNull() == true && hour != null

        val activityEntity = ActivityTaskEntity(
            title = title,
            dateEpochDay = targetDay,
            startTimeMinutes = minutes,
            reminderEnabled = withReminder,
            reminderHour = hour ?: 9,
            reminderMinute = minute ?: 0,
            reminderSecond = second,
            reminderEpochDay = if (withReminder) targetDay else null
        )
        val activityId = repository.saveActivity(activityEntity)
        var exactScheduled = false
        var permStatus: AlarmPermissionStatus? = inspectPermissions()
        if (withReminder && hour != null) {
            val savedEntity = activityEntity.copy(id = activityId)
            if (alarmCoordinator != null) {
                val outcome = alarmCoordinator.scheduleActivityReminder(savedEntity)
                exactScheduled = outcome?.usedExactAlarm ?: false
                permStatus = outcome?.permissionStatus ?: permStatus
            } else {
                val tag = "activity_$activityId"
                val dispatch = reminderScheduler?.scheduleOneTimeReminderWithStatus(
                    uniqueTag = tag,
                    notificationId = 30000 + activityId.toInt(),
                    title = title,
                    message = "زمان انجام «$title» فرا رسیده است.",
                    epochDay = targetDay,
                    hour = hour,
                    minute = minute ?: 0,
                    second = second
                )
                exactScheduled = dispatch?.usedExactAlarm ?: false
                repository.replaceReminderForTarget(
                    ReminderEntity(
                        targetType = "ACTIVITY",
                        targetId = activityId,
                        title = title,
                        message = "زمان انجام «$title» فرا رسیده است.",
                        hour = hour,
                        minute = minute ?: 0,
                        second = second,
                        epochDay = targetDay,
                        isRepeatingDaily = false,
                        workRequestUuid = dispatch?.workToken
                    )
                )
            }
        }
        reminderScheduler?.sendRegistrationNotification(
            itemType = "فعالیت",
            title = title,
            details = "برای ${JalaliCalendar.formatEpochDayLabel(targetDay, true)}"
        )
        val reminderNote = if (withReminder) {
            "\n" + buildHonestSchedulingSummary(
                savedLabel = "یادآور این فعالیت",
                exactScheduled = exactScheduled,
                permissionStatus = permStatus
            )
        } else {
            ""
        }
        return ToolExecutionResult(
            executed = true,
            actionTag = "CREATE_TASK",
            summaryText = "وظیفه «$title» به برنامه ${JalaliCalendar.formatEpochDayLabel(targetDay, true)} اضافه شد.$reminderNote",
            createdEntityId = activityId
        )
    }

    private suspend fun handleCompleteTask(arguments: Map<String, Any?>): ToolExecutionResult {
        val query = (arguments["title"] ?: arguments["query"])?.toString()?.trim().orEmpty()
        val tasks = repository.getAllActivitiesOnce().filter { !it.isCompleted }
        val target = if (query.isNotBlank()) {
            tasks.firstOrNull { it.title.contains(query, ignoreCase = true) }
        } else {
            tasks.firstOrNull()
        } ?: return ToolExecutionResult(false, null, "وظیفه ناتمامی با این عنوان یافت نشد.")

        repository.toggleActivityComplete(target)
        if (alarmCoordinator != null) {
            alarmCoordinator.cancelForTarget(Tak1AlarmCoordinator.TARGET_ACTIVITY, target.id)
        } else {
            reminderScheduler?.cancelReminder("activity_${target.id}")
            repository.removeReminderForTarget("ACTIVITY", target.id)
        }
        return ToolExecutionResult(
            executed = true,
            actionTag = "TASK_COMPLETED",
            summaryText = "وظیفه «${target.title}» با موفقیت به‌عنوان انجام‌شده علامت خورد.",
            createdEntityId = target.id
        )
    }

    private suspend fun handleListTasks(today: Long): ToolExecutionResult {
        val tasks = repository.getActivitiesForDayOnce(today)
        val summary = if (tasks.isEmpty()) {
            "برای امروز هیچ فعالیت ثبت‌شده‌ای ندارید."
        } else {
            "فعالیت‌های امروز:\n" + tasks.joinToString("\n") { t ->
                val doneMark = if (t.isCompleted) "✓" else "•"
                val timePart = t.startTimeMinutes?.let { " (ساعت ${PersianTextUtils.formatTime(it / 60, it % 60, true)})" }.orEmpty()
                "$doneMark ${t.title}$timePart"
            }
        }
        return ToolExecutionResult(
            executed = true,
            actionTag = "LIST_TASKS",
            summaryText = summary
        )
    }

    private suspend fun handleCreateHabit(arguments: Map<String, Any?>, today: Long): ToolExecutionResult {
        val title = arguments["title"]?.toString()?.trim()?.takeIf { it.isNotBlank() } ?: "عادت جدید"
        val habitId = repository.saveHabit(
            HabitEntity(
                title = title,
                frequencyType = "DAILY",
                startEpochDay = today,
                status = "ACTIVE"
            )
        )
        reminderScheduler?.sendRegistrationNotification(
            itemType = "عادت",
            title = title,
            details = "عادت روزانه با موفقیت ثبت شد."
        )
        return ToolExecutionResult(
            executed = true,
            actionTag = "CREATE_HABIT",
            summaryText = "عادت «$title» با موفقیت ثبت شد.",
            createdEntityId = habitId
        )
    }

    private suspend fun handleCheckHabit(arguments: Map<String, Any?>, today: Long): ToolExecutionResult {
        val query = (arguments["title"] ?: arguments["query"])?.toString()?.trim().orEmpty()
        val habits = repository.getHabitsOnce().filter { it.status == "ACTIVE" }
        val target = if (query.isNotBlank()) {
            habits.firstOrNull { it.title.contains(query, ignoreCase = true) }
        } else {
            habits.firstOrNull()
        } ?: return ToolExecutionResult(false, null, "عادت فعالی با این نام یافت نشد.")

        val done = repository.toggleHabitCompletion(target.id, today)
        val msg = if (done) "تیک عادت «${target.title}» برای امروز ثبت شد." else "تیک امروز عادت «${target.title}» برداشته شد."
        return ToolExecutionResult(
            executed = true,
            actionTag = "HABIT_CHECKED",
            summaryText = msg,
            createdEntityId = target.id
        )
    }

    private fun parseHourMinuteSecond(arguments: Map<String, Any?>): Triple<Int?, Int?, Int> {
        val explicitHour = arguments["hour"]?.toString()?.toIntOrNull()?.coerceIn(0, 23)
        val explicitMin = arguments["minute"]?.toString()?.toIntOrNull()?.coerceIn(0, 59)
        val explicitSec = arguments["second"]?.toString()?.toIntOrNull()?.coerceIn(0, 59) ?: 0
        if (explicitHour != null) return Triple(explicitHour, explicitMin ?: 0, explicitSec)

        val timeStr = arguments["time"]?.toString()?.let { PersianTextUtils.toEnglishDigits(it) }.orEmpty()
        val parsed = PersianNumberAndDateParser.parseTimeExpression(timeStr)
        if (parsed != null && !parsed.isInvalidOver24 && parsed.hour != null) {
            return Triple(parsed.hour, parsed.minute ?: 0, parsed.second)
        }
        return Triple(null, null, 0)
    }

    private fun inspectPermissions(fallbackStatus: AlarmPermissionStatus? = null): AlarmPermissionStatus? =
        fallbackStatus ?: alarmCoordinator?.inspectPermissions() ?: reminderScheduler?.inspectPermissions()

    private fun buildHonestSchedulingSummary(
        savedLabel: String,
        exactScheduled: Boolean,
        permissionStatus: AlarmPermissionStatus?
    ): String {
        val missingCritical = buildList {
            if (permissionStatus != null && !permissionStatus.notificationsAllowed) {
                add("مجوز نمایش اعلان (POST_NOTIFICATIONS)")
            }
            if ((permissionStatus != null && !permissionStatus.exactAlarmAllowed) || !exactScheduled) {
                add("مجوز آلارم دقیق سر ساعت (SCHEDULE_EXACT_ALARM)")
            }
        }
        return if (missingCritical.isNotEmpty()) {
            "$savedLabel در پایگاه‌داده محلی (Room) ذخیره شد، اما زمان‌بندی زنگ دقیق در AlarmManager به‌دلیل نبود ${missingCritical.joinToString(" و ")} انجام نشد. لطفاً از بخش تنظیمات گوشی یا صفحه یادآورها این مجوزها را فعال کنید."
        } else {
            "$savedLabel در Room ذخیره و در AlarmManager به‌صورت دقیق زمان‌بندی شد."
        }
    }
}
