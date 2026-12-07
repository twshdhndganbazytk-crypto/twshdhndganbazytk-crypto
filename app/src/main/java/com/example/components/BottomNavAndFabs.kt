package com.example.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.navigation.MainTab
import com.example.ui.theme.DarkBottomBar
import com.example.ui.theme.DarkDivider
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceElevated
import com.example.ui.theme.LocalAccentTheme
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.utilities.JalaliCalendar
import com.example.utilities.PersianTextUtils

@Composable
fun PlanYarBottomNavigation(
    currentTab: MainTab,
    usePersianDigits: Boolean,
    onSelectTab: (MainTab) -> Unit,
    onAssistantClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = LocalAccentTheme.current
    val todayJalaliDay = PersianTextUtils.formatInt(
        JalaliCalendar.epochDayToJalali(JalaliCalendar.todayEpochDay()).day,
        usePersianDigits
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding(),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Subtle top divider
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(DarkDivider)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .background(DarkBottomBar)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BottomNavItem(
                    label = "امروز",
                    isSelected = currentTab == MainTab.TODAY,
                    onClick = { onSelectTab(MainTab.TODAY) },
                    testTag = "nav_today",
                    modifier = Modifier.weight(1f),
                    iconContent = { color ->
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Today,
                                contentDescription = "امروز",
                                tint = color,
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = todayJalaliDay,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = color,
                                modifier = Modifier.offset(y = 3.dp)
                            )
                        }
                    }
                )
                BottomNavItem(
                    label = "فعالیت ها",
                    isSelected = currentTab == MainTab.ACTIVITIES,
                    onClick = { onSelectTab(MainTab.ACTIVITIES) },
                    testTag = "nav_activities",
                    modifier = Modifier.weight(1f),
                    iconContent = { color ->
                        Icon(
                            imageVector = if (currentTab == MainTab.ACTIVITIES) Icons.Filled.CheckBox else Icons.Outlined.CheckBox,
                            contentDescription = "فعالیت ها",
                            tint = color,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                )
                // Center spacer for glowing assistant FAB
                Spacer(modifier = Modifier.width(72.dp))
                BottomNavItem(
                    label = "عادت ها",
                    isSelected = currentTab == MainTab.HABITS,
                    onClick = { onSelectTab(MainTab.HABITS) },
                    testTag = "nav_habits",
                    modifier = Modifier.weight(1f),
                    iconContent = { color ->
                        Icon(
                            imageVector = Icons.Filled.Repeat,
                            contentDescription = "عادت ها",
                            tint = color,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                )
                BottomNavItem(
                    label = "هدف ها",
                    isSelected = currentTab == MainTab.GOALS,
                    onClick = { onSelectTab(MainTab.GOALS) },
                    testTag = "nav_goals",
                    modifier = Modifier.weight(1f),
                    iconContent = { color ->
                        Icon(
                            imageVector = Icons.Filled.TrackChanges,
                            contentDescription = "هدف ها",
                            tint = color,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                )
            }
        }

        // Center glowing Sparkle AI Assistant button overlapping bottom bar edge
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = (-26).dp),
            contentAlignment = Alignment.Center
        ) {
            // Soft outer aura
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .background(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accent.primary.copy(alpha = 0.40f),
                                accent.secondary.copy(alpha = 0.16f),
                                Color.Transparent
                            )
                        ),
                        shape = CircleShape
                    )
            )
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .shadow(10.dp, CircleShape)
                    .clip(CircleShape)
                    .background(accent.gradient)
                    .border(1.5.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                    .clickable(onClick = onAssistantClick)
                    .testTag("center_assistant_fab"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = "دستیار هوشمند",
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}

@Composable
private fun BottomNavItem(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    iconContent: @Composable (Color) -> Unit
) {
    val accent = LocalAccentTheme.current
    val tint = if (isSelected) accent.primary else TextSecondary
    Column(
        modifier = modifier
            .height(60.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        iconContent(tint)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1
        )
    }
}

@Composable
fun GradientAddFab(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = LocalAccentTheme.current
    Box(
        modifier = modifier
            .size(58.dp)
            .shadow(10.dp, RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .background(accent.gradient)
            .clickable(onClick = onClick)
            .testTag("gradient_add_fab"),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Filled.Add,
            contentDescription = "ایجاد جدید",
            tint = Color.White,
            modifier = Modifier.size(28.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickCreateBottomSheet(
    onCreateActivity: () -> Unit,
    onCreateHabit: () -> Unit,
    onCreateGoal: () -> Unit,
    onCreateRoutine: () -> Unit,
    onDismiss: () -> Unit
) {
    val accent = LocalAccentTheme.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = DarkSurfaceElevated,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 12.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(TextSecondary.copy(alpha = 0.4f))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "چه چیزی بسازیم؟",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 4.dp)
            )
            QuickCreateRow(
                icon = Icons.Filled.CheckBox,
                title = "فعالیت جدید",
                subtitle = "کار روزانه، یادآور و زمان‌بندی دقیق",
                iconTint = accent.secondary,
                onClick = onCreateActivity,
                testTag = "quick_create_activity"
            )
            QuickCreateRow(
                icon = Icons.Filled.Repeat,
                title = "عادت جدید",
                subtitle = "ساخت عادت روزانه یا هفتگی با زنجیره پیشرفت",
                iconTint = accent.primary,
                onClick = onCreateHabit,
                testTag = "quick_create_habit"
            )
            QuickCreateRow(
                icon = Icons.Filled.TrackChanges,
                title = "هدف جدید",
                subtitle = "تعیین هدف با تاریخ شروع، پایان و دسته‌بندی",
                iconTint = Color(0xFF49C78A),
                onClick = onCreateGoal,
                testTag = "quick_create_goal"
            )
            QuickCreateRow(
                icon = Icons.Filled.Loop,
                title = "روتین شخصی جدید",
                subtitle = "چیدمان چند مرحله متوالی با ساعت اجرا",
                iconTint = Color(0xFFE89138),
                onClick = onCreateRoutine,
                testTag = "quick_create_routine"
            )
        }
    }
}

@Composable
private fun QuickCreateRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    iconTint: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = DarkSurface,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(iconTint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }
    }
}
