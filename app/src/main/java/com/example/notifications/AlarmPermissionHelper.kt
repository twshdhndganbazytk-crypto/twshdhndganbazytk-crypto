package com.example.notifications

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

data class AlarmPermissionStatus(
    val notificationsAllowed: Boolean,
    val exactAlarmAllowed: Boolean,
    val batteryOptimizationIgnored: Boolean,
    val fullScreenIntentAllowed: Boolean
) {
    val hasCriticalIssue: Boolean
        get() = !notificationsAllowed || !exactAlarmAllowed

    val hasAnyIssue: Boolean
        get() = !notificationsAllowed || !exactAlarmAllowed || !batteryOptimizationIgnored

    fun missingItemsPersian(): List<String> = buildList {
        if (!notificationsAllowed) add("مجوز نمایش اعلان (POST_NOTIFICATIONS)")
        if (!exactAlarmAllowed) add("مجوز آلارم دقیق سر ساعت (SCHEDULE_EXACT_ALARM)")
        if (!batteryOptimizationIgnored) add("معافیت از محدودیت باتری پس‌زمینه")
    }

    fun toPersianStatusSummary(): String {
        if (!hasCriticalIssue && batteryOptimizationIgnored) {
            return "تمامی مجوزهای اعلان، زمان‌بندی دقیق و اجرای پس‌زمینه فعال است."
        }
        val parts = mutableListOf<String>()
        if (!notificationsAllowed) {
            parts.add("مجوز ارسال اعلان غیرفعال است؛ بدون آن اعلان یادآوری نمایش داده نمی‌شود.")
        }
        if (!exactAlarmAllowed) {
            parts.add("مجوز آلارم دقیق در تنظیمات اندروید غیرفعال است؛ زنگ ممکن است با تأخیر به صدا دربیاید.")
        }
        if (!batteryOptimizationIgnored) {
            parts.add("بهینه‌سازی باتری سیستم فعال است و ممکن است در برخی گوشی‌ها باعث تأخیر زنگ در حالت خواب شود.")
        }
        return parts.joinToString("\n")
    }
}

object AlarmPermissionHelper {
    fun inspect(context: Context): AlarmPermissionStatus {
        val appContext = context.applicationContext
        val notificationsAllowed = NotificationHelper.hasNotificationPermission(appContext)
        val exactAlarmAllowed = ReminderScheduler(appContext).canScheduleExactAlarms()
        val batteryIgnored = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
            runCatching { pm?.isIgnoringBatteryOptimizations(appContext.packageName) ?: true }.getOrDefault(false)
        } else {
            true
        }
        val fullScreenAllowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            runCatching { nm?.canUseFullScreenIntent() ?: true }.getOrDefault(true)
        } else {
            true
        }
        return AlarmPermissionStatus(
            notificationsAllowed = notificationsAllowed,
            exactAlarmAllowed = exactAlarmAllowed,
            batteryOptimizationIgnored = batteryIgnored,
            fullScreenIntentAllowed = fullScreenAllowed
        )
    }

    fun createNotificationSettingsIntent(context: Context): Intent {
        return Intent().apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                action = Settings.ACTION_APP_NOTIFICATION_SETTINGS
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            } else {
                action = Settings.ACTION_APPLICATION_DETAILS_SETTINGS
                data = Uri.parse("package:${context.packageName}")
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun createExactAlarmSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            createNotificationSettingsIntent(context)
        }
    }

    fun createBatteryOptimizationSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }
}
