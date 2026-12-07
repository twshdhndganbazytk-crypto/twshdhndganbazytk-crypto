package com.example.features.activities

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.components.ConfirmDeleteDialog
import com.example.components.EmptyStateView
import com.example.components.PlannerTopBar
import com.example.data.local.entity.ActivityTaskEntity
import com.example.data.local.entity.CategoryEntity
import com.example.domain.PriorityLevel
import com.example.presentation.PlannerUiState
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkDivider
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.LocalAccentTheme
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningOrange
import com.example.utilities.JalaliCalendar
import com.example.utilities.PersianTextUtils

@Composable
fun ActivitiesScreen(
    state: PlannerUiState,
    onMenuClick: () -> Unit,
    onToggleComplete: (ActivityTaskEntity) -> Unit,
    onToggleArchive: (ActivityTaskEntity) -> Unit,
    onEditActivity: (Long) -> Unit,
    onDeleteActivity: (ActivityTaskEntity) -> Unit
) {
    val accent = LocalAccentTheme.current
    val usePersianDigits = state.preferences.usePersianDigits

    var filterIndex by remember { mutableIntStateOf(0) } // 0: همه, 1: در انتظار, 2: انجام شده, 3: اولویت بالا
    var showArchive by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var sortByPriority by remember { mutableStateOf(false) }
    var activityToDelete by remember { mutableStateOf<ActivityTaskEntity?>(null) }

    val categoryMap = remember(state.categories) { state.categories.associateBy { it.id } }
    val goalMap = remember(state.goals) { state.goals.associateBy { it.id } }

    val filtered = remember(state.activities, filterIndex, showArchive, searchQuery, sortByPriority) {
        state.activities
            .filter { it.isArchived == showArchive }
            .filter { act ->
                when (filterIndex) {
                    1 -> !act.isCompleted
                    2 -> act.isCompleted
                    3 -> act.priority == PriorityLevel.HIGH.value
                    else -> true
                }
            }
            .filter { searchQuery.isBlank() || it.title.contains(searchQuery, ignoreCase = true) }
            .let { list ->
                if (sortByPriority) {
                    list.sortedWith(compareByDescending<ActivityTaskEntity> { it.priority }.thenBy { it.dateEpochDay })
                } else {
                    list.sortedWith(compareBy<ActivityTaskEntity> { it.dateEpochDay }.thenBy { it.startTimeMinutes ?: Int.MAX_VALUE })
                }
            }
    }

    val groupedByDay = remember(filtered) { filtered.groupBy { it.dateEpochDay } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
    ) {
        PlannerTopBar(
            title = if (showArchive) "بایگانی فعالیت ها" else "فعالیت ها",
            onMenuClick = onMenuClick,
            showSortAction = true,
            onSortClick = { sortByPriority = !sortByPriority },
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
                placeholder = { Text("جستجو در فعالیت ها...", color = TextMuted) },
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

        // Filter chips
        val filterLabels = listOf("همه", "در انتظار", "انجام شده", "اولویت بالا")
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filterLabels.size) { idx ->
                FilterChip(
                    selected = filterIndex == idx,
                    onClick = { filterIndex = idx },
                    label = { Text(filterLabels[idx]) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accent.pillBg,
                        selectedLabelColor = accent.primary,
                        labelColor = TextSecondary
                    )
                )
            }
        }

        if (groupedByDay.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                EmptyStateView(message = "هیچ فعالیتی هنوز ایجاد نشده است!")
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 110.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                groupedByDay.forEach { (epochDay, dayItems) ->
                    item(key = "header_$epochDay") {
                        Text(
                            text = JalaliCalendar.formatEpochDayWithWeekday(epochDay, usePersianDigits),
                            style = MaterialTheme.typography.titleSmall,
                            color = accent.primary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                        )
                    }
                    items(dayItems, key = { it.id }) { act ->
                        ActivityListCard(
                            activity = act,
                            category = act.categoryId?.let { categoryMap[it] },
                            goalTitle = act.goalId?.let { goalMap[it]?.title },
                            usePersianDigits = usePersianDigits,
                            onToggle = { onToggleComplete(act) },
                            onEdit = { onEditActivity(act.id) },
                            onArchive = { onToggleArchive(act) },
                            onDelete = { activityToDelete = act }
                        )
                    }
                }
            }
        }
    }

    activityToDelete?.let { target ->
        ConfirmDeleteDialog(
            title = "حذف فعالیت",
            message = "آیا از حذف «${target.title}» مطمئن هستید؟",
            onConfirm = {
                onDeleteActivity(target)
                activityToDelete = null
            },
            onDismiss = { activityToDelete = null }
        )
    }
}

@Composable
private fun ActivityListCard(
    activity: ActivityTaskEntity,
    category: CategoryEntity?,
    goalTitle: String?,
    usePersianDigits: Boolean,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit
) {
    val accent = LocalAccentTheme.current
    val prio = PriorityLevel.fromValue(activity.priority)
    val prioColor = when (prio) {
        PriorityLevel.HIGH -> Color(0xFFE86A92)
        PriorityLevel.MEDIUM -> WarningOrange
        PriorityLevel.LOW -> SuccessGreen
    }

    Surface(
        onClick = onEdit,
        shape = RoundedCornerShape(14.dp),
        color = DarkSurface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onToggle, modifier = Modifier.size(44.dp)) {
                Icon(
                    imageVector = if (activity.isCompleted) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                    contentDescription = "تکمیل فعالیت",
                    tint = if (activity.isCompleted) accent.primary else TextSecondary
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = activity.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (activity.isCompleted) TextMuted else TextPrimary,
                    textDecoration = if (activity.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                    fontWeight = FontWeight.Medium
                )
                Row(
                    modifier = Modifier.padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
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
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(prioColor.copy(alpha = 0.16f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(prio.persianLabel, style = MaterialTheme.typography.labelSmall, color = prioColor)
                    }
                    if (category != null) {
                        Text(category.name, style = MaterialTheme.typography.labelSmall, color = Color(category.colorHex))
                    }
                }
                if (goalTitle != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        Icon(Icons.Filled.Flag, contentDescription = null, tint = accent.primary, modifier = Modifier.size(12.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("هدف: $goalTitle", style = MaterialTheme.typography.labelSmall, color = accent.primary)
                    }
                }
            }
            IconButton(onClick = onArchive, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Filled.Inventory2, contentDescription = "بایگانی", tint = TextSecondary, modifier = Modifier.size(17.dp))
            }
            IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Filled.Edit, contentDescription = "ویرایش", tint = TextSecondary, modifier = Modifier.size(17.dp))
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Filled.DeleteOutline, contentDescription = "حذف", tint = DangerRed, modifier = Modifier.size(17.dp))
            }
        }
    }
}
