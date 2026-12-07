package com.example.features.habits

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.components.ConfirmDeleteDialog
import com.example.components.EmptyStateView
import com.example.components.PlannerTopBar
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.HabitEntity
import com.example.data.local.entity.HabitLogEntity
import com.example.domain.HabitFrequency
import com.example.presentation.PlannerUiState
import com.example.ui.theme.DangerRed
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

@Composable
fun HabitsScreen(
    state: PlannerUiState,
    onMenuClick: () -> Unit,
    onToggleHabitForDay: (Long, Long) -> Unit,
    onUpdateHabitStatus: (HabitEntity, String) -> Unit,
    onEditHabit: (Long) -> Unit,
    onDeleteHabit: (Long) -> Unit
) {
    val accent = LocalAccentTheme.current
    val usePersianDigits = state.preferences.usePersianDigits
    val today = JalaliCalendar.todayEpochDay()

    // Tab 0 = فعال (right), Tab 1 = شروع نشده (left)
    var selectedTab by remember { mutableIntStateOf(0) }
    var showArchive by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var habitForDetail by remember { mutableStateOf<HabitEntity?>(null) }
    var habitToDelete by remember { mutableStateOf<HabitEntity?>(null) }

    val categoryMap = remember(state.categories) { state.categories.associateBy { it.id } }
    val logsByHabit = remember(state.habitLogs) { state.habitLogs.groupBy { it.habitId } }

    val filteredHabits = remember(state.habits, selectedTab, showArchive, searchQuery) {
        state.habits.filter { habit ->
            val matchesBucket = if (showArchive) {
                habit.status == "ARCHIVED"
            } else {
                if (selectedTab == 0) habit.status == "ACTIVE" else habit.status == "NOT_STARTED"
            }
            val matchesQuery = searchQuery.isBlank() || habit.title.contains(searchQuery, ignoreCase = true)
            matchesBucket && matchesQuery
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
    ) {
        PlannerTopBar(
            title = if (showArchive) "بایگانی عادت ها" else "عادت ها",
            onMenuClick = onMenuClick,
            showArchiveAction = true,
            isArchiveActive = showArchive,
            onArchiveClick = { showArchive = !showArchive },
            showSearchAction = true,
            onSearchClick = { showSearch = !showSearch }
        )

        AnimatedVisibility(visible = showSearch) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("جستجو در عادت ها...", color = TextMuted) },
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

        if (!showArchive) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
            ) {
                HabitTabItem(
                    label = "فعال",
                    icon = Icons.Filled.CheckCircleOutline,
                    isSelected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    modifier = Modifier.weight(1f).testTag("habits_tab_active")
                )
                HabitTabItem(
                    label = "شروع نشده",
                    icon = Icons.Filled.RemoveCircleOutline,
                    isSelected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    modifier = Modifier.weight(1f).testTag("habits_tab_not_started")
                )
            }
        }

        if (filteredHabits.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                EmptyStateView(
                    message = if (showArchive) "عادت بایگانی‌شده‌ای وجود ندارد" else "هیچ عادتی هنوز ثبت نشده است"
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 110.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filteredHabits, key = { it.id }) { habit ->
                    val logs = logsByHabit[habit.id].orEmpty()
                    HabitCard(
                        habit = habit,
                        category = habit.categoryId?.let { categoryMap[it] },
                        logs = logs,
                        todayEpochDay = today,
                        usePersianDigits = usePersianDigits,
                        onToggleToday = { onToggleHabitForDay(habit.id, today) },
                        onActivate = { onUpdateHabitStatus(habit, "ACTIVE") },
                        onOpenDetail = { habitForDetail = habit },
                        onEdit = { onEditHabit(habit.id) },
                        onDelete = { habitToDelete = habit }
                    )
                }
            }
        }
    }

    habitForDetail?.let { selectedHabit ->
        val freshHabit = state.habits.firstOrNull { it.id == selectedHabit.id } ?: selectedHabit
        HabitDetailBottomSheet(
            habit = freshHabit,
            logs = logsByHabit[freshHabit.id].orEmpty(),
            todayEpochDay = today,
            usePersianDigits = usePersianDigits,
            onToggleDay = { day -> onToggleHabitForDay(freshHabit.id, day) },
            onToggleArchive = {
                val nextStatus = if (freshHabit.status == "ARCHIVED") "ACTIVE" else "ARCHIVED"
                onUpdateHabitStatus(freshHabit, nextStatus)
                habitForDetail = null
            },
            onDismiss = { habitForDetail = null }
        )
    }

    habitToDelete?.let { target ->
        ConfirmDeleteDialog(
            title = "حذف عادت",
            message = "آیا از حذف عادت «${target.title}» و سوابق آن مطمئن هستید؟",
            onConfirm = {
                onDeleteHabit(target.id)
                habitToDelete = null
            },
            onDismiss = { habitToDelete = null }
        )
    }
}

@Composable
private fun HabitTabItem(
    label: String,
    icon: ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = LocalAccentTheme.current
    Column(
        modifier = modifier
            .clickable(onClick = onClick)
            .padding(top = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isSelected) accent.primary else TextSecondary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = if (isSelected) TextPrimary else TextSecondary,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.5.dp)
                .background(if (isSelected) accent.primary else DarkDivider)
        )
    }
}

@Composable
private fun HabitCard(
    habit: HabitEntity,
    category: CategoryEntity?,
    logs: List<HabitLogEntity>,
    todayEpochDay: Long,
    usePersianDigits: Boolean,
    onToggleToday: () -> Unit,
    onActivate: () -> Unit,
    onOpenDetail: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val accent = LocalAccentTheme.current
    val doneDays = remember(logs) { logs.filter { it.completed }.map { it.epochDay }.toSet() }
    val doneToday = doneDays.contains(todayEpochDay)

    Surface(
        onClick = onOpenDetail,
        shape = RoundedCornerShape(16.dp),
        color = DarkSurface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(if (doneToday) accent.primary else DarkSurfaceElevated)
                        .border(1.5.dp, if (doneToday) accent.primary else TextSecondary, CircleShape)
                        .clickable(onClick = onToggleToday),
                    contentAlignment = Alignment.Center
                ) {
                    if (doneToday) {
                        Icon(Icons.Filled.Check, contentDescription = "تکمیل امروز", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = habit.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        Text(
                            text = HabitFrequency.fromKey(habit.frequencyType).persianLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        if (category != null) {
                            Text(
                                text = "• ${category.name}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(category.colorHex)
                            )
                        }
                    }
                }
                if (habit.status == "NOT_STARTED") {
                    IconButton(onClick = onActivate, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "شروع عادت", tint = SuccessGreen)
                    }
                }
                IconButton(onClick = onEdit, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Filled.Edit, contentDescription = "ویرایش", tint = TextSecondary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = "حذف", tint = DangerRed, modifier = Modifier.size(18.dp))
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 7-day recent tracker dots + streak badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (offset in 6L downTo 0L) {
                        val day = todayEpochDay - offset
                        val completed = doneDays.contains(day)
                        val wChar = JalaliCalendar.weekdayShortFromIndex(
                            JalaliCalendar.epochDayToPersianWeekdayIndex(day)
                        )
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(if (completed) accent.primary else DarkSurfaceElevated),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = wChar,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (completed) Color.White else TextMuted
                                )
                            }
                        }
                    }
                }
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
                        color = accent.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HabitDetailBottomSheet(
    habit: HabitEntity,
    logs: List<HabitLogEntity>,
    todayEpochDay: Long,
    usePersianDigits: Boolean,
    onToggleDay: (Long) -> Unit,
    onToggleArchive: () -> Unit,
    onDismiss: () -> Unit
) {
    val accent = LocalAccentTheme.current
    val doneDays = logs.filter { it.completed }.map { it.epochDay }.toSet()
    val totalCompletions = doneDays.size

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = DarkSurfaceElevated
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = habit.title,
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary,
                fontWeight = FontWeight.Bold
            )
            if (habit.description.isNotBlank()) {
                Text(habit.description, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HabitStatChip(
                    label = "زنجیره فعلی",
                    value = "${PersianTextUtils.formatInt(habit.currentStreak, usePersianDigits)} روز",
                    modifier = Modifier.weight(1f)
                )
                HabitStatChip(
                    label = "بهترین رکورد",
                    value = "${PersianTextUtils.formatInt(habit.bestStreak, usePersianDigits)} روز",
                    modifier = Modifier.weight(1f)
                )
                HabitStatChip(
                    label = "کل انجام",
                    value = "${PersianTextUtils.formatInt(totalCompletions, usePersianDigits)} بار",
                    modifier = Modifier.weight(1f)
                )
            }

            Text("سابقه ۱۴ روز اخیر (برای تغییر لمس کنید)", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                for (offset in 6L downTo 0L) {
                    val d = todayEpochDay - offset
                    val done = doneDays.contains(d)
                    val j = JalaliCalendar.epochDayToJalali(d)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onToggleDay(d) }
                            .padding(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(if (done) accent.primary else DarkSurface),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = PersianTextUtils.formatInt(j.day, usePersianDigits),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (done) Color.White else TextSecondary
                            )
                        }
                    }
                }
            }

            Surface(
                onClick = onToggleArchive,
                shape = RoundedCornerShape(12.dp),
                color = DarkSurface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (habit.status == "ARCHIVED") "بازگردانی از بایگانی" else "انتقال به بایگانی",
                    style = MaterialTheme.typography.labelLarge,
                    color = accent.primary,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }
    }
}

@Composable
private fun HabitStatChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val accent = LocalAccentTheme.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = DarkSurface,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleMedium, color = accent.primary, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(2.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        }
    }
}
