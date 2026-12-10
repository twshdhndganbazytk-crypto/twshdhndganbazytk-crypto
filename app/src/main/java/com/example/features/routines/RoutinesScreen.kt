package com.example.features.routines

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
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
import com.example.components.ConfirmDeleteDialog
import com.example.components.EmptyStateView
import com.example.components.FormOutlinedInput
import com.example.components.GradientAddFab
import com.example.components.SubScreenTopBar
import com.example.components.Tak1ReminderSection
import com.example.data.local.entity.RoutineEntity
import com.example.data.local.entity.RoutineStepEntity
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
import com.example.utilities.JalaliCalendar
import com.example.utilities.PersianTextUtils

@Composable
fun RoutinesScreen(
    state: PlannerUiState,
    openCreateInitially: Boolean = false,
    onBack: () -> Unit,
    onSaveRoutine: (
        routineId: Long?,
        title: String,
        description: String,
        hour: Int,
        minute: Int,
        second: Int,
        reminderEnabled: Boolean,
        alarmSoundKey: String,
        alarmSoundUri: String?,
        steps: List<Pair<String, Int>>
    ) -> Unit,
    onAddStep: (Long, String, Int, Int) -> Unit,
    onDeleteStep: (Long) -> Unit,
    onToggleStepToday: (RoutineStepEntity) -> Unit,
    onDeleteRoutine: (Long) -> Unit
) {
    val accent = LocalAccentTheme.current
    val usePersianDigits = state.preferences.usePersianDigits
    val today = JalaliCalendar.todayEpochDay()

    var showCreateDialog by remember { mutableStateOf(openCreateInitially) }
    var editingRoutine by remember { mutableStateOf<RoutineEntity?>(null) }
    var routineToDelete by remember { mutableStateOf<RoutineEntity?>(null) }
    var addStepRoutineId by remember { mutableStateOf<Long?>(null) }

    val stepsByRoutine = remember(state.routineSteps) { state.routineSteps.groupBy { it.routineId } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            SubScreenTopBar(
                title = "روتین‌های شخصی",
                onBack = onBack
            )

            if (state.routines.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    EmptyStateView(
                        message = "هنوز روتینی ساخته نشده است؛ روتین صبحگاهی یا شبانه بسازید!",
                        icon = Icons.Filled.Loop
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 100.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(state.routines, key = { it.id }) { routine ->
                        val steps = stepsByRoutine[routine.id].orEmpty()
                        val doneSteps = steps.count { it.completedEpochDay == today }
                        val progress = if (steps.isEmpty()) 0f else doneSteps.toFloat() / steps.size

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = DarkSurface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(accent.pillBg),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Filled.Loop, contentDescription = null, tint = accent.primary)
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = routine.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "ساعت: ${PersianTextUtils.formatSmartExactTime(routine.executionHour, routine.executionMinute, routine.executionSecond, usePersianDigits)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextSecondary
                                            )
                                            Text(
                                                text = if (routine.reminderEnabled) "• زنگ فعال" else "• بدون زنگ",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (routine.reminderEnabled) SuccessGreen else TextMuted
                                            )
                                            Text(
                                                text = "• ${PersianTextUtils.formatInt(routine.completionCount, usePersianDigits)} بار",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = accent.primary
                                            )
                                        }
                                    }
                                    IconButton(onClick = { editingRoutine = routine }) {
                                        Icon(Icons.Filled.Edit, contentDescription = "ویرایش روتین", tint = TextSecondary)
                                    }
                                    IconButton(onClick = { addStepRoutineId = routine.id }) {
                                        Icon(Icons.Filled.Add, contentDescription = "افزودن مرحله", tint = accent.primary)
                                    }
                                    IconButton(onClick = { routineToDelete = routine }) {
                                        Icon(Icons.Filled.DeleteOutline, contentDescription = "حذف روتین", tint = DangerRed)
                                    }
                                }

                                if (steps.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    LinearProgressIndicator(
                                        progress = { progress },
                                        color = if (progress >= 1f) SuccessGreen else accent.primary,
                                        trackColor = DarkDivider,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(CircleShape)
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    steps.forEach { step ->
                                        val isDone = step.completedEpochDay == today
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable { onToggleStepToday(step) }
                                                .padding(vertical = 6.dp, horizontal = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = if (isDone) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                                contentDescription = null,
                                                tint = if (isDone) SuccessGreen else TextSecondary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Text(
                                                text = step.title,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = if (isDone) TextMuted else TextPrimary,
                                                textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = "${PersianTextUtils.formatInt(step.durationMinutes, usePersianDigits)} دقیقه",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextSecondary
                                            )
                                            IconButton(
                                                onClick = { onDeleteStep(step.id) },
                                                modifier = Modifier.size(30.dp)
                                            ) {
                                                Icon(Icons.Filled.DeleteOutline, contentDescription = "حذف مرحله", tint = TextMuted, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        GradientAddFab(
            onClick = { showCreateDialog = true },
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 20.dp, bottom = 20.dp)
                .testTag("add_routine_fab")
        )
    }

    if (showCreateDialog || editingRoutine != null) {
        val target = editingRoutine
        RoutineFormDialog(
            existingRoutine = target,
            defaultAlarmSoundKey = state.preferences.defaultAlarmSoundKey,
            defaultAlarmSoundUri = state.preferences.defaultAlarmSoundUri,
            usePersianDigits = usePersianDigits,
            onSave = { title, desc, h, m, s, reminder, soundKey, soundUri, steps ->
                onSaveRoutine(target?.id, title, desc, h, m, s, reminder, soundKey, soundUri, steps)
                showCreateDialog = false
                editingRoutine = null
            },
            onDismiss = {
                showCreateDialog = false
                editingRoutine = null
            }
        )
    }

    addStepRoutineId?.let { rId ->
        val nextIndex = stepsByRoutine[rId]?.size ?: 0
        AddRoutineStepDialog(
            onAdd = { stepTitle, duration ->
                onAddStep(rId, stepTitle, duration, nextIndex)
                addStepRoutineId = null
            },
            onDismiss = { addStepRoutineId = null }
        )
    }

    routineToDelete?.let { target ->
        ConfirmDeleteDialog(
            title = "حذف روتین",
            message = "آیا از حذف روتین «${target.title}» مطمئن هستید؟",
            onConfirm = {
                onDeleteRoutine(target.id)
                routineToDelete = null
            },
            onDismiss = { routineToDelete = null }
        )
    }
}

@Composable
private fun RoutineFormDialog(
    existingRoutine: RoutineEntity?,
    defaultAlarmSoundKey: String,
    defaultAlarmSoundUri: String?,
    usePersianDigits: Boolean,
    onSave: (String, String, Int, Int, Int, Boolean, String, String?, List<Pair<String, Int>>) -> Unit,
    onDismiss: () -> Unit
) {
    val accent = LocalAccentTheme.current
    var title by remember { mutableStateOf(existingRoutine?.title ?: "") }
    var description by remember { mutableStateOf(existingRoutine?.description ?: "") }
    var hour by remember { mutableIntStateOf(existingRoutine?.executionHour ?: 7) }
    var minute by remember { mutableIntStateOf(existingRoutine?.executionMinute ?: 30) }
    var second by remember { mutableIntStateOf(existingRoutine?.executionSecond ?: 0) }
    var reminderEnabled by remember { mutableStateOf(existingRoutine?.reminderEnabled ?: true) }
    var alarmSoundKey by remember { mutableStateOf(existingRoutine?.alarmSoundKey ?: defaultAlarmSoundKey) }
    var alarmSoundUri by remember { mutableStateOf(existingRoutine?.alarmSoundUri ?: defaultAlarmSoundUri) }
    var newStepText by remember { mutableStateOf("") }
    val steps = remember { mutableStateListOf<Pair<String, Int>>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DarkSurfaceElevated,
        title = {
            Text(
                text = if (existingRoutine == null) "ساخت روتین شخصی" else "ویرایش روتین",
                color = TextPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FormOutlinedInput(
                    value = title,
                    onValueChange = { title = it },
                    label = "نام روتین",
                    placeholder = "مثلاً: روتین صبحگاهی",
                    testTag = "routine_title_input"
                )
                FormOutlinedInput(
                    value = description,
                    onValueChange = { description = it },
                    label = "توضیح کوتاه",
                    testTag = "routine_description_input"
                )

                Tak1ReminderSection(
                    testTagPrefix = "routine",
                    selectorCardTestTag = "routine_reminder_selector",
                    reminderEnabled = reminderEnabled,
                    onReminderEnabledChange = { reminderEnabled = it },
                    reminderHour = hour,
                    reminderMinute = minute,
                    reminderSecond = second,
                    onExactTimeChange = { h, m, s, _ ->
                        hour = h
                        minute = m
                        second = s
                    },
                    reminderEpochDay = JalaliCalendar.todayEpochDay(),
                    onEpochDayChange = {},
                    isRepeatingDaily = true,
                    onRepeatingDailyChange = null,
                    showDateSelector = false,
                    alarmSoundKey = alarmSoundKey,
                    alarmSoundUri = alarmSoundUri,
                    onAlarmSoundChange = { key, uri ->
                        alarmSoundKey = key
                        alarmSoundUri = uri
                    },
                    usePersianDigits = usePersianDigits,
                    itemTitlePreview = title
                )

                if (existingRoutine == null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            FormOutlinedInput(value = newStepText, onValueChange = { newStepText = it }, label = "مرحله جدید")
                        }
                        Surface(
                            onClick = {
                                if (newStepText.isNotBlank()) {
                                    steps.add(newStepText.trim() to 10)
                                    newStepText = ""
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = accent.primary,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Add, contentDescription = "افزودن مرحله", tint = Color.White)
                            }
                        }
                    }

                    steps.forEachIndexed { idx, (stepName, mins) ->
                        Text(
                            text = "${PersianTextUtils.formatInt(idx + 1, usePersianDigits)}. $stepName (${PersianTextUtils.formatInt(mins, usePersianDigits)} دقیقه)",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (title.isBlank()) return@TextButton
                    if (newStepText.isNotBlank()) {
                        steps.add(newStepText.trim() to 10)
                        newStepText = ""
                    }
                    onSave(
                        title.trim(),
                        description,
                        hour,
                        minute,
                        second,
                        reminderEnabled,
                        alarmSoundKey,
                        alarmSoundUri,
                        steps.toList()
                    )
                },
                modifier = Modifier.testTag("routine_save_button")
            ) {
                Text("ثبت روتین", color = accent.primary, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("انصراف", color = TextSecondary)
            }
        }
    )
}

@Composable
private fun AddRoutineStepDialog(
    onAdd: (String, Int) -> Unit,
    onDismiss: () -> Unit
) {
    val accent = LocalAccentTheme.current
    var stepTitle by remember { mutableStateOf("") }
    var durationText by remember { mutableStateOf("10") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DarkSurfaceElevated,
        title = { Text("افزودن مرحله به روتین", color = TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FormOutlinedInput(value = stepTitle, onValueChange = { stepTitle = it }, label = "عنوان مرحله")
                FormOutlinedInput(value = durationText, onValueChange = { durationText = it }, label = "مدت زمان (دقیقه)")
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val mins = PersianTextUtils.toEnglishDigits(durationText).toIntOrNull() ?: 10
                onAdd(stepTitle, mins)
            }) {
                Text("افزودن", color = accent.primary, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("انصراف", color = TextSecondary)
            }
        }
    )
}
