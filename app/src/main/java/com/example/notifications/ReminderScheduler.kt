package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.AlarmManagerCompat
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.utilities.JalaliCalendar
import java.util.concurrent.TimeUnit

data class AlarmDispatchResult(
    val workToken: String,
    val usedExactAlarm: Boolean
)

class ReminderScheduler(private val context: Context) {
    private val appContext = context.applicationContext
    private val workManager: WorkManager? by lazy {
        runCatching { WorkManager.getInstance(appContext) }.getOrNull()
    }
    private val alarmManager: AlarmManager? by lazy {
        appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
    }

    fun canScheduleExactAlarms(): Boolean {
        val am = alarmManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { am.canScheduleExactAlarms() }.getOrDefault(false)
        } else {
            true
        }
    }

    fun inspectPermissions(): AlarmPermissionStatus = AlarmPermissionHelper.inspect(appContext)

    fun scheduleOneTimeReminder(
        uniqueTag: String,
        notificationId: Int,
        title: String,
        message: String,
        epochDay: Long,
        hour: Int,
        minute: Int,
        second: Int = 0,
        alarmSoundKey: String = AlarmSoundOption.DEFAULT_ALARM.key,
        alarmSoundUri: String? = null,
        targetType: String = "CUSTOM",
        targetId: Long = 0L,
        reminderId: Long = 0L
    ): String = scheduleOneTimeReminderWithStatus(
        uniqueTag = uniqueTag,
        notificationId = notificationId,
        title = title,
        message = message,
        epochDay = epochDay,
        hour = hour,
        minute = minute,
        second = second,
        alarmSoundKey = alarmSoundKey,
        alarmSoundUri = alarmSoundUri,
        targetType = targetType,
        targetId = targetId,
        reminderId = reminderId
    ).workToken

    fun scheduleOneTimeReminderWithStatus(
        uniqueTag: String,
        notificationId: Int,
        title: String,
        message: String,
        epochDay: Long,
        hour: Int,
        minute: Int,
        second: Int = 0,
        alarmSoundKey: String = AlarmSoundOption.DEFAULT_ALARM.key,
        alarmSoundUri: String? = null,
        targetType: String = "CUSTOM",
        targetId: Long = 0L,
        reminderId: Long = 0L
    ): AlarmDispatchResult {
        val triggerMillis = JalaliCalendar.millisAtDateAndTime(epochDay, hour, minute, second)
            .coerceAtLeast(System.currentTimeMillis() + 5_000L)

        val exactUsed = scheduleAlarmInternal(
            uniqueTag = uniqueTag,
            notificationId = notificationId,
            title = title,
            message = message,
            triggerMillis = triggerMillis,
            isDaily = false,
            hour = hour,
            minute = minute,
            second = second,
            alarmSoundKey = alarmSoundKey,
            alarmSoundUri = alarmSoundUri,
            targetType = targetType,
            targetId = targetId,
            reminderId = reminderId,
            epochDay = epochDay
        )
        return AlarmDispatchResult(workToken = "alarm:$uniqueTag", usedExactAlarm = exactUsed)
    }

    fun scheduleDailyReminder(
        uniqueTag: String,
        notificationId: Int,
        title: String,
        message: String,
        hour: Int,
        minute: Int,
        forceNextDay: Boolean = false,
        second: Int = 0,
        alarmSoundKey: String = AlarmSoundOption.DEFAULT_ALARM.key,
        alarmSoundUri: String? = null,
        targetType: String = "CUSTOM",
        targetId: Long = 0L,
        reminderId: Long = 0L,
        epochDay: Long = 0L
    ): String = scheduleDailyReminderWithStatus(
        uniqueTag = uniqueTag,
        notificationId = notificationId,
        title = title,
        message = message,
        hour = hour,
        minute = minute,
        forceNextDay = forceNextDay,
        second = second,
        alarmSoundKey = alarmSoundKey,
        alarmSoundUri = alarmSoundUri,
        targetType = targetType,
        targetId = targetId,
        reminderId = reminderId,
        epochDay = epochDay
    ).workToken

    fun scheduleDailyReminderWithStatus(
        uniqueTag: String,
        notificationId: Int,
        title: String,
        message: String,
        hour: Int,
        minute: Int,
        forceNextDay: Boolean = false,
        second: Int = 0,
        alarmSoundKey: String = AlarmSoundOption.DEFAULT_ALARM.key,
        alarmSoundUri: String? = null,
        targetType: String = "CUSTOM",
        targetId: Long = 0L,
        reminderId: Long = 0L,
        epochDay: Long = 0L
    ): AlarmDispatchResult {
        val today = JalaliCalendar.todayEpochDay()
        val resolvedEpochDay = if (forceNextDay) today + 1 else today
        var triggerMillis = JalaliCalendar.millisAtDateAndTime(
            epochDay = resolvedEpochDay,
            hour = hour,
            minute = minute,
            second = second
        )
        var effectiveEpochDay = if (epochDay > 0L) epochDay else resolvedEpochDay
        if (!forceNextDay && triggerMillis <= System.currentTimeMillis()) {
            triggerMillis = JalaliCalendar.millisAtDateAndTime(today + 1, hour, minute, second)
            effectiveEpochDay = today + 1
        }

        val exactUsed = scheduleAlarmInternal(
            uniqueTag = uniqueTag,
            notificationId = notificationId,
            title = title,
            message = message,
            triggerMillis = triggerMillis,
            isDaily = true,
            hour = hour,
            minute = minute,
            second = second,
            alarmSoundKey = alarmSoundKey,
            alarmSoundUri = alarmSoundUri,
            targetType = targetType,
            targetId = targetId,
            reminderId = reminderId,
            epochDay = effectiveEpochDay
        )
        return AlarmDispatchResult(workToken = "alarm_daily:$uniqueTag", usedExactAlarm = exactUsed)
    }

    fun scheduleSnoozeReminder(
        uniqueTag: String,
        notificationId: Int,
        title: String,
        message: String,
        delayMillis: Long = 5 * 60 * 1000L,
        alarmSoundKey: String = AlarmSoundOption.DEFAULT_ALARM.key,
        alarmSoundUri: String? = null,
        targetType: String = "CUSTOM",
        targetId: Long = 0L,
        reminderId: Long = 0L,
        epochDay: Long = 0L
    ): String {
        val triggerMillis = System.currentTimeMillis() + delayMillis.coerceAtLeast(10_000L)
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = triggerMillis }
        val snoozeHour = cal.get(java.util.Calendar.HOUR_OF_DAY)
        val snoozeMinute = cal.get(java.util.Calendar.MINUTE)
        val snoozeSecond = cal.get(java.util.Calendar.SECOND)
        val snoozeTag = if (uniqueTag.startsWith("snooze_")) uniqueTag else "snooze_$uniqueTag"

        scheduleAlarmInternal(
            uniqueTag = snoozeTag,
            notificationId = notificationId,
            title = title,
            message = message,
            triggerMillis = triggerMillis,
            isDaily = false,
            hour = snoozeHour,
            minute = snoozeMinute,
            second = snoozeSecond,
            alarmSoundKey = alarmSoundKey,
            alarmSoundUri = alarmSoundUri,
            targetType = targetType,
            targetId = targetId,
            reminderId = reminderId,
            epochDay = if (epochDay > 0L) epochDay else JalaliCalendar.todayEpochDay()
        )
        return "alarm_snooze:$snoozeTag"
    }

    fun cancelReminder(uniqueTag: String) {
        val am = alarmManager
        val intent = buildAlarmReceiverIntent(uniqueTag)
        val pi = PendingIntent.getBroadcast(
            appContext,
            requestCodeForTag(uniqueTag),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            am?.cancel(pi)
            pi.cancel()
        }
        // Also cancel snooze variant if pending
        val snoozeTag = if (uniqueTag.startsWith("snooze_")) uniqueTag else "snooze_$uniqueTag"
        val snoozePi = PendingIntent.getBroadcast(
            appContext,
            requestCodeForTag(snoozeTag),
            buildAlarmReceiverIntent(snoozeTag),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (snoozePi != null) {
            am?.cancel(snoozePi)
            snoozePi.cancel()
        }
        workManager?.cancelUniqueWork(uniqueTag)
        workManager?.cancelAllWorkByTag(uniqueTag)
    }

    fun sendImmediateTestNotification() {
        NotificationHelper.showReminderNotification(
            context = appContext,
            notificationId = 9999,
            title = "یادآور آزمایشی همراه تک1",
            body = "سیستم اعلان‌های محلی و AlarmManager فعال است و سر زمان تنظیم‌شده یادآورها را پخش می‌کند."
        )
    }

    fun sendRegistrationNotification(itemType: String, title: String, details: String = "") {
        NotificationHelper.showRegistrationNotification(
            context = appContext,
            itemType = itemType,
            title = title,
            details = details
        )
    }

    fun scheduleReviewReminder(delayMillis: Long) {
        val uniqueTag = "review_reminder_one_hour"
        val request = OneTimeWorkRequestBuilder<ReviewReminderWorker>()
            .setInitialDelay(delayMillis.coerceAtLeast(1_000L), TimeUnit.MILLISECONDS)
            .addTag(uniqueTag)
            .build()

        workManager?.enqueueUniqueWork(uniqueTag, ExistingWorkPolicy.KEEP, request)
    }

    private fun buildAlarmReceiverIntent(uniqueTag: String): Intent {
        return Intent(appContext, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_TRIGGER_REMINDER
            data = Uri.parse("tak1://alarm/$uniqueTag")
        }
    }

    private fun scheduleAlarmInternal(
        uniqueTag: String,
        notificationId: Int,
        title: String,
        message: String,
        triggerMillis: Long,
        isDaily: Boolean,
        hour: Int,
        minute: Int,
        second: Int,
        alarmSoundKey: String,
        alarmSoundUri: String?,
        targetType: String,
        targetId: Long = 0L,
        reminderId: Long = 0L,
        epochDay: Long = 0L
    ): Boolean {
        val am = alarmManager ?: return false
        val parsed = Tak1AlarmCoordinator.parseTargetFromTag(uniqueTag)
        val resolvedType = if (targetType == Tak1AlarmCoordinator.TARGET_CUSTOM && parsed.targetType != Tak1AlarmCoordinator.TARGET_CUSTOM) {
            parsed.targetType
        } else {
            targetType
        }
        val resolvedTargetId = if (targetId > 0L) targetId else parsed.targetId
        val resolvedReminderId = if (reminderId > 0L) reminderId else parsed.reminderId

        val intent = buildAlarmReceiverIntent(uniqueTag).apply {
            putExtra(AlarmReceiver.EXTRA_TITLE, title)
            putExtra(AlarmReceiver.EXTRA_MESSAGE, message)
            putExtra(AlarmReceiver.EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(AlarmReceiver.EXTRA_UNIQUE_TAG, uniqueTag)
            putExtra(AlarmReceiver.EXTRA_IS_DAILY, isDaily)
            putExtra(AlarmReceiver.EXTRA_HOUR, hour)
            putExtra(AlarmReceiver.EXTRA_MINUTE, minute)
            putExtra(AlarmReceiver.EXTRA_SECOND, second)
            putExtra(AlarmReceiver.EXTRA_SOUND_KEY, alarmSoundKey)
            putExtra(AlarmReceiver.EXTRA_SOUND_URI, alarmSoundUri)
            putExtra(AlarmReceiver.EXTRA_TARGET_TYPE, resolvedType)
            putExtra(AlarmReceiver.EXTRA_TARGET_ID, resolvedTargetId)
            putExtra(AlarmReceiver.EXTRA_REMINDER_ID, resolvedReminderId)
            putExtra(AlarmReceiver.EXTRA_EPOCH_DAY, epochDay)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            requestCodeForTag(uniqueTag),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return try {
            if (canScheduleExactAlarms()) {
                AlarmManagerCompat.setExactAndAllowWhileIdle(
                    am,
                    AlarmManager.RTC_WAKEUP,
                    triggerMillis,
                    pendingIntent
                )
                true
            } else {
                AlarmManagerCompat.setAndAllowWhileIdle(
                    am,
                    AlarmManager.RTC_WAKEUP,
                    triggerMillis,
                    pendingIntent
                )
                false
            }
        } catch (_: SecurityException) {
            AlarmManagerCompat.setAndAllowWhileIdle(
                am,
                AlarmManager.RTC_WAKEUP,
                triggerMillis,
                pendingIntent
            )
            false
        }
    }

    internal fun requestCodeForTag(uniqueTag: String): Int =
        (uniqueTag.hashCode() and 0x7FFFFFFF).coerceAtLeast(100)
}
