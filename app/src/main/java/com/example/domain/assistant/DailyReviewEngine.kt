package com.example.domain.assistant

import com.example.data.local.entity.ActivityTaskEntity
import com.example.data.local.entity.DailyReviewEntity
import com.example.data.local.entity.IdempotencyRecordEntity
import com.example.data.repository.PlannerRepository
import com.example.domain.PriorityLevel
import com.example.utilities.JalaliCalendar
import com.example.utilities.PersianTextUtils
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

enum class ReviewEnergyLevel(val key: String, val persianLabel: String) {
    LOW("LOW", "کم"),
    MEDIUM("MEDIUM", "متوسط"),
    HIGH("HIGH", "بالا");

    companion object {
        fun fromInput(raw: String?): ReviewEnergyLevel? {
            val s = PersianTextUtils.toEnglishDigits(raw.orEmpty()).trim().lowercase()
            return when {
                s == "low" || s.contains("کم") || s.contains("خسته") || s.contains("پایین") -> LOW
                s == "high" || s.contains("زیاد") || s.contains("بالا") || s.contains("پرانرژی") -> HIGH
                s == "medium" || s.contains("متوسط") || s.contains("معمولی") -> MEDIUM
                else -> null
            }
        }
    }
}

enum class ReviewObstacle(val key: String, val persianLabel: String) {
    TIME("TIME", "کمبود زمان"),
    ENERGY("ENERGY", "کمبود انرژی / خستگی"),
    UNEXPECTED("UNEXPECTED", "پیشامد غیرمنتظره"),
    UNCLEAR("UNCLEAR", "ابهام در برنامه یا مسیر");

    companion object {
        fun fromInput(raw: String?): ReviewObstacle? {
            val s = PersianTextUtils.toEnglishDigits(raw.orEmpty()).trim().lowercase()
            return when {
                s == "time" || s.contains("وقت") || s.contains("زمان") -> TIME
                s == "energy" || s.contains("انرژی") || s.contains("خست") -> ENERGY
                s == "unexpected" || s.contains("غیرمنتظره") || s.contains("پیشامد") || s.contains("ناگهانی") -> UNEXPECTED
                s == "unclear" || s.contains("ابهام") || s.contains("گیج") || s.contains("نامشخص") -> UNCLEAR
                else -> null
            }
        }
    }
}

data class DailyActivityAudit(
    val completed: List<ActivityTaskEntity>,
    val missed: List<ActivityTaskEntity>,
    val unreported: List<ActivityTaskEntity>
)

class DailyReviewEngine(
    private val repository: PlannerRepository
) {

    suspend fun auditDayActivities(
        epochDay: Long,
        currentMinuteOfDay: Int = defaultCurrentMinuteOfDay()
    ): DailyActivityAudit {
        val today = JalaliCalendar.todayEpochDay()
        val tasks = repository.getActivitiesForDayOnce(epochDay)
        val completed = tasks.filter { it.isCompleted }
        val pending = tasks.filter { !it.isCompleted }

        val missed = mutableListOf<ActivityTaskEntity>()
        val unreported = mutableListOf<ActivityTaskEntity>()

        pending.forEach { t ->
            when {
                epochDay < today -> missed.add(t)
                epochDay == today && t.startTimeMinutes != null && (t.startTimeMinutes + t.durationMinutes) < currentMinuteOfDay ->
                    missed.add(t)
                else -> unreported.add(t)
            }
        }
        return DailyActivityAudit(completed, missed, unreported)
    }

    /**
     * Step 5: Morning Review Checkpoint.
     * Audits today's plan, surfaces priorities & conflicts, asks for available time/energy/obstacles
     * when not provided yet, adjusts the schedule, and persists morning review idempotently.
     */
    suspend fun runMorningCheckpoint(
        params: JSONObject?,
        userMessage: String,
        idempotencyKey: String? = null
    ): ToolExecutionResult {
        val today = JalaliCalendar.todayEpochDay()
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

        val todayTasks = repository.getActivitiesForDayOnce(today)
            .sortedWith(compareByDescending<ActivityTaskEntity> { it.priority }.thenBy { it.startTimeMinutes ?: Int.MAX_VALUE })
        val overdue = repository.getAllActivitiesOnce().filter { it.dateEpochDay < today && !it.isCompleted }

        val existingMorning = repository.getDailyReviewOnce(today, "MORNING")
        if (existingMorning != null && params == null && !userMessage.contains("تغییر") && !userMessage.contains("به‌روز")) {
            return ToolExecutionResult(
                executed = true,
                actionTag = "MORNING_REVIEW",
                summaryText = "مرور صبحگاهی امروز (${JalaliCalendar.epochDayToJalali(today).formatShort(true)}) قبلاً ثبت شده است:\n\n${existingMorning.summaryText}"
            )
        }

        val availableMinutes = extractAvailableMinutes(params, userMessage)
        val energy = ReviewEnergyLevel.fromInput(params?.optString("energyLevel") ?: userMessage)
        val obstacle = ReviewObstacle.fromInput(params?.optString("mainObstacle") ?: userMessage)

        val prioritiesText = if (todayTasks.isEmpty()) {
            "هنوز کاری برای امروز ثبت نشده است."
        } else {
            todayTasks.filter { !it.isCompleted }.take(3).joinToString("، ") {
                "«${it.title}» (${PriorityLevel.fromValue(it.priority).persianLabel})"
            }.ifBlank { "همه کارهای امروز انجام شده‌اند." }
        }

        val totalPlannedMinutes = todayTasks.filter { !it.isCompleted }.sumOf { it.durationMinutes }

        // Step 4 of Operation Safety: Ask missing info if user hasn't supplied available time or energy
        if (availableMinutes == null && energy == null) {
            return ToolExecutionResult(
                executed = false,
                actionTag = null,
                summaryText = buildString {
                    append("**چک‌پوینت صبحگاهی امروز** (${JalaliCalendar.formatEpochDayWithWeekday(today)})\n\n")
                    append("• **اولویت‌های امروز:** $prioritiesText\n")
                    append("• **حجم کل کارهای باز امروز:** ${PersianTextUtils.formatInt(todayTasks.count { !it.isCompleted })} کار (${PersianTextUtils.formatInt(totalPlannedMinutes)} دقیقه)\n")
                    if (overdue.isNotEmpty()) {
                        append("• **کارهای عقب‌افتاده:** ${PersianTextUtils.formatInt(overdue.size)} مورد\n")
                    }
                    append("\nبرای تنظیم دقیق برنامه امروز لطفاً بگو:\n")
                    append("۱. امروز حدوداً **چند ساعت وقت آزاد** داری؟\n")
                    append("۲. **سطح انرژی** فعلی‌ات چطور است (کم / متوسط / بالا)؟\n")
                    append("۳. آیا **مانع احتمالی** خاصی پیش‌بینی می‌کنی؟")
                }
            )
        }

        val effectiveEnergy = energy ?: ReviewEnergyLevel.MEDIUM
        val effectiveMinutes = availableMinutes ?: when (effectiveEnergy) {
            ReviewEnergyLevel.LOW -> 120
            ReviewEnergyLevel.MEDIUM -> 240
            ReviewEnergyLevel.HIGH -> 360
        }

        // Adjust schedule if overloaded vs availableMinutes / energy
        var shiftedCount = 0
        val pendingToday = todayTasks.filter { !it.isCompleted }
        if (totalPlannedMinutes > effectiveMinutes && pendingToday.size > 1) {
            var remaining = effectiveMinutes
            pendingToday.forEach { task ->
                if (remaining >= task.durationMinutes || task.priority == 3) {
                    remaining -= task.durationMinutes
                } else {
                    repository.updateActivity(task.copy(dateEpochDay = today + 1))
                    shiftedCount++
                }
            }
        }

        val finalAudit = auditDayActivities(today)
        val summary = buildString {
            append("**چک‌پوینت صبحگاهی ذخیره شد:**\n")
            append("• انرژی: **${effectiveEnergy.persianLabel}** | زمان آزاد: **${PersianTextUtils.formatInt(effectiveMinutes)} دقیقه**\n")
            if (obstacle != null) append("• مانع پیش‌بینی‌شده: **${obstacle.persianLabel}**\n")
            append("• اولویت‌های اصلی امروز: $prioritiesText\n")
            if (shiftedCount > 0) {
                append("• برای جلوگیری از فشار بیش‌ازحد، **${PersianTextUtils.formatInt(shiftedCount)} کار** کم‌اولویت به فردا منتقل شد.")
            } else {
                append("• چیدمان امروز متناسب با زمان آزاد و انرژی شما متعادل است.")
            }
        }

        val insertedId = repository.saveDailyReview(
            DailyReviewEntity(
                epochDay = today,
                reviewPhase = "MORNING",
                energyLevel = effectiveEnergy.key,
                mainObstacle = obstacle?.key,
                availableMinutes = effectiveMinutes,
                userNote = params?.optString("note", "")?.trim().orEmpty(),
                completedCount = finalAudit.completed.size,
                missedCount = finalAudit.missed.size,
                unreportedCount = finalAudit.unreported.size,
                summaryText = summary,
                idempotencyKey = idempotencyKey
            )
        )
        val verified = repository.getDailyReviewOnce(today, "MORNING")
            ?: return ToolExecutionResult(false, null, "خطا در تأیید ذخیره مرور صبحگاهی در پایگاه‌داده.")

        if (!idempotencyKey.isNullOrBlank()) {
            repository.saveIdempotencyRecord(
                IdempotencyRecordEntity(
                    idempotencyKey = idempotencyKey,
                    operationType = "MORNING_REVIEW",
                    resultTag = "MORNING_REVIEW",
                    resultMessage = verified.summaryText,
                    createdEntityId = insertedId
                )
            )
        }

        return ToolExecutionResult(
            executed = true,
            actionTag = "MORNING_REVIEW",
            summaryText = verified.summaryText,
            createdEntityId = verified.id
        )
    }

    /**
     * Step 6: Evening Review.
     * Collects Energy Level (LOW/MEDIUM/HIGH), Main Obstacle (TIME/ENERGY/UNEXPECTED/UNCLEAR),
     * optional note, real Completed/Missed/Unreported counts, saves once per day, and offers next-day plan.
     */
    suspend fun submitEveningReview(
        energyLevel: ReviewEnergyLevel?,
        mainObstacle: ReviewObstacle?,
        note: String = "",
        epochDay: Long = JalaliCalendar.todayEpochDay(),
        idempotencyKey: String? = null
    ): ToolExecutionResult {
        if (!idempotencyKey.isNullOrBlank()) {
            repository.getIdempotencyRecord(idempotencyKey)?.let { rec ->
                return ToolExecutionResult(
                    executed = true,
                    actionTag = rec.resultTag,
                    summaryText = rec.resultMessage,
                    createdEntityId = rec.createdEntityId
                )
            }
        }

        val existing = repository.getDailyReviewOnce(epochDay, "EVENING")
        if (existing != null && energyLevel == null && mainObstacle == null) {
            return ToolExecutionResult(
                executed = true,
                actionTag = "EVENING_REVIEW",
                summaryText = "مرور شبانه این روز قبلاً ثبت شده است:\n\n${existing.summaryText}"
            )
        }

        val audit = auditDayActivities(epochDay)

        if (energyLevel == null || mainObstacle == null) {
            return ToolExecutionResult(
                executed = false,
                actionTag = null,
                summaryText = buildString {
                    append("**مرور پایان روز** (${JalaliCalendar.formatEpochDayWithWeekday(epochDay)})\n\n")
                    append("بر اساس داده‌های واقعی امروز:\n")
                    append("• **انجام‌شده:** ${PersianTextUtils.formatInt(audit.completed.size)} مورد\n")
                    append("• **انجام‌نشده / جاافتاده:** ${PersianTextUtils.formatInt(audit.missed.size)} مورد\n")
                    append("• **در انتظار گزارش:** ${PersianTextUtils.formatInt(audit.unreported.size)} مورد\n\n")
                    append("برای ثبت مرور شبانه فقط بگو:\n")
                    append("۱. **سطح انرژی** امروزت چطور بود؟ (کم / متوسط / بالا)\n")
                    append("۲. **مهم‌ترین مانع** امروز چه بود؟ (کمبود زمان / خستگی و انرژی / پیشامد غیرمنتظره / ابهام در برنامه)\n")
                    append("۳. اگر یادداشت کوتاهی داری اضافه کن.")
                }
            )
        }

        val nextDay = epochDay + 1
        val carryOver = (audit.missed + audit.unreported).sortedByDescending { it.priority }
        val nextDayTasks = repository.getActivitiesForDayOnce(nextDay).filter { !it.isCompleted }

        val maxTomorrowTasks = when {
            energyLevel == ReviewEnergyLevel.LOW || mainObstacle == ReviewObstacle.ENERGY -> 3
            mainObstacle == ReviewObstacle.TIME -> 4
            else -> 5
        }

        val proposedSlots = buildTomorrowProposals(
            nextDay = nextDay,
            carryOver = carryOver,
            existingTomorrow = nextDayTasks,
            maxItems = maxTomorrowTasks
        )

        val summary = buildString {
            append("**خلاصه واقعی مرور شبانه** (${JalaliCalendar.epochDayToJalali(epochDay).formatShort(true)})\n\n")
            append("• **انجام‌شده:** ${PersianTextUtils.formatInt(audit.completed.size)} فعالیت")
            if (audit.completed.isNotEmpty()) append(" (${audit.completed.take(3).joinToString("، ") { it.title }})")
            append("\n")
            append("• **جاافتاده:** ${PersianTextUtils.formatInt(audit.missed.size)} فعالیت")
            if (audit.missed.isNotEmpty()) append(" (${audit.missed.take(3).joinToString("، ") { it.title }})")
            append("\n")
            append("• **گزارش‌نشده:** ${PersianTextUtils.formatInt(audit.unreported.size)} فعالیت\n")
            append("• **انرژی ثبت‌شده:** ${energyLevel.persianLabel} | **مانع اصلی:** ${mainObstacle.persianLabel}\n")
            if (note.isNotBlank()) append("• **یادداشت شما:** «$note»\n")

            if (proposedSlots.isNotEmpty()) {
                append("\n**پیشنهاد برنامه فردا** (تنظیم‌شده بر اساس مانع ${mainObstacle.persianLabel}):\n")
                proposedSlots.forEach { slot ->
                    append("  - ساعت ${PersianTextUtils.formatTimeFromMinutes(slot.startTimeMinutes)}: ${slot.title} (${PersianTextUtils.formatInt(slot.durationMinutes)} دقیقه)\n")
                }
                append("\nآیا تأیید می‌کنی این برنامه اصلاح‌شده برای فردا ثبت شود؟")
            }
        }

        val existingId = existing?.id ?: 0L
        val savedId = repository.saveDailyReview(
            DailyReviewEntity(
                id = existingId,
                epochDay = epochDay,
                reviewPhase = "EVENING",
                energyLevel = energyLevel.key,
                mainObstacle = mainObstacle.key,
                userNote = note.trim(),
                completedCount = audit.completed.size,
                missedCount = audit.missed.size,
                unreportedCount = audit.unreported.size,
                summaryText = summary,
                idempotencyKey = idempotencyKey
            )
        )
        val verified = repository.getDailyReviewOnce(epochDay, "EVENING")
            ?: return ToolExecutionResult(false, null, "خطا در تأیید ذخیره مرور شبانه.")

        if (!idempotencyKey.isNullOrBlank()) {
            repository.saveIdempotencyRecord(
                IdempotencyRecordEntity(
                    idempotencyKey = idempotencyKey,
                    operationType = "EVENING_REVIEW",
                    resultTag = "EVENING_REVIEW",
                    resultMessage = verified.summaryText,
                    createdEntityId = savedId
                )
            )
        }

        val planPayload = if (proposedSlots.isNotEmpty()) {
            JSONObject().apply {
                put("slots", JSONArray().apply {
                    proposedSlots.forEach { s ->
                        put(JSONObject().apply {
                            s.existingTaskId?.let { put("existingTaskId", it) }
                            put("title", s.title)
                            put("epochDay", s.epochDay)
                            put("startTimeMinutes", s.startTimeMinutes)
                            put("durationMinutes", s.durationMinutes)
                            put("priority", s.priority)
                        })
                    }
                })
            }.toString()
        } else null

        return ToolExecutionResult(
            executed = true,
            actionTag = "EVENING_REVIEW",
            summaryText = verified.summaryText,
            pendingConfirmationType = if (planPayload != null) "APPLY_STRUCTURED_PLAN" else null,
            pendingConfirmationPayload = planPayload,
            createdEntityId = verified.id
        )
    }

    private fun buildTomorrowProposals(
        nextDay: Long,
        carryOver: List<ActivityTaskEntity>,
        existingTomorrow: List<ActivityTaskEntity>,
        maxItems: Int
    ): List<PlannedTaskSlot> {
        val slots = mutableListOf<PlannedTaskSlot>()
        val occupied = existingTomorrow.mapNotNull { t ->
            t.startTimeMinutes?.let { it to (it + t.durationMinutes) }
        }.toMutableList()

        carryOver.take(maxItems).forEach { task ->
            val dur = task.durationMinutes.coerceIn(15, 45)
            val start = findSlot(occupied, dur)
            occupied.add(start to (start + dur))
            slots.add(
                PlannedTaskSlot(
                    existingTaskId = task.id,
                    title = task.title,
                    epochDay = nextDay,
                    startTimeMinutes = start,
                    durationMinutes = dur,
                    priority = task.priority,
                    goalId = task.goalId
                )
            )
        }
        return slots
    }

    private fun findSlot(occupied: List<Pair<Int, Int>>, durationMinutes: Int): Int {
        var cur = 9 * 60
        while (cur + durationMinutes <= 21 * 60) {
            val end = cur + durationMinutes
            if (occupied.none { (s, e) -> cur < e && end > s }) return cur
            cur += 30
        }
        return 10 * 60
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

    private fun defaultCurrentMinuteOfDay(): Int {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }
}
