package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.local.AppDatabase
import com.example.utilities.JalaliCalendar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Locale

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == ACTION_QUICKBOOT_POWERON ||
            intent.action == Intent.ACTION_TIMEZONE_CHANGED ||
            intent.action == Intent.ACTION_DATE_CHANGED
        ) {
            val pendingResult = goAsync()
            val appContext = context.applicationContext
            val db = AppDatabase.getInstance(appContext)
            val scheduler = ReminderScheduler(appContext)

            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val nowMillis = System.currentTimeMillis()
                    val reminders = db.reminderDao().getAllOnce()
                    for (rem in reminders) {
                        if (rem.isEnabled) {
                            val normalizedType = rem.targetType.uppercase(Locale.ROOT)
                            val tag = if (normalizedType == "CUSTOM") {
                                "reminder_${rem.id}"
                            } else {
                                "${rem.targetType.lowercase(Locale.ROOT)}_${rem.targetId}"
                            }
                            val notificationId = when (normalizedType) {
                                "GOAL" -> 10_000 + rem.targetId.toInt()
                                "HABIT" -> 20_000 + rem.targetId.toInt()
                                "ACTIVITY" -> 30_000 + rem.targetId.toInt()
                                "ROUTINE" -> 40_000 + rem.targetId.toInt()
                                else -> 50_000 + rem.id.toInt()
                            }
                            if (rem.isRepeatingDaily) {
                                scheduler.scheduleDailyReminder(
                                    uniqueTag = tag,
                                    notificationId = notificationId,
                                    title = rem.title,
                                    message = rem.message,
                                    hour = rem.hour,
                                    minute = rem.minute
                                )
                            } else {
                                val scheduledMillis = JalaliCalendar.millisAtDateAndTime(
                                    epochDay = rem.epochDay,
                                    hour = rem.hour,
                                    minute = rem.minute
                                )
                                if (scheduledMillis > nowMillis) {
                                    scheduler.scheduleOneTimeReminder(
                                        uniqueTag = tag,
                                        notificationId = notificationId,
                                        title = rem.title,
                                        message = rem.message,
                                        epochDay = rem.epochDay,
                                        hour = rem.hour,
                                        minute = rem.minute
                                    )
                                } else {
                                    // Expired one-time alarm: mark disabled cleanly so it doesn't fire unexpectedly on boot
                                    db.reminderDao().insert(rem.copy(isEnabled = false))
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                } finally {
                    runCatching { pendingResult?.finish() }
                }
            }
        }
    }

    companion object {
        private const val ACTION_QUICKBOOT_POWERON = "android.intent.action.QUICKBOOT_POWERON"
    }
}
