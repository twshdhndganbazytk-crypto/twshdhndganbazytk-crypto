package com.example.features.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.components.SubScreenTopBar
import com.example.domain.GoalStatus
import com.example.domain.StatsPeriod
import com.example.presentation.PlannerUiState
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkDivider
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.LocalAccentTheme
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningOrange
import com.example.utilities.JalaliCalendar
import com.example.utilities.PersianTextUtils

@Composable
fun StatisticsScreen(
    state: PlannerUiState,
    onBack: () -> Unit
) {
    val accent = LocalAccentTheme.current
    val usePersianDigits = state.preferences.usePersianDigits
    val today = JalaliCalendar.todayEpochDay()
    var selectedPeriod by remember { mutableStateOf(StatsPeriod.WEEKLY) }

    val periodDays = when (selectedPeriod) {
        StatsPeriod.DAILY -> 1L
        StatsPeriod.WEEKLY -> 7L
        StatsPeriod.MONTHLY -> 30L
    }
    val startEpoch = today - (periodDays - 1)

    val periodActivities = remember(state.activities, startEpoch, today) {
        state.activities.filter { !it.isArchived && it.dateEpochDay in startEpoch..today }
    }
    val completedActivities = periodActivities.count { it.isCompleted }
    val completionRate = if (periodActivities.isEmpty()) 0 else (completedActivities * 100) / periodActivities.size

    val periodHabitCompletions = remember(state.habitLogs, startEpoch, today) {
        state.habitLogs.count { it.completed && it.epochDay in startEpoch..today }
    }

    val completedGoalsCount = state.goals.count { it.status == GoalStatus.COMPLETED.key }
    val activeGoalsCount = state.goals.count { it.status == GoalStatus.ACTIVE.key }
    val bestHabitStreak = state.habits.maxOfOrNull { it.bestStreak } ?: 0
    val routineTotalDone = state.routines.sumOf { it.completionCount }

    // 7-day chart points
    val chartDays = remember(today) { (6L downTo 0L).map { today - it } }
    val dailyChartValues = remember(state.activities, state.habitLogs, chartDays) {
        chartDays.map { d ->
            val actDone = state.activities.count { it.dateEpochDay == d && it.isCompleted }
            val habDone = state.habitLogs.count { it.epochDay == d && it.completed }
            val label = JalaliCalendar.weekdayShortFromIndex(JalaliCalendar.epochDayToPersianWeekdayIndex(d))
            label to (actDone + habDone)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .navigationBarsPadding()
    ) {
        SubScreenTopBar(title = "گزارش عملکرد", onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Segmented period selector
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = DarkSurface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        StatsPeriod.entries.forEach { period ->
                            val selected = period == selectedPeriod
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) accent.primary else Color.Transparent)
                                    .clickable { selectedPeriod = period }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = period.persianLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) Color.White else TextSecondary,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
            }

            // KPI grid (2x2)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatKpiCard(
                            title = "نرخ انجام فعالیت",
                            value = "${PersianTextUtils.formatInt(completionRate, usePersianDigits)}٪",
                            subtitle = "${PersianTextUtils.formatInt(completedActivities, usePersianDigits)} از ${PersianTextUtils.formatInt(periodActivities.size, usePersianDigits)}",
                            accentColor = accent.primary,
                            modifier = Modifier.weight(1f)
                        )
                        StatKpiCard(
                            title = "تکمیل عادت‌ها",
                            value = PersianTextUtils.formatInt(periodHabitCompletions, usePersianDigits),
                            subtitle = "بهترین زنجیره: ${PersianTextUtils.formatInt(bestHabitStreak, usePersianDigits)} روز",
                            accentColor = SuccessGreen,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatKpiCard(
                            title = "اهداف تکمیل‌شده",
                            value = PersianTextUtils.formatInt(completedGoalsCount, usePersianDigits),
                            subtitle = "فعال: ${PersianTextUtils.formatInt(activeGoalsCount, usePersianDigits)} هدف",
                            accentColor = accent.secondary,
                            modifier = Modifier.weight(1f)
                        )
                        StatKpiCard(
                            title = "انجام روتین‌ها",
                            value = PersianTextUtils.formatInt(routineTotalDone, usePersianDigits),
                            subtitle = "مجموع دفعات ثبت‌شده",
                            accentColor = WarningOrange,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 7-day Progress Bar Chart
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = DarkSurface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "روند ۷ روز اخیر (فعالیت + عادت)",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        val maxVal = (dailyChartValues.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)
                        val barGradient = accent.gradient
                        val emptyBarColor = DarkDivider

                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(140.dp)
                        ) {
                            val count = dailyChartValues.size
                            val slotWidth = size.width / count
                            val barWidth = (slotWidth * 0.45f).coerceAtMost(32.dp.toPx())
                            dailyChartValues.forEachIndexed { idx, (_, value) ->
                                val x = idx * slotWidth + (slotWidth - barWidth) / 2f
                                val ratio = value.toFloat() / maxVal.toFloat()
                                val barH = (size.height * 0.85f * ratio).coerceAtLeast(8.dp.toPx())
                                val y = size.height - barH

                                // Background track
                                drawRoundRect(
                                    color = emptyBarColor,
                                    topLeft = Offset(x, size.height * 0.15f),
                                    size = Size(barWidth, size.height * 0.85f),
                                    cornerRadius = CornerRadius(10f, 10f)
                                )
                                // Filled value bar
                                if (value > 0) {
                                    drawRoundRect(
                                        brush = barGradient,
                                        topLeft = Offset(x, y),
                                        size = Size(barWidth, barH),
                                        cornerRadius = CornerRadius(10f, 10f)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth()) {
                            dailyChartValues.forEach { (dayLabel, value) ->
                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = dayLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = PersianTextUtils.formatInt(value, usePersianDigits),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (value > 0) accent.primary else TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Category Breakdown
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = DarkSurface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "توزیع بر اساس دسته‌بندی",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        val totalItems = (state.activities.size + state.goals.size + state.habits.size).coerceAtLeast(1)
                        state.categories.forEach { cat ->
                            val count = state.activities.count { it.categoryId == cat.id } +
                                state.goals.count { it.categoryId == cat.id } +
                                state.habits.count { it.categoryId == cat.id }
                            if (count > 0) {
                                val pct = count.toFloat() / totalItems.toFloat()
                                Column {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(cat.name, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                                        Text(
                                            text = "${PersianTextUtils.formatInt(count, usePersianDigits)} مورد",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(cat.colorHex)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    LinearProgressIndicator(
                                        progress = { pct },
                                        color = Color(cat.colorHex),
                                        trackColor = DarkDivider,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(CircleShape)
                                    )
                                }
                            }
                        }
                        if (state.activities.isEmpty() && state.goals.isEmpty() && state.habits.isEmpty()) {
                            Text(
                                text = "با ثبت فعالیت، عادت یا هدف، نمودار دسته‌بندی‌ها اینجا نمایش داده می‌شود.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatKpiCard(
    title: String,
    value: String,
    subtitle: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = DarkSurface,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = TextSecondary)
            Spacer(modifier = Modifier.height(8.dp))
            Text(value, style = MaterialTheme.typography.headlineMedium, color = accentColor, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        }
    }
}
