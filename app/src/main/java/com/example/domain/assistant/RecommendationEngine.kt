package com.example.domain.assistant

import com.example.data.repository.PlannerRepository
import com.example.utilities.JalaliCalendar
import com.example.utilities.PersianTextUtils

class RecommendationEngine(
    private val repository: PlannerRepository
) {

    suspend fun analyzeAndRecommend(isWeeklyReport: Boolean = false): ToolExecutionResult {
        val today = JalaliCalendar.todayEpochDay()
        val allActivities = repository.getAllActivitiesOnce()
        val todayTasks = allActivities.filter { it.dateEpochDay == today }
        val doneToday = todayTasks.count { it.isCompleted }
        val weekTasks = allActivities.filter { it.dateEpochDay in (today - 6)..today }
        val doneWeek = weekTasks.count { it.isCompleted }
        val overdueTasks = allActivities.filter { it.dateEpochDay < today && !it.isCompleted }
        val goals = repository.getGoalsOnce()
        val activeGoals = goals.filter { it.status == "ACTIVE" }
        val completedGoals = goals.filter { it.status == "COMPLETED" }
        val habits = repository.getHabitsOnce().filter { it.status == "ACTIVE" }
        val logs7 = repository.getHabitLogsSinceOnce(today - 6)
        val recentReviews = repository.getRecentDailyReviewsOnce(14)

        val sb = StringBuilder()
        if (isWeeklyReport) {
            val weekRate = if (weekTasks.isEmpty()) 0 else (doneWeek * 100) / weekTasks.size
            sb.append("**گزارش واقعی عملکرد این هفته** (تا ${JalaliCalendar.epochDayToJalali(today).formatFull(true)}):\n")
            sb.append("• وظایف ۷ روز اخیر: ${PersianTextUtils.formatInt(doneWeek)} از ${PersianTextUtils.formatInt(weekTasks.size)} انجام شده (**${PersianTextUtils.formatInt(weekRate)}٪**)\n")
        } else {
            val todayRate = if (todayTasks.isEmpty()) 0 else (doneToday * 100) / todayTasks.size
            sb.append("**گزارش و تحلیل وضعیت امروز** (${JalaliCalendar.epochDayToJalali(today).formatFull(true)}):\n")
            sb.append("• وظایف امروز: ${PersianTextUtils.formatInt(doneToday)} از ${PersianTextUtils.formatInt(todayTasks.size)} انجام شده (**${PersianTextUtils.formatInt(todayRate)}٪**)\n")
        }

        sb.append("• اهداف فعال: ${PersianTextUtils.formatInt(activeGoals.size)} مورد | تکمیل‌شده: ${PersianTextUtils.formatInt(completedGoals.size)} مورد\n")
        sb.append("• عادت‌های فعال: ${PersianTextUtils.formatInt(habits.size)} مورد\n")

        val insights = mutableListOf<String>()

        // 1. Repeated obstacle pattern mined from real DailyReviewEntity history
        val obstacleCounts = recentReviews.mapNotNull { it.mainObstacle }.groupingBy { it }.eachCount()
        val topObstacle = obstacleCounts.maxByOrNull { it.value }
        if (topObstacle != null && topObstacle.value >= 2) {
            when (topObstacle.key) {
                "TIME" -> insights.add(
                    "بر اساس ${PersianTextUtils.formatInt(topObstacle.value)} مرور روزانه اخیر، **کمبود زمان** پرتکرارترین مانع شما بوده است. پیشنهاد می‌کنم حجم کارهای روزانه را ۳۰٪ سبک‌تر کنیم و کارها را به بلوک‌های ۲۰ تا ۲۵ دقیقه‌ای بشکنیم."
                )
                "ENERGY" -> insights.add(
                    "در ${PersianTextUtils.formatInt(topObstacle.value)} روز اخیر **کمبود انرژی** مانع اصلی بوده است. کارهای سنگین را فقط به ساعت اوج انرژی صبح یا عصر منتقل کن و بیش از ۲ کار اولویت‌دار در روز نگذار."
                )
                "UNEXPECTED" -> insights.add(
                    "چند روز اخیر با **پیشامدهای غیرمنتظره** مواجه بودی؛ حتماً روزی ۶۰ دقیقه حاشیه زمانی خالی (Buffer) بین کارها بگذار تا برنامه به هم نریزد."
                )
                "UNCLEAR" -> insights.add(
                    "تکرار مانع **ابهام در مسیر** نشان می‌دهد کارها باید قبل از شروع شفاف شوند؛ هدف‌ها را به مایلستون‌های ۱۵ دقیقه‌ای بشکن."
                )
            }
        }

        // 2. Repeatedly missed identical task titles
        val repeatedMisses = overdueTasks
            .groupingBy { it.title.trim().lowercase() }
            .eachCount()
            .filter { it.value >= 2 }
        if (repeatedMisses.isNotEmpty()) {
            val sampleTitle = overdueTasks.first { it.title.trim().lowercase() == repeatedMisses.keys.first() }.title
            insights.add(
                "کار «$sampleTitle» بیش از یک‌بار عقب افتاده است؛ این نشانه سنگینی یا نامناسب بودن ساعت انجام آن است. بهتر است زمانش را کوچک‌تر کنی یا به ساعت خلوت‌تری ببری."
            )
        } else if (overdueTasks.isNotEmpty()) {
            val oldest = overdueTasks.minByOrNull { it.dateEpochDay }
            val missedDays = oldest?.let { (today - it.dateEpochDay).toInt() } ?: 1
            insights.add(
                "تعداد **${PersianTextUtils.formatInt(overdueTasks.size)} کار عقب‌افتاده** دارید (قدیمی‌ترین: «${oldest?.title}» با ${PersianTextUtils.formatInt(missedDays)} روز تأخیر). می‌توانم زمان‌بندی آن‌ها را به زمان‌های آزاد این هفته منتقل کنم."
            )
        }

        // 3. Failing / broken habit insight
        val weakHabits = habits.filter { h ->
            val done7 = logs7.count { it.habitId == h.id && it.completed }
            val rate = (done7 * 100) / h.targetDaysPerWeek.coerceAtLeast(1)
            rate < 45 && (today - h.startEpochDay) >= 2
        }
        if (weakHabits.isNotEmpty()) {
            val sample = weakHabits.first()
            insights.add(
                "عادت «${sample.title}» در ۷ روز اخیر پیشرفت کمی داشته. برای بازگشت استمرار، هدفش را نصف کن (نسخه حداقلی ۵ دقیقه‌ای) و بلافاصله بعد از یک روتین ثابت انجامش بده."
            )
        }

        // 4. Stalled goals nearing deadline
        val urgentStalledGoal = activeGoals.firstOrNull { g ->
            val daysLeft = g.endEpochDay?.let { it - today } ?: 999L
            g.progress < 25 && daysLeft in 0L..10L
        }
        if (urgentStalledGoal != null) {
            val left = (urgentStalledGoal.endEpochDay ?: today) - today
            insights.add(
                "هدف «${urgentStalledGoal.title}» کمتر از ${PersianTextUtils.formatInt(left.toInt())} روز تا مهلت دارد ولی پیشرفتش ${PersianTextUtils.formatInt(urgentStalledGoal.progress)}٪ است. بگو تا همین الان به مراحل کوچک تقسیمش کنم."
            )
        }

        if (insights.isNotEmpty()) {
            sb.append("\n**پیشنهادهای تطبیقی بر اساس داده‌های واقعی شما:**\n")
            insights.forEach { sb.append("• $it\n") }
        } else if (todayTasks.isEmpty() && habits.isEmpty() && activeGoals.isEmpty() && recentReviews.isEmpty()) {
            sb.append("\nهنوز داده واقعی کافی برای تحلیل ثبت نشده؛ هر کار، عادت یا مروری را ثبت کن تا دقیقاً بر اساس داده‌هایت پیشنهاد بدهم.")
        } else {
            sb.append("\nوضعیت برنامه متعادل است و مانع تکرارشونده‌ای دیده نمی‌شود.")
        }

        return ToolExecutionResult(
            executed = true,
            actionTag = "SUMMARY",
            summaryText = sb.toString().trim()
        )
    }

    suspend fun buildUnfinishedTasksReport(): ToolExecutionResult {
        val today = JalaliCalendar.todayEpochDay()
        val allPending = repository.getAllActivitiesOnce().filter { !it.isCompleted }
        val todayPending = allPending.filter { it.dateEpochDay == today }
        val overdue = allPending.filter { it.dateEpochDay < today }

        if (todayPending.isEmpty() && overdue.isEmpty()) {
            return ToolExecutionResult(
                executed = true,
                actionTag = "UNFINISHED",
                summaryText = "هیچ وظیفه انجام‌نشده یا عقب‌افتاده‌ای برای امروز باقی نمانده است."
            )
        }

        val sb = StringBuilder()
        if (todayPending.isNotEmpty()) {
            sb.append("**کارهای انجام‌نشده امروز (${PersianTextUtils.formatInt(todayPending.size)} مورد):**\n")
            todayPending.forEachIndexed { idx, task ->
                val timeStr = task.startTimeMinutes?.let { " (ساعت ${PersianTextUtils.formatTimeFromMinutes(it)})" } ?: ""
                sb.append("${PersianTextUtils.formatInt(idx + 1)}. ${task.title}$timeStr\n")
            }
        }
        if (overdue.isNotEmpty()) {
            sb.append("\n**کارهای عقب‌افتاده قبلی (${PersianTextUtils.formatInt(overdue.size)} مورد):**\n")
            overdue.forEachIndexed { idx, task ->
                val dateLabel = JalaliCalendar.epochDayToJalali(task.dateEpochDay).formatShort(true)
                sb.append("${PersianTextUtils.formatInt(idx + 1)}. ${task.title} ($dateLabel)\n")
            }
        }

        return ToolExecutionResult(
            executed = true,
            actionTag = "UNFINISHED",
            summaryText = sb.toString().trim()
        )
    }
}
