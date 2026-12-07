package com.example.notifications

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.data.preferences.UserPreferencesRepository
import kotlinx.coroutines.flow.first

class ReviewReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = UserPreferencesRepository(applicationContext).preferencesFlow.first()
        if (prefs.reviewDialogShown) return Result.success()

        val context = applicationContext
        val hasPermission = NotificationHelper.hasNotificationPermission(context)

        if (hasPermission && prefs.notificationsEnabled) {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("SHOW_REVIEW_DIALOG", true)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                9988,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, NotificationHelper.CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("امتیاز و نظر به همراه تک1 ⭐️")
                .setContentText("از استفاده از همراه تک1 لذت می‌برید؟ نظرتان برای ما بسیار ارزشمند است.")
                .setStyle(NotificationCompat.BigTextStyle().bigText("از استفاده از همراه تک1 لذت می‌برید؟ لطفاً نظرتان را در کافه‌بازار یا مایکت با ما در میان بگذارید."))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            NotificationManagerCompat.from(context).notify(9988, notification)
        }

        return Result.success()
    }
}
