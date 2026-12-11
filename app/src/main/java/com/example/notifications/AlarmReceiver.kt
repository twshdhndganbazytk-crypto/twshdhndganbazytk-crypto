package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.example.PlanYarApplication
import com.example.data.local.AppDatabase
import com.example.data.preferences.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val wakeLock = runCatching {
            val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Tak1PlanYar::AlarmReceiverLock")?.apply {
                setReferenceCounted(false)
                acquire(15_000L)
            }
        }.getOrNull()

        val title = intent.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() } ?: "یادآور همراه تک۱"
        val message = intent.getStringExtra(EXTRA_MESSAGE)?.takeIf { it.isNotBlank() }
            ?: "زمان انجام فعالیتی است که برای آن یادآوری تنظیم کرده بودید."
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, 50000)
        val uniqueTag = intent.getStringExtra(EXTRA_UNIQUE_TAG) ?: "alarm_$notificationId"
        val isDaily = intent.getBooleanExtra(EXTRA_IS_DAILY, false)
        val hour = intent.getIntExtra(EXTRA_HOUR, 9)
        val minute = intent.getIntExtra(EXTRA_MINUTE, 0)
        val second = intent.getIntExtra(EXTRA_SECOND, 0)
        val soundKey = intent.getStringExtra(EXTRA_SOUND_KEY) ?: AlarmSoundOption.DEFAULT_ALARM.key
        val soundUri = intent.getStringExtra(EXTRA_SOUND_URI)
        val targetType = intent.getStringExtra(EXTRA_TARGET_TYPE) ?: Tak1AlarmCoordinator.TARGET_CUSTOM
        val parsed = Tak1AlarmCoordinator.parseTargetFromTag(uniqueTag)
        val resolvedTargetType = if (targetType == Tak1AlarmCoordinator.TARGET_CUSTOM && parsed.targetType != Tak1AlarmCoordinator.TARGET_CUSTOM) {
            parsed.targetType
        } else {
            targetType
        }
        val targetId = intent.getLongExtra(EXTRA_TARGET_ID, 0L).let { if (it > 0L) it else parsed.targetId }
        val reminderId = intent.getLongExtra(EXTRA_REMINDER_ID, 0L).let { if (it > 0L) it else parsed.reminderId }
        val epochDay = intent.getLongExtra(EXTRA_EPOCH_DAY, 0L)
        val triggerInstanceId = "$uniqueTag:${System.nanoTime()}"

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = (appContext as? PlanYarApplication)?.cachedPreferences
                    ?: runCatching {
                        withTimeoutOrNull(250L) {
                            UserPreferencesRepository(appContext).preferencesFlow.first()
                        }
                    }.getOrNull()
                val notificationsEnabled = prefs?.notificationsEnabled ?: true
                val resolvedSoundKey = if (soundKey.isBlank()) {
                    prefs?.defaultAlarmSoundKey ?: AlarmSoundOption.DEFAULT_ALARM.key
                } else {
                    soundKey
                }
                val resolvedSoundUri = soundUri ?: prefs?.defaultAlarmSoundUri

                if (notificationsEnabled) {
                    val serviceIntent = Intent(appContext, AlarmSoundService::class.java).apply {
                        putExtra(AlarmSoundService.EXTRA_TITLE, title)
                        putExtra(AlarmSoundService.EXTRA_MESSAGE, message)
                        putExtra(AlarmSoundService.EXTRA_NOTIFICATION_ID, notificationId)
                        putExtra(AlarmSoundService.EXTRA_UNIQUE_TAG, uniqueTag)
                        putExtra(AlarmSoundService.EXTRA_TRIGGER_INSTANCE_ID, triggerInstanceId)
                        putExtra(AlarmSoundService.EXTRA_HOUR, hour)
                        putExtra(AlarmSoundService.EXTRA_MINUTE, minute)
                        putExtra(AlarmSoundService.EXTRA_SECOND, second)
                        putExtra(AlarmSoundService.EXTRA_SOUND_KEY, resolvedSoundKey)
                        putExtra(AlarmSoundService.EXTRA_SOUND_URI, resolvedSoundUri)
                        putExtra(AlarmSoundService.EXTRA_TARGET_TYPE, resolvedTargetType)
                        putExtra(AlarmSoundService.EXTRA_TARGET_ID, targetId)
                        putExtra(AlarmSoundService.EXTRA_REMINDER_ID, reminderId)
                        putExtra(AlarmSoundService.EXTRA_EPOCH_DAY, epochDay)
                    }
                    val started = runCatching {
                        ContextCompat.startForegroundService(appContext, serviceIntent)
                        true
                    }.getOrElse {
                        runCatching {
                            appContext.startService(serviceIntent)
                            true
                        }.getOrDefault(false)
                    }
                    if (!started) {
                        runCatching {
                            NotificationHelper.showReminderNotification(
                                context = appContext,
                                notificationId = notificationId,
                                title = title,
                                body = message,
                                uniqueTag = uniqueTag,
                                triggerInstanceId = triggerInstanceId,
                                targetType = resolvedTargetType,
                                targetId = targetId,
                                reminderId = reminderId,
                                epochDay = epochDay
                            )
                        }
                    }
                }

                if (isDaily) {
                    ReminderScheduler(appContext).scheduleDailyReminder(
                        uniqueTag = uniqueTag,
                        notificationId = notificationId,
                        title = title,
                        message = message,
                        hour = hour,
                        minute = minute,
                        forceNextDay = true,
                        second = second,
                        alarmSoundKey = resolvedSoundKey,
                        alarmSoundUri = resolvedSoundUri,
                        targetType = resolvedTargetType,
                        targetId = targetId,
                        reminderId = reminderId,
                        epochDay = if (epochDay > 0L) epochDay + 1L else 0L
                    )
                } else if (!uniqueTag.startsWith("snooze_")) {
                    // Mark fired one-time DB reminder disabled cleanly
                    runCatching {
                        val db = AppDatabase.getInstance(appContext)
                        val reminders = db.reminderDao().getAllOnce()
                        reminders.firstOrNull { rem ->
                            !rem.isRepeatingDaily &&
                                rem.isEnabled &&
                                Tak1AlarmCoordinator.uniqueTagFor(rem.targetType, rem.targetId, rem.id) == uniqueTag
                        }?.let { matched ->
                            db.reminderDao().insert(matched.copy(isEnabled = false))
                        }
                    }
                }
            } finally {
                runCatching {
                    if (wakeLock?.isHeld == true) {
                        wakeLock.release()
                    }
                }
                runCatching { pendingResult?.finish() }
            }
        }
    }

    companion object {
        const val ACTION_TRIGGER_REMINDER = "com.example.notifications.ACTION_TRIGGER_REMINDER"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_MESSAGE = "extra_message"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
        const val EXTRA_UNIQUE_TAG = "extra_unique_tag"
        const val EXTRA_IS_DAILY = "extra_is_daily"
        const val EXTRA_HOUR = "extra_hour"
        const val EXTRA_MINUTE = "extra_minute"
        const val EXTRA_SECOND = "extra_second"
        const val EXTRA_SOUND_KEY = "extra_sound_key"
        const val EXTRA_SOUND_URI = "extra_sound_uri"
        const val EXTRA_TARGET_TYPE = "extra_target_type"
        const val EXTRA_TARGET_ID = "extra_target_id"
        const val EXTRA_REMINDER_ID = "extra_reminder_id"
        const val EXTRA_EPOCH_DAY = "extra_epoch_day"
    }
}
