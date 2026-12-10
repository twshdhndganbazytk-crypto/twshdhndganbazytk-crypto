package com.example.features.habits

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.components.CategoryPickerDialog
import com.example.components.FormBottomActionBar
import com.example.components.FormOutlinedInput
import com.example.components.FormSelectorCard
import com.example.components.JalaliDatePickerDialog
import com.example.components.PersianTimePickerDialog
import com.example.components.SubScreenTopBar
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.HabitEntity
import com.example.domain.HabitFrequency
import com.example.domain.HabitStatus
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.LocalAccentTheme
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.utilities.JalaliCalendar
import com.example.utilities.PersianTextUtils

@Composable
fun HabitFormScreen(
    existingHabit: HabitEntity?,
    categories: List<CategoryEntity>,
    usePersianDigits: Boolean,
    onSave: (
        habitId: Long?,
        title: String,
        description: String,
        categoryId: Long?,
        frequencyType: String,
        targetDaysPerWeek: Int,
        startEpochDay: Long,
        status: String,
        reminderEnabled: Boolean,
        reminderHour: Int,
        reminderMinute: Int
    ) -> Unit,
    onCancel: () -> Unit
) {
    val accent = LocalAccentTheme.current
    var title by remember { mutableStateOf(existingHabit?.title ?: "") }
    var description by remember { mutableStateOf(existingHabit?.description ?: "") }
    var selectedCategoryId by remember { mutableStateOf(existingHabit?.categoryId) }
    var frequencyType by remember { mutableStateOf(existingHabit?.frequencyType ?: HabitFrequency.DAILY.key) }
    var targetDaysPerWeek by remember { mutableIntStateOf(existingHabit?.targetDaysPerWeek ?: 7) }
    var startEpochDay by remember { mutableLongStateOf(existingHabit?.startEpochDay ?: JalaliCalendar.todayEpochDay()) }
    var status by remember { mutableStateOf(existingHabit?.status ?: HabitStatus.ACTIVE.key) }
    var reminderEnabled by remember { mutableStateOf(existingHabit?.reminderEnabled ?: false) }
    var reminderHour by remember { mutableIntStateOf(existingHabit?.reminderHour ?: 8) }
    var reminderMinute by remember { mutableIntStateOf(existingHabit?.reminderMinute ?: 30) }
    var showMore by remember { mutableStateOf(existingHabit != null) }

    LaunchedEffect(existingHabit?.id) {
        if (existingHabit != null) {
            title = existingHabit.title
            description = existingHabit.description
            selectedCategoryId = existingHabit.categoryId
            frequencyType = existingHabit.frequencyType
            targetDaysPerWeek = existingHabit.targetDaysPerWeek
            startEpochDay = existingHabit.startEpochDay
            status = existingHabit.status
            reminderEnabled = existingHabit.reminderEnabled
            reminderHour = existingHabit.reminderHour
            reminderMinute = existingHabit.reminderMinute
        }
    }

    var showCategoryDialog by remember { mutableStateOf(false) }
    var showDateDialog by remember { mutableStateOf(false) }
    var showTimeDialog by remember { mutableStateOf(false) }

    val selectedCategoryName = categories.firstOrNull { it.id == selectedCategoryId }?.name ?: "انتخاب"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .navigationBarsPadding()
    ) {
        SubScreenTopBar(
            title = if (existingHabit == null) "ساخت عادت جدید" else "ویرایش عادت",
            onBack = onCancel
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            FormOutlinedInput(
                value = title,
                onValueChange = { title = it },
                label = "عنوان عادت",
                placeholder = "مثلاً: ۲۰ دقیقه مطالعه روزانه",
                testTag = "habit_title_input"
            )

            FormSelectorCard(
                icon = Icons.Filled.GridView,
                label = "دسته بندی",
                pillText = selectedCategoryName,
                onClick = { showCategoryDialog = true }
            )

            FormSelectorCard(
                icon = Icons.Filled.Repeat,
                label = "تناوب انجام",
                pillText = HabitFrequency.fromKey(frequencyType).persianLabel,
                onClick = {
                    val entries = HabitFrequency.entries
                    val next = entries[(entries.indexOfFirst { it.key == frequencyType } + 1) % entries.size]
                    frequencyType = next.key
                    targetDaysPerWeek = when (next) {
                        HabitFrequency.DAILY -> 7
                        HabitFrequency.WEEKLY -> 1
                        HabitFrequency.CUSTOM -> 3
                    }
                }
            )

            FormSelectorCard(
                icon = Icons.Filled.Event,
                label = "تاریخ شروع",
                pillText = JalaliCalendar.formatEpochDayLabel(startEpochDay, usePersianDigits),
                onClick = { showDateDialog = true }
            )

            FormSelectorCard(
                icon = Icons.Filled.Alarm,
                label = "یادآوری",
                pillText = if (reminderEnabled) {
                    PersianTextUtils.formatTime(reminderHour, reminderMinute, usePersianDigits)
                } else {
                    PersianTextUtils.formatInt(0, usePersianDigits)
                },
                onClick = { showTimeDialog = true }
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("تنظیمات بیشتر", style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
                Switch(
                    checked = showMore,
                    onCheckedChange = { showMore = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = accent.primary,
                        checkedTrackColor = accent.pillBg,
                        uncheckedThumbColor = TextSecondary,
                        uncheckedTrackColor = DarkSurface
                    )
                )
            }

            AnimatedVisibility(visible = showMore) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = DarkSurface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FormOutlinedInput(
                            value = description,
                            onValueChange = { description = it },
                            label = "توضیحات عادت",
                            singleLine = false,
                            minLines = 2
                        )
                        Text("وضعیت", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(HabitStatus.ACTIVE, HabitStatus.NOT_STARTED).forEach { st ->
                                FilterChip(
                                    selected = status == st.key,
                                    onClick = { status = st.key },
                                    label = { Text(st.persianTitle) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = accent.pillBg,
                                        selectedLabelColor = accent.primary,
                                        labelColor = TextSecondary
                                    )
                                )
                            }
                        }
                        if (reminderEnabled) {
                            Surface(
                                onClick = { reminderEnabled = false },
                                shape = RoundedCornerShape(8.dp),
                                color = accent.pillBg
                            ) {
                                Text(
                                    text = "غیرفعال‌سازی یادآور",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent.primary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = DarkSurface,
                modifier = Modifier.fillMaxWidth()
            ) {
                val freqTxt = HabitFrequency.fromKey(frequencyType).persianLabel
                val alarmTxt = if (reminderEnabled) {
                    "یادآور ساعت ${PersianTextUtils.formatTime(reminderHour, reminderMinute, usePersianDigits)}"
                } else {
                    "بدون یادآور"
                }
                Text(
                    text = "خلاصه عادت: ${title.trim().ifBlank { "عادت جدید" }} • $freqTxt • $alarmTxt",
                    style = MaterialTheme.typography.bodySmall,
                    color = accent.primary,
                    modifier = Modifier.padding(12.dp)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        FormBottomActionBar(
            onSubmit = {
                if (title.isBlank()) return@FormBottomActionBar
                onSave(
                    existingHabit?.id,
                    title.trim(),
                    description,
                    selectedCategoryId,
                    frequencyType,
                    targetDaysPerWeek,
                    startEpochDay,
                    status,
                    reminderEnabled,
                    reminderHour,
                    reminderMinute
                )
            },
            onCancel = onCancel
        )
    }

    if (showCategoryDialog) {
        CategoryPickerDialog(
            categories = categories,
            selectedCategoryId = selectedCategoryId,
            onSelect = {
                selectedCategoryId = it?.id
                showCategoryDialog = false
            },
            onDismiss = { showCategoryDialog = false }
        )
    }

    if (showDateDialog) {
        JalaliDatePickerDialog(
            initialEpochDay = startEpochDay,
            usePersianDigits = usePersianDigits,
            onDateSelected = {
                startEpochDay = it
                showDateDialog = false
            },
            onDismiss = { showDateDialog = false }
        )
    }

    if (showTimeDialog) {
        PersianTimePickerDialog(
            initialHour = reminderHour,
            initialMinute = reminderMinute,
            usePersianDigits = usePersianDigits,
            onTimeSelected = { h, m ->
                reminderHour = h
                reminderMinute = m
                reminderEnabled = true
                showTimeDialog = false
            },
            onDismiss = { showTimeDialog = false }
        )
    }
}
