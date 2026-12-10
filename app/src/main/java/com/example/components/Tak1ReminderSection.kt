package com.example.components

import android.Manifest
import android.app.Activity
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.notifications.AlarmPermissionHelper
import com.example.notifications.AlarmSoundCatalog
import com.example.notifications.AlarmSoundOption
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Tak1ReminderSection(
    testTagPrefix: String,
    reminderEnabled: Boolean,
    onReminderEnabledChange: (Boolean) -> Unit,
    reminderHour: Int,
    reminderMinute: Int,
    reminderSecond: Int,
    onExactTimeChange: (hour: Int, minute: Int, second: Int, shiftToNextDay: Boolean) -> Unit,
    reminderEpochDay: Long,
    onEpochDayChange: (Long) -> Unit,
    isRepeatingDaily: Boolean,
    onRepeatingDailyChange: ((Boolean) -> Unit)? = null,
    showDateSelector: Boolean = true,
    alarmSoundKey: String,
    alarmSoundUri: String?,
    onAlarmSoundChange: (soundKey: String, soundUri: String?) -> Unit,
    usePersianDigits: Boolean = true,
    itemTitlePreview: String = "",
    selectorCardTestTag: String = "${testTagPrefix}_reminder_selector"
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val accent = LocalAccentTheme.current

    var showTimeDialog by remember { mutableStateOf(false) }
    var showDateDialog by remember { mutableStateOf(false) }
    var showSoundDialog by remember { mutableStateOf(false) }
    var permissionStatus by remember { mutableStateOf(AlarmPermissionHelper.inspect(context)) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        permissionStatus = AlarmPermissionHelper.inspect(context)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissionStatus = AlarmPermissionHelper.inspect(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val soundLabel = remember(alarmSoundKey, alarmSoundUri) {
        AlarmSoundCatalog.resolveLabel(context, alarmSoundKey, alarmSoundUri)
    }
    val timeDisplayText = PersianTextUtils.formatSmartExactTime(
        hour = reminderHour,
        minute = reminderMinute,
        second = reminderSecond,
        usePersianDigits = usePersianDigits
    )

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Main "یادآوری" card preserving the exact visual hierarchy from the screenshot
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = DarkSurface,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(selectorCardTestTag)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (!reminderEnabled) {
                            onReminderEnabledChange(true)
                        }
                        showTimeDialog = true
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Alarm,
                    contentDescription = "یادآوری",
                    tint = accent.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "یادآوری",
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextPrimary
                    )
                    Text(
                        text = if (reminderEnabled) {
                            val freqText = if (isRepeatingDaily) "هر روز" else JalaliCalendar.formatEpochDayLabel(reminderEpochDay, usePersianDigits)
                            "$freqText • ساعت $timeDisplayText"
                        } else {
                            "برای زنگ هشدار سر ساعت، کلید را روشن کنید"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (reminderEnabled) accent.primary else TextSecondary
                    )
                }
                Surface(
                    onClick = {
                        if (!reminderEnabled) onReminderEnabledChange(true)
                        showTimeDialog = true
                    },
                    shape = RoundedCornerShape(10.dp),
                    color = accent.pillBg,
                    modifier = Modifier.testTag("${testTagPrefix}_reminder_time_pill")
                ) {
                    Text(
                        text = if (reminderEnabled) timeDisplayText else PersianTextUtils.formatInt(0, usePersianDigits),
                        style = MaterialTheme.typography.labelLarge,
                        color = accent.primary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = reminderEnabled,
                    onCheckedChange = { enabled ->
                        onReminderEnabledChange(enabled)
                        permissionStatus = AlarmPermissionHelper.inspect(context)
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = accent.primary,
                        checkedTrackColor = accent.pillBg,
                        uncheckedThumbColor = TextSecondary,
                        uncheckedTrackColor = DarkSurfaceElevated
                    ),
                    modifier = Modifier.testTag("${testTagPrefix}_reminder_switch")
                )
            }
        }

        AnimatedVisibility(visible = reminderEnabled) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = DarkSurface,
                border = BorderStroke(1.dp, accent.primary.copy(alpha = 0.25f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${testTagPrefix}_reminder_details_panel")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Time + Date row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            onClick = { showTimeDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            color = DarkSurfaceElevated,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("${testTagPrefix}_pick_exact_time_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Filled.AccessTime, contentDescription = null, tint = accent.primary, modifier = Modifier.size(18.dp))
                                Column {
                                    Text("ساعت و ثانیه", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                    Text(
                                        text = PersianTextUtils.formatTimeWithSeconds(
                                            reminderHour,
                                            reminderMinute,
                                            reminderSecond,
                                            usePersianDigits
                                        ),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        if (showDateSelector) {
                            Surface(
                                onClick = { showDateDialog = true },
                                shape = RoundedCornerShape(12.dp),
                                color = DarkSurfaceElevated,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("${testTagPrefix}_pick_reminder_date_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Filled.Event, contentDescription = null, tint = accent.primary, modifier = Modifier.size(18.dp))
                                    Column {
                                        Text(
                                            text = if (isRepeatingDaily) "تاریخ شروع" else "تاریخ زنگ",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary
                                        )
                                        Text(
                                            text = JalaliCalendar.formatEpochDayLabel(reminderEpochDay, usePersianDigits),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Optional one-time vs daily repeat mode
                    if (onRepeatingDailyChange != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = !isRepeatingDaily,
                                onClick = { onRepeatingDailyChange(false) },
                                label = { Text("یک‌بار در تاریخ مشخص") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent.pillBg,
                                    selectedLabelColor = accent.primary,
                                    labelColor = TextSecondary
                                ),
                                modifier = Modifier.testTag("${testTagPrefix}_repeat_once_chip")
                            )
                            FilterChip(
                                selected = isRepeatingDaily,
                                onClick = { onRepeatingDailyChange(true) },
                                label = { Text("تکرار روزانه") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent.pillBg,
                                    selectedLabelColor = accent.primary,
                                    labelColor = TextSecondary
                                ),
                                modifier = Modifier.testTag("${testTagPrefix}_repeat_daily_chip")
                            )
                        }
                    }

                    // Alarm Sound Picker row
                    Surface(
                        onClick = { showSoundDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        color = DarkSurfaceElevated,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("${testTagPrefix}_alarm_sound_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Filled.MusicNote, contentDescription = null, tint = accent.primary, modifier = Modifier.size(18.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("صدای زنگ هشدار", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                Text(soundLabel, style = MaterialTheme.typography.bodySmall, color = TextPrimary, fontWeight = FontWeight.Medium)
                            }
                            Text("تغییر", style = MaterialTheme.typography.labelMedium, color = accent.primary)
                        }
                    }

                    // Schedule review card
                    val reviewTitle = itemTitlePreview.trim().ifBlank { "مورد ثبتی" }
                    val scheduleMillis = JalaliCalendar.millisAtDateAndTime(
                        epochDay = reminderEpochDay,
                        hour = reminderHour,
                        minute = reminderMinute,
                        second = reminderSecond
                    )
                    val today = JalaliCalendar.todayEpochDay()
                    val dailyNextHint = if (isRepeatingDaily && scheduleMillis <= System.currentTimeMillis()) {
                        " (چون ساعت امروز گذشته، اولین زنگ فردا به صدا درمی‌آید)"
                    } else {
                        ""
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = accent.pillBg.copy(alpha = 0.45f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("${testTagPrefix}_alarm_review_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "برنامه زنگ «$reviewTitle»: " +
                                    (if (isRepeatingDaily) "هر روز " else if (reminderEpochDay == today) "امروز " else "${JalaliCalendar.formatEpochDayWithWeekday(reminderEpochDay, usePersianDigits)} ") +
                                    "ساعت ${PersianTextUtils.formatTimeWithSeconds(reminderHour, reminderMinute, reminderSecond, usePersianDigits)}$dailyNextHint",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "پخش آفلاین زنگ پیوسته ($soundLabel) همراه با اعلان فوری و دکمه‌های «توقف» و «تعویق ۵ دقیقه‌ای».",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }

                    // System permission inspection & quick repair banner
                    if (permissionStatus.hasAnyIssue) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = WarningOrange.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, WarningOrange.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("${testTagPrefix}_alarm_permission_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = WarningOrange, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = "هشدار مجوز سیستم برای زنگ دقیق",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = WarningOrange,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = permissionStatus.toPersianStatusSummary(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPrimary
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (!permissionStatus.notificationsAllowed) {
                                        OutlinedButton(
                                            onClick = {
                                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                                } else {
                                                    runCatching {
                                                        context.startActivity(AlarmPermissionHelper.createNotificationSettingsIntent(context))
                                                    }
                                                }
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.testTag("${testTagPrefix}_grant_notif_button")
                                        ) {
                                            Text("فعال‌سازی اعلان", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    if (!permissionStatus.exactAlarmAllowed) {
                                        OutlinedButton(
                                            onClick = {
                                                runCatching {
                                                    context.startActivity(AlarmPermissionHelper.createExactAlarmSettingsIntent(context))
                                                }
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.testTag("${testTagPrefix}_grant_exact_alarm_button")
                                        ) {
                                            Text("مجوز آلارم دقیق", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    if (!permissionStatus.batteryOptimizationIgnored) {
                                        OutlinedButton(
                                            onClick = {
                                                runCatching {
                                                    context.startActivity(AlarmPermissionHelper.createBatteryOptimizationSettingsIntent(context))
                                                }
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.testTag("${testTagPrefix}_battery_opt_button")
                                        ) {
                                            Text("بهینه‌سازی باتری", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.testTag("${testTagPrefix}_alarm_permissions_ok")
                        ) {
                            Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(16.dp))
                            Text(
                                text = "مجوز اعلان و زمان‌بندی دقیق روی دستگاه فعال است ✓",
                                style = MaterialTheme.typography.labelSmall,
                                color = SuccessGreen
                            )
                        }
                    }
                }
            }
        }
    }

    if (showTimeDialog) {
        PersianExactTimePickerDialog(
            initialHour = reminderHour,
            initialMinute = reminderMinute,
            initialSecond = reminderSecond,
            showSeconds = true,
            usePersianDigits = usePersianDigits,
            onExactTimeSelected = { h, m, s, shiftDay ->
                onReminderEnabledChange(true)
                onExactTimeChange(h, m, s, shiftDay)
                if (shiftDay) {
                    onEpochDayChange(reminderEpochDay + 1L)
                }
                showTimeDialog = false
            },
            onDismiss = { showTimeDialog = false }
        )
    }

    if (showDateDialog) {
        JalaliDatePickerDialog(
            initialEpochDay = reminderEpochDay,
            usePersianDigits = usePersianDigits,
            onDateSelected = { chosenDay ->
                onEpochDayChange(chosenDay)
                showDateDialog = false
            },
            onDismiss = { showDateDialog = false }
        )
    }

    if (showSoundDialog) {
        AlarmSoundPickerDialog(
            selectedSoundKey = alarmSoundKey,
            selectedSoundUri = alarmSoundUri,
            onSoundSelected = { key, uri ->
                onAlarmSoundChange(key, uri)
                showSoundDialog = false
            },
            onDismiss = { showSoundDialog = false }
        )
    }
}

@Composable
fun AlarmSoundPickerDialog(
    selectedSoundKey: String,
    selectedSoundUri: String?,
    onSoundSelected: (soundKey: String, soundUri: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val accent = LocalAccentTheme.current

    val ringtonePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val pickedUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            if (pickedUri != null) {
                onSoundSelected(AlarmSoundOption.CUSTOM_URI.key, pickedUri.toString())
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DarkSurfaceElevated,
        title = {
            Text(
                text = "انتخاب صدای زنگ هشدار",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    AlarmSoundOption.DEFAULT_ALARM,
                    AlarmSoundOption.RINGTONE,
                    AlarmSoundOption.NOTIFICATION
                ).forEach { option ->
                    val selected = selectedSoundKey.equals(option.key, ignoreCase = true)
                    Surface(
                        onClick = { onSoundSelected(option.key, null) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) accent.pillBg else DarkSurface
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(option.persianLabel, color = TextPrimary, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(option.description, color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                            }
                            if (selected) {
                                Icon(Icons.Filled.Check, contentDescription = null, tint = accent.primary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                val customSelected = selectedSoundKey.equals(AlarmSoundOption.CUSTOM_URI.key, ignoreCase = true)
                val customTitle = if (customSelected && !selectedSoundUri.isNullOrBlank()) {
                    AlarmSoundCatalog.resolveLabel(context, selectedSoundKey, selectedSoundUri)
                } else {
                    "انتخاب آهنگ یا زنگ دلخواه از لیست گوشی"
                }
                Surface(
                    onClick = {
                        runCatching {
                            ringtonePickerLauncher.launch(
                                AlarmSoundCatalog.buildRingtonePickerIntent(selectedSoundUri)
                            )
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = if (customSelected) accent.pillBg else DarkSurface,
                    border = BorderStroke(1.dp, DarkDivider)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.MusicNote, contentDescription = null, tint = accent.primary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(AlarmSoundOption.CUSTOM_URI.persianLabel, color = TextPrimary, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(customTitle, color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                        }
                        if (customSelected) {
                            Icon(Icons.Filled.Check, contentDescription = null, tint = accent.primary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("بستن", color = accent.primary)
            }
        }
    )
}

@Composable
fun PastAlarmTimeConfirmationDialog(
    hour: Int,
    minute: Int,
    second: Int,
    usePersianDigits: Boolean,
    onMoveToTomorrowAndSave: () -> Unit,
    onEditTime: () -> Unit
) {
    val accent = LocalAccentTheme.current
    val timeText = PersianTextUtils.formatSmartExactTime(hour, minute, second, usePersianDigits)
    AlertDialog(
        onDismissRequest = onEditTime,
        containerColor = DarkSurfaceElevated,
        title = {
            Text(
                text = "آیا منظورتان فرداست؟",
                color = TextPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = "زمان انتخاب‌شده ($timeText) برای امروز گذشته است. آیا می‌خواهید این یادآور و زنگ هشدار برای فردا ثبت شود یا زمان را ویرایش می‌کنید؟",
                color = TextSecondary
            )
        },
        confirmButton = {
            TextButton(
                onClick = onMoveToTomorrowAndSave,
                modifier = Modifier.testTag("past_time_move_tomorrow_button")
            ) {
                Text("انتقال به فردا و ثبت", color = accent.primary, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onEditTime,
                modifier = Modifier.testTag("past_time_edit_button")
            ) {
                Text("ویرایش زمان", color = TextSecondary)
            }
        }
    )
}
