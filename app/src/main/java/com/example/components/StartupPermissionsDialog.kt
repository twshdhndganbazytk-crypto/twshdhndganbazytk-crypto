package com.example.components

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.notifications.AlarmPermissionHelper
import com.example.notifications.AlarmPermissionStatus
import com.example.ui.theme.DarkDivider
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceElevated
import com.example.ui.theme.LocalAccentTheme
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.Tak1LuxuryColors
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningOrange

@Composable
fun StartupPermissionsDialog(
    statusInspector: (() -> AlarmPermissionStatus)? = null,
    onComplete: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val accent = LocalAccentTheme.current
    val isDark = LocalIsDarkTheme.current

    val inspectNow: () -> AlarmPermissionStatus = {
        statusInspector?.invoke() ?: AlarmPermissionHelper.inspect(context)
    }

    var status by remember {
        mutableStateOf(inspectNow())
    }
    var triedRuntimeNotifPrompt by remember { mutableStateOf(false) }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        triedRuntimeNotifPrompt = true
        status = inspectNow()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                status = inspectNow()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val allGranted = !status.hasAnyIssue
    val requestNotifications: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !triedRuntimeNotifPrompt) {
            triedRuntimeNotifPrompt = true
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            runCatching {
                context.startActivity(AlarmPermissionHelper.createNotificationSettingsIntent(context))
            }
        }
    }
    val requestExactAlarm: () -> Unit = {
        runCatching {
            context.startActivity(AlarmPermissionHelper.createExactAlarmSettingsIntent(context))
        }
    }
    val requestBatteryExemption: () -> Unit = {
        runCatching {
            context.startActivity(AlarmPermissionHelper.createBatteryOptimizationSettingsIntent(context))
        }
    }

    val primaryButtonLabel = when {
        allGranted -> "همه مجوزها فعال شد • ورود به برنامه"
        !status.notificationsAllowed -> "تأیید مجوز اعلان‌ها"
        !status.exactAlarmAllowed -> "تأیید مجوز زنگ دقیق"
        !status.batteryOptimizationIgnored -> "تنظیم معافیت باتری پس‌زمینه"
        else -> "ادامه"
    }

    val cardBg = if (isDark) Tak1LuxuryColors.ObsidianCard else DarkSurface
    val borderBrush = Brush.linearGradient(
        colors = listOf(
            Tak1LuxuryColors.GoldPrimary.copy(alpha = 0.55f),
            accent.primary.copy(alpha = 0.55f)
        )
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = cardBg,
            border = BorderStroke(1.2.dp, borderBrush),
            tonalElevation = 8.dp,
            shadowElevation = 18.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 430.dp)
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .testTag("startup_permissions_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            Brush.linearGradient(
                                colors = if (allGranted) {
                                    listOf(SuccessGreen, accent.primary)
                                } else {
                                    listOf(Tak1LuxuryColors.GoldPrimary, accent.primary)
                                }
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (allGranted) Icons.Rounded.CheckCircle else Icons.Rounded.VerifiedUser,
                        contentDescription = "مجوزهای ضروری برنامه",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "دریافت مجوزهای ضروری هنگام ورود",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "برای نمایش اعلان‌ها و به صدا درآمدن دقیق زنگ یادآورها حتی در زمان بسته بودن برنامه، مجوزهای زیر را تأیید کنید.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(16.dp))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StartupPermissionItemRow(
                        title = "اعلان‌ها و یادآوری‌ها",
                        subtitle = "نمایش یادآورها، کد تأیید و هشدارهای زمان‌بندی‌شده",
                        icon = Icons.Rounded.NotificationsActive,
                        granted = status.notificationsAllowed,
                        isDark = isDark,
                        testTag = "startup_perm_notif_row",
                        onClick = requestNotifications
                    )
                    StartupPermissionItemRow(
                        title = "آلارم و زنگ دقیق سر ساعت",
                        subtitle = "پخش به‌موقع زنگ یادآور سر ثانیه تنظیم‌شده",
                        icon = Icons.Rounded.Alarm,
                        granted = status.exactAlarmAllowed,
                        isDark = isDark,
                        testTag = "startup_perm_exact_alarm_row",
                        onClick = requestExactAlarm
                    )
                    StartupPermissionItemRow(
                        title = "اجرای بدون محدودیت در پس‌زمینه",
                        subtitle = "معافیت از بهینه‌سازی باتری برای بیدار شدن مطمئن آلارم",
                        icon = Icons.Rounded.BatteryChargingFull,
                        granted = status.batteryOptimizationIgnored,
                        isDark = isDark,
                        testTag = "startup_perm_battery_row",
                        onClick = requestBatteryExemption
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                Button(
                    onClick = {
                        when {
                            allGranted -> onComplete()
                            !status.notificationsAllowed -> requestNotifications()
                            !status.exactAlarmAllowed -> requestExactAlarm()
                            !status.batteryOptimizationIgnored -> requestBatteryExemption()
                            else -> onComplete()
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Transparent,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("startup_permissions_grant_all_button")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                brush = Brush.horizontalGradient(
                                    colors = if (allGranted) {
                                        listOf(SuccessGreen, accent.primary)
                                    } else {
                                        listOf(accent.primary, accent.secondary)
                                    }
                                ),
                                shape = RoundedCornerShape(16.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = primaryButtonLabel,
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (!allGranted) {
                    Spacer(modifier = Modifier.height(6.dp))
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("startup_permissions_dismiss_button")
                    ) {
                        Text(
                            text = "فعلاً ادامه بده",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StartupPermissionItemRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    granted: Boolean,
    isDark: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val rowBg = if (isDark) Tak1LuxuryColors.ObsidianElevated else DarkSurfaceElevated
    val statusColor = if (granted) SuccessGreen else WarningOrange

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = rowBg,
        border = BorderStroke(
            1.dp,
            if (granted) SuccessGreen.copy(alpha = 0.45f) else DarkDivider
        ),
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(statusColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = if (granted) "فعال ✓" else "تنظیم",
                style = MaterialTheme.typography.labelMedium,
                color = statusColor,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
