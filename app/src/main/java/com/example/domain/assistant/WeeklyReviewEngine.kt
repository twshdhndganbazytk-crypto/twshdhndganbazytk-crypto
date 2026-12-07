package com.example.domain.assistant

import com.example.data.local.entity.IdempotencyRecordEntity
import com.example.data.local.entity.WeeklyReviewEntity
import com.example.data.repository.PlannerRepository
import com.example.utilities.JalaliCalendar
import com.example.utilities.PersianTextUtils
import org.json.JSONArray
import org.json.JSONObject

class WeeklyReviewEngine(
    private val repository: PlannerRepository
) {

    /**
     * Step 7: Comprehensive Weekly Review.
     * Analyzes real total/completed/missed tasks, habit consistency, goal progress,
     * productivity trends, and common obstacles, persists the review idempotently,
     * and offers a concrete structured next-week plan tailored to the findings.
     */
    suspend fun generateWeeklyReview(
        idempotencyKey: String? = null
    ): ToolExecutionResult {
        val today = JalaliCalendar.todayEpochDay()
        val weekStart = today - 6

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

        val weekTasks = repository.getActivitiesBetweenDaysOnce(weekStart, today)
        val totalTasks = weekTasks.size
        val completedTasks = weekTasks.count { it.isCompleted }
        val missedTasks = weekTasks.count { !it.isCompleted }
        val completionPct = if (totalTasks == 0) 0 else (completedTasks * 100) / totalTasks

        // Productivity trend: compare days 0..2 vs days 3..6 of the 7-day window
        val earlyHalf = weekTasks.filter { it.dateEpochDay in weekStart..(weekStart + 2) }
        val lateHalf = weekTasks.filter { it.dateEpochDay in (weekStart + 3)..today }
        val earlyRate = if (earlyHalf.isEmpty()) 0 else (earlyHalf.count { it.isCompleted } * 100) / earlyHalf.size
        val lateRate = if (lateHalf.isEmpty()) 0 else (lateHalf.count { it.isCompleted } * 100) / lateHalf.size
        val trendText = when {
            totalTasks == 0 -> "داده کافی برای محاسبه روند هفتگی ثبت نشده است"
            lateRate > earlyRate + 10 -> "روند صعودی (+${PersianTextUtils.formatInt(lateRate - earlyRate)}٪ بهبود در نیمه دوم هفته)"
            earlyRate > lateRate + 10 -> "روند نزولی (${PersianTextUtils.formatInt(earlyRate - lateRate)}٪ افت در نیمه دوم هفته)"
            else -> "روند پایدار (${PersianTextUtils.formatInt(completionPct)}٪ میانگین هفته)"
        }

        // Habit consistency from actual habit logs
        val activeHabits = repository.getHabitsOnce().filter { it.status == "ACTIVE" }
        val habitLogs = repository.getHabitLogsSinceOnce(weekStart)
        val habitConsistencyPercent = if (activeHabits.isEmpty()) {
            0
        } else {
            val expectedTotal = activeHabits.sumOf { it.targetDaysPerWeek.coerceIn(1, 7) }.coerceAtLeast(1)
            val actualDone = activeHabits.sumOf { h ->
                habitLogs.count { it.habitId == h.id && it.completed }.coerceAtMost(h.targetDaysPerWeek.coerceIn(1, 7))
            }
            ((actualDone * 100) / expectedTotal).coerceIn(0, 100)
        }

        // Goal progress summary
        val activeGoals = repository.getGoalsOnce().filter { it.status == "ACTIVE" }
        val delayedGoals = activeGoals.filter { g ->
            g.endEpochDay != null && g.endEpochDay <= today && g.progress < 100
        }

        // Common obstacles from persisted daily reviews
        val recentDailyReviews = repository.getRecentDailyReviewsOnce(7)
            .filter { it.epochDay in weekStart..today }
        val obstacleCounts = recentDailyReviews
            .mapNotNull { it.mainObstacle }
            .groupingBy { it }
            .eachCount()
        val topObstacleKey = obstacleCounts.maxByOrNull { it.value }?.key
        val topObstacleLabel = topObstacleKey?.let { key ->
            ReviewObstacle.entries.firstOrNull { it.key == key }?.persianLabel ?: key
        } ?: "ثبت‌نشده"

        // Build structured next-week plan slots based on missed tasks & active goals
        val nextWeekSlots = buildNextWeekPlanSlots(
            today = today,
            missedTasks = weekTasks.filter { !it.isCompleted },
            activeGoals = activeGoals,
            topObstacleKey = topObstacleKey
        )

        val reportText = buildString {
            append("**مرور جامع هفتگی** (${JalaliCalendar.epochDayToJalali(weekStart).formatShort(true)} تا ${JalaliCalendar.epochDayToJalali(today).formatShort(true)})\n\n")
            append("• **کل وظایف هفته:** ${PersianTextUtils.formatInt(totalTasks)} مورد\n")
            append("• **انجام‌شده:** ${PersianTextUtils.formatInt(completedTasks)} مورد (${PersianTextUtils.formatInt(completionPct)}٪)\n")
            append("• **انجام‌نشده / عقب‌افتاده:** ${PersianTextUtils.formatInt(missedTasks)} مورد\n")
            append("• **استمرار عادت‌ها:** ${if (activeHabits.isEmpty()) "بدون عادت فعال" else "${PersianTextUtils.formatInt(habitConsistencyPercent)}٪"}\n")
            append("• **پیشرفت اهداف فعال:** ${PersianTextUtils.formatInt(activeGoals.size)} هدف")
            if (activeGoals.isNotEmpty()) {
                val avgGoalPct = activeGoals.sumOf { it.progress } / activeGoals.size
                append(" (میانگین پیشرفت: ${PersianTextUtils.formatInt(avgGoalPct)}٪)")
            }
            if (delayedGoals.isNotEmpty()) {
                append(" — ⚠️ ${PersianTextUtils.formatInt(delayedGoals.size)} هدف نیازمند بازبینی مهلت")
            }
            append("\n")
            append("• **روند بهره‌وری:** $trendText\n")
            append("• **مانع پرتکرار هفته:** $topObstacleLabel\n")

            if (nextWeekSlots.isNotEmpty()) {
                append("\n**پیشنهاد برنامه هفته آینده بر اساس تحلیل واقعی:**\n")
                nextWeekSlots.take(5).forEach { slot ->
                    val dayStr = JalaliCalendar.epochDayToJalali(slot.epochDay).formatShort(true)
                    append("  - $dayStr ساعت ${PersianTextUtils.formatTimeFromMinutes(slot.startTimeMinutes)}: ${slot.title}\n")
                }
                append("\nآیا می‌خواهی این برنامه هفتگی جدید را در تقویم هفته آینده ثبت کنم؟")
            }
        }

        val savedId = repository.saveWeeklyReview(
            WeeklyReviewEntity(
                weekStartEpochDay = weekStart,
                weekEndEpochDay = today,
                totalTasks = totalTasks,
                completedTasks = completedTasks,
                missedTasks = missedTasks,
                habitConsistencyPercent = habitConsistencyPercent,
                topObstacle = topObstacleKey,
                trendSummary = trendText,
                reportText = reportText,
                idempotencyKey = idempotencyKey
            )
        )
        val verified = repository.getWeeklyReviewOnce(weekStart)
            ?: return ToolExecutionResult(false, null, "خطا در تأیید ذخیره گزارش هفتگی.")

        if (!idempotencyKey.isNullOrBlank()) {
            repository.saveIdempotencyRecord(
                IdempotencyRecordEntity(
                    idempotencyKey = idempotencyKey,
                    operationType = "WEEKLY_REVIEW",
                    resultTag = "WEEKLY_REVIEW",
                    resultMessage = verified.reportText,
                    createdEntityId = savedId
                )
            )
        }

        val planPayload = if (nextWeekSlots.isNotEmpty()) {
            JSONObject().apply {
                put("slots", JSONArray().apply {
                    nextWeekSlots.forEach { s ->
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
        } else null

        return ToolExecutionResult(
            executed = true,
            actionTag = "WEEKLY_REVIEW",
            summaryText = verified.reportText,
            pendingConfirmationType = if (planPayload != null) "APPLY_STRUCTURED_PLAN" else null,
            pendingConfirmationPayload = planPayload,
            createdEntityId = verified.id
        )
    }

    private fun buildNextWeekPlanSlots(
        today: Long,
        missedTasks: List<com.example.data.local.entity.ActivityTaskEntity>,
        activeGoals: List<com.example.data.local.entity.GoalEntity>,
        topObstacleKey: String?
    ): List<PlannedTaskSlot> {
        val slots = mutableListOf<PlannedTaskSlot>()
        val durationCap = if (topObstacleKey == "TIME" || topObstacleKey == "ENERGY") 25 else 45

        missedTasks.sortedByDescending { it.priority }.take(4).forEachIndexed { idx, t ->
            slots.add(
                PlannedTaskSlot(
                    existingTaskId = t.id,
                    title = t.title,
                    epochDay = today + 1 + (idx / 2),
                    startTimeMinutes = if (idx % 2 == 0) 9 * 60 else 16 * 60,
                    durationMinutes = t.durationMinutes.coerceAtMost(durationCap),
                    priority = t.priority,
                    goalId = t.goalId
                )
            )
        }
        activeGoals.sortedByDescending { it.priority }.take(2).forEachIndexed { idx, g ->
            slots.add(
                PlannedTaskSlot(
                    existingTaskId = null,
                    title = "پیشبرد هدف «${g.title}»",
                    epochDay = today + 3 + idx,
                    startTimeMinutes = 10 * 60,
                    durationMinutes = durationCap,
                    priority = g.priority,
                    goalId = g.id
                )
            )
        }
        return slots
    }
}
