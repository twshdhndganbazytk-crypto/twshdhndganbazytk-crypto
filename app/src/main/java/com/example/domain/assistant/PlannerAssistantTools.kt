package com.example.domain.assistant

import com.example.data.local.entity.RoutineEntity
import com.example.data.repository.PlannerRepository
import com.example.utilities.PersianTextUtils
import org.json.JSONObject

class PlannerAssistantTools(
    private val repository: PlannerRepository,
    private val taskEngine: TaskManagementEngine = TaskManagementEngine(repository),
    private val habitEngine: HabitEngine = HabitEngine(repository),
    private val goalEngine: GoalManagementEngine = GoalManagementEngine(repository),
    private val planningEngine: PlanningEngine = PlanningEngine(repository),
    private val dailyReviewEngine: DailyReviewEngine = DailyReviewEngine(repository),
    private val weeklyReviewEngine: WeeklyReviewEngine = WeeklyReviewEngine(repository),
    private val recommendationEngine: RecommendationEngine = RecommendationEngine(repository)
) : AssistantTools {

    override suspend fun execute(
        tool: String?,
        userMessage: String,
        parametersJson: String?
    ): ToolExecutionResult? {
        if (tool.isNullOrBlank() || tool.uppercase() == "NONE") return null
        val params = parametersJson?.let { runCatching { JSONObject(it) }.getOrNull() }

        return when (tool.uppercase()) {
            "CREATE_GOAL" -> goalEngine.createGoal(params, userMessage)
            "SPLIT_GOAL" -> goalEngine.splitGoal(params, userMessage)
            "CHECK_DELAYED_GOALS" -> goalEngine.checkDelayedGoalsAndSuggest()
            "DELETE_GOAL" -> goalEngine.requestDeleteGoal(params, userMessage)
            "CREATE_TASK" -> taskEngine.createTask(params, userMessage)
            "EDIT_TASK" -> taskEngine.editTask(params, userMessage)
            "COMPLETE_TASK" -> taskEngine.completeTask(params, userMessage)
            "DELETE_TASK" -> taskEngine.requestDeleteTask(params, userMessage)
            "QUERY_HIGH_PRIORITY" -> taskEngine.queryHighPriorityTasks()
            "CREATE_HABIT" -> habitEngine.createHabit(params, userMessage)
            "CHECK_HABIT" -> habitEngine.checkInHabit(params, userMessage)
            "HABIT_REPORT" -> habitEngine.analyzeHabitsReport()
            "DELETE_HABIT" -> habitEngine.requestDeleteHabit(params, userMessage)
            "CREATE_ROUTINE" -> executeCreateRoutine(params)
            "MORNING_REVIEW" -> dailyReviewEngine.runMorningCheckpoint(params, userMessage)
            "EVENING_REVIEW" -> dailyReviewEngine.submitEveningReview(
                energyLevel = ReviewEnergyLevel.fromInput(params?.optString("energyLevel") ?: userMessage),
                mainObstacle = ReviewObstacle.fromInput(params?.optString("mainObstacle") ?: userMessage),
                note = params?.optString("note", "").orEmpty()
            )
            "WEEKLY_REVIEW" -> weeklyReviewEngine.generateWeeklyReview()
            "QUERY_SUMMARY" -> recommendationEngine.analyzeAndRecommend(isWeeklyReport = userMessage.contains("هفته"))
            "QUERY_UNFINISHED" -> recommendationEngine.buildUnfinishedTasksReport()
            "QUERY_SCHEDULE", "DAILY_PLAN" -> planningEngine.buildDailyPlan(emptyList(), isLightPlan = userMessage.contains("سبک"))
            "WEEKLY_PLAN" -> planningEngine.buildWeeklyPlan(emptyList())
            "LONG_TERM_PLAN" -> planningEngine.buildLongTermPlan()
            else -> null
        }
    }

    private suspend fun executeCreateRoutine(params: JSONObject?): ToolExecutionResult {
        val rawTitle = params?.optString("title", "")?.trim().orEmpty()
        if (rawTitle.isBlank()) {
            return ToolExecutionResult(false, null, "عنوان روتین مشخص نبود؛ لطفاً عنوان روتین را بگو.")
        }
        val timeStr = params?.optString("time", "08:00")
        val clean = PersianTextUtils.toEnglishDigits(timeStr.orEmpty()).trim()
        val match = Regex("(\\d{1,2}):(\\d{1,2})").find(clean)
        val h = match?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(0, 23) ?: 8
        val m = match?.groupValues?.get(2)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
        val id = repository.saveRoutine(
            RoutineEntity(title = rawTitle, executionHour = h, executionMinute = m, isActive = true)
        )
        return ToolExecutionResult(
            executed = true,
            actionTag = "ROUTINE_CREATED",
            summaryText = "روتین **«$rawTitle»** برای ساعت ${PersianTextUtils.formatTime(h, m)} ثبت شد (شناسه $id)."
        )
    }
}
