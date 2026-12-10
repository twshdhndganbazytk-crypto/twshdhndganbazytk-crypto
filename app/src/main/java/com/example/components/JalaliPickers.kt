package com.example.components

import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DarkDivider
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceElevated
import com.example.ui.theme.LocalAccentTheme
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.utilities.JalaliCalendar
import com.example.utilities.JalaliDate
import com.example.utilities.PersianTextUtils

@Composable
fun JalaliDatePickerDialog(
    initialEpochDay: Long,
    usePersianDigits: Boolean = true,
    onDateSelected: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val accent = LocalAccentTheme.current
    val initialJalali = remember(initialEpochDay) { JalaliCalendar.epochDayToJalali(initialEpochDay) }
    var currentYear by remember { mutableIntStateOf(initialJalali.year) }
    var currentMonth by remember { mutableIntStateOf(initialJalali.month) }
    var selectedDay by remember { mutableIntStateOf(initialJalali.day) }

    val daysInMonth = JalaliCalendar.daysInJalaliMonth(currentYear, currentMonth)
    val firstDayEpoch = JalaliCalendar.jalaliToEpochDay(JalaliDate(currentYear, currentMonth, 1))
    val firstWeekdayOffset = JalaliCalendar.epochDayToPersianWeekdayIndex(firstDayEpoch) // 0=Saturday .. 6=Friday
    val todayJalali = JalaliCalendar.epochDayToJalali(JalaliCalendar.todayEpochDay())

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DarkSurfaceElevated,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = {
                    if (currentMonth == 1) {
                        currentMonth = 12
                        currentYear--
                    } else {
                        currentMonth--
                    }
                    selectedDay = selectedDay.coerceAtMost(JalaliCalendar.daysInJalaliMonth(currentYear, currentMonth))
                }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "ماه قبل", tint = accent.primary)
                }
                Text(
                    text = "${JalaliCalendar.monthName(currentMonth)} ${PersianTextUtils.formatInt(currentYear, usePersianDigits)}",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = {
                    if (currentMonth == 12) {
                        currentMonth = 1
                        currentYear++
                    } else {
                        currentMonth++
                    }
                    selectedDay = selectedDay.coerceAtMost(JalaliCalendar.daysInJalaliMonth(currentYear, currentMonth))
                }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "ماه بعد", tint = accent.primary)
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    listOf("ش", "ی", "د", "س", "چ", "پ", "ج").forEach { w ->
                        Text(
                            text = w,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                val totalCells = firstWeekdayOffset + daysInMonth
                val rows = (totalCells + 6) / 7
                for (r in 0 until rows) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        for (c in 0 until 7) {
                            val cellIndex = r * 7 + c
                            val dayNum = cellIndex - firstWeekdayOffset + 1
                            if (dayNum in 1..daysInMonth) {
                                val isSelected = dayNum == selectedDay
                                val isToday = currentYear == todayJalali.year &&
                                    currentMonth == todayJalali.month &&
                                    dayNum == todayJalali.day
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp)
                                        .padding(2.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                isSelected -> accent.primary
                                                isToday -> accent.pillBg
                                                else -> Color.Transparent
                                            }
                                        )
                                        .clickable { selectedDay = dayNum },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = PersianTextUtils.formatInt(dayNum, usePersianDigits),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (isSelected) Color.White else if (isToday) accent.primary else TextPrimary,
                                        fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val chosen = JalaliCalendar.jalaliToEpochDay(JalaliDate(currentYear, currentMonth, selectedDay))
                onDateSelected(chosen)
            }) {
                Text("تایید", color = accent.primary, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = {
                    val today = JalaliCalendar.todayEpochDay()
                    onDateSelected(today)
                }) {
                    Text("امروز", color = TextSecondary)
                }
                TextButton(onClick = onDismiss) {
                    Text("انصراف", color = TextMuted)
                }
            }
        }
    )
}

sealed interface ExactTimeInputValidation {
    data class Valid(val hour: Int, val minute: Int, val second: Int) : ExactTimeInputValidation
    data class TwentyFourThirtyError(val suggestedMinute: Int, val suggestedSecond: Int) : ExactTimeInputValidation
    data class Invalid(val message: String) : ExactTimeInputValidation
}

fun validateTyped24HourTimeInput(rawInput: String): ExactTimeInputValidation {
    val normalized = PersianTextUtils.toEnglishDigits(rawInput)
        .replace('٫', ':')
        .replace('：', ':')
        .trim()
    if (normalized.isEmpty()) {
        return ExactTimeInputValidation.Invalid("لطفاً ساعت را در قالب ۲۴ ساعته مثل ۱۳:۳۰ یا ۲۳:۵۹:۴۵ وارد کنید.")
    }
    val parts = normalized.split(':')
    if (parts.size !in 2..3) {
        return ExactTimeInputValidation.Invalid("قالب زمان معتبر نیست؛ از فرمت ساعت:دقیقه (مثل ۰۸:۳۰) یا ساعت:دقیقه:ثانیه استفاده کنید.")
    }
    val h = parts[0].trim().toIntOrNull()
    val m = parts[1].trim().toIntOrNull()
    val s = if (parts.size == 3) parts[2].trim().toIntOrNull() else 0
    if (h == null || m == null || s == null) {
        return ExactTimeInputValidation.Invalid("فقط عدد و دو نقطه (:) مجاز است.")
    }
    if (h == 24) {
        val cleanM = m.coerceIn(0, 59)
        val cleanS = s.coerceIn(0, 59)
        return ExactTimeInputValidation.TwentyFourThirtyError(cleanM, cleanS)
    }
    if (h !in 0..23 || m !in 0..59 || s !in 0..59) {
        return ExactTimeInputValidation.Invalid("در سیستم ۲۴ ساعته، ساعت باید بین ۰ تا ۲۳ و دقیقه و ثانیه بین ۰ تا ۵۹ باشد.")
    }
    return ExactTimeInputValidation.Valid(h, m, s)
}

@Composable
fun PersianTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    usePersianDigits: Boolean = true,
    onTimeSelected: (Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    PersianExactTimePickerDialog(
        initialHour = initialHour,
        initialMinute = initialMinute,
        initialSecond = 0,
        showSeconds = false,
        usePersianDigits = usePersianDigits,
        onExactTimeSelected = { h, m, _, _ -> onTimeSelected(h, m) },
        onDismiss = onDismiss
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PersianExactTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    initialSecond: Int = 0,
    showSeconds: Boolean = true,
    usePersianDigits: Boolean = true,
    onExactTimeSelected: (hour: Int, minute: Int, second: Int, shiftToNextDay: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val accent = LocalAccentTheme.current
    var hour by remember { mutableIntStateOf(initialHour.coerceIn(0, 23)) }
    var minute by remember { mutableIntStateOf(initialMinute.coerceIn(0, 59)) }
    var second by remember { mutableIntStateOf(initialSecond.coerceIn(0, 59)) }
    var shiftToNextDay by remember { mutableStateOf(false) }

    var directInput by remember {
        mutableStateOf(
            if (showSeconds) {
                "%02d:%02d:%02d".format(initialHour.coerceIn(0, 23), initialMinute.coerceIn(0, 59), initialSecond.coerceIn(0, 59))
            } else {
                "%02d:%02d".format(initialHour.coerceIn(0, 23), initialMinute.coerceIn(0, 59))
            }
        )
    }
    var validationError by remember { mutableStateOf<String?>(null) }
    var twentyFourSuggestion by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    fun syncDirectInputFromSteppers(h: Int, m: Int, s: Int) {
        directInput = if (showSeconds || s > 0) {
            "%02d:%02d:%02d".format(h, m, s)
        } else {
            "%02d:%02d".format(h, m)
        }
        validationError = null
        twentyFourSuggestion = null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DarkSurfaceElevated,
        title = {
            Text(
                text = if (showSeconds) "انتخاب زمان دقیق (۲۴ ساعته)" else "انتخاب ساعت یادآوری",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (showSeconds) {
                        TimeStepperBox(
                            label = "ثانیه",
                            value = second,
                            usePersianDigits = usePersianDigits,
                            compact = true,
                            onIncrement = {
                                second = (second + 1) % 60
                                syncDirectInputFromSteppers(hour, minute, second)
                            },
                            onDecrement = {
                                second = (second - 1 + 60) % 60
                                syncDirectInputFromSteppers(hour, minute, second)
                            },
                            onIncrementFast = {
                                second = (second + 10) % 60
                                syncDirectInputFromSteppers(hour, minute, second)
                            },
                            onDecrementFast = {
                                second = (second - 10 + 60) % 60
                                syncDirectInputFromSteppers(hour, minute, second)
                            }
                        )
                        Text(":", style = MaterialTheme.typography.headlineSmall, color = accent.primary)
                    }
                    TimeStepperBox(
                        label = "دقیقه",
                        value = minute,
                        usePersianDigits = usePersianDigits,
                        compact = showSeconds,
                        onIncrement = {
                            minute = (minute + 1) % 60
                            syncDirectInputFromSteppers(hour, minute, second)
                        },
                        onDecrement = {
                            minute = (minute - 1 + 60) % 60
                            syncDirectInputFromSteppers(hour, minute, second)
                        },
                        onIncrementFast = {
                            minute = (minute + 5) % 60
                            syncDirectInputFromSteppers(hour, minute, second)
                        },
                        onDecrementFast = {
                            minute = (minute - 5 + 60) % 60
                            syncDirectInputFromSteppers(hour, minute, second)
                        }
                    )
                    Text(":", style = MaterialTheme.typography.headlineSmall, color = accent.primary)
                    TimeStepperBox(
                        label = "ساعت",
                        value = hour,
                        usePersianDigits = usePersianDigits,
                        compact = showSeconds,
                        onIncrement = {
                            hour = (hour + 1) % 24
                            shiftToNextDay = false
                            syncDirectInputFromSteppers(hour, minute, second)
                        },
                        onDecrement = {
                            hour = (hour - 1 + 24) % 24
                            shiftToNextDay = false
                            syncDirectInputFromSteppers(hour, minute, second)
                        }
                    )
                }

                // Direct exact input (accepts HH:mm and HH:mm:ss, validates 24:30 cleanly)
                OutlinedTextField(
                    value = directInput,
                    onValueChange = { typed ->
                        directInput = typed
                        when (val result = validateTyped24HourTimeInput(typed)) {
                            is ExactTimeInputValidation.Valid -> {
                                hour = result.hour
                                minute = result.minute
                                second = if (showSeconds) result.second else 0
                                shiftToNextDay = false
                                validationError = null
                                twentyFourSuggestion = null
                            }
                            is ExactTimeInputValidation.TwentyFourThirtyError -> {
                                twentyFourSuggestion = result.suggestedMinute to result.suggestedSecond
                                val suggestedText = PersianTextUtils.formatTime(
                                    0,
                                    result.suggestedMinute,
                                    usePersianDigits
                                )
                                validationError =
                                    "ساعت ۲۴:${PersianTextUtils.toPersianDigits("%02d".format(result.suggestedMinute), usePersianDigits)} در قالب ۲۴ ساعته معتبر نیست (بازه مجاز ۰۰:۰۰ تا ۲۳:۵۹ است). آیا منظورتان $suggestedText روز بعد است؟"
                            }
                            is ExactTimeInputValidation.Invalid -> {
                                twentyFourSuggestion = null
                                validationError = result.message
                            }
                        }
                    },
                    label = { Text("ورود مستقیم زمان (مثلاً ۱۳:۳۰ یا ۲۳:۵۹:۴۵)", color = accent.primary) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = if (validationError != null) DangerRed else accent.primary,
                        unfocusedBorderColor = if (validationError != null) DangerRed else DarkDivider,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("time_picker_direct_input")
                )

                validationError?.let { err ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = DangerRed.copy(alpha = 0.14f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("time_picker_validation_error")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = DangerRed
                            )
                            twentyFourSuggestion?.let { (sugMin, sugSec) ->
                                OutlinedButton(
                                    onClick = {
                                        hour = 0
                                        minute = sugMin
                                        second = if (showSeconds) sugSec else 0
                                        shiftToNextDay = true
                                        directInput = if (showSeconds) {
                                            "00:%02d:%02d".format(sugMin, sugSec)
                                        } else {
                                            "00:%02d".format(sugMin)
                                        }
                                        validationError = null
                                        twentyFourSuggestion = null
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = accent.primary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("time_picker_midnight_next_day_button")
                                ) {
                                    Text(
                                        "انتخاب ساعت ${PersianTextUtils.formatTime(0, sugMin, usePersianDigits)} بامداد (روز بعد)",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }
                }

                // Live preview
                val formattedPreview = if (showSeconds) {
                    PersianTextUtils.formatTimeWithSeconds(hour, minute, second, usePersianDigits)
                } else {
                    PersianTextUtils.formatTime(hour, minute, usePersianDigits)
                }
                Text(
                    text = buildString {
                        append("زمان انتخابی: ")
                        append(formattedPreview)
                        if (shiftToNextDay) append(" (روز بعد)")
                        append(" • ۲۴ ساعته")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = accent.primary,
                    fontWeight = FontWeight.Medium
                )

                // Quick preset times
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val presets = if (showSeconds) {
                        listOf(
                            Triple(1, 30, 0),
                            Triple(8, 0, 0),
                            Triple(13, 30, 0),
                            Triple(21, 0, 0),
                            Triple(23, 59, 45)
                        )
                    } else {
                        listOf(
                            Triple(1, 30, 0),
                            Triple(8, 0, 0),
                            Triple(13, 30, 0),
                            Triple(18, 0, 0),
                            Triple(21, 0, 0)
                        )
                    }
                    presets.forEach { (h, m, s) ->
                        Surface(
                            onClick = {
                                hour = h
                                minute = m
                                second = s
                                shiftToNextDay = false
                                syncDirectInputFromSteppers(h, m, s)
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = DarkSurface
                        ) {
                            Text(
                                text = if (s > 0) {
                                    PersianTextUtils.formatTimeWithSeconds(h, m, s, usePersianDigits)
                                } else {
                                    PersianTextUtils.formatTime(h, m, usePersianDigits)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = accent.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = validationError == null,
                onClick = { onExactTimeSelected(hour, minute, second, shiftToNextDay) },
                modifier = Modifier.testTag("time_picker_confirm_button")
            ) {
                Text(
                    "تایید",
                    color = if (validationError == null) accent.primary else TextMuted,
                    fontWeight = FontWeight.Bold
                )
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
private fun TimeStepperBox(
    label: String,
    value: Int,
    usePersianDigits: Boolean,
    compact: Boolean = false,
    onIncrement: () -> Unit,
    onDecrement: () -> Unit,
    onIncrementFast: (() -> Unit)? = null,
    onDecrementFast: (() -> Unit)? = null
) {
    val accent = LocalAccentTheme.current
    val boxWidth = if (compact) 78.dp else 102.dp
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        Spacer(modifier = Modifier.height(4.dp))
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = DarkSurface,
            modifier = Modifier.width(boxWidth)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(vertical = 4.dp, horizontal = 2.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onIncrementFast != null) {
                        IconButton(onClick = onIncrementFast, modifier = Modifier.size(26.dp)) {
                            Text(
                                text = if (compact) "+۱۰" else "+۵",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent.primary
                            )
                        }
                    }
                    IconButton(onClick = onIncrement, modifier = Modifier.size(26.dp)) {
                        Text("▲", color = accent.primary)
                    }
                }
                Text(
                    text = PersianTextUtils.toPersianDigits("%02d".format(value), usePersianDigits),
                    style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onDecrementFast != null) {
                        IconButton(onClick = onDecrementFast, modifier = Modifier.size(26.dp)) {
                            Text(
                                text = if (compact) "-۱۰" else "-۵",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent.primary
                            )
                        }
                    }
                    IconButton(onClick = onDecrement, modifier = Modifier.size(26.dp)) {
                        Text("▼", color = accent.primary)
                    }
                }
            }
        }
    }
}
