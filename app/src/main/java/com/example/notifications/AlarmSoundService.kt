package com.example.notifications

import android.app.Notification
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
import com.example.R

class AlarmSoundService : Service() {

    private data class ActiveAlarmEntry(
        val notificationId: Int,
        val uniqueTag: String,
        val triggerInstanceId: String,
        val notification: Notification
    )

    private var mediaPlayer: MediaPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var vibrator: Vibrator? = null
    private var audioManager: AudioManager? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private val activeAlarms = linkedMapOf<Int, ActiveAlarmEntry>()
    private var foregroundNotificationId: Int? = null
    private var isAlarmPlaying: Boolean = false

    override fun onCreate() {
        super.onCreate()
        activeInstance = this
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            if (!isAlarmPlaying || activeAlarms.isEmpty()) {
                stopSelf()
            }
            return START_NOT_STICKY
        }

        val action = intent.action
        val title = intent.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() } ?: "یادآور همراه تک۱"
        val message = intent.getStringExtra(EXTRA_MESSAGE)?.takeIf { it.isNotBlank() }
            ?: "زمان انجام فعالیتی است که برای آن یادآوری تنظیم کرده بودید."
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, 88888)
        val uniqueTag = intent.getStringExtra(EXTRA_UNIQUE_TAG)?.takeIf { it.isNotBlank() }
            ?: "alarm_$notificationId"
        val triggerInstanceIdExtra = intent.getStringExtra(EXTRA_TRIGGER_INSTANCE_ID)
        val soundKey = intent.getStringExtra(EXTRA_SOUND_KEY) ?: AlarmSoundOption.DEFAULT_ALARM.key
        val soundUri = intent.getStringExtra(EXTRA_SOUND_URI)

        val parsed = Tak1AlarmCoordinator.parseTargetFromTag(uniqueTag)
        val rawTargetType = intent.getStringExtra(EXTRA_TARGET_TYPE) ?: Tak1AlarmCoordinator.TARGET_CUSTOM
        val targetType = if (rawTargetType == Tak1AlarmCoordinator.TARGET_CUSTOM && parsed.targetType != Tak1AlarmCoordinator.TARGET_CUSTOM) {
            parsed.targetType
        } else {
            rawTargetType
        }
        val targetId = intent.getLongExtra(EXTRA_TARGET_ID, 0L).let { if (it > 0L) it else parsed.targetId }
        val reminderId = intent.getLongExtra(EXTRA_REMINDER_ID, 0L).let { if (it > 0L) it else parsed.reminderId }
        val epochDay = intent.getLongExtra(EXTRA_EPOCH_DAY, 0L)

        if (action == ACTION_STOP_ALARM || action == ACTION_NOTIFICATION_TAP) {
            dismissSingleAlarm(notificationId, triggerInstanceIdExtra)
            return START_NOT_STICKY
        }

        if (action == ACTION_SNOOZE_ALARM) {
            dismissSingleAlarm(notificationId, triggerInstanceIdExtra)
            val cleanMessage = message.removeSuffix(" (تعویق‌یافته)")
            ReminderScheduler(applicationContext).scheduleSnoozeReminder(
                uniqueTag = uniqueTag,
                notificationId = notificationId,
                title = title,
                message = "$cleanMessage (تعویق‌یافته)",
                delayMillis = 5 * 60 * 1000L,
                alarmSoundKey = soundKey,
                alarmSoundUri = soundUri,
                targetType = targetType,
                targetId = targetId,
                reminderId = reminderId,
                epochDay = epochDay
            )
            return START_NOT_STICKY
        }

        val resolvedInstanceId = triggerInstanceIdExtra?.takeIf { it.isNotBlank() }
            ?: "svc:$notificationId:$uniqueTag:${System.nanoTime()}"

        // Idempotent guard: never restart or replay an alarm occurrence that was already tapped/stopped.
        if (AlarmPlaybackStateStore.isDismissed(applicationContext, resolvedInstanceId)) {
            runCatching { NotificationManagerCompat.from(this).cancel(notificationId) }
            if (activeAlarms.isEmpty()) {
                releaseAudioAndHardware()
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                foregroundNotificationId = null
                isAlarmPlaying = false
                stopSelf()
            }
            return START_NOT_STICKY
        }

        val notification = buildAlarmNotification(
            notificationId = notificationId,
            uniqueTag = uniqueTag,
            triggerInstanceId = resolvedInstanceId,
            title = title,
            message = message,
            targetType = targetType,
            targetId = targetId,
            reminderId = reminderId,
            epochDay = epochDay,
            originalIntent = intent
        )

        val previousForegroundId = foregroundNotificationId
        if (previousForegroundId != null && previousForegroundId != notificationId) {
            val prevEntry = activeAlarms[previousForegroundId]
            if (prevEntry != null) {
                runCatching {
                    ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
                    NotificationManagerCompat.from(this).notify(previousForegroundId, prevEntry.notification)
                }
            }
        }

        activeAlarms[notificationId] = ActiveAlarmEntry(
            notificationId = notificationId,
            uniqueTag = uniqueTag,
            triggerInstanceId = resolvedInstanceId,
            notification = notification
        )
        AlarmPlaybackStateStore.markRinging(applicationContext, notificationId, resolvedInstanceId)

        isAlarmPlaying = true
        foregroundNotificationId = notificationId
        ServiceCompat.startForeground(this, notificationId, notification, foregroundServiceTypeCompat())

        acquireWakeLock()
        requestAlarmAudioFocus()
        startAlarmVibration()
        if (mediaPlayer == null || !isPlayerActuallyPlaying()) {
            playAlarmAudioWithFallback(soundKey, soundUri)
        }

        return START_NOT_STICKY
    }

    internal fun dismissSingleAlarm(notificationId: Int, triggerInstanceId: String?) {
        val removed = activeAlarms.remove(notificationId)
        val instanceToDismiss = triggerInstanceId?.takeIf { it.isNotBlank() }
            ?: removed?.triggerInstanceId
            ?: AlarmPlaybackStateStore.getRingingTriggerInstanceId(applicationContext, notificationId)

        AlarmPlaybackStateStore.markDismissed(applicationContext, notificationId, instanceToDismiss)
        runCatching { NotificationManagerCompat.from(this).cancel(notificationId) }

        if (activeAlarms.isNotEmpty()) {
            if (foregroundNotificationId == notificationId) {
                val nextEntry = activeAlarms.values.last()
                runCatching {
                    ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
                    NotificationManagerCompat.from(this).cancel(notificationId)
                    foregroundNotificationId = nextEntry.notificationId
                    ServiceCompat.startForeground(
                        this,
                        nextEntry.notificationId,
                        nextEntry.notification,
                        foregroundServiceTypeCompat()
                    )
                }
            }
            return
        }

        stopAllAudioAndServiceLocked()
    }

    private fun stopAllAudioAndServiceLocked() {
        isAlarmPlaying = false
        foregroundNotificationId = null
        if (activeInstance === this) {
            activeInstance = null
        }
        releaseAudioAndHardware()
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        stopSelf()
    }

    private fun foregroundServiceTypeCompat(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        } else {
            0
        }

    private fun isPlayerActuallyPlaying(): Boolean =
        runCatching { mediaPlayer?.isPlaying == true }.getOrDefault(false)

    private fun buildAlarmNotification(
        notificationId: Int,
        uniqueTag: String,
        triggerInstanceId: String,
        title: String,
        message: String,
        targetType: String,
        targetId: Long,
        reminderId: Long,
        epochDay: Long,
        originalIntent: Intent
    ): Notification {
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
            data = Uri.parse("tak1://alarm-stop/$uniqueTag/$notificationId")
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(EXTRA_UNIQUE_TAG, uniqueTag)
            putExtra(EXTRA_TRIGGER_INSTANCE_ID, triggerInstanceId)
        }
        val stopPi = PendingIntent.getService(
            this,
            (("stop:$uniqueTag:$notificationId").hashCode() and 0x7FFFFFFF).coerceAtLeast(20_000),
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = Intent(this, AlarmSoundService::class.java).apply {
            action = ACTION_SNOOZE_ALARM
            data = Uri.parse("tak1://alarm-snooze/$uniqueTag/$notificationId")
            putExtras(originalIntent)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(EXTRA_UNIQUE_TAG, uniqueTag)
            putExtra(EXTRA_TRIGGER_INSTANCE_ID, triggerInstanceId)
            putExtra(EXTRA_TARGET_TYPE, targetType)
            putExtra(EXTRA_TARGET_ID, targetId)
            putExtra(EXTRA_REMINDER_ID, reminderId)
            putExtra(EXTRA_EPOCH_DAY, epochDay)
        }
        val snoozePi = PendingIntent.getService(
            this,
            (("snooze:$uniqueTag:$notificationId").hashCode() and 0x7FFFFFFF).coerceAtLeast(30_000),
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val tapPi = NotificationHelper.createAlarmNotificationTapPendingIntent(
            context = this,
            notificationId = notificationId,
            uniqueTag = uniqueTag,
            triggerInstanceId = triggerInstanceId,
            targetType = targetType,
            targetId = targetId,
            reminderId = reminderId,
            epochDay = epochDay
        )

        return NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setSilent(true)
            .setOngoing(true)
            .setAutoCancel(true)
            .setContentIntent(tapPi)
            .addAction(0, "توقف", stopPi)
            .addAction(0, "تعویق ۵ دقیقه‌ای", snoozePi)
            .build()
    }

    private fun acquireWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) {
                return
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
            if (audioFocusRequest != null && audioManager != null) return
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
            if (vibrator != null) return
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
    private fun releaseAudioAndHardware() {
        runCatching {
            vibrator?.cancel()
            vibrator = null
        }
        runCatching {
            val player = mediaPlayer
            mediaPlayer = null
            if (player != null) {
                runCatching {
                    if (player.isPlaying) {
                        player.stop()
                    }
                }
                runCatching { player.release() }
            }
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
    }

    internal fun activeAlarmIds(): Set<Int> = activeAlarms.keys.toSet()

    internal fun currentMediaPlayerForTesting(): MediaPlayer? = mediaPlayer

    internal fun isAudioPlayingForTesting(): Boolean = isAlarmPlaying && isPlayerActuallyPlaying()

    override fun onDestroy() {
        if (activeInstance === this) {
            activeInstance = null
        }
        val toClear = activeAlarms.values.toList()
        activeAlarms.clear()
        toClear.forEach { entry ->
            AlarmPlaybackStateStore.markDismissed(applicationContext, entry.notificationId, entry.triggerInstanceId)
            runCatching { NotificationManagerCompat.from(this).cancel(entry.notificationId) }
        }
        isAlarmPlaying = false
        foregroundNotificationId = null
        releaseAudioAndHardware()
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        super.onDestroy()
    }

    companion object {
        const val ALARM_SILENT_CHANNEL_ID = "tak1_alarm_silent_channel"
        const val ACTION_STOP_ALARM = "com.example.notifications.ACTION_STOP_ALARM"
        const val ACTION_SNOOZE_ALARM = "com.example.notifications.ACTION_SNOOZE_ALARM"
        const val ACTION_NOTIFICATION_TAP = "com.example.notifications.ACTION_NOTIFICATION_TAP"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_MESSAGE = "extra_message"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
        const val EXTRA_UNIQUE_TAG = "extra_unique_tag"
        const val EXTRA_TRIGGER_INSTANCE_ID = "extra_trigger_instance_id"
        const val EXTRA_HOUR = "extra_hour"
        const val EXTRA_MINUTE = "extra_minute"
        const val EXTRA_SECOND = "extra_second"
        const val EXTRA_SOUND_KEY = "extra_sound_key"
        const val EXTRA_SOUND_URI = "extra_sound_uri"
        const val EXTRA_TARGET_TYPE = "extra_target_type"
        const val EXTRA_TARGET_ID = "extra_target_id"
        const val EXTRA_REMINDER_ID = "extra_reminder_id"
        const val EXTRA_EPOCH_DAY = "extra_epoch_day"

        @Volatile
        internal var activeInstance: AlarmSoundService? = null

        fun dismissAlarmFromNotificationTap(context: Context, intent: Intent?) {
            if (intent == null) return
            val action = intent.action
            if (action != ACTION_NOTIFICATION_TAP && action != ACTION_STOP_ALARM) return
            val appContext = context.applicationContext
            val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, 88888)
            val triggerInstanceId = intent.getStringExtra(EXTRA_TRIGGER_INSTANCE_ID)

            AlarmPlaybackStateStore.markDismissed(appContext, notificationId, triggerInstanceId)
            runCatching { NotificationManagerCompat.from(appContext).cancel(notificationId) }

            val liveService = activeInstance
            if (liveService != null) {
                liveService.dismissSingleAlarm(notificationId, triggerInstanceId)
            } else if (!AlarmPlaybackStateStore.hasOtherRingingAlarms(appContext, notificationId)) {
                runCatching {
                    appContext.stopService(Intent(appContext, AlarmSoundService::class.java))
                }
            }
        }
    }
}
