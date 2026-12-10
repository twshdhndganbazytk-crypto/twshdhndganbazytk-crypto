package com.example.features.activities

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
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.components.CategoryPickerDialog
import com.example.components.FormBottomActionBar
import com.example.components.FormOutlinedInput
import com.example.components.FormSelectorCard
import com.example.components.JalaliDatePickerDialog
import com.example.components.PastAlarmTimeConfirmationDialog
import com.example.components.PersianExactTimePickerDialog
import com.example.components.SubScreenTopBar
import com.example.components.Tak1ReminderSection
import com.example.data.local.entity.ActivityTaskEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.GoalEntity
import com.example.domain.PriorityLevel
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceElevated
import com.example.ui.theme.LocalAccentTheme
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.utilities.JalaliCalendar
import com.example.utilities.PersianTextUtils

@Composable
fun ActivityFormScreen(
    existingActivity: ActivityTaskEntity?,
    initialEpochDay: Long,
    initialGoalId: Long?,
    categories: List<CategoryEntity>,
    goals: List<GoalEntity>,
    usePersianDigits: Boolean,
    defaultAlarmSoundKey: String = "DEFAULT_ALARM",
    defaultAlarmSoundUri: String? = null,
    onSave: (
        activityId: Long?,
        title: String,
        description: String,
        categoryId: Long?,
        goalId: Long?,
        dateEpochDay: Long,
        startTimeMinutes: Int?,
        durationMinutes: Int,
        priority: Int,
        reminderEnabled: Boolean,
        reminderHour: Int,
        reminderMinute: Int,
        reminderSecond: Int,
        reminderEpochDay: Long?,
        alarmSoundKey: String,
        alarmSoundUri: String?
    ) -> Unit,
    onCancel: () -> Unit
) {
    val accent = LocalAccentTheme.current
    var title by remember { mutableStateOf(existingActivity?.title ?: "") }
    var description by remember { mutableStateOf(existingActivity?.description ?: "") }
    var selectedCategoryId by remember { mutableStateOf(existingActivity?.categoryId) }
    var selectedGoalId by remember { mutableStateOf(existingActivity?.goalId ?: initialGoalId) }
    var dateEpochDay by remember { mutableLongStateOf(existingActivity?.dateEpochDay ?: initialEpochDay) }
    var startTimeMinutes by remember { mutableStateOf(existingActivity?.startTimeMinutes) }
    var durationMinutes by remember { mutableIntStateOf(existingActivity?.durationMinutes ?: 30) }
    var priority by remember { mutableIntStateOf(existingActivity?.priority ?: PriorityLevel.MEDIUM.value) }
    var reminderEnabled by remember { mutableStateOf(existingActivity?.reminderEnabled ?: false) }
    var reminderHour by remember { mutableIntStateOf(existingActivity?.reminderHour ?: 9) }
    var reminderMinute by remember { mutableIntStateOf(existingActivity?.reminderMinute ?: 0) }
    var reminderSecond by remember { mutableIntStateOf(existingActivity?.reminderSecond ?: 0) }
    var reminderEpochDay by remember {
        mutableLongStateOf(existingActivity?.reminderEpochDay ?: existingActivity?.dateEpochDay ?: initialEpochDay)
    }
    var customReminderDateSet by remember { mutableStateOf(existingActivity?.reminderEpochDay != null) }
    var alarmSoundKey by remember { mutableStateOf(existingActivity?.alarmSoundKey ?: defaultAlarmSoundKey) }
    var alarmSoundUri by remember { mutableStateOf(existingActivity?.alarmSoundUri ?: defaultAlarmSoundUri) }
    var showMore by remember { mutableStateOf(existingActivity != null || initialGoalId != null) }

    LaunchedEffect(existingActivity?.id) {
        if (existingActivity != null) {
            title = existingActivity.title
            description = existingActivity.description
            selectedCategoryId = existingActivity.categoryId
            selectedGoalId = existingActivity.goalId
            dateEpochDay = existingActivity.dateEpochDay
            startTimeMinutes = existingActivity.startTimeMinutes
            durationMinutes = existingActivity.durationMinutes
            priority = existingActivity.priority
            reminderEnabled = existingActivity.reminderEnabled
            reminderHour = existingActivity.reminderHour
            reminderMinute = existingActivity.reminderMinute
            reminderSecond = existingActivity.reminderSecond
            reminderEpochDay = existingActivity.reminderEpochDay ?: existingActivity.dateEpochDay
            customReminderDateSet = existingActivity.reminderEpochDay != null
            alarmSoundKey = existingActivity.alarmSoundKey
            alarmSoundUri = existingActivity.alarmSoundUri
        }
    }

    var showCategoryDialog by remember { mutableStateOf(false) }
    var showDateDialog by remember { mutableStateOf(false) }
    var showStartTimeDialog by remember { mutableStateOf(false) }
    var showGoalDialog by remember { mutableStateOf(false) }
    var showPastTimeWarningDialog by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val categoryName = categories.firstOrNull { it.id == selectedCategoryId }?.name ?: "انتخاب"
    val goalName = goals.firstOrNull { it.id == selectedGoalId }?.title ?: "انتخاب"

    fun submitActivity(finalDateEpochDay: Long, finalReminderEpochDay: Long) {
        onSave(
            existingActivity?.id,
            title.trim(),
            description,
            selectedCategoryId,
            selectedGoalId,
            finalDateEpochDay,
            startTimeMinutes,
            durationMinutes,
            priority,
            reminderEnabled,
            reminderHour,
            reminderMinute,
            reminderSecond,
            if (reminderEnabled) finalReminderEpochDay else null,
            alarmSoundKey,
            alarmSoundUri
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .navigationBarsPadding()
    ) {
        SubScreenTopBar(
            title = if (existingActivity == null) "ساخت فعالیت جدید" else "ویرایش فعالیت",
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
                onValueChange = {
                    title = it
                    validationError = null
                },
                label = "عنوان فعالیت",
                placeholder = "مثلاً: تمرین مکالمه انگلیسی",
                testTag = "activity_title_input"
            )

            validationError?.let { err ->
                Text(
                    text = err,
                    color = com.example.ui.theme.DangerRed,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            FormSelectorCard(
                icon = Icons.Filled.GridView,
                label = "دسته بندی",
                pillText = categoryName,
                onClick = { showCategoryDialog = true }
            )

            FormSelectorCard(
                icon = Icons.Filled.Event,
                label = "تاریخ انجام",
                pillText = JalaliCalendar.formatEpochDayLabel(dateEpochDay, usePersianDigits),
                onClick = { showDateDialog = true }
            )

            FormSelectorCard(
                icon = Icons.Filled.AccessTime,
                label = "ساعت شروع",
                pillText = startTimeMinutes?.let {
                    PersianTextUtils.formatTimeFromMinutes(it, usePersianDigits)
                } ?: "انتخاب",
                onClick = { showStartTimeDialog = true }
            )

            FormSelectorCard(
                icon = Icons.Filled.Flag,
                label = "اولویت",
                pillText = PriorityLevel.fromValue(priority).persianLabel,
                onClick = {
                    val levels = PriorityLevel.entries
                    val next = levels[(levels.indexOfFirst { it.value == priority } + 1) % levels.size]
                    priority = next.value
                }
            )

            Tak1ReminderSection(
                testTagPrefix = "activity",
                selectorCardTestTag = "activity_reminder_selector",
                reminderEnabled = reminderEnabled,
                onReminderEnabledChange = { reminderEnabled = it },
                reminderHour = reminderHour,
                reminderMinute = reminderMinute,
                reminderSecond = reminderSecond,
                onExactTimeChange = { h, m, s, _ ->
                    reminderHour = h
                    reminderMinute = m
                    reminderSecond = s
                },
                reminderEpochDay = reminderEpochDay,
                onEpochDayChange = {
                    reminderEpochDay = it
                    customReminderDateSet = true
                },
                isRepeatingDaily = false,
                onRepeatingDailyChange = null,
                showDateSelector = true,
                alarmSoundKey = alarmSoundKey,
                alarmSoundUri = alarmSoundUri,
                onAlarmSoundChange = { key, uri ->
                    alarmSoundKey = key
                    alarmSoundUri = uri
                },
                usePersianDigits = usePersianDigits,
                itemTitlePreview = title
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
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    FormSelectorCard(
                        icon = Icons.Filled.TrackChanges,
                        label = "اتصال به هدف",
                        pillText = goalName,
                        onClick = { showGoalDialog = true }
                    )
                    FormOutlinedInput(
                        value = description,
                        onValueChange = { description = it },
                        label = "یادداشت و جزئیات",
                        singleLine = false,
                        minLines = 2
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = DarkSurface,
                modifier = Modifier.fillMaxWidth()
            ) {
                val dateTxt = JalaliCalendar.formatEpochDayLabel(dateEpochDay, usePersianDigits)
                val timeTxt = startTimeMinutes?.let { " • شروع ${PersianTextUtils.formatTimeFromMinutes(it, usePersianDigits)}" }.orEmpty()
                val alarmTxt = if (reminderEnabled) {
                    " • زنگ ${JalaliCalendar.formatEpochDayLabel(reminderEpochDay, usePersianDigits)} ساعت ${PersianTextUtils.formatSmartExactTime(reminderHour, reminderMinute, reminderSecond, usePersianDigits)}"
                } else {
                    " • بدون زنگ یادآور"
                }
                Text(
                    text = "خلاصه ثبت: ${title.trim().ifBlank { "فعالیت جدید" }} ($dateTxt$timeTxt$alarmTxt)",
                    style = MaterialTheme.typography.bodySmall,
                    color = accent.primary,
                    modifier = Modifier.padding(12.dp)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        FormBottomActionBar(
            onSubmit = {
                if (title.isBlank()) {
                    validationError = "لطفاً عنوان فعالیت را وارد کنید."
                    return@FormBottomActionBar
                }
                val isToday = reminderEpochDay == JalaliCalendar.todayEpochDay()
                val scheduledMillis = JalaliCalendar.millisAtDateAndTime(
                    epochDay = reminderEpochDay,
                    hour = reminderHour,
                    minute = reminderMinute,
                    second = reminderSecond
                )
                if (reminderEnabled && isToday && scheduledMillis <= System.currentTimeMillis()) {
                    showPastTimeWarningDialog = true
                } else {
                    submitActivity(dateEpochDay, reminderEpochDay)
                }
            },
            onCancel = onCancel
        )
    }

    if (showPastTimeWarningDialog) {
        PastAlarmTimeConfirmationDialog(
            hour = reminderHour,
            minute = reminderMinute,
            second = reminderSecond,
            usePersianDigits = usePersianDigits,
            onMoveToTomorrowAndSave = {
                showPastTimeWarningDialog = false
                val tomorrow = reminderEpochDay + 1L
                val nextActivityDay = if (dateEpochDay == JalaliCalendar.todayEpochDay()) tomorrow else dateEpochDay
                submitActivity(nextActivityDay, tomorrow)
            },
            onEditTime = { showPastTimeWarningDialog = false }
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
            initialEpochDay = dateEpochDay,
            usePersianDigits = usePersianDigits,
            onDateSelected = {
                dateEpochDay = it
                if (!customReminderDateSet) {
                    reminderEpochDay = it
                }
                showDateDialog = false
            },
            onDismiss = { showDateDialog = false }
        )
    }

    if (showStartTimeDialog) {
        val initH = (startTimeMinutes ?: 540) / 60
        val initM = (startTimeMinutes ?: 540) % 60
        PersianExactTimePickerDialog(
            initialHour = initH,
            initialMinute = initM,
            initialSecond = 0,
            showSeconds = false,
            usePersianDigits = usePersianDigits,
            onExactTimeSelected = { h, m, _, shiftNextDay ->
                startTimeMinutes = h * 60 + m
                if (shiftNextDay) {
                    dateEpochDay += 1L
                    if (!customReminderDateSet) reminderEpochDay = dateEpochDay
                }
                showStartTimeDialog = false
            },
            onDismiss = { showStartTimeDialog = false }
        )
    }

    if (showGoalDialog) {
        AlertDialog(
            onDismissRequest = { showGoalDialog = false },
            containerColor = DarkSurfaceElevated,
            title = { Text("اتصال به هدف", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        onClick = {
                            selectedGoalId = null
                            showGoalDialog = false
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = DarkSurface
                    ) {
                        Text("بدون هدف مرتبط", color = TextSecondary, modifier = Modifier.fillMaxWidth().padding(12.dp))
                    }
                    goals.filter { it.status != "ARCHIVED" }.forEach { g ->
                        Surface(
                            onClick = {
                                selectedGoalId = g.id
                                showGoalDialog = false
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selectedGoalId == g.id) accent.pillBg else DarkSurface
                        ) {
                            Text(g.title, color = TextPrimary, modifier = Modifier.fillMaxWidth().padding(12.dp))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showGoalDialog = false }) {
                    Text("بستن", color = accent.primary)
                }
            }
        )
    }
}
