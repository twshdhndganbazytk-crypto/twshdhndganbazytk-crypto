package com.example.domain.assistant

import com.example.data.local.entity.ActivityTaskEntity
import com.example.data.local.entity.IdempotencyRecordEntity
import com.example.data.local.entity.ReminderEntity
import com.example.data.repository.PlannerRepository
import com.example.domain.PriorityLevel
import com.example.domain.assistant.action.PersianNumberAndDateParser
import com.example.notifications.AlarmPermissionStatus
import com.example.notifications.ReminderScheduler
import com.example.notifications.Tak1AlarmCoordinator
import com.example.utilities.JalaliCalendar
import com.example.utilities.PersianTextUtils
import org.json.JSONObject

class TaskManagementEngine(
    private val repository: PlannerRepository,
    private val reminderScheduler: ReminderScheduler? = null,
    private val alarmCoordinator: Tak1AlarmCoordinator? = null
) {

    suspend fun createTask(
        params: JSONObject?,
        userMessage: String,
        idempotencyKey: String? = null
    ): ToolExecutionResult {
        if (!idempotencyKey.isNullOrBlank()) {
            repository.getIdempotencyRecord(idempotencyKey)?.let { existing ->
                return ToolExecutionResult(
                    executed = true,
                    actionTag = existing.resultTag,
                    summaryText = existing.resultMessage,
                    createdEntityId = existing.createdEntityId
                )
            }
        }

        val today = JalaliCalendar.todayEpochDay()
        val normalized = PersianTextUtils.toEnglishDigits(userMessage)
        val rawTitle = params?.optString("title", "")?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: extractTaskTitleFallback(userMessage)

        if (rawTitle.isBlank() || rawTitle.length < 2) {
            return ToolExecutionResult(
                executed = false,
                actionTag = null,
                summaryText = "عنوان فعالیت مشخص نیست. لطفاً بگو دقیقاً چه کاری را در برنامه قرار دهم و برای چه روزی و ساعتی باشد؟"
            )
        }

        val daysFromNow = params?.takeIf { it.has("daysFromNow") && !it.isNull("daysFromNow") }
            ?.optLong("daysFromNow", -1L)
            ?.takeIf { it >= 0L }
            ?: inferDayOffset(normalized)

        val parsedMsgTime = PersianNumberAndDateParser.parseTimeExpression(normalized)
        if (parsedMsgTime?.isInvalidOver24 == true) {
            return ToolExecutionResult(
                executed = false,
                actionTag = null,
                summaryText = "ساعت واردشده در قالب ۲۴ ساعته نامعتبر است (بازه مجاز ۰۰:۰۰ تا ۲۳:۵۹). لطفاً ساعت صحیح را وارد کنید."
            )
        }
        val paramTimeStr = params?.optString("time", "")?.takeIf { it.isNotBlank() }
        val parsedParamTime = paramTimeStr?.let { PersianNumberAndDateParser.parseTimeExpression(it) }
        if (parsedParamTime?.isInvalidOver24 == true) {
            return ToolExecutionResult(
                executed = false,
                actionTag = null,
                summaryText = "ساعت واردشده در قالب ۲۴ ساعته نامعتبر است (بازه مجاز ۰۰:۰۰ تا ۲۳:۵۹)."
            )
        }

        val targetDay = today + daysFromNow
        val resolvedHour = parsedParamTime?.hour ?: parsedMsgTime?.hour ?: parseTimeToMinutes(paramTimeStr)?.div(60)
        val resolvedMin = if (parsedParamTime?.hour != null) (parsedParamTime.minute ?: 0) else parsedMsgTime?.minute ?: parseTimeToMinutes(paramTimeStr)?.rem(60)
        val resolvedSec = parsedParamTime?.second ?: parsedMsgTime?.second ?: 0
        val timeMinutes = resolvedHour?.let { it * 60 + (resolvedMin ?: 0) }

        // Duplicate Task Prevention Guard (Section 14)
        val existingDayTasks = repository.getActivitiesForDayOnce(targetDay)
        val duplicate = existingDayTasks.firstOrNull {
            !it.isCompleted &&
                it.title.equals(rawTitle, ignoreCase = true) &&
                (timeMinutes == null || it.startTimeMinutes == timeMinutes)
        }
        if (duplicate != null) {
            val dayStr = JalaliCalendar.epochDayToJalali(targetDay).formatShort(true)
            return ToolExecutionResult(
                executed = true,
                actionTag = "TASK_DUPLICATE_PREVENTED",
                summaryText = "وظیفه **«${duplicate.title}»** قبلاً برای تاریخ $dayStr ثبت شده بود، بنابراین نسخه تکراری ساخته نشد (شناسه ${PersianTextUtils.formatInt(duplicate.id.toInt())}).",
                createdEntityId = duplicate.id
            )
        }

        val duration = params?.optInt("durationMinutes", 30)?.coerceIn(10, 480)
            ?: estimateDuration(rawTitle)
        val priority = params?.optInt("priority", -1)?.takeIf { it in 1..3 }
            ?: inferPriority(normalized)
        val description = params?.optString("description", "")?.trim().orEmpty()
        val goalId = params?.takeIf { it.has("goalId") && !it.isNull("goalId") }
            ?.optLong("goalId")?.takeIf { it > 0L }
        val wantsReminder = params?.optBoolean("reminder", false) == true ||
            normalized.contains("یادآور") || normalized.contains("آلارم") ||
            normalized.contains("زنگ") || normalized.contains("خبرم کن") ||
            normalized.lowercase().contains("remind")

        val remHour = timeMinutes?.div(60) ?: 9
        val remMin = timeMinutes?.rem(60) ?: 0
        val remSec = resolvedSec.coerceIn(0, 59)

        val id = repository.saveActivity(
            ActivityTaskEntity(
                title = rawTitle,
                description = description,
                goalId = goalId,
                dateEpochDay = targetDay,
                startTimeMinutes = timeMinutes,
                durationMinutes = duration,
                priority = priority,
                reminderEnabled = wantsReminder,
                reminderHour = remHour,
                reminderMinute = remMin,
                reminderSecond = remSec,
                reminderEpochDay = if (wantsReminder) targetDay else null
            )
        )

        // Step 7: Verify persisted row in Room before confirming
        val verified = repository.getActivityById(id)
            ?: return ToolExecutionResult(
                executed = false,
                actionTag = null,
                summaryText = "ذخیره فعالیت در پایگاه‌داده تأیید نشد. لطفاً دوباره امتحان کن."
            )

        var exactScheduled = false
        var permStatus: AlarmPermissionStatus? = alarmCoordinator?.inspectPermissions() ?: reminderScheduler?.inspectPermissions()
        if (wantsReminder) {
            if (alarmCoordinator != null) {
                val outcome = alarmCoordinator.scheduleActivityReminder(verified)
                exactScheduled = outcome?.usedExactAlarm ?: false
                permStatus = outcome?.permissionStatus ?: permStatus
            } else {
                val dispatch = reminderScheduler?.scheduleOneTimeReminderWithStatus(
                    uniqueTag = "activity_${verified.id}",
                    notificationId = (30_000 + verified.id).toInt(),
                    title = verified.title,
                    message = "زمان انجام «${verified.title}» فرا رسید.",
                    epochDay = targetDay,
                    hour = remHour,
                    minute = remMin,
                    second = remSec
                )
                exactScheduled = dispatch?.usedExactAlarm ?: false
                repository.replaceReminderForTarget(
                    ReminderEntity(
                        targetType = "ACTIVITY",
                        targetId = verified.id,
                        title = verified.title,
                        message = "زمان انجام «${verified.title}» فرا رسید.",
                        hour = remHour,
                        minute = remMin,
                        second = remSec,
                        epochDay = targetDay,
                        isRepeatingDaily = false,
                        isEnabled = true,
                        workRequestUuid = dispatch?.workToken
                    )
                )
            }
        }

        val dayLabel = when (daysFromNow) {
            0L -> "امروز"
            1L -> "فردا"
            2L -> "پس‌فردا"
            else -> JalaliCalendar.epochDayToJalali(targetDay).formatShort(true)
        }
        val timeLabel = timeMinutes?.let { " در ساعت ${PersianTextUtils.formatTimeFromMinutes(it)}" } ?: ""
        val reminderNote = if (wantsReminder) " همراه با یادآور" else ""
        val permissionNote = if (wantsReminder) buildAlarmNotice(exactScheduled, permStatus) else ""
        val summary = "وظیفه **«${verified.title}»** برای $dayLabel$timeLabel$reminderNote در پایگاه‌داده ثبت و تأیید شد (شناسه ${PersianTextUtils.formatInt(verified.id.toInt())}).$permissionNote"

        reminderScheduler?.sendRegistrationNotification(
            itemType = "فعالیت",
            title = verified.title,
            details = "برای $dayLabel$timeLabel$reminderNote"
        )

        if (!idempotencyKey.isNullOrBlank()) {
            repository.saveIdempotencyRecord(
                IdempotencyRecordEntity(
                    idempotencyKey = idempotencyKey,
                    operationType = "CREATE_TASK",
                    resultTag = "TASK_CREATED",
                    resultMessage = summary,
                    createdEntityId = verified.id
                )
            )
        }

        return ToolExecutionResult(
            executed = true,
            actionTag = "TASK_CREATED",
            summaryText = summary,
            createdEntityId = verified.id
        )
    }

    suspend fun editTask(params: JSONObject?, userMessage: String): ToolExecutionResult {
        val task = findTargetTask(params, userMessage, includeCompleted = true)
            ?: return ToolExecutionResult(
                executed = false,
                actionTag = null,
                summaryText = "کار مورد نظر در برنامه پیدا نشد. لطفاً نام دقیق‌تر کار را بگو تا ویرایشش کنم."
            )

        val norm = PersianTextUtils.toEnglishDigits(userMessage)
        val parsedMsgTime = PersianNumberAndDateParser.parseTimeExpression(norm)
        if (parsedMsgTime?.isInvalidOver24 == true) {
            return ToolExecutionResult(
                executed = false,
                actionTag = null,
                summaryText = "ساعت واردشده در قالب ۲۴ ساعته نامعتبر است (بازه مجاز ۰۰:۰۰ تا ۲۳:۵۹)."
            )
        }
        val paramTimeStr = params?.optString("time", "")?.takeIf { it.isNotBlank() }
        val parsedParamTime = paramTimeStr?.let { PersianNumberAndDateParser.parseTimeExpression(it) }
        val newTitle = params?.optString("newTitle", "")?.trim()?.takeIf { it.isNotBlank() } ?: task.title
        val newTime = parsedParamTime?.hour?.let { it * 60 + (parsedParamTime.minute ?: 0) }
            ?: parseTimeToMinutes(paramTimeStr)
            ?: parsedMsgTime?.hour?.let { it * 60 + (parsedMsgTime.minute ?: 0) }
            ?: inferTimeMinutes(norm)
            ?: task.startTimeMinutes
        val newSecond = parsedParamTime?.second ?: parsedMsgTime?.second ?: task.reminderSecond
        val newDay = params?.takeIf { it.has("daysFromNow") && !it.isNull("daysFromNow") }
            ?.optLong("daysFromNow", -1L)
            ?.takeIf { it >= 0L }
            ?.let { JalaliCalendar.todayEpochDay() + it }
            ?: if (norm.contains("امروز") || norm.contains("فردا") || norm.contains("پس فردا") || norm.contains("پس‌فردا")) {
                JalaliCalendar.todayEpochDay() + inferDayOffset(norm)
            } else {
                task.dateEpochDay
            }
        val newPriority = params?.optInt("priority", -1)?.takeIf { it in 1..3 } ?: task.priority
        val newDesc = params?.optString("description", "")?.trim()?.takeIf { it.isNotBlank() } ?: task.description
        val wantsReminderCue = params?.optBoolean("reminder", false) == true ||
            norm.contains("یادآور") || norm.contains("آلارم") || norm.contains("زنگ")
        val updatedReminderEnabled = task.reminderEnabled || wantsReminderCue ||
            (newTime != null && norm.contains("تنظیم کن"))
        val remHour = newTime?.div(60) ?: task.reminderHour
        val remMin = newTime?.rem(60) ?: task.reminderMinute

        repository.updateActivity(
            task.copy(
                title = newTitle,
                description = newDesc,
                dateEpochDay = newDay,
                startTimeMinutes = newTime,
                priority = newPriority,
                reminderEnabled = updatedReminderEnabled,
                reminderHour = remHour,
                reminderMinute = remMin,
                reminderSecond = newSecond,
                reminderEpochDay = if (updatedReminderEnabled) newDay else task.reminderEpochDay
            )
        )
        val verified = repository.getActivityById(task.id)
            ?: return ToolExecutionResult(false, null, "به‌روزرسانی وظیفه در پایگاه‌داده تأیید نشد.")

        val reminderActive = verified.reminderEnabled && !verified.isCompleted
        var exactScheduled = false
        var permStatus: AlarmPermissionStatus? = alarmCoordinator?.inspectPermissions() ?: reminderScheduler?.inspectPermissions()
        if (alarmCoordinator != null) {
            val outcome = alarmCoordinator.scheduleActivityReminder(verified)
            exactScheduled = outcome?.usedExactAlarm ?: false
            permStatus = outcome?.permissionStatus ?: permStatus
        } else {
            val tag = "activity_${verified.id}"
            reminderScheduler?.cancelReminder(tag)
            if (reminderActive) {
                val dispatch = reminderScheduler?.scheduleOneTimeReminderWithStatus(
                    uniqueTag = tag,
                    notificationId = (30_000 + verified.id).toInt(),
                    title = verified.title,
                    message = "زمان انجام «${verified.title}» فرا رسید.",
                    epochDay = verified.dateEpochDay,
                    hour = verified.reminderHour,
                    minute = verified.reminderMinute,
                    second = verified.reminderSecond
                )
                exactScheduled = dispatch?.usedExactAlarm ?: false
                repository.replaceReminderForTarget(
                    ReminderEntity(
                        targetType = "ACTIVITY",
                        targetId = verified.id,
                        title = verified.title,
                        message = "زمان انجام «${verified.title}» فرا رسید.",
                        hour = verified.reminderHour,
                        minute = verified.reminderMinute,
                        second = verified.reminderSecond,
                        epochDay = verified.dateEpochDay,
                        isRepeatingDaily = false,
                        isEnabled = true,
                        workRequestUuid = dispatch?.workToken
                    )
                )
            }
        }

        val dateLabel = JalaliCalendar.epochDayToJalali(verified.dateEpochDay).formatShort(true)
        val timeDesc = verified.startTimeMinutes?.let { " ساعت ${PersianTextUtils.formatTimeFromMinutes(it)}" } ?: ""
        reminderScheduler?.sendRegistrationNotification(
            itemType = "ویرایش فعالیت",
            title = verified.title,
            details = "برای $dateLabel$timeDesc"
        )
        val permissionNote = if (reminderActive) buildAlarmNotice(exactScheduled, permStatus) else ""
        return ToolExecutionResult(
            executed = true,
            actionTag = "TASK_UPDATED",
            summaryText = "وظیفه **«${verified.title}»** برای تاریخ $dateLabel$timeDesc به‌روزرسانی و تأیید شد.$permissionNote",
            createdEntityId = verified.id
        )
    }

    private fun buildAlarmNotice(exactScheduled: Boolean, status: AlarmPermissionStatus?): String {
        val missing = buildList {
            if (status != null && !status.notificationsAllowed) add("مجوز نمایش اعلان (POST_NOTIFICATIONS)")
            if ((status != null && !status.exactAlarmAllowed) || !exactScheduled) add("مجوز آلارم دقیق (SCHEDULE_EXACT_ALARM)")
        }
        return if (missing.isEmpty()) {
            ""
        } else {
            "\n\nتوجه: زمان‌بندی زنگ دقیق در AlarmManager به‌دلیل نبود ${missing.joinToString(" و ")} انجام نشد؛ فعالیت در Room ذخیره شد و پس از فعال‌سازی مجوزها در تنظیمات گوشی عمل خواهد کرد."
        }
    }

    suspend fun completeTask(
        params: JSONObject?,
        userMessage: String,
        idempotencyKey: String? = null
    ): ToolExecutionResult {
        if (!idempotencyKey.isNullOrBlank()) {
            repository.getIdempotencyRecord(idempotencyKey)?.let { existing ->
                return ToolExecutionResult(true, existing.resultTag, existing.resultMessage, createdEntityId = existing.createdEntityId)
            }
        }
        val task = findTargetTask(params, userMessage, includeCompleted = false)
            ?: return ToolExecutionResult(
                executed = false,
                actionTag = null,
                summaryText = "وظیفه انجام‌نشده‌ای با این عنوان در برنامه پیدا نشد."
            )

        if (!task.isCompleted) {
            repository.toggleActivityComplete(task)
        }
        val verified = repository.getActivityById(task.id)
        if (verified?.isCompleted != true) {
            return ToolExecutionResult(false, null, "تغییر وضعیت انجام وظیفه در پایگاه‌داده تأیید نشد.")
        }
        if (alarmCoordinator != null) {
            alarmCoordinator.cancelForTarget(Tak1AlarmCoordinator.TARGET_ACTIVITY, verified.id)
        } else {
            reminderScheduler?.cancelReminder("activity_${verified.id}")
            repository.removeReminderForTarget("ACTIVITY", verified.id)
        }

        val summary = "وظیفه **«${verified.title}»** با موفقیت به عنوان انجام‌شده در پایگاه‌داده ثبت شد."
        if (!idempotencyKey.isNullOrBlank()) {
            repository.saveIdempotencyRecord(
                IdempotencyRecordEntity(
                    idempotencyKey = idempotencyKey,
                    operationType = "COMPLETE_TASK",
                    resultTag = "TASK_COMPLETED",
                    resultMessage = summary,
                    createdEntityId = verified.id
                )
            )
        }
        return ToolExecutionResult(
            executed = true,
            actionTag = "TASK_COMPLETED",
            summaryText = summary,
            createdEntityId = verified.id
        )
    }

    suspend fun queryHighPriorityTasks(): ToolExecutionResult {
        val pending = repository.getAllActivitiesOnce()
            .filter { !it.isCompleted }
            .sortedWith(compareByDescending<ActivityTaskEntity> { it.priority }.thenBy { it.dateEpochDay })
        if (pending.isEmpty()) {
            return ToolExecutionResult(
                executed = true,
                actionTag = "HIGH_PRIORITY_TASKS",
                summaryText = "در حال حاضر هیچ وظیفه انجام‌نشده‌ای در برنامه ثبت نشده است."
            )
        }
        val highOnly = pending.filter { it.priority == PriorityLevel.HIGH.value }
        val shown = if (highOnly.isNotEmpty()) highOnly else pending.take(5)
        val header = if (highOnly.isNotEmpty()) {
            "**وظایف با اولویت بالا (${PersianTextUtils.formatInt(highOnly.size)} مورد):**\n\n"
        } else {
            "وظیفه با برچسب اولویت بالا ثبت نشده، اما مهم‌ترین کارهای باز شما به ترتیب:\n\n"
        }
        val lines = shown.take(8).mapIndexed { idx, t ->
            val dateStr = JalaliCalendar.epochDayToJalali(t.dateEpochDay).formatShort(true)
            val timeStr = t.startTimeMinutes?.let { " • ساعت ${PersianTextUtils.formatTimeFromMinutes(it)}" } ?: ""
            val prio = PriorityLevel.fromValue(t.priority).persianLabel
            "${PersianTextUtils.formatInt(idx + 1)}. **${t.title}** ($dateStr$timeStr — اولویت $prio)"
        }.joinToString("\n")
        return ToolExecutionResult(
            executed = true,
            actionTag = "HIGH_PRIORITY_TASKS",
            summaryText = header + lines
        )
    }

    suspend fun requestDeleteTask(params: JSONObject?, userMessage: String): ToolExecutionResult {
        val task = findTargetTask(params, userMessage, includeCompleted = true)
            ?: return ToolExecutionResult(
                executed = false,
                actionTag = null,
                summaryText = "وظیفه‌ای با این عنوان یا شناسه برای حذف پیدا نشد."
            )

        val payload = JSONObject().apply {
            put("taskId", task.id)
            put("title", task.title)
        }.toString()

        val dayLabel = JalaliCalendar.epochDayToJalali(task.dateEpochDay).formatShort(true)
        return ToolExecutionResult(
            executed = false,
            actionTag = null,
            summaryText = "حذف یک کار عملیات حساس و غیرقابل بازگشت است.\nآیا مطمئنی می‌خواهی وظیفه **«${task.title}»** (تاریخ $dayLabel) حذف شود؟",
            pendingConfirmationType = "DELETE_TASK",
            pendingConfirmationPayload = payload
        )
    }

    suspend fun confirmDeleteTask(payloadJson: String?): ToolExecutionResult {
        val json = payloadJson?.let { runCatching { JSONObject(it) }.getOrNull() }
        val taskId = json?.optLong("taskId", 0L) ?: 0L
        val task = repository.getActivityById(taskId)
            ?: return ToolExecutionResult(
                executed = false,
                actionTag = null,
                summaryText = "این وظیفه قبلاً حذف شده یا دیگر در برنامه وجود ندارد."
            )

        if (alarmCoordinator != null) {
            alarmCoordinator.cancelForTarget(Tak1AlarmCoordinator.TARGET_ACTIVITY, task.id)
        } else {
            reminderScheduler?.cancelReminder("activity_${task.id}")
            repository.removeReminderForTarget("ACTIVITY", task.id)
        }
        repository.deleteActivity(task)
        val verifiedGone = repository.getActivityById(taskId) == null
        if (!verifiedGone) {
            return ToolExecutionResult(false, null, "حذف وظیفه در پایگاه‌داده تأیید نشد.")
        }
        return ToolExecutionResult(
            executed = true,
            actionTag = "TASK_DELETED",
            summaryText = "وظیفه **«${task.title}»** با تأیید شما به‌طور کامل از برنامه حذف شد."
        )
    }

    private suspend fun findTargetTask(
        params: JSONObject?,
        userMessage: String,
        includeCompleted: Boolean
    ): ActivityTaskEntity? {
        val taskId = params?.optLong("taskId", 0L) ?: 0L
        if (taskId > 0L) return repository.getActivityById(taskId)

        val today = JalaliCalendar.todayEpochDay()
        val prefersToday = userMessage.contains("امروز") || userMessage.lowercase().contains("today")
        val all = repository.getAllActivitiesOnce()
            .filter { includeCompleted || !it.isCompleted }
            .let { list ->
                if (prefersToday) list.sortedByDescending { it.dateEpochDay == today } else list
            }

        val targetTitle = params?.optString("title", "")?.trim().orEmpty()
        if (targetTitle.isNotBlank()) {
            return all.firstOrNull { it.title.contains(targetTitle, ignoreCase = true) }
                ?: all.firstOrNull { targetTitle.contains(it.title, ignoreCase = true) }
        }
        all.firstOrNull { userMessage.contains(it.title, ignoreCase = true) }?.let { return it }

        val cleanedUserWords = userMessage.lowercase()
            .split(Regex("\\s+"))
            .filter { it.length >= 3 && it !in setOf("today", "today's", "task", "mark", "completed", "complete", "امروز", "کار", "وظیفه", "فعالیت", "انجام", "شد", "بزن", "این", "ساعت", "تنظیم") }
        val wordMatch = all.firstOrNull { task ->
            val lowerTask = task.title.lowercase()
            cleanedUserWords.any { w -> lowerTask.contains(w) }
        }
        if (wordMatch != null) return wordMatch

        if (userMessage.contains("این فعالیت") || userMessage.contains("این کار") || userMessage.contains("همین فعالیت") || userMessage.contains("همین کار")) {
            return all.maxByOrNull { it.id }
        }
        return null
    }

    private fun extractTaskTitleFallback(original: String): String {
        val lower = original.lowercase().trim()
        if (lower.startsWith("add ") || lower.startsWith("schedule ") || lower.startsWith("create task ")) {
            return original
                .replace(Regex("^(?i)(add|schedule|create task)\\s+"), "")
                .replace(Regex("(?i)\\b(today|tomorrow|at\\s+\\d{1,2}(:\\d{2})?\\s*(am|pm)?)\\b"), "")
                .replace(Regex("\\s+"), " ")
                .trim { it.isWhitespace() || it in charArrayOf('.', '!', '؟', ',', '،') }
        }
        return original
            .replace(Regex("^(لطفاً|لطفا|بی زحمت|میشه)?\\s*(برای|واسه)?\\s*(امروز|فردا|پس‌فردا|پس فردا)?\\s*"), "")
            .replace(Regex("ساعت\\s*[۰-۹0-9]{1,2}(?:[:：][۰-۹0-9]{1,2})?\\s*(صبح|ظهر|بعدازظهر|عصر|شب)?"), "")
            .replace(Regex("(با|همراه با)?\\s*(یادآور|آلارم)\\s*(هم)?\\s*(بذار|بگذار|تنظیم کن|بزن|داشته باشه)?"), "")
            .replace(Regex("(را|رو)?\\s*(در|تو|به)\\s*برنامه[\u200C]?(?:ام|م)?\\s*(قرار بده|اضافه کن|بذار|ثبت کن|بنویس)"), "")
            .replace(Regex("^(افزودن|اضافه کردن|ایجاد|ساخت|ثبت)\\s*(کار|فعالیت|وظیفه)?\\s*(جدید)?[:：]?\\s*"), "")
            .replace(Regex("(اضافه کن|ثبت کن|قرار بده|بساز)$"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun estimateDuration(title: String): Int {
        val t = title.lowercase()
        return when {
            t.contains("ورزش") || t.contains("دویدن") || t.contains("exercise") || t.contains("gym") -> 45
            t.contains("مطالعه") || t.contains("خواندن") || t.contains("درس") || t.contains("reading") -> 40
            t.contains("پروژه") || t.contains("کد") || t.contains("برنامه‌نویسی") -> 60
            else -> 30
        }
    }

    private fun inferDayOffset(normalized: String): Long = when {
        normalized.contains("پس‌فردا") || normalized.contains("پس فردا") -> 2L
        normalized.contains("فردا") || normalized.contains("فراد") || normalized.lowercase().contains("tomorrow") -> 1L
        else -> 0L
    }

    private fun inferTimeMinutes(normalized: String): Int? {
        val match = Regex("(?:ساعت|at)\\s*(\\d{1,2})(?:[:：](\\d{1,2}))?(?:\\s*(صبح|ظهر|عصر|بعدازظهر|شب|am|pm))?", RegexOption.IGNORE_CASE)
            .find(normalized) ?: return null
        var h = match.groupValues[1].toIntOrNull()?.coerceIn(0, 23) ?: return null
        val m = match.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: 0
        val period = match.groupValues[3].lowercase()
        if ((period in listOf("عصر", "بعدازظهر", "شب", "pm")) && h in 1..11) {
            h += 12
        } else if (period in listOf("صبح", "am") && h == 12) {
            h = 0
        }
        return h * 60 + m
    }

    private fun inferPriority(normalized: String): Int = when {
        normalized.contains("فوری") || normalized.contains("مهم") || normalized.lowercase().contains("high") -> 3
        normalized.contains("کم") || normalized.contains("سبک") || normalized.lowercase().contains("low") -> 1
        else -> 2
    }

    private fun parseTimeToMinutes(timeStr: String?): Int? {
        if (timeStr.isNullOrBlank()) return null
        val clean = PersianTextUtils.toEnglishDigits(timeStr).trim()
        val match = Regex("(\\d{1,2}):(\\d{1,2})").find(clean) ?: Regex("(\\d{1,2})").find(clean)
        return match?.let {
            val h = it.groupValues[1].toIntOrNull()?.coerceIn(0, 23) ?: return null
            val m = if (it.groupValues.size > 2) it.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: 0 else 0
            h * 60 + m
        }
    }
}

typealias TaskExecutionEngine = TaskManagementEngine
