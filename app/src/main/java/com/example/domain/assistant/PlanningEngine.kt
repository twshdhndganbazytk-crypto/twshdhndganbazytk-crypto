package com.example.domain.assistant

import com.example.data.local.entity.ActivityTaskEntity
import com.example.data.local.entity.GoalEntity
import com.example.data.local.entity.IdempotencyRecordEntity
import com.example.data.local.entity.UserMemoryEntity
import com.example.data.repository.PlannerRepository
import com.example.domain.PriorityLevel
import com.example.utilities.JalaliCalendar
import com.example.utilities.PersianTextUtils
import org.json.JSONArray
import org.json.JSONObject

class PlanningEngine(
    private val repository: PlannerRepository
) {

    fun detectSchedulingConflicts(tasks: List<ActivityTaskEntity>): List<Pair<ActivityTaskEntity, ActivityTaskEntity>> {
        val timed = tasks.filter { !it.isCompleted && it.startTimeMinutes != null }
            .sortedBy { it.startTimeMinutes }
        val conflicts = mutableListOf<Pair<ActivityTaskEntity, ActivityTaskEntity>>()
        for (i in 0 until timed.size - 1) {
            val a = timed[i]
            val aStart = a.startTimeMinutes ?: continue
            val aEnd = aStart + a.durationMinutes.coerceAtLeast(15)
            for (j in i + 1 until timed.size) {
                val b = timed[j]
                val bStart = b.startTimeMinutes ?: continue
                if (bStart < aEnd) {
                    conflicts.add(a to b)
                }
            }
        }
        return conflicts
    }

    suspend fun buildDailyPlan(
        memories: List<UserMemoryEntity>,
        isLightPlan: Boolean = false,
        availableMinutesParam: Int? = null,
        targetDayOffset: Long = 0L
    ): ToolExecutionResult {
        val today = JalaliCalendar.todayEpochDay()
        val targetDay = today + targetDayOffset
        val tasks = repository.getActivitiesForDayOnce(targetDay).filter { !it.isCompleted }
        val goals = repository.getGoalsOnce().filter { it.status == "ACTIVE" }
        val urgentGoalIds = goals.filter { g ->
            val end = g.endEpochDay ?: return@filter false
            (end - today) <= 7L
        }.map { it.id }.toHashSet()

        val sortedTasks = tasks.sortedWith(
            compareByDescending<ActivityTaskEntity> { if (it.goalId in urgentGoalIds) 1 else 0 }
                .thenByDescending { it.priority }
                .thenBy { it.startTimeMinutes ?: Int.MAX_VALUE }
        )

        val overdue = repository.getAllActivitiesOnce().filter { it.dateEpochDay < today && !it.isCompleted }
        val habits = repository.getHabitsOnce().filter { it.status == "ACTIVE" }
        val routines = repository.getRoutinesOnce().filter { it.isActive }
        val conflicts = detectSchedulingConflicts(tasks)

        val maxCapMinutes = availableMinutesParam ?: if (isLightPlan) 150 else 300
        val occupiedSlots = tasks.mapNotNull { t ->
            t.startTimeMinutes?.let { it to (it + t.durationMinutes.coerceAtLeast(15)) }
        } + routines.map { r ->
            val start = r.executionHour * 60 + r.executionMinute
            start to (start + 30)
        }

        val constraintText = memories.filter { it.consentGranted && (it.level == "CONSTRAINT" || it.level == "PREFERENCE") }
            .joinToString(" | ") { it.content }

        val proposedSlots = mutableListOf<PlannedTaskSlot>()
        val dynamicSlots = occupiedSlots.toMutableList()
        var allocatedMinutes = 0

        if (sortedTasks.isNotEmpty()) {
            sortedTasks.forEach { t ->
                val estDuration = t.durationMinutes.coerceIn(15, 120)
                if (allocatedMinutes + estDuration <= maxCapMinutes || t.priority == 3) {
                    val slot = t.startTimeMinutes ?: findNextFreeSlot(dynamicSlots, estDuration, memories).also { s ->
                        dynamicSlots.add(s to (s + estDuration))
                    }
                    allocatedMinutes += estDuration
                    proposedSlots.add(
                        PlannedTaskSlot(
                            existingTaskId = t.id,
                            title = t.title,
                            epochDay = targetDay,
                            startTimeMinutes = slot,
                            durationMinutes = estDuration,
                            priority = t.priority,
                            goalId = t.goalId
                        )
                    )
                }
            }
        } else {
            // Propose concrete structured tasks derived from overdue / active goals or realistic focus blocks
            val seedItems = overdue.take(2).map { Triple(it.id as Long?, it.title, it.priority) } +
                goals.take(2).map { Triple(null as Long?, "گام عملی برای هدف «${it.title}»", it.priority) }
            val fallbackItems = if (seedItems.isNotEmpty()) {
                seedItems
            } else if (isLightPlan) {
                listOf(
                    Triple(null, "تمرکز عمیق روی مهم‌ترین کار روز", 3),
                    Triple(null, "جمع‌بندی و آماده‌سازی برنامه فردا", 2)
                )
            } else emptyList()

            fallbackItems.forEach { (id, title, prio) ->
                val dur = if (isLightPlan) 25 else 35
                if (allocatedMinutes + dur <= maxCapMinutes) {
                    val slot = findNextFreeSlot(dynamicSlots, dur, memories)
                    dynamicSlots.add(slot to (slot + dur))
                    allocatedMinutes += dur
                    proposedSlots.add(
                        PlannedTaskSlot(
                            existingTaskId = id,
                            title = title,
                            epochDay = targetDay,
                            startTimeMinutes = slot,
                            durationMinutes = dur,
                            priority = prio
                        )
                    )
                }
            }
        }

        if (proposedSlots.isEmpty() && habits.isEmpty() && routines.isEmpty() && overdue.isEmpty()) {
            return ToolExecutionResult(
                executed = true,
                actionTag = "SCHEDULE",
                summaryText = "برای این روز هنوز کاری ثبت نشده است. بگو چه کارهایی داری و حدوداً چند ساعت وقت آزاد داری تا یک برنامه ساختاریافته و واقعی برایت بسازم."
            )
        }

        val totalTaskMinutes = sortedTasks.sumOf { it.durationMinutes }
        val isOverloaded = sortedTasks.size > 6 || totalTaskMinutes > maxCapMinutes

        val sb = StringBuilder("**پیشنهاد برنامه ساختاریافته** (${JalaliCalendar.formatEpochDayWithWeekday(targetDay)}):\n\n")
        if (constraintText.isNotBlank()) {
            sb.append("• **ترجیحات و محدودیت‌های لحاظ‌شده:** $constraintText\n\n")
        }

        if (conflicts.isNotEmpty()) {
            sb.append("⚠️ **هشدار تداخل زمانی شناسایی شد:**\n")
            conflicts.forEach { (a, b) ->
                sb.append("  - «${a.title}» و «${b.title}» در ساعت ${PersianTextUtils.formatTimeFromMinutes(b.startTimeMinutes ?: 0)} هم‌پوشانی دارند.\n")
            }
            sb.append("\n")
        }

        if (routines.isNotEmpty()) {
            sb.append("• **روتین‌های ثابت:**\n")
            routines.forEach {
                sb.append("  - ساعت ${PersianTextUtils.formatTime(it.executionHour, it.executionMinute)}: ${it.title}\n")
            }
        }

        if (proposedSlots.isNotEmpty()) {
            sb.append("• **چیدمان وظایف ساختاریافته (ظرفیت ${PersianTextUtils.formatInt(maxCapMinutes)} دقیقه):**\n")
            proposedSlots.forEach { slot ->
                val prio = PriorityLevel.fromValue(slot.priority).persianLabel
                sb.append("  - ساعت ${PersianTextUtils.formatTimeFromMinutes(slot.startTimeMinutes)} (${PersianTextUtils.formatInt(slot.durationMinutes)} دقیقه): ${slot.title} — اولویت $prio\n")
            }
        }

        if (isOverloaded) {
            sb.append("\n⚠️ **هشدار اضافه‌بار:** مجموع کارهای ثبت‌شده (${PersianTextUtils.formatInt(totalTaskMinutes)} دقیقه) از ظرفیت واقعی (${PersianTextUtils.formatInt(maxCapMinutes)} دقیقه) بیشتر است. کارهای اولویت پایین‌تر از این فهرست کنار گذاشته شدند.")
        }

        if (overdue.isNotEmpty()) {
            sb.append("\n⏰ **کارهای عقب‌افتاده (${PersianTextUtils.formatInt(overdue.size)} مورد):** ${overdue.take(3).joinToString("، ") { it.title }}")
        }

        if (habits.isNotEmpty()) {
            sb.append("\n• **عادت‌های روز:** ${habits.joinToString("، ") { it.title }}")
        }

        val payloadJson = serializeSlotsPayload(proposedSlots)
        sb.append("\n\nآیا تأیید می‌کنی این برنامه ساختاریافته مستقیماً در تقویم ذخیره شود؟")

        return ToolExecutionResult(
            executed = true,
            actionTag = "SCHEDULE",
            summaryText = sb.toString().trim(),
            pendingConfirmationType = if (proposedSlots.isNotEmpty()) "APPLY_STRUCTURED_PLAN" else null,
            pendingConfirmationPayload = payloadJson
        )
    }

    suspend fun buildWeeklyPlan(memories: List<UserMemoryEntity>): ToolExecutionResult {
        val today = JalaliCalendar.todayEpochDay()
        val allPending = repository.getAllActivitiesOnce().filter { !it.isCompleted }
        val activeGoals = repository.getGoalsOnce().filter { it.status == "ACTIVE" }
        val overdue = allPending.filter { it.dateEpochDay < today }

        val structuredSlots = mutableListOf<PlannedTaskSlot>()
        val sb = StringBuilder("**برنامه هفتگی واقع‌بینانه** (شروع از ${JalaliCalendar.formatEpochDayWithWeekday(today)}):\n\n")

        for (offset in 0..6) {
            val day = today + offset
            val dayLabel = JalaliCalendar.formatEpochDayWithWeekday(day)
            val dayTasks = allPending.filter { it.dateEpochDay == day }
                .sortedByDescending { it.priority }
            if (dayTasks.isNotEmpty()) {
                val summary = dayTasks.joinToString("، ") { t ->
                    val time = t.startTimeMinutes?.let { " (${PersianTextUtils.formatTimeFromMinutes(it)})" } ?: ""
                    "${t.title}$time"
                }
                sb.append("• **$dayLabel:** $summary\n")
            } else {
                val focusGoal = activeGoals.getOrNull(offset % activeGoals.size.coerceAtLeast(1))
                val overduePick = overdue.getOrNull(offset)
                if (overduePick != null) {
                    structuredSlots.add(
                        PlannedTaskSlot(
                            existingTaskId = overduePick.id,
                            title = overduePick.title,
                            epochDay = day,
                            startTimeMinutes = 10 * 60,
                            durationMinutes = overduePick.durationMinutes.coerceAtMost(45),
                            priority = overduePick.priority,
                            goalId = overduePick.goalId
                        )
                    )
                    sb.append("• **$dayLabel:** انتقال کار عقب‌افتاده «${overduePick.title}» به ساعت ۱۰:۰۰\n")
                } else if (focusGoal != null) {
                    val slotTitle = "گام هدف «${focusGoal.title}»"
                    structuredSlots.add(
                        PlannedTaskSlot(
                            existingTaskId = null,
                            title = slotTitle,
                            epochDay = day,
                            startTimeMinutes = 16 * 60,
                            durationMinutes = 30,
                            priority = focusGoal.priority,
                            goalId = focusGoal.id
                        )
                    )
                    sb.append("• **$dayLabel:** $slotTitle (ساعت ۱۶:۰۰ — ۳۰ دقیقه)\n")
                } else {
                    sb.append("• **$dayLabel:** زمان آزاد برای استراحت یا جبران کارها\n")
                }
            }
        }

        val constraintNote = memories.firstOrNull { it.consentGranted && it.level == "CONSTRAINT" }?.content
        if (!constraintNote.isNullOrBlank()) {
            sb.append("\nترجیح ثبت‌شده: $constraintNote")
        }

        val payloadJson = if (structuredSlots.isNotEmpty()) serializeSlotsPayload(structuredSlots) else null
        if (payloadJson != null) {
            sb.append("\n\nآیا مایل هستی این وظایف هفتگی در تقویم شما ثبت و زمان‌بندی شوند؟")
        }

        return ToolExecutionResult(
            executed = true,
            actionTag = "SCHEDULE",
            summaryText = sb.toString().trim(),
            pendingConfirmationType = if (payloadJson != null) "APPLY_STRUCTURED_PLAN" else null,
            pendingConfirmationPayload = payloadJson
        )
    }

    suspend fun buildLongTermPlan(): ToolExecutionResult {
        val today = JalaliCalendar.todayEpochDay()
        val activeGoals = repository.getGoalsOnce().filter { it.status == "ACTIVE" }
            .sortedWith(compareBy<GoalEntity> { it.endEpochDay ?: Long.MAX_VALUE }.thenByDescending { it.priority })

        if (activeGoals.isEmpty()) {
            return ToolExecutionResult(
                executed = true,
                actionTag = "LONG_TERM_PLAN",
                summaryText = "برای ساخت برنامه بلندمدت ابتدا یک هدف با مهلت مشخص ثبت کن تا نقشه راه ماهانه و هفتگی‌اش را بسازم."
            )
        }

        val sb = StringBuilder("**برنامه بلندمدت بر اساس اهداف و ددلاین‌ها (${PersianTextUtils.formatInt(activeGoals.size)} هدف):**\n\n")
        val proposedSlots = mutableListOf<PlannedTaskSlot>()

        activeGoals.take(4).forEachIndexed { idx, g ->
            val daysLeft = g.endEpochDay?.let { (it - today).coerceAtLeast(1L) } ?: 30L
            val milestones = repository.getGoalMilestonesOnce(g.id)
            val remainingPct = (100 - g.progress).coerceAtLeast(0)
            val suggestedWeeklySessions = when {
                daysLeft <= 14 -> 4
                daysLeft <= 30 -> 3
                else -> 2
            }
            sb.append("${PersianTextUtils.formatInt(idx + 1)}. **${g.title}** — باقیمانده تا مهلت: ${PersianTextUtils.formatInt(daysLeft.toInt())} روز | پیشرفت فعلی: ${PersianTextUtils.formatInt(g.progress)}٪ (مانده: ${PersianTextUtils.formatInt(remainingPct)}٪)\n")
            sb.append("   پیشنهاد بلندمدت: ${PersianTextUtils.formatInt(suggestedWeeklySessions)} جلسه ۴۵ دقیقه‌ای در هفته")
            if (milestones.isNotEmpty()) {
                val nextMilestone = milestones.firstOrNull { !it.isCompleted }?.title
                if (nextMilestone != null) sb.append(" | گام بعدی: «$nextMilestone»")
            }
            sb.append("\n")

            proposedSlots.add(
                PlannedTaskSlot(
                    existingTaskId = null,
                    title = "جلسه برنامه‌ریزی بلندمدت «${g.title}»",
                    epochDay = today + 2 + idx,
                    startTimeMinutes = 10 * 60,
                    durationMinutes = 45,
                    priority = g.priority,
                    goalId = g.id
                )
            )
        }

        val payloadJson = if (proposedSlots.isNotEmpty()) serializeSlotsPayload(proposedSlots) else null
        if (payloadJson != null) {
            sb.append("\nآیا می‌خواهی جلسات اولیه این برنامه بلندمدت در تقویم هفته پیش‌رو ثبت شوند؟")
        }

        return ToolExecutionResult(
            executed = true,
            actionTag = "LONG_TERM_PLAN",
            summaryText = sb.toString().trim(),
            pendingConfirmationType = if (payloadJson != null) "APPLY_STRUCTURED_PLAN" else null,
            pendingConfirmationPayload = payloadJson
        )
    }

    suspend fun applyStructuredPlan(
        payloadJson: String?,
        idempotencyKey: String? = null
    ): ToolExecutionResult {
        if (!idempotencyKey.isNullOrBlank()) {
            repository.getIdempotencyRecord(idempotencyKey)?.let { existing ->
                return ToolExecutionResult(true, existing.resultTag, existing.resultMessage, createdEntityId = existing.createdEntityId)
            }
        }
        val json = payloadJson?.let { runCatching { JSONObject(it) }.getOrNull() }
        val slotsArr = json?.optJSONArray("slots")
            ?: return ToolExecutionResult(false, null, "ساختار برنامه معتبر نبود.")

        var createdOrUpdated = 0
        for (i in 0 until slotsArr.length()) {
            val item = slotsArr.optJSONObject(i) ?: continue
            val existingId = if (item.has("existingTaskId") && !item.isNull("existingTaskId")) {
                item.optLong("existingTaskId", 0L).takeIf { it > 0L }
            } else null
            val title = item.optString("title", "").trim()
            val epochDay = item.optLong("epochDay", JalaliCalendar.todayEpochDay())
            val startMin = item.optInt("startTimeMinutes", 10 * 60)
            val durMin = item.optInt("durationMinutes", 30)
            val priority = item.optInt("priority", 2)
            val goalId = if (item.has("goalId") && !item.isNull("goalId")) {
                item.optLong("goalId", 0L).takeIf { it > 0L }
            } else null

            if (existingId != null) {
                val existing = repository.getActivityById(existingId)
                if (existing != null) {
                    repository.updateActivity(
                        existing.copy(
                            dateEpochDay = epochDay,
                            startTimeMinutes = startMin,
                            durationMinutes = durMin
                        )
                    )
                    if (repository.getActivityById(existingId)?.dateEpochDay == epochDay) {
                        createdOrUpdated++
                    }
                }
            } else if (title.isNotBlank()) {
                val dayTasks = repository.getActivitiesForDayOnce(epochDay)
                val alreadyExists = dayTasks.any { !it.isCompleted && it.title.equals(title, ignoreCase = true) }
                if (!alreadyExists) {
                    val newId = repository.saveActivity(
                        ActivityTaskEntity(
                            title = title,
                            goalId = goalId,
                            dateEpochDay = epochDay,
                            startTimeMinutes = startMin,
                            durationMinutes = durMin,
                            priority = priority
                        )
                    )
                    if (repository.getActivityById(newId) != null) {
                        createdOrUpdated++
                    }
                }
            }
        }

        val summary = "${PersianTextUtils.formatInt(createdOrUpdated)} فعالیت ساختاریافته با موفقیت در پایگاه‌داده و تقویم شما ثبت و تأیید شد."
        if (!idempotencyKey.isNullOrBlank()) {
            repository.saveIdempotencyRecord(
                IdempotencyRecordEntity(
                    idempotencyKey = idempotencyKey,
                    operationType = "APPLY_STRUCTURED_PLAN",
                    resultTag = "STRUCTURED_PLAN_APPLIED",
                    resultMessage = summary
                )
            )
        }
        return ToolExecutionResult(
            executed = true,
            actionTag = "STRUCTURED_PLAN_APPLIED",
            summaryText = summary
        )
    }

    suspend fun requestRescheduleOverdueOrToday(
        userMessage: String
    ): ToolExecutionResult {
        val today = JalaliCalendar.todayEpochDay()
        val normalized = PersianTextUtils.toEnglishDigits(userMessage).lowercase()
        val isTodayShift = normalized.contains("امروز وقت ندارم") ||
            normalized.contains("کارهای امروز") ||
            normalized.contains("unfinished tasks") ||
            normalized.contains("کارهای ناتمام") ||
            normalized.contains("باقیمانده")
        val targetTasks = if (isTodayShift) {
            repository.getActivitiesForDayOnce(today).filter { !it.isCompleted }
        } else {
            repository.getAllActivitiesOnce().filter { it.dateEpochDay < today && !it.isCompleted }
        }

        if (targetTasks.isEmpty()) {
            return ToolExecutionResult(
                executed = true,
                actionTag = "SCHEDULE",
                summaryText = if (isTodayShift) {
                    "امروز هیچ کار انجام‌نشده یا ناتمامی برای انتقال به فردا وجود ندارد."
                } else {
                    "کار عقب‌افتاده‌ای در برنامه وجود ندارد که نیاز به زمان‌بندی مجدد داشته باشد."
                }
            )
        }

        val payload = JSONObject().apply {
            put("mode", if (isTodayShift) "SHIFT_TODAY_TO_TOMORROW" else "RESCHEDULE_OVERDUE")
            put("count", targetTasks.size)
        }.toString()

        val actionDesc = if (isTodayShift) {
            "انتقال ${PersianTextUtils.formatInt(targetTasks.size)} کار ناتمام امروز به فردا"
        } else {
            "زمان‌بندی مجدد ${PersianTextUtils.formatInt(targetTasks.size)} کار عقب‌افتاده در روزهای آزاد هفته پیش‌رو"
        }

        return ToolExecutionResult(
            executed = false,
            actionTag = null,
            summaryText = "تغییر برنامه یک عملیات زمان‌بندی جمعی است.\nآیا تأیید می‌کنی **$actionDesc** انجام شود؟",
            pendingConfirmationType = "RESCHEDULE_PLAN",
            pendingConfirmationPayload = payload
        )
    }

    suspend fun confirmReschedulePlan(payloadJson: String?): ToolExecutionResult {
        val json = payloadJson?.let { runCatching { JSONObject(it) }.getOrNull() }
        val mode = json?.optString("mode", "RESCHEDULE_OVERDUE") ?: "RESCHEDULE_OVERDUE"
        val today = JalaliCalendar.todayEpochDay()

        val candidates = if (mode == "SHIFT_TODAY_TO_TOMORROW" || mode == "SHIFT_TODAY_LOW") {
            repository.getActivitiesForDayOnce(today).filter { !it.isCompleted }
        } else {
            repository.getAllActivitiesOnce().filter { it.dateEpochDay < today && !it.isCompleted }
        }

        if (candidates.isEmpty()) {
            return ToolExecutionResult(
                executed = false,
                actionTag = null,
                summaryText = "موردی برای انتقال یا زمان‌بندی مجدد پیدا نشد."
            )
        }

        var dayOffset = 1L
        var movedCount = 0
        candidates.forEach { task ->
            val targetDay = today + dayOffset
            val dayTasks = repository.getActivitiesForDayOnce(targetDay).filter { !it.isCompleted }
            val occupied = dayTasks.mapNotNull { t -> t.startTimeMinutes?.let { it to (it + t.durationMinutes) } }
            val slot = findNextFreeSlot(occupied, task.durationMinutes, emptyList())
            repository.updateActivity(
                task.copy(
                    dateEpochDay = targetDay,
                    startTimeMinutes = task.startTimeMinutes ?: slot
                )
            )
            if (repository.getActivityById(task.id)?.dateEpochDay == targetDay) {
                movedCount++
            }
            if (mode == "RESCHEDULE_OVERDUE" && dayTasks.size >= 3) {
                dayOffset++
            }
        }

        return ToolExecutionResult(
            executed = true,
            actionTag = "PLAN_RESCHEDULED",
            summaryText = "${PersianTextUtils.formatInt(movedCount)} وظیفه با موفقیت در زمان‌های آزاد روزهای آینده زمان‌بندی مجدد و در پایگاه‌داده تأیید شد."
        )
    }

    private fun serializeSlotsPayload(slots: List<PlannedTaskSlot>): String {
        return JSONObject().apply {
            put("slots", JSONArray().apply {
                slots.forEach { s ->
                    put(JSONObject().apply {
                        s.existingTaskId?.let { put("existingTaskId", it) }
                        put("title", s.title)
                        put("epochDay", s.epochDay)
                        put("startTimeMinutes", s.startTimeMinutes)
                        put("durationMinutes", s.durationMinutes)
                        put("priority", s.priority)
                        s.goalId?.let { put("goalId", it) }
                    })
                }
            })
        }.toString()
    }

    private fun findNextFreeSlot(
        occupied: List<Pair<Int, Int>>,
        durationMinutes: Int,
        memories: List<UserMemoryEntity>
    ): Int {
        val prefersAfternoon = memories.any {
            it.consentGranted && (it.content.contains("بعدازظهر") || it.content.contains("عصر"))
        }
        val startSearch = if (prefersAfternoon) 15 * 60 else 9 * 60
        var candidate = startSearch
        while (candidate + durationMinutes <= 22 * 60) {
            val end = candidate + durationMinutes
            val overlaps = occupied.any { (occStart, occEnd) ->
                candidate < occEnd && end > occStart
            }
            if (!overlaps) return candidate
            candidate += 30
        }
        return startSearch
    }
}
