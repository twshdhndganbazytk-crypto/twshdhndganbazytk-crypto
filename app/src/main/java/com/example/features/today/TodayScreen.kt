package com.example.features.today

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.components.EmptyStateView
import com.example.components.JalaliDatePickerDialog
import com.example.components.PlannerTopBar
import com.example.data.local.entity.ActivityTaskEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.HabitEntity
import com.example.domain.PriorityLevel
import com.example.presentation.PlannerUiState
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkDivider
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceElevated
import com.example.ui.theme.LocalAccentTheme
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningOrange
import com.example.utilities.JalaliCalendar
import com.example.utilities.PersianTextUtils

private val coachMessages = listOf(
    "اول از همه، برای ساخت فعالیت یا عادت یا هدف جدید، این دکمه + رو بزن.",
    "دکمه درخشان پایین وسط، دستیار هوشمند همراه تک1 است؛ می‌تونی با زبان فارسی باهاش گفتگو کنی و دستور کار و هدف بدی.",
    "از نوار تقویم جلالی بالا، هر روزی رو انتخاب کن تا برنامه همون روز رو ببینی.",
    "در تب «عادت ها» می‌تونی عادت‌های روزانه و زنجیره تداوم (Streak) رو پیگیری کنی.",
    "در تب «هدف ها» تاریخ شروع و پایان جلالی بذار و کارهای مرتبط رو بهش وصل کن.",
    "از منوی کناری به روتین‌های شخصی، آمار عملکرد و شخصی‌سازی رنگ دسترسی داری."
)

@Composable
fun TodayScreen(
    state: PlannerUiState,
    onMenuClick: () -> Unit,
    onSelectDay: (Long) -> Unit,
    onToggleActivity: (ActivityTaskEntity) -> Unit,
    onEditActivity: (Long) -> Unit,
    onToggleHabitToday: (Long) -> Unit,
    onOpenRoutines: () -> Unit,
    onOpenGoalDetail: (Long) -> Unit,
    onAdvanceCoachStep: (Int) -> Unit,
    onDismissCoachTour: () -> Unit
) {
    val accent = LocalAccentTheme.current
    val usePersianDigits = state.preferences.usePersianDigits
    val selectedDay = state.selectedEpochDay
    val today = JalaliCalendar.todayEpochDay()

    var showCalendarDialog by remember { mutableStateOf(false) }
    var showSearchBar by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var sortByPriority by remember { mutableStateOf(false) }

    val weekDays = remember(selectedDay) {
        (-3L..4L).map { offset -> selectedDay + offset }
    }

    val dayActivities = remember(state.activities, selectedDay, searchQuery, sortByPriority) {
        state.activities
            .filter { !it.isArchived && it.dateEpochDay == selectedDay }
            .filter { searchQuery.isBlank() || it.title.contains(searchQuery, ignoreCase = true) }
            .let { list ->
                if (sortByPriority) {
                    list.sortedWith(compareBy<ActivityTaskEntity> { it.isCompleted }.thenByDescending { it.priority })
                } else {
                    list.sortedWith(compareBy<ActivityTaskEntity> { it.isCompleted }.thenBy { it.startTimeMinutes ?: Int.MAX_VALUE })
                }
            }
    }

    val activeHabits = remember(state.habits, searchQuery) {
        state.habits
            .filter { it.status == "ACTIVE" }
            .filter { searchQuery.isBlank() || it.title.contains(searchQuery, ignoreCase = true) }
    }

    val completedHabitIdsForSelectedDay = remember(state.habitLogs, selectedDay) {
        state.habitLogs.filter { it.epochDay == selectedDay && it.completed }.map { it.habitId }.toSet()
    }

    val activeRoutines = remember(state.routines) {
        state.routines.filter { it.isActive }
    }

    val categoryMap = remember(state.categories) { state.categories.associateBy { it.id } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            PlannerTopBar(
                title = JalaliCalendar.formatEpochDayLabel(selectedDay, usePersianDigits),
                onMenuClick = onMenuClick,
                showUpgradeBadge = true,
                onUpgradeClick = onOpenRoutines,
                showCalendarAction = true,
                onCalendarClick = { showCalendarDialog = true },
                showSortAction = true,
                onSortClick = { sortByPriority = !sortByPriority },
                showSearchAction = true,
                onSearchClick = { showSearchBar = !showSearchBar }
            )

            AnimatedVisibility(visible = showSearchBar) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("جستجو در برنامه امروز...", color = TextMuted) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = accent.primary) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "پاک کردن", tint = TextSecondary)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accent.primary,
                        unfocusedBorderColor = DarkDivider,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            // Horizontal Jalali week strip matching screenshot
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(weekDays) { epochDay ->
                    val jDate = JalaliCalendar.epochDayToJalali(epochDay)
                    val wChar = JalaliCalendar.weekdayShortFromIndex(
                        JalaliCalendar.epochDayToPersianWeekdayIndex(epochDay)
                    )
                    val isSelected = epochDay == selectedDay
                    val isToday = epochDay == today

                    Column(
                        modifier = Modifier
                            .width(46.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) accent.selectedDayBg else DarkSurface)
                            .then(
                                if (isToday && !isSelected) {
                                    Modifier.border(1.dp, accent.primary.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                } else Modifier
                            )
                            .clickable { onSelectDay(epochDay) }
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = wChar,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSelected) accent.primary else TextSecondary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = PersianTextUtils.formatInt(jDate.day, usePersianDigits),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) accent.primary else TextPrimary
                        )
                        if (isSelected) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .width(20.dp)
                                    .height(2.5.dp)
                                    .clip(CircleShape)
                                    .background(accent.primary)
                            )
                        }
                    }
                }
            }

            val hasNothing = dayActivities.isEmpty() && activeHabits.isEmpty() && activeRoutines.isEmpty()

            if (hasNothing) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    EmptyStateView(
                        message = "هیچ فعالیتی هنوز ایجاد نشده است!",
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 120.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Daily Progress Card
                    val totalItems = dayActivities.size + activeHabits.size
                    val completedItems = dayActivities.count { it.isCompleted } +
                        activeHabits.count { completedHabitIdsForSelectedDay.contains(it.id) }
                    if (totalItems > 0) {
                        item {
                            val ratio = completedItems.toFloat() / totalItems.toFloat()
                            val pct = (ratio * 100).toInt()
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = DarkSurface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "پیشرفت ${JalaliCalendar.formatEpochDayWithWeekday(selectedDay, usePersianDigits)}",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${PersianTextUtils.formatInt(pct, usePersianDigits)}٪",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = accent.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    LinearProgressIndicator(
                                        progress = { ratio },
                                        color = accent.primary,
                                        trackColor = DarkDivider,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(CircleShape)
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "${PersianTextUtils.formatInt(completedItems, usePersianDigits)} از ${PersianTextUtils.formatInt(totalItems, usePersianDigits)} مورد انجام شده",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    }

                    // Today's Activities
                    if (dayActivities.isNotEmpty()) {
                        item {
                            Text(
                                text = "فعالیت‌ها (${PersianTextUtils.formatInt(dayActivities.size, usePersianDigits)})",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextSecondary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        items(dayActivities, key = { "act_${it.id}" }) { activity ->
                            TodayActivityCard(
                                activity = activity,
                                category = activity.categoryId?.let { categoryMap[it] },
                                usePersianDigits = usePersianDigits,
                                onToggle = { onToggleActivity(activity) },
                                onClick = { onEditActivity(activity.id) }
                            )
                        }
                    }

                    // Active Habits Quick Check
                    if (activeHabits.isNotEmpty()) {
                        item {
                            Text(
                                text = "عادت‌های امروز",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextSecondary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        items(activeHabits, key = { "hab_${it.id}" }) { habit ->
                            val isDone = completedHabitIdsForSelectedDay.contains(habit.id)
                            TodayHabitCard(
                                habit = habit,
                                isDone = isDone,
                                usePersianDigits = usePersianDigits,
                                onToggle = { onToggleHabitToday(habit.id) }
                            )
                        }
                    }

                    // Active Routines Summary
                    if (activeRoutines.isNotEmpty()) {
                        item {
                            Text(
                                text = "روتین‌های فعال",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextSecondary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        items(activeRoutines, key = { "rout_${it.id}" }) { routine ->
                            val doneToday = routine.lastCompletedEpochDay == today
                            Surface(
                                onClick = onOpenRoutines,
                                shape = RoundedCornerShape(14.dp),
                                color = DarkSurface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Loop,
                                        contentDescription = null,
                                        tint = if (doneToday) SuccessGreen else accent.primary
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(routine.title, color = TextPrimary, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                        Text(
                                            text = "ساعت اجرا: ${PersianTextUtils.formatTime(routine.executionHour, routine.executionMinute, usePersianDigits)}",
                                            color = TextSecondary,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                    Text(
                                        text = if (doneToday) "تکمیل شد" else "مشاهده",
                                        color = if (doneToday) SuccessGreen else accent.primary,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }

                    // Active Goals Strip
                    val activeGoals = state.goals.filter { it.status == "ACTIVE" }
                    if (activeGoals.isNotEmpty()) {
                        item {
                            Text(
                                text = "اهداف فعال",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextSecondary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        item {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(activeGoals, key = { it.id }) { goal ->
                                    Surface(
                                        onClick = { onOpenGoalDetail(goal.id) },
                                        shape = RoundedCornerShape(14.dp),
                                        color = DarkSurface,
                                        modifier = Modifier.width(200.dp)
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp)) {
                                            Text(
                                                text = goal.title,
                                                color = TextPrimary,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1
                                            )
                                            Spacer(modifier = Modifier.height(8.dp))
                                            LinearProgressIndicator(
                                                progress = { goal.progress / 100f },
                                                color = accent.primary,
                                                trackColor = DarkDivider,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(6.dp)
                                                    .clip(CircleShape)
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = "${PersianTextUtils.formatInt(goal.progress, usePersianDigits)}٪ تکمیل",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextSecondary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Coach Mark Onboarding Bubble matching screenshot
        if (!state.preferences.coachTourDismissed) {
            val step = state.preferences.coachStepIndex.coerceIn(0, coachMessages.lastIndex)
            Surface(
                onClick = { onAdvanceCoachStep(coachMessages.size) },
                shape = RoundedCornerShape(16.dp),
                color = DarkSurfaceElevated,
                shadowElevation = 10.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 16.dp, end = 16.dp, bottom = 100.dp)
                    .fillMaxWidth()
                    .testTag("coach_mark_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(accent.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = PersianTextUtils.formatInt(step + 1, usePersianDigits),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = coachMessages[step],
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onDismissCoachTour,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "بستن راهنما",
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                    ) {
                        repeat(coachMessages.size) { idx ->
                            val active = idx == step
                            Box(
                                modifier = Modifier
                                    .size(if (active) 9.dp else 7.dp)
                                    .clip(CircleShape)
                                    .background(if (active) accent.primary else TextMuted.copy(alpha = 0.45f))
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCalendarDialog) {
        JalaliDatePickerDialog(
            initialEpochDay = selectedDay,
            usePersianDigits = usePersianDigits,
            onDateSelected = {
                onSelectDay(it)
                showCalendarDialog = false
            },
            onDismiss = { showCalendarDialog = false }
        )
    }
}

@Composable
private fun TodayActivityCard(
    activity: ActivityTaskEntity,
    category: CategoryEntity?,
    usePersianDigits: Boolean,
    onToggle: () -> Unit,
    onClick: () -> Unit
) {
    val accent = LocalAccentTheme.current
    val prio = PriorityLevel.fromValue(activity.priority)
    val prioColor = when (prio) {
        PriorityLevel.HIGH -> Color(0xFFE86A92)
        PriorityLevel.MEDIUM -> WarningOrange
        PriorityLevel.LOW -> SuccessGreen
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = DarkSurface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onToggle,
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    imageVector = if (activity.isCompleted) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                    contentDescription = if (activity.isCompleted) "انجام شده" else "تکمیل فعالیت",
                    tint = if (activity.isCompleted) accent.primary else TextSecondary,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = activity.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (activity.isCompleted) TextMuted else TextPrimary,
                    textDecoration = if (activity.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                    fontWeight = FontWeight.Medium
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    activity.startTimeMinutes?.let { mins ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.AccessTime, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(13.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = PersianTextUtils.formatTimeFromMinutes(mins, usePersianDigits),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }
                    if (category != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(category.colorHex).copy(alpha = 0.18f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = category.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(category.colorHex)
                            )
                        }
                    }
                }
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(prioColor.copy(alpha = 0.15f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(prio.persianLabel, style = MaterialTheme.typography.labelSmall, color = prioColor)
            }
        }
    }
}

@Composable
private fun TodayHabitCard(
    habit: HabitEntity,
    isDone: Boolean,
    usePersianDigits: Boolean,
    onToggle: () -> Unit
) {
    val accent = LocalAccentTheme.current
    Surface(
        onClick = onToggle,
        shape = RoundedCornerShape(14.dp),
        color = DarkSurface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(if (isDone) accent.primary else DarkSurfaceElevated)
                    .border(1.5.dp, if (isDone) accent.primary else TextSecondary, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (isDone) {
                    Icon(Icons.Filled.Check, contentDescription = "انجام شد", tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = habit.title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (isDone) TextSecondary else TextPrimary,
                modifier = Modifier.weight(1f)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(accent.pillBg)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Icon(Icons.Filled.LocalFireDepartment, contentDescription = null, tint = WarningOrange, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = "${PersianTextUtils.formatInt(habit.currentStreak, usePersianDigits)} روز",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent.primary
                )
            }
        }
    }
}
