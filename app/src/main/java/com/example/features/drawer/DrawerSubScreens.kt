package com.example.features.drawer

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.BuildConfig
import com.example.components.AlarmSoundPickerDialog
import com.example.components.ConfirmDeleteDialog
import com.example.components.FormOutlinedInput
import com.example.components.GradientAddFab
import com.example.components.PersianExactTimePickerDialog
import com.example.components.SubScreenTopBar
import com.example.data.local.entity.CategoryEntity
import com.example.data.preferences.UserPreferences
import com.example.notifications.AlarmPermissionHelper
import com.example.notifications.AlarmSoundCatalog
import com.example.notifications.NotificationHelper
import com.example.notifications.ReminderScheduler
import com.example.ui.theme.AccentThemePreset
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkDivider
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceElevated
import com.example.ui.theme.LocalAccentTheme
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.WarningOrange
import com.example.utilities.PersianTextUtils

private val categoryColorChoices = listOf(
    0xFFD067C9L,
    0xFF7B74F2L,
    0xFF49C78AL,
    0xFF48A9FEL,
    0xFFE89138L,
    0xFFE86A92L,
    0xFFF5B942L
)

private val Tak1GoldAccent = Color(0xFFF5B942)
private val Tak1BlueAccent = Color(0xFF3B82F6)
private val Tak1PurpleAccent = Color(0xFF8C7AE6)

@Composable
fun SettingsScreen(
    categories: List<CategoryEntity> = emptyList(),
    preferences: UserPreferences = UserPreferences(),
    onOpenCategories: () -> Unit = {},
    onOpenThemeCustomization: () -> Unit = {},
    onOpenSupport: () -> Unit = {},
    onTestNotification: () -> Unit = {},
    onSaveDailySummaryReminder: (enabled: Boolean, hour: Int, minute: Int, second: Int, soundKey: String, soundUri: String?) -> Unit = { _, _, _, _, _, _ -> },
    onSetDefaultAlarmSound: (soundKey: String, soundUri: String?) -> Unit = { _, _ -> },
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isDark = LocalIsDarkTheme.current
    val activeThemeMode = ThemeMode.fromKey(preferences.themeModeKey)
    val activeAccent = AccentThemePreset.fromKey(preferences.accentThemeKey)
    val cardBorderColor = if (isDark) Color(0xFF252A40) else DarkDivider

    var permStatus by remember {
        mutableStateOf(AlarmPermissionHelper.inspect(context))
    }
    val hasNotifPerm = permStatus.notificationsAllowed
    val canExactAlarm = permStatus.exactAlarmAllowed
    val batteryIgnored = permStatus.batteryOptimizationIgnored
    var permissionMessage by remember { mutableStateOf<String?>(null) }
    var showDailyTimeDialog by remember { mutableStateOf(false) }
    var showDailySoundDialog by remember { mutableStateOf(false) }
    var showDefaultSoundDialog by remember { mutableStateOf(false) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        permStatus = AlarmPermissionHelper.inspect(context)
        permissionMessage = if (granted) {
            "مجوز اعلان‌ها با موفقیت فعال شد."
        } else {
            "مجوز اعلان‌ها رد شد؛ برای فعال‌سازی از تنظیمات برنامه اقدام کنید."
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permStatus = AlarmPermissionHelper.inspect(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .navigationBarsPadding()
            .testTag("settings_screen")
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SubScreenTopBar(title = "تنظیمات", onBack = onBack)

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    SettingsSectionCard(
                        title = "دسته‌بندی‌ها",
                        subtitle = "مشاهده، افزودن، ویرایش و مدیریت دسته‌بندی‌های هدف‌ها و فعالیت‌ها",
                        icon = Icons.Filled.GridView,
                        iconBrush = Brush.linearGradient(
                            listOf(Tak1PurpleAccent, activeAccent.primary)
                        ),
                        borderColor = cardBorderColor,
                        testTag = "settings_section_categories",
                        onClick = onOpenCategories
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = DarkSurfaceElevated
                            ) {
                                Text(
                                    text = "${PersianTextUtils.formatInt(categories.size, preferences.usePersianDigits)} دسته‌بندی",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Tak1PurpleAccent,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                categories.take(5).forEach { cat ->
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(Color(cat.colorHex))
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    SettingsSectionCard(
                        title = "شخصی‌سازی رنگ و تم",
                        subtitle = "حالت روشن، تیره یا پیش‌فرض سیستم، پالت رنگی و پیش‌نمایش زنده",
                        icon = Icons.Filled.Palette,
                        iconBrush = Brush.linearGradient(
                            listOf(Tak1BlueAccent, Tak1PurpleAccent)
                        ),
                        borderColor = cardBorderColor,
                        testTag = "settings_section_personalization",
                        onClick = onOpenThemeCustomization
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = DarkSurfaceElevated
                            ) {
                                Text(
                                    text = activeThemeMode.persianName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Tak1BlueAccent,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = DarkSurfaceElevated
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(activeAccent.gradient)
                                    )
                                    Text(
                                        text = activeAccent.persianName,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TextPrimary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    SettingsSectionCard(
                        title = "پشتیبانی",
                        subtitle = "ارتباط از طریق ایمیل و ایتا با تیم پشتیبانی همراه تک۱",
                        icon = Icons.Filled.SupportAgent,
                        iconBrush = Brush.linearGradient(
                            listOf(Tak1GoldAccent, Tak1BlueAccent)
                        ),
                        borderColor = cardBorderColor,
                        testTag = "settings_section_support",
                        onClick = onOpenSupport
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = DarkSurfaceElevated
                            ) {
                                Text(
                                    text = "نسخه ${PersianTextUtils.toPersianDigits(BuildConfig.VERSION_NAME)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Tak1GoldAccent,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = DarkSurfaceElevated
                            ) {
                                Text(
                                    text = "ارتباط با ما",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextSecondary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }

                item {
                    val cardBg = if (isDark) Color(0xFF121728) else DarkSurface
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = cardBg,
                        border = BorderStroke(1.dp, cardBorderColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_permissions_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Brush.linearGradient(listOf(Tak1GoldAccent, SuccessGreen))),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = Color.White)
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "وضعیت مجوزهای اعلان و آلارم دقیق",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "برای به صدا درآمدن زنگ یادآورها سر ثانیه دقیق، مجوزهای زیر لازم است.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    onClick = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPerm) {
                                            notifPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                                        } else {
                                            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                            runCatching { context.startActivity(intent) }
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = DarkSurfaceElevated,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("settings_notif_permission_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.NotificationsActive,
                                            contentDescription = null,
                                            tint = if (hasNotifPerm) SuccessGreen else WarningOrange,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Column {
                                            Text("اعلان‌ها", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                                            Text(
                                                text = if (hasNotifPerm) "فعال ✓" else "نیاز به فعال‌سازی",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (hasNotifPerm) SuccessGreen else WarningOrange
                                            )
                                        }
                                    }
                                }

                                Surface(
                                    onClick = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                                data = Uri.parse("package:${context.packageName}")
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                            runCatching { context.startActivity(intent) }
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = DarkSurfaceElevated,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("settings_exact_alarm_permission_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.Alarm,
                                            contentDescription = null,
                                            tint = if (canExactAlarm) SuccessGreen else WarningOrange,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Column {
                                            Text("زنگ دقیق", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                                            Text(
                                                text = if (canExactAlarm) "مجاز ✓" else "تنظیم در سیستم",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (canExactAlarm) SuccessGreen else WarningOrange
                                            )
                                        }
                                    }
                                }
                            }

                            Surface(
                                onClick = {
                                    runCatching {
                                        context.startActivity(AlarmPermissionHelper.createBatteryOptimizationSettingsIntent(context))
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = DarkSurfaceElevated,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_battery_permission_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.BatteryChargingFull,
                                        contentDescription = null,
                                        tint = if (batteryIgnored) SuccessGreen else WarningOrange,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("بهینه‌سازی باتری پس‌زمینه", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                                        Text(
                                            text = if (batteryIgnored) "بهینه‌سازی محدودیت ندارد ✓" else "توصیه می‌شود برنامه از بهینه‌سازی باتری مستثنا شود",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (batteryIgnored) SuccessGreen else WarningOrange
                                        )
                                    }
                                }
                            }

                            permissionMessage?.let { msg ->
                                Text(msg, style = MaterialTheme.typography.bodySmall, color = activeAccent.primary)
                            }

                            OutlinedButton(
                                onClick = {
                                    onTestNotification()
                                    permissionMessage = "اعلان آزمایشی ارسال شد."
                                },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, activeAccent.primary.copy(alpha = 0.6f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = activeAccent.primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_test_notification_button")
                            ) {
                                Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("ارسال اعلان آزمایشی")
                            }
                        }
                    }
                }

                item {
                    val cardBg = if (isDark) Color(0xFF121728) else DarkSurface
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = cardBg,
                        border = BorderStroke(1.dp, cardBorderColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_daily_alarm_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "زنگ مرور برنامه روزانه",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "ساعت ${PersianTextUtils.formatTimeWithSeconds(preferences.dailySummaryHour, preferences.dailySummaryMinute, preferences.dailySummarySecond, preferences.usePersianDigits)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = activeAccent.primary
                                    )
                                }
                                Switch(
                                    checked = preferences.dailySummaryEnabled,
                                    onCheckedChange = { enabled ->
                                        onSaveDailySummaryReminder(
                                            enabled,
                                            preferences.dailySummaryHour,
                                            preferences.dailySummaryMinute,
                                            preferences.dailySummarySecond,
                                            preferences.dailySummarySoundKey,
                                            preferences.dailySummarySoundUri
                                        )
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = activeAccent.primary,
                                        checkedTrackColor = LocalAccentTheme.current.pillBg
                                    ),
                                    modifier = Modifier.testTag("settings_daily_summary_switch")
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    onClick = { showDailyTimeDialog = true },
                                    shape = RoundedCornerShape(12.dp),
                                    color = DarkSurfaceElevated,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("settings_daily_summary_time_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Filled.Alarm, contentDescription = null, tint = activeAccent.primary, modifier = Modifier.size(18.dp))
                                        Column {
                                            Text("تنظیم ساعت دقیق", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                                            Text(
                                                text = PersianTextUtils.formatTimeWithSeconds(
                                                    preferences.dailySummaryHour,
                                                    preferences.dailySummaryMinute,
                                                    preferences.dailySummarySecond,
                                                    preferences.usePersianDigits
                                                ),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = activeAccent.primary
                                            )
                                        }
                                    }
                                }

                                Surface(
                                    onClick = { showDailySoundDialog = true },
                                    shape = RoundedCornerShape(12.dp),
                                    color = DarkSurfaceElevated,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("settings_daily_summary_sound_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Filled.MusicNote, contentDescription = null, tint = activeAccent.primary, modifier = Modifier.size(18.dp))
                                        Column {
                                            Text("صدای زنگ مرور", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                                            Text(
                                                text = AlarmSoundCatalog.resolveLabel(
                                                    context,
                                                    preferences.dailySummarySoundKey,
                                                    preferences.dailySummarySoundUri
                                                ),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextSecondary,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }

                            Surface(
                                onClick = { showDefaultSoundDialog = true },
                                shape = RoundedCornerShape(12.dp),
                                color = DarkSurfaceElevated,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_default_sound_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Filled.MusicNote, contentDescription = null, tint = Tak1GoldAccent, modifier = Modifier.size(18.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("نوای پیش‌فرض یادآورهای جدید", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                                        Text(
                                            text = AlarmSoundCatalog.resolveLabel(
                                                context,
                                                preferences.defaultAlarmSoundKey,
                                                preferences.defaultAlarmSoundUri
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary
                                        )
                                    }
                                    Text("تغییر", style = MaterialTheme.typography.labelSmall, color = activeAccent.primary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDailyTimeDialog) {
        PersianExactTimePickerDialog(
            initialHour = preferences.dailySummaryHour,
            initialMinute = preferences.dailySummaryMinute,
            initialSecond = preferences.dailySummarySecond,
            showSeconds = true,
            usePersianDigits = preferences.usePersianDigits,
            onExactTimeSelected = { h, m, s, _ ->
                onSaveDailySummaryReminder(
                    true,
                    h,
                    m,
                    s,
                    preferences.dailySummarySoundKey,
                    preferences.dailySummarySoundUri
                )
                showDailyTimeDialog = false
            },
            onDismiss = { showDailyTimeDialog = false }
        )
    }

    if (showDailySoundDialog) {
        AlarmSoundPickerDialog(
            selectedSoundKey = preferences.dailySummarySoundKey,
            selectedSoundUri = preferences.dailySummarySoundUri,
            onSoundSelected = { key, uri ->
                onSaveDailySummaryReminder(
                    preferences.dailySummaryEnabled,
                    preferences.dailySummaryHour,
                    preferences.dailySummaryMinute,
                    preferences.dailySummarySecond,
                    key,
                    uri
                )
                showDailySoundDialog = false
            },
            onDismiss = { showDailySoundDialog = false }
        )
    }

    if (showDefaultSoundDialog) {
        AlarmSoundPickerDialog(
            selectedSoundKey = preferences.defaultAlarmSoundKey,
            selectedSoundUri = preferences.defaultAlarmSoundUri,
            onSoundSelected = { key, uri ->
                onSetDefaultAlarmSound(key, uri)
                showDefaultSoundDialog = false
            },
            onDismiss = { showDefaultSoundDialog = false }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconBrush: Brush,
    borderColor: Color,
    testTag: String,
    onClick: () -> Unit,
    badgeContent: @Composable () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val cardBackground = if (isDark) Color(0xFF121728) else DarkSurface

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = cardBackground,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 96.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(iconBrush),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(2.dp))
                badgeContent()
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = TextSecondary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
fun CategoriesScreen(
    categories: List<CategoryEntity>,
    onSaveCategory: (String, Long, CategoryEntity?) -> Unit,
    onDeleteCategory: (CategoryEntity) -> Unit,
    onBack: () -> Unit
) {
    val accent = LocalAccentTheme.current
    var editingCategory by remember { mutableStateOf<CategoryEntity?>(null) }
    var showFormDialog by remember { mutableStateOf(false) }
    var categoryToDelete by remember { mutableStateOf<CategoryEntity?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .navigationBarsPadding()
            .testTag("categories_screen")
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SubScreenTopBar(title = "دسته بندی ها", onBack = onBack)

            if (categories.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = DarkSurface,
                        modifier = Modifier.widthIn(max = 480.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.GridView,
                                contentDescription = null,
                                tint = accent.primary,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = "هنوز دسته‌بندی‌ای ثبت نشده است",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "با دکمه + پایین صفحه، اولین دسته‌بندی دلخواه خود را بسازید.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .widthIn(max = 640.dp)
                        .testTag("categories_list"),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 100.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(categories, key = { it.id }) { cat ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = DarkSurface,
                            border = BorderStroke(1.dp, DarkDivider),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("category_item_${cat.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(Color(cat.colorHex))
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = cat.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Medium
                                    )
                                    if (cat.isDefault) {
                                        Text(
                                            text = "دسته‌بندی پیش‌فرض",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        editingCategory = cat
                                        showFormDialog = true
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("edit_category_${cat.id}")
                                ) {
                                    Icon(Icons.Filled.Edit, contentDescription = "ویرایش دسته‌بندی", tint = TextSecondary)
                                }
                                if (!cat.isDefault) {
                                    IconButton(
                                        onClick = { categoryToDelete = cat },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("delete_category_${cat.id}")
                                    ) {
                                        Icon(Icons.Filled.DeleteOutline, contentDescription = "حذف دسته‌بندی", tint = DangerRed)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        GradientAddFab(
            onClick = {
                editingCategory = null
                showFormDialog = true
            },
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 20.dp, bottom = 20.dp)
                .testTag("add_category_fab")
        )
    }

    if (showFormDialog) {
        CategoryFormDialog(
            editing = editingCategory,
            onSave = { name, colorHex ->
                onSaveCategory(name, colorHex, editingCategory)
                showFormDialog = false
            },
            onDismiss = { showFormDialog = false }
        )
    }

    categoryToDelete?.let { target ->
        ConfirmDeleteDialog(
            title = "حذف دسته‌بندی",
            message = "آیا از حذف دسته‌بندی «${target.name}» مطمئن هستید؟",
            onConfirm = {
                onDeleteCategory(target)
                categoryToDelete = null
            },
            onDismiss = { categoryToDelete = null }
        )
    }
}

@Composable
private fun CategoryFormDialog(
    editing: CategoryEntity?,
    onSave: (String, Long) -> Unit,
    onDismiss: () -> Unit
) {
    val accent = LocalAccentTheme.current
    var name by remember { mutableStateOf(editing?.name ?: "") }
    var selectedColor by remember { mutableLongStateOf(editing?.colorHex ?: categoryColorChoices.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DarkSurfaceElevated,
        title = {
            Text(
                text = if (editing == null) "دسته‌بندی جدید" else "ویرایش دسته‌بندی",
                color = TextPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FormOutlinedInput(
                    value = name,
                    onValueChange = { name = it },
                    label = "نام دسته‌بندی",
                    testTag = "category_name_input"
                )
                Text("رنگ دسته‌بندی", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    categoryColorChoices.forEach { hex ->
                        val active = hex == selectedColor
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .then(if (active) Modifier.border(2.5.dp, Color.White, CircleShape) else Modifier)
                                .clickable { selectedColor = hex },
                            contentAlignment = Alignment.Center
                        ) {
                            if (active) {
                                Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(name, selectedColor) },
                modifier = Modifier.testTag("save_category_button")
            ) {
                Text("ذخیره", color = accent.primary, fontWeight = FontWeight.Bold)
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
fun AppGuideScreen(
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .navigationBarsPadding()
            .testTag("app_guide_screen")
    ) {
        SubScreenTopBar(title = "", onBack = onBack)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("app_guide_empty_content")
        )
    }
}
