package com.example.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R

class AlarmSoundService : Service() {

    private var mediaPlayer: MediaPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var vibrator: Vibrator? = null
    private var audioManager: AudioManager? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var activeNotificationId: Int = 88888
    private var isAlarmPlaying: Boolean = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        val title = intent?.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() } ?: "یادآور همراه تک۱"
        val message = intent?.getStringExtra(EXTRA_MESSAGE)?.takeIf { it.isNotBlank() }
            ?: "زمان انجام فعالیتی است که برای آن یادآوری تنظیم کرده بودید."
        val notificationId = intent?.getIntExtra(EXTRA_NOTIFICATION_ID, 88888) ?: 88888
        val soundKey = intent?.getStringExtra(EXTRA_SOUND_KEY) ?: AlarmSoundOption.DEFAULT_ALARM.key
        val soundUri = intent?.getStringExtra(EXTRA_SOUND_URI)
        val targetType = intent?.getStringExtra(EXTRA_TARGET_TYPE) ?: Tak1AlarmCoordinator.TARGET_CUSTOM

        if (action == ACTION_STOP_ALARM) {
            stopAlarm(notificationId)
            stopSelf()
            return START_NOT_STICKY
        }

        if (action == ACTION_SNOOZE_ALARM) {
            stopAlarm(notificationId)
            val uniqueTag = intent.getStringExtra(EXTRA_UNIQUE_TAG) ?: "snooze_${notificationId}"
            val cleanMessage = message.removeSuffix(" (تعویق‌یافته)")
            ReminderScheduler(applicationContext).scheduleSnoozeReminder(
                uniqueTag = uniqueTag,
                notificationId = notificationId,
                title = title,
                message = "$cleanMessage (تعویق‌یافته)",
                delayMillis = 5 * 60 * 1000L,
                alarmSoundKey = soundKey,
                alarmSoundUri = soundUri,
                targetType = targetType
            )
            stopSelf()
            return START_NOT_STICKY
        }

        if (isAlarmPlaying && activeNotificationId != notificationId) {
            runCatching { NotificationManagerCompat.from(this).cancel(activeNotificationId) }
        }
        activeNotificationId = notificationId
        isAlarmPlaying = true
        acquireWakeLock()
        requestAlarmAudioFocus()
        startForegroundServiceAndPlaySound(
            notificationId = notificationId,
            title = title,
            message = message,
            soundKey = soundKey,
            soundUri = soundUri,
            originalIntent = intent
        )

        return START_STICKY
    }

    private fun acquireWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            wakeLock = pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "Tak1PlanYar::AlarmWakeLock"
            ).apply {
                setReferenceCounted(false)
                acquire(10 * 60 * 1000L)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun requestAlarmAudioFocus() {
        runCatching {
            val am = (getSystemService(Context.AUDIO_SERVICE) as? AudioManager) ?: return
            audioManager = am
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAcceptsDelayedFocusGain(false)
                    .build()
                audioFocusRequest = focusRequest
                am.requestAudioFocus(focusRequest)
            } else {
                am.requestAudioFocus(
                    null,
                    AudioManager.STREAM_ALARM,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
                )
            }
        }
    }

    private fun startForegroundServiceAndPlaySound(
        notificationId: Int,
        title: String,
        message: String,
        soundKey: String,
        soundUri: String?,
        originalIntent: Intent?
    ) {
        val channelId = ALARM_SILENT_CHANNEL_ID
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "زنگ هشدار یادآورهای تک۱",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "پخش زنگ هشدار صوتی و ماندگار برای یادآورهای مهم"
                setSound(null, null)
                enableVibration(false)
                setBypassDnd(true)
            }
            manager.createNotificationChannel(channel)
        }

        val stopIntent = Intent(this, AlarmSoundService::class.java).apply {
            action = ACTION_STOP_ALARM
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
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
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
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
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setSilent(true)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(mainPi)
            .addAction(0, "توقف", stopPi)
            .addAction(0, "تعویق ۵ دقیقه‌ای", snoozePi)
            .build()

        val foregroundType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        } else {
            0
        }
        ServiceCompat.startForeground(this, notificationId, notification, foregroundType)

        startAlarmVibration()
        playAlarmAudioWithFallback(soundKey, soundUri)
    }

    private fun playAlarmAudioWithFallback(soundKey: String, soundUri: String?) {
        val candidates = listOfNotNull(
            AlarmSoundCatalog.resolvePlayableUri(applicationContext, soundKey, soundUri),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        ).distinct()

        for (uri in candidates) {
            if (tryStartPlayer(uri)) return
        }
    }

    private fun tryStartPlayer(uri: Uri): Boolean {
        return try {
            mediaPlayer?.release()
            val player = MediaPlayer().apply {
                setWakeMode(applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
                setDataSource(applicationContext, uri)
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                isLooping = true
                prepare()
                start()
            }
            mediaPlayer = player
            true
        } catch (_: Throwable) {
            runCatching { mediaPlayer?.release() }
            mediaPlayer = null
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun startAlarmVibration() {
        runCatching {
            vibrator?.cancel()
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

    @Suppress("DEPRECATION")
    private fun stopAlarm(notificationId: Int = activeNotificationId) {
        isAlarmPlaying = false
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
            val am = audioManager
            val req = audioFocusRequest
            if (am != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && req != null) {
                    am.abandonAudioFocusRequest(req)
                } else {
                    am.abandonAudioFocus(null)
                }
            }
            audioFocusRequest = null
            audioManager = null
        }
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
            wakeLock = null
        }
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        runCatching {
            val notifManager = NotificationManagerCompat.from(this)
            notifManager.cancel(notificationId)
            if (activeNotificationId != notificationId) {
                notifManager.cancel(activeNotificationId)
            }
        }
    }

    override fun onDestroy() {
        stopAlarm(activeNotificationId)
        super.onDestroy()
    }

    companion object {
        const val ALARM_SILENT_CHANNEL_ID = "tak1_alarm_silent_channel"
        const val ACTION_STOP_ALARM = "com.example.notifications.ACTION_STOP_ALARM"
        const val ACTION_SNOOZE_ALARM = "com.example.notifications.ACTION_SNOOZE_ALARM"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_MESSAGE = "extra_message"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
        const val EXTRA_UNIQUE_TAG = "extra_unique_tag"
        const val EXTRA_HOUR = "extra_hour"
        const val EXTRA_MINUTE = "extra_minute"
        const val EXTRA_SECOND = "extra_second"
        const val EXTRA_SOUND_KEY = "extra_sound_key"
        const val EXTRA_SOUND_URI = "extra_sound_uri"
        const val EXTRA_TARGET_TYPE = "extra_target_type"
    }
}
