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
        if (prefs.notificationsEnabled) {
            postReviewNotification(context)
        }

        return Result.success()
    }

    companion object {
        const val NOTIFICATION_ID = 9988
        private const val ACTION_MYKET_REQUEST_CODE = 9989
        const val EXTRA_SHOW_REVIEW_DIALOG = "SHOW_REVIEW_DIALOG"
        const val EXTRA_OPEN_MYKET_REVIEW = "OPEN_MYKET_REVIEW"

        fun postReviewNotification(context: Context): Boolean {
            NotificationHelper.createNotificationChannel(context)
            if (!NotificationHelper.hasNotificationPermission(context)) return false

            val dialogIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_SHOW_REVIEW_DIALOG, true)
            }
            val dialogPendingIntent = PendingIntent.getActivity(
                context,
                NOTIFICATION_ID,
                dialogIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val directMyketIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_MYKET_REVIEW, true)
            }
            val directMyketPendingIntent = PendingIntent.getActivity(
                context,
                ACTION_MYKET_REQUEST_CODE,
                directMyketIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, NotificationHelper.CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setColor(0xFFD9AE56.toInt())
                .setSubText("مایکت")
                .setContentTitle("امتیاز و نظر در مایکت ⭐")
                .setContentText("تجربه‌تان با همراه تک۱ چطور بود؟ با ثبت نظر در مایکت از ما حمایت کنید.")
                .setStyle(
                    NotificationCompat.BigTextStyle()
                        .setBigContentTitle("حمایت از همراه تک۱ در مایکت ⭐")
                        .bigText(
                            "اگر همراه تک۱ در نظم‌دهی کارها و اهدافتان مفید بوده، خوشحال می‌شویم امتیاز و نظر ارزشمند خود را در مایکت ثبت کنید."
                        )
                )
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .setContentIntent(dialogPendingIntent)
                .addAction(0, "ثبت نظر در مایکت", directMyketPendingIntent)
                .build()

            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            return true
        }
    }
}
