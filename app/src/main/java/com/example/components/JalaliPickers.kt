package com.example.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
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

@Composable
fun PersianTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    usePersianDigits: Boolean = true,
    onTimeSelected: (Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    val accent = LocalAccentTheme.current
    var hour by remember { mutableIntStateOf(initialHour.coerceIn(0, 23)) }
    var minute by remember { mutableIntStateOf(initialMinute.coerceIn(0, 59)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DarkSurfaceElevated,
        title = {
            Text(
                text = "انتخاب ساعت یادآوری",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Minute column (exact 1-minute and 5-minute stepper)
                    TimeStepperBox(
                        label = "دقیقه (۰۰ - ۵۹)",
                        value = minute,
                        usePersianDigits = usePersianDigits,
                        onIncrement = { minute = (minute + 1) % 60 },
                        onDecrement = { minute = (minute - 1 + 60) % 60 },
                        onIncrementFast = { minute = (minute + 5) % 60 },
                        onDecrementFast = { minute = (minute - 5 + 60) % 60 }
                    )
                    Text(":", style = MaterialTheme.typography.headlineMedium, color = accent.primary)
                    // Hour column (24-hour format 00 - 23)
                    TimeStepperBox(
                        label = "ساعت (۰۰ - ۲۳)",
                        value = hour,
                        usePersianDigits = usePersianDigits,
                        onIncrement = { hour = (hour + 1) % 24 },
                        onDecrement = { hour = (hour - 1 + 24) % 24 }
                    )
                }
                // Live format preview
                Text(
                    text = "ساعت انتخابی: " + PersianTextUtils.formatTime(hour, minute, usePersianDigits) + " (قالب ۲۴ ساعته)",
                    style = MaterialTheme.typography.bodySmall,
                    color = accent.primary,
                    fontWeight = FontWeight.Medium
                )
                // Quick preset times
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                ) {
                    listOf(1 to 30, 1 to 42, 8 to 0, 13 to 30, 13 to 42, 21 to 0).forEach { (h, m) ->
                        Surface(
                            onClick = { hour = h; minute = m },
                            shape = RoundedCornerShape(8.dp),
                            color = DarkSurface
                        ) {
                            Text(
                                text = PersianTextUtils.formatTime(h, m, usePersianDigits),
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
            TextButton(onClick = { onTimeSelected(hour, minute) }) {
                Text("تایید", color = accent.primary, fontWeight = FontWeight.Bold)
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
    onIncrement: () -> Unit,
    onDecrement: () -> Unit,
    onIncrementFast: (() -> Unit)? = null,
    onDecrementFast: (() -> Unit)? = null
) {
    val accent = LocalAccentTheme.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        Spacer(modifier = Modifier.height(4.dp))
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = DarkSurface,
            modifier = Modifier.width(104.dp)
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
                        IconButton(onClick = onIncrementFast, modifier = Modifier.size(28.dp)) {
                            Text("+۵", style = MaterialTheme.typography.labelSmall, color = accent.primary)
                        }
                    }
                    IconButton(onClick = onIncrement, modifier = Modifier.size(28.dp)) {
                        Text("▲", color = accent.primary)
                    }
                }
                Text(
                    text = PersianTextUtils.toPersianDigits("%02d".format(value), usePersianDigits),
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onDecrementFast != null) {
                        IconButton(onClick = onDecrementFast, modifier = Modifier.size(28.dp)) {
                            Text("-۵", style = MaterialTheme.typography.labelSmall, color = accent.primary)
                        }
                    }
                    IconButton(onClick = onDecrement, modifier = Modifier.size(28.dp)) {
                        Text("▼", color = accent.primary)
                    }
                }
            }
        }
    }
}
