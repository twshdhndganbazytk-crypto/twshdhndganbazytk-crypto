package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

object NotificationHelper {
    const val CHANNEL_ID = "planyar_reminders_channel"
    private const val CHANNEL_NAME = "یادآورهای همراه تک1"
    private const val CHANNEL_DESC = "اعلان‌های یادآور هدف‌ها، عادت‌ها، فعالیت‌ها و روتین‌ها"

    const val REGISTRATION_CHANNEL_ID = "tak1_registration_channel"
    private const val REGISTRATION_CHANNEL_NAME = "ثبت فعالیت‌ها و یادآورها"
    private const val REGISTRATION_CHANNEL_DESC = "اعلان تأیید ثبت اهداف، فعالیت‌ها، برنامه‌ها و یادآورها"

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val reminderChannel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = CHANNEL_DESC
                enableVibration(true)
            }
            manager.createNotificationChannel(reminderChannel)

            val regChannel = NotificationChannel(
                REGISTRATION_CHANNEL_ID,
                REGISTRATION_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = REGISTRATION_CHANNEL_DESC
                enableVibration(true)
            }
            manager.createNotificationChannel(regChannel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun createAlarmNotificationTapPendingIntent(
        context: Context,
        notificationId: Int,
        uniqueTag: String,
        triggerInstanceId: String?,
        targetType: String,
        targetId: Long,
        reminderId: Long = 0L,
        epochDay: Long = 0L
    ): PendingIntent {
        val cleanTag = uniqueTag.ifBlank { "alarm_$notificationId" }
        val intent = Intent(context, MainActivity::class.java).apply {
            action = AlarmSoundService.ACTION_NOTIFICATION_TAP
            data = Uri.parse("tak1://alarm-tap/$cleanTag/$notificationId")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(AlarmSoundService.EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(AlarmSoundService.EXTRA_UNIQUE_TAG, cleanTag)
            if (!triggerInstanceId.isNullOrBlank()) {
                putExtra(AlarmSoundService.EXTRA_TRIGGER_INSTANCE_ID, triggerInstanceId)
            }
            putExtra(AlarmSoundService.EXTRA_TARGET_TYPE, targetType)
            putExtra(AlarmSoundService.EXTRA_TARGET_ID, targetId)
            putExtra(AlarmSoundService.EXTRA_REMINDER_ID, reminderId)
            putExtra(AlarmSoundService.EXTRA_EPOCH_DAY, epochDay)
        }
        val reqCode = (("tap:$cleanTag:$notificationId").hashCode() and 0x7FFFFFFF).coerceAtLeast(10_000)
        return PendingIntent.getActivity(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun showReminderNotification(
        context: Context,
        notificationId: Int,
        title: String,
        body: String,
        uniqueTag: String? = null,
        triggerInstanceId: String? = null,
        targetType: String = Tak1AlarmCoordinator.TARGET_CUSTOM,
        targetId: Long = 0L,
        reminderId: Long = 0L,
        epochDay: Long = 0L
    ) {
        createNotificationChannel(context)
        if (!hasNotificationPermission(context)) return

        val resolvedTag = uniqueTag ?: "reminder_$notificationId"
        val pendingIntent = createAlarmNotificationTapPendingIntent(
            context = context,
            notificationId = notificationId,
            uniqueTag = resolvedTag,
            triggerInstanceId = triggerInstanceId,
            targetType = targetType,
            targetId = targetId,
            reminderId = reminderId,
            epochDay = epochDay
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }

    fun cancelNotification(context: Context, notificationId: Int) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(notificationId)
        }
    }

    fun showRegistrationNotification(
        context: Context,
        itemType: String,
        title: String,
        details: String = ""
    ) {
        createNotificationChannel(context)
        if (!hasNotificationPermission(context)) return

        val notificationId = (System.currentTimeMillis() and 0x7FFFFFFF).toInt()
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notifTitle = "✓ $itemType با موفقیت ثبت شد"
        val notifBody = if (details.isNotBlank()) "$title\n$details" else title

        val notification = NotificationCompat.Builder(context, REGISTRATION_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(notifTitle)
            .setContentText(notifBody)
            .setStyle(NotificationCompat.BigTextStyle().bigText(notifBody))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }
}
