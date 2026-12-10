package com.example.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R

class AlarmSoundService : Service() {

    private var mediaPlayer: MediaPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var vibrator: Vibrator? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        val title = intent?.getStringExtra(EXTRA_TITLE) ?: "یادآور همراه تک۱"
        val message = intent?.getStringExtra(EXTRA_MESSAGE) ?: "زمان موعود فرا رسیده است."
        val notificationId = intent?.getIntExtra(EXTRA_NOTIFICATION_ID, 88888) ?: 88888

        if (action == ACTION_STOP_ALARM) {
            stopAlarm()
            stopSelf()
            return START_NOT_STICKY
        }

        if (action == ACTION_SNOOZE_ALARM) {
            stopAlarm()
            val uniqueTag = intent?.getStringExtra(EXTRA_UNIQUE_TAG) ?: "snooze_${notificationId}"
            val cleanMessage = message.removeSuffix(" (تعویق‌یافته)")
            ReminderScheduler(applicationContext).scheduleSnoozeReminder(
                uniqueTag = uniqueTag,
                notificationId = notificationId,
                title = title,
                message = "$cleanMessage (تعویق‌یافته)",
                delayMillis = 5 * 60 * 1000L
            )
            stopSelf()
            return START_NOT_STICKY
        }

        acquireWakeLock()
        startForegroundServiceAndPlaySound(notificationId, title, message, intent)

        return START_STICKY
    }

    private fun acquireWakeLock() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE,
                "Tak1PlanYar::AlarmWakeLock"
            ).apply {
                acquire(3 * 60 * 1000L)
            }
        } catch (_: Throwable) {
        }
    }

    private fun startForegroundServiceAndPlaySound(
        notificationId: Int,
        title: String,
        message: String,
        originalIntent: Intent?
    ) {
        val channelId = "tak1_alarm_service_channel"
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "زنگ هشدار یادآورهای تک۱",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "پخش زنگ هشدار صوتی برای یادآورهای مهم"
                enableVibration(true)
            }
            manager.createNotificationChannel(channel)
        }

        val stopIntent = Intent(this, AlarmSoundService::class.java).apply {
            action = ACTION_STOP_ALARM
        }
        val stopPi = PendingIntent.getService(
            this,
            notificationId + 1000,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = Intent(this, AlarmSoundService::class.java).apply {
            action = ACTION_SNOOZE_ALARM
            putExtras(originalIntent ?: Intent())
        }
        val snoozePi = PendingIntent.getService(
            this,
            notificationId + 2000,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val mainIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val mainPi = PendingIntent.getActivity(
            this,
            notificationId,
            mainIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(mainPi)
            .addAction(0, "توقف", stopPi)
            .addAction(0, "تعویق ۵ دقیقه‌ای", snoozePi)
            .build()

        startForeground(notificationId, notification)

        startAlarmVibration()

        try {
            val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)

            mediaPlayer?.release()
            mediaPlayer = MediaPlayer().apply {
                setDataSource(applicationContext, alarmUri)
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                isLooping = true
                prepare()
                start()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    @Suppress("DEPRECATION")
    private fun startAlarmVibration() {
        runCatching {
            vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            val pattern = longArrayOf(0L, 600L, 400L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = VibrationEffect.createWaveform(pattern, 0)
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                vibrator?.vibrate(effect, attrs)
            } else {
                vibrator?.vibrate(pattern, 0)
            }
        }
    }

    private fun stopAlarm() {
        runCatching {
            vibrator?.cancel()
            vibrator = null
        }
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
            mediaPlayer = null
        }
        runCatching {
            wakeLock?.release()
            wakeLock = null
        }
        runCatching {
            stopForeground(STOP_FOREGROUND_REMOVE)
        }
    }

    override fun onDestroy() {
        stopAlarm()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP_ALARM = "com.example.notifications.ACTION_STOP_ALARM"
        const val ACTION_SNOOZE_ALARM = "com.example.notifications.ACTION_SNOOZE_ALARM"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_MESSAGE = "extra_message"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
        const val EXTRA_UNIQUE_TAG = "extra_unique_tag"
        const val EXTRA_HOUR = "extra_hour"
        const val EXTRA_MINUTE = "extra_minute"
    }
}
