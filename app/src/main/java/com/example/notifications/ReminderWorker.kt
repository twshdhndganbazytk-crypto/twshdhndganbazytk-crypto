package com.example.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.preferences.UserPreferencesRepository
import kotlinx.coroutines.flow.first

class ReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = UserPreferencesRepository(applicationContext).preferencesFlow.first()
        if (!prefs.notificationsEnabled) return Result.success()

        val title = inputData.getString(KEY_TITLE) ?: "یادآور همراه تک1"
        val message = inputData.getString(KEY_MESSAGE) ?: "زمان رسیدگی به برنامه شما فرا رسیده است."
        val notifId = inputData.getInt(KEY_NOTIFICATION_ID, System.currentTimeMillis().toInt())

        NotificationHelper.showReminderNotification(
            context = applicationContext,
            notificationId = notifId,
            title = title,
            body = message
        )
        return Result.success()
    }

    companion object {
        const val KEY_TITLE = "reminder_title"
        const val KEY_MESSAGE = "reminder_message"
        const val KEY_NOTIFICATION_ID = "reminder_notification_id"
    }
}
