package com.example.domain.assistant

import com.example.data.local.entity.HabitEntity
import com.example.data.local.entity.IdempotencyRecordEntity
import com.example.data.local.entity.ReminderEntity
import com.example.data.repository.PlannerRepository
import com.example.domain.assistant.action.PersianNumberAndDateParser
import com.example.notifications.AlarmPermissionStatus
import com.example.notifications.ReminderScheduler
import com.example.notifications.Tak1AlarmCoordinator
import com.example.utilities.JalaliCalendar
import com.example.utilities.PersianTextUtils
import org.json.JSONObject

class HabitEngine(
    private val repository: PlannerRepository,
    private val reminderScheduler: ReminderScheduler? = null,
    private val alarmCoordinator: Tak1AlarmCoordinator? = null
) {

    suspend fun createHabit(
        params: JSONObject?,
        userMessage: String,
        idempotencyKey: String? = null
    ): ToolExecutionResult {
        if (!idempotencyKey.isNullOrBlank()) {
            repository.getIdempotencyRecord(idempotencyKey)?.let { existing ->
                return ToolExecutionResult(true, existing.resultTag, existing.resultMessage, createdEntityId = existing.createdEntityId)
            }
        }

        val today = JalaliCalendar.todayEpochDay()
        val normalized = PersianTextUtils.toEnglishDigits(userMessage)
        val rawTitle = params?.optString("title", "")?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: extractHabitTitleFallback(userMessage)

        if (rawTitle.isBlank() || rawTitle.length < 2) {
            return ToolExecutionResult(
                executed = false,
                actionTag = null,
                summaryText = "برای ساخت عادت جدید، بگو:\n\n۱. **نام عادت** چیست؟\n۲. تکرار آن **روزانه**، **هفتگی** یا چند روز در هفته باشد؟"
            )
        }

        val customDaysMatch = Regex("(\\d)\\s*(?:روز در هفته|بار در هفته|days per week)", RegexOption.IGNORE_CASE).find(normalized)
        val parsedDaysPerWeek = params?.takeIf { it.has("targetDaysPerWeek") && !it.isNull("targetDaysPerWeek") }
            ?.optInt("targetDaysPerWeek", -1)?.takeIf { it in 1..7 }
            ?: customDaysMatch?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(1, 7)

        val freqParam = params?.optString("frequency", "")?.uppercase().orEmpty()
        val freq = when {
            freqParam == "CUSTOM" || parsedDaysPerWeek != null && parsedDaysPerWeek in 1..6 -> "CUSTOM"
            freqParam == "WEEKLY" || normalized.contains("هفتگی") || normalized.lowercase().contains("weekly") -> "WEEKLY"
            else -> "DAILY"
        }
        val targetDays = when (freq) {
            "CUSTOM" -> parsedDaysPerWeek ?: 4
            "WEEKLY" -> parsedDaysPerWeek ?: 3
            else -> 7
        }

        val parsedTimeExpr = PersianNumberAndDateParser.parseTimeExpression(normalized)
        if (parsedTimeExpr?.isInvalidOver24 == true) {
            return ToolExecutionResult(
                executed = false,
                actionTag = null,
                summaryText = "ساعت واردشده در قالب ۲۴ ساعته نامعتبر است (بازه مجاز ۰۰:۰۰ تا ۲۳:۵۹)."
            )
        }
        val parsedTime = if (parsedTimeExpr?.hour != null) (parsedTimeExpr.hour to (parsedTimeExpr.minute ?: 0)) else extractOptionalTime(normalized)
        val wantsReminder = params?.optBoolean("reminder", false) == true ||
            parsedTime != null ||
            normalized.contains("یادآور") || normalized.contains("آلارم") || normalized.contains("زنگ")
        val remHour = parsedTime?.first ?: 8
        val remMin = parsedTime?.second ?: 30
        val remSec = parsedTimeExpr?.second ?: 0

        val id = repository.saveHabit(
            HabitEntity(
                title = rawTitle,
                frequencyType = freq,
                targetDaysPerWeek = targetDays,
                startEpochDay = today,
                status = "ACTIVE",
                reminderEnabled = wantsReminder,
                reminderHour = remHour,
                reminderMinute = remMin,
                reminderSecond = remSec
            )
        )
        val verified = repository.getHabitById(id)
            ?: return ToolExecutionResult(false, null, "ذخیره عادت در پایگاه‌داده تأیید نشد.")

        var exactScheduled = false
        var permStatus: AlarmPermissionStatus? = alarmCoordinator?.inspectPermissions() ?: reminderScheduler?.inspectPermissions()
        if (wantsReminder) {
            if (alarmCoordinator != null) {
                val outcome = alarmCoordinator.scheduleHabitReminder(verified)
                exactScheduled = outcome?.usedExactAlarm ?: false
                permStatus = outcome?.permissionStatus ?: permStatus
            } else {
                val dispatch = reminderScheduler?.scheduleDailyReminderWithStatus(
                    uniqueTag = "habit_${verified.id}",
                    notificationId = (20_000 + verified.id).toInt(),
                    title = verified.title,
                    message = "زمان انجام عادت «${verified.title}» است!",
                    hour = remHour,
                    minute = remMin,
                    second = remSec
                )
                exactScheduled = dispatch?.usedExactAlarm ?: false
                repository.replaceReminderForTarget(
                    ReminderEntity(
                        targetType = "HABIT",
                        targetId = verified.id,
                        title = verified.title,
                        message = "زمان انجام عادت «${verified.title}» است!",
                        hour = remHour,
                        minute = remMin,
                        second = remSec,
                        epochDay = today,
                        isRepeatingDaily = true,
                        isEnabled = true,
                        workRequestUuid = dispatch?.workToken
                    )
                )
            }
        }

        val freqLabel = when (freq) {
            "CUSTOM" -> "سفارشی (${PersianTextUtils.formatInt(targetDays)} روز در هفته)"
            "WEEKLY" -> "هفتگی (${PersianTextUtils.formatInt(targetDays)} روز در هفته)"
            else -> "روزانه"
        }
        val reminderDesc = if (wantsReminder) " • یادآور روزانه ساعت ${PersianTextUtils.formatSmartExactTime(remHour, remMin, remSec, true)}" else ""
        val missingCritical = if (wantsReminder) {
            buildList {
                if (permStatus != null && !permStatus.notificationsAllowed) add("مجوز نمایش اعلان (POST_NOTIFICATIONS)")
                if ((permStatus != null && !permStatus.exactAlarmAllowed) || !exactScheduled) add("مجوز آلارم دقیق (SCHEDULE_EXACT_ALARM)")
            }
        } else emptyList()
        val permNotice = if (missingCritical.isNotEmpty()) {
            "\n\nتوجه: زمان‌بندی زنگ دقیق در AlarmManager به‌دلیل نبود ${missingCritical.joinToString(" و ")} انجام نشد؛ عادت در Room ذخیره شد و پس از فعال‌سازی مجوزها عمل خواهد کرد."
        } else ""
        val summary = "عادت $freqLabel **«${verified.title}»** در پایگاه‌داده ثبت و تأیید شد$reminderDesc (شناسه ${PersianTextUtils.formatInt(verified.id.toInt())}).$permNotice"

        reminderScheduler?.sendRegistrationNotification(
            itemType = "عادت",
            title = verified.title,
            details = "$freqLabel$reminderDesc"
        )

        if (!idempotencyKey.isNullOrBlank()) {
            repository.saveIdempotencyRecord(
                IdempotencyRecordEntity(
                    idempotencyKey = idempotencyKey,
                    operationType = "CREATE_HABIT",
                    resultTag = "HABIT_CREATED",
                    resultMessage = summary,
                    createdEntityId = verified.id
                )
            )
        }
        return ToolExecutionResult(
            executed = true,
            actionTag = "HABIT_CREATED",
            summaryText = summary,
            createdEntityId = verified.id
        )
    }

    private fun extractOptionalTime(normalized: String): Pair<Int, Int>? {
        val m = Regex("(?:ساعت|at)\\s*(\\d{1,2})(?:[:.](\\d{1,2}))?(?:\\s*(صبح|عصر|شب|pm))?").find(normalized)
            ?: return null
        var h = m.groupValues[1].toIntOrNull()?.coerceIn(0, 23) ?: return null
        val min = m.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: 0
        val p = m.groupValues[3]
        if ((p == "عصر" || p == "شب" || p == "pm") && h in 1..11) h += 12
        return h to min
    }

    suspend fun checkInHabit(params: JSONObject?, userMessage: String): ToolExecutionResult {
        val today = JalaliCalendar.todayEpochDay()
        val habits = repository.getHabitsOnce().filter { it.status != "ARCHIVED" }
        val targetTitle = params?.optString("title", "")?.trim().orEmpty()
        val habitId = params?.optLong("habitId", 0L) ?: 0L

        val habit = when {
            habitId > 0L -> habits.firstOrNull { it.id == habitId }
            targetTitle.isNotBlank() -> habits.firstOrNull {
                it.title.contains(targetTitle, ignoreCase = true) || targetTitle.contains(it.title, ignoreCase = true)
            }
            else -> habits.firstOrNull { userMessage.contains(it.title, ignoreCase = true) }
        } ?: return ToolExecutionResult(
            executed = false,
            actionTag = null,
            summaryText = "عادتی با این نام پیدا نشد تا ثبت انجام برایش بزنم."
        )

        val logsToday = repository.getHabitLogsForHabitOnce(habit.id).any { it.epochDay == today && it.completed }
        if (logsToday) {
            return ToolExecutionResult(
                executed = true,
                actionTag = "HABIT_CHECKED",
                summaryText = "عادت **«${habit.title}»** امروز قبلاً ثبت شده است (زنجیره فعلی: ${PersianTextUtils.formatInt(habit.currentStreak)} روز)."
            )
        }

        val completedNow = repository.toggleHabitCompletion(habit.id, today)
        val updated = repository.getHabitById(habit.id) ?: habit
        if (!completedNow) {
            return ToolExecutionResult(false, null, "ثبت انجام عادت در پایگاه‌داده تأیید نشد.")
        }
        return ToolExecutionResult(
            executed = true,
            actionTag = "HABIT_CHECKED",
            summaryText = "انجام امروز عادت **«${updated.title}»** ثبت و تأیید شد. زنجیره فعلی: **${PersianTextUtils.formatInt(updated.currentStreak)} روز** متوالی (بهترین رکورد: ${PersianTextUtils.formatInt(updated.bestStreak)} روز).",
            createdEntityId = updated.id
        )
    }

    suspend fun requestDeleteHabit(params: JSONObject?, userMessage: String): ToolExecutionResult {
        val habits = repository.getHabitsOnce()
        val title = params?.optString("title", "")?.trim().orEmpty()
        val target = habits.firstOrNull {
            (title.isNotBlank() && it.title.contains(title, ignoreCase = true)) ||
                userMessage.contains(it.title, ignoreCase = true)
        } ?: return ToolExecutionResult(
            executed = false,
            actionTag = null,
            summaryText = "عادتی با این نام برای حذف پیدا نشد."
        )

        val payload = JSONObject().apply {
            put("habitId", target.id)
            put("title", target.title)
        }.toString()

        return ToolExecutionResult(
            executed = false,
            actionTag = null,
            summaryText = "آیا مطمئنی می‌خواهی عادت **«${target.title}»** و سابقه زنجیره‌اش حذف شود؟",
            pendingConfirmationType = "DELETE_HABIT",
            pendingConfirmationPayload = payload
        )
    }

    suspend fun confirmDeleteHabit(payloadJson: String?): ToolExecutionResult {
        val json = payloadJson?.let { runCatching { JSONObject(it) }.getOrNull() }
        val habitId = json?.optLong("habitId", 0L) ?: 0L
        val habit = repository.getHabitById(habitId)
            ?: return ToolExecutionResult(
                executed = false,
                actionTag = null,
                summaryText = "این عادت دیگر وجود ندارد."
            )
        if (alarmCoordinator != null) {
            alarmCoordinator.cancelForTarget(Tak1AlarmCoordinator.TARGET_HABIT, habitId)
        } else {
            reminderScheduler?.cancelReminder("habit_$habitId")
            repository.removeReminderForTarget("HABIT", habitId)
        }
        repository.deleteHabit(habitId)
        if (repository.getHabitById(habitId) != null) {
            return ToolExecutionResult(false, null, "حذف عادت در پایگاه‌داده تأیید نشد.")
        }
        return ToolExecutionResult(
            executed = true,
            actionTag = "HABIT_DELETED",
            summaryText = "عادت **«${habit.title}»** با تأیید شما حذف شد."
        )
    }

    suspend fun analyzeHabitsReport(): ToolExecutionResult {
        val today = JalaliCalendar.todayEpochDay()
        val habits = repository.getHabitsOnce().filter { it.status == "ACTIVE" }
        if (habits.isEmpty()) {
            return ToolExecutionResult(
                executed = true,
                actionTag = "HABIT_REPORT",
                summaryText = "هنوز هیچ عادت فعالی ثبت نشده است. اگر بخواهی می‌توانم همین الان برایت یک عادت ساده و قابل تداوم بسازم."
            )
        }

        val logs7 = repository.getHabitLogsSinceOnce(today - 6)
        val sb = StringBuilder("**تحلیل واقعی عادت‌های فعال (${PersianTextUtils.formatInt(habits.size)} مورد):**\n\n")
        val struggling = mutableListOf<String>()

        habits.forEach { h ->
            val done7 = logs7.count { it.habitId == h.id && it.completed }
            val target7 = h.targetDaysPerWeek.coerceIn(1, 7)
            val missed7 = (target7 - done7).coerceAtLeast(0)
            val rate = ((done7 * 100) / target7).coerceAtMost(100)
            sb.append("• **${h.title}**: زنجیره ${PersianTextUtils.formatInt(h.currentStreak)} روز | بهترین ${PersianTextUtils.formatInt(h.bestStreak)} روز | موفقیت هفته: **${PersianTextUtils.formatInt(rate)}٪** (${PersianTextUtils.formatInt(missed7)} روز جاافتاده از هدف)\n")
            if (rate < 50 || (h.currentStreak == 0 && (today - h.startEpochDay) >= 2)) {
                struggling.add(h.title)
            }
        }

        if (struggling.isNotEmpty()) {
            sb.append("\n**عادت‌های نیازمند توجه:** ${struggling.joinToString("، ")}\n")
            sb.append("پیشنهاد شخصی‌سازی‌شده استمرار: این عادت‌ها را به یک زمان ثابت بعد از روتین روزانه وصل کن و نسخه حداقلی ۵ دقیقه‌ای بساز تا زنجیره دوباره شکل بگیرد.")
        } else {
            sb.append("\nروند استمرار عادت‌هایت بسیار خوب است؛ همین ریتم را حفظ کن!")
        }

        return ToolExecutionResult(
            executed = true,
            actionTag = "HABIT_REPORT",
            summaryText = sb.toString().trim()
        )
    }

    private fun extractHabitTitleFallback(original: String): String {
        val normalizedDigits = PersianTextUtils.toEnglishDigits(original)
        return normalizedDigits
            .replace(Regex("^(ساخت|ایجاد|افزودن|ثبت)\\s*عادت\\s*(جدید)?[:：]?\\s*"), "")
            .replace(Regex("^عادت\\s*(جدید)?[:：]?\\s*"), "")
            .replace(Regex("(?:ساعت|at)\\s*\\d{1,2}(?:[:.]\\d{1,2})?(?:\\s*(?:صبح|عصر|شب|pm|am))?"), " ")
            .replace(Regex("(?<![\\p{L}\\p{N}])(کمکم کن|یه|یک|برام|بسازم|بساز|ثبت کن|اضافه کن|هر روز|هرروز|روزانه|هفتگی|جدید|رو|را)(?![\\p{L}\\p{N}])"), " ")
            .replace(Regex("\\d\\s*(?:روز در هفته|بار در هفته)"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}

typealias HabitAnalysisEngine = HabitEngine
