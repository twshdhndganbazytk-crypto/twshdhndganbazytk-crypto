package com.example.notifications

import android.content.Context
import com.example.data.local.entity.ActivityTaskEntity
import com.example.data.local.entity.GoalEntity
import com.example.data.local.entity.HabitEntity
import com.example.data.local.entity.ReminderEntity
import com.example.data.local.entity.RoutineEntity
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.PlannerRepository
import com.example.utilities.JalaliCalendar
import java.util.Locale

data class AlarmScheduleOutcome(
    val reminderId: Long,
    val uniqueTag: String,
    val workToken: String,
    val permissionStatus: AlarmPermissionStatus,
    val scheduledEpochDay: Long,
    val scheduledHour: Int,
    val scheduledMinute: Int,
    val scheduledSecond: Int,
    val isRepeatingDaily: Boolean,
    val alarmSoundKey: String,
    val alarmSoundUri: String?,
    val usedExactAlarm: Boolean = false
) {
    val isAlarmFullyPermitted: Boolean
        get() = !permissionStatus.hasCriticalIssue && usedExactAlarm
}

class Tak1AlarmCoordinator(
    private val context: Context,
    private val repository: PlannerRepository,
    private val scheduler: ReminderScheduler = ReminderScheduler(context.applicationContext),
    private val prefsRepository: UserPreferencesRepository? = null
) {
    private val appContext = context.applicationContext

    fun inspectPermissions(): AlarmPermissionStatus = AlarmPermissionHelper.inspect(appContext)

    suspend fun scheduleGoalReminder(goal: GoalEntity): AlarmScheduleOutcome? {
        if (!goal.reminderEnabled || goal.status == "COMPLETED" || goal.status == "ARCHIVED") {
            cancelForTarget(TARGET_GOAL, goal.id)
            return null
        }
        val targetEpochDay = goal.reminderEpochDay ?: goal.startEpochDay
        val body = "زمان رسیدگی به هدف «${goal.title}» است."
        return scheduleTargetReminder(
            targetType = TARGET_GOAL,
            targetId = goal.id,
            title = goal.title,
            message = body,
            epochDay = targetEpochDay,
            hour = goal.reminderHour,
            minute = goal.reminderMinute,
            second = goal.reminderSecond,
            isRepeatingDaily = goal.reminderRepeatingDaily,
            soundKey = goal.alarmSoundKey,
            soundUri = goal.alarmSoundUri
        )
    }

    suspend fun scheduleHabitReminder(habit: HabitEntity): AlarmScheduleOutcome? {
        if (!habit.reminderEnabled || habit.status == "ARCHIVED") {
            cancelForTarget(TARGET_HABIT, habit.id)
            return null
        }
        val body = "زمان انجام عادت «${habit.title}» فرا رسیده است."
        return scheduleTargetReminder(
            targetType = TARGET_HABIT,
            targetId = habit.id,
            title = habit.title,
            message = body,
            epochDay = habit.startEpochDay,
            hour = habit.reminderHour,
            minute = habit.reminderMinute,
            second = habit.reminderSecond,
            isRepeatingDaily = true,
            soundKey = habit.alarmSoundKey,
            soundUri = habit.alarmSoundUri
        )
    }

    suspend fun scheduleActivityReminder(activity: ActivityTaskEntity): AlarmScheduleOutcome? {
        if (!activity.reminderEnabled || activity.isCompleted || activity.isArchived) {
            cancelForTarget(TARGET_ACTIVITY, activity.id)
            return null
        }
        val targetEpochDay = activity.reminderEpochDay ?: activity.dateEpochDay
        val body = "زمان انجام فعالیتی است که برای «${activity.title}» یادآوری تنظیم کرده بودید."
        return scheduleTargetReminder(
            targetType = TARGET_ACTIVITY,
            targetId = activity.id,
            title = activity.title,
            message = body,
            epochDay = targetEpochDay,
            hour = activity.reminderHour,
            minute = activity.reminderMinute,
            second = activity.reminderSecond,
            isRepeatingDaily = false,
            soundKey = activity.alarmSoundKey,
            soundUri = activity.alarmSoundUri
        )
    }

    suspend fun scheduleRoutineReminder(routine: RoutineEntity): AlarmScheduleOutcome? {
        if (!routine.reminderEnabled || !routine.isActive) {
            cancelForTarget(TARGET_ROUTINE, routine.id)
            return null
        }
        val body = "زمان اجرای روتین «${routine.title}» فرا رسیده است."
        return scheduleTargetReminder(
            targetType = TARGET_ROUTINE,
            targetId = routine.id,
            title = routine.title,
            message = body,
            epochDay = JalaliCalendar.todayEpochDay(),
            hour = routine.executionHour,
            minute = routine.executionMinute,
            second = routine.executionSecond,
            isRepeatingDaily = true,
            soundKey = routine.alarmSoundKey,
            soundUri = routine.alarmSoundUri
        )
    }

    suspend fun scheduleDailySummaryReminder(
        enabled: Boolean,
        hour: Int,
        minute: Int,
        second: Int = 0,
        soundKey: String = AlarmSoundOption.DEFAULT_ALARM.key,
        soundUri: String? = null
    ): AlarmScheduleOutcome? {
        val cleanHour = hour.coerceIn(0, 23)
        val cleanMinute = minute.coerceIn(0, 59)
        val cleanSecond = second.coerceIn(0, 59)
        prefsRepository?.setDailySummaryReminder(
            enabled = enabled,
            hour = cleanHour,
            minute = cleanMinute,
            second = cleanSecond,
            soundKey = soundKey,
            soundUri = soundUri
        )
        if (!enabled) {
            cancelForTarget(TARGET_DAILY_PLAN, DAILY_PLAN_TARGET_ID)
            scheduler.cancelReminder(DAILY_SUMMARY_TAG)
            NotificationHelper.cancelNotification(appContext, DAILY_PLAN_NOTIFICATION_ID)
            return null
        }
        return scheduleTargetReminder(
            targetType = TARGET_DAILY_PLAN,
            targetId = DAILY_PLAN_TARGET_ID,
            title = "مرور برنامه روزانه همراه تک۱",
            message = "زمان جمع‌بندی و بررسی برنامه‌ها و کارهای امروز فرا رسیده است.",
            epochDay = JalaliCalendar.todayEpochDay(),
            hour = cleanHour,
            minute = cleanMinute,
            second = cleanSecond,
            isRepeatingDaily = true,
            soundKey = soundKey,
            soundUri = soundUri
        )
    }

    suspend fun scheduleCustomReminder(
        title: String,
        message: String,
        epochDay: Long,
        hour: Int,
        minute: Int,
        second: Int = 0,
        isRepeatingDaily: Boolean = false,
        soundKey: String = AlarmSoundOption.DEFAULT_ALARM.key,
        soundUri: String? = null,
        targetType: String = TARGET_CUSTOM,
        targetId: Long = 0L
    ): AlarmScheduleOutcome {
        val normalizedType = targetType.uppercase(Locale.ROOT)
        val cleanHour = hour.coerceIn(0, 23)
        val cleanMinute = minute.coerceIn(0, 59)
        val cleanSecond = second.coerceIn(0, 59)
        val cleanTitle = title.trim().ifBlank { "یادآور شخصی" }
        val cleanMessage = message.trim().ifBlank {
            "زمان انجام یادآوری «$cleanTitle» فرا رسیده است."
        }

        if (normalizedType != TARGET_CUSTOM && targetId > 0L) {
            return scheduleTargetReminder(
                targetType = normalizedType,
                targetId = targetId,
                title = cleanTitle,
                message = cleanMessage,
                epochDay = epochDay,
                hour = cleanHour,
                minute = cleanMinute,
                second = cleanSecond,
                isRepeatingDaily = isRepeatingDaily,
                soundKey = soundKey,
                soundUri = soundUri
            )
        }

        val initialEntity = ReminderEntity(
            targetType = TARGET_CUSTOM,
            targetId = targetId,
            title = cleanTitle,
            message = cleanMessage,
            hour = cleanHour,
            minute = cleanMinute,
            second = cleanSecond,
            epochDay = epochDay,
            isRepeatingDaily = isRepeatingDaily,
            isEnabled = true,
            alarmSoundKey = soundKey,
            alarmSoundUri = soundUri
        )
        val insertedId = repository.replaceReminderForTargetIfNonCustom(initialEntity)
        val uniqueTag = uniqueTagFor(TARGET_CUSTOM, targetId, insertedId)
        val notificationId = notificationIdFor(TARGET_CUSTOM, targetId, insertedId)

        val dispatch = if (isRepeatingDaily) {
            scheduler.scheduleDailyReminderWithStatus(
                uniqueTag = uniqueTag,
                notificationId = notificationId,
                title = cleanTitle,
                message = cleanMessage,
                hour = cleanHour,
                minute = cleanMinute,
                second = cleanSecond,
                alarmSoundKey = soundKey,
                alarmSoundUri = soundUri,
                targetType = TARGET_CUSTOM,
                targetId = targetId,
                reminderId = insertedId,
                epochDay = epochDay
            )
        } else {
            scheduler.scheduleOneTimeReminderWithStatus(
                uniqueTag = uniqueTag,
                notificationId = notificationId,
                title = cleanTitle,
                message = cleanMessage,
                epochDay = epochDay,
                hour = cleanHour,
                minute = cleanMinute,
                second = cleanSecond,
                alarmSoundKey = soundKey,
                alarmSoundUri = soundUri,
                targetType = TARGET_CUSTOM,
                targetId = targetId,
                reminderId = insertedId
            )
        }

        repository.updateReminderWorkToken(insertedId, dispatch.workToken)
        return AlarmScheduleOutcome(
            reminderId = insertedId,
            uniqueTag = uniqueTag,
            workToken = dispatch.workToken,
            permissionStatus = inspectPermissions(),
            scheduledEpochDay = epochDay,
            scheduledHour = cleanHour,
            scheduledMinute = cleanMinute,
            scheduledSecond = cleanSecond,
            isRepeatingDaily = isRepeatingDaily,
            alarmSoundKey = soundKey,
            alarmSoundUri = soundUri,
            usedExactAlarm = dispatch.usedExactAlarm
        )
    }

    suspend fun cancelForTarget(targetType: String, targetId: Long) {
        val normalized = targetType.uppercase(Locale.ROOT)
        val existing = repository.getRemindersForTarget(normalized, targetId)
        existing.forEach { rem ->
            val tag = uniqueTagFor(normalized, targetId, rem.id)
            scheduler.cancelReminder(tag)
            NotificationHelper.cancelNotification(
                appContext,
                notificationIdFor(normalized, targetId, rem.id)
            )
        }
        val defaultTag = uniqueTagFor(normalized, targetId, 0L)
        scheduler.cancelReminder(defaultTag)
        NotificationHelper.cancelNotification(
            appContext,
            notificationIdFor(normalized, targetId, 0L)
        )
        repository.removeReminderForTarget(normalized, targetId)
    }

    suspend fun cancelCustomReminder(reminderId: Long) {
        val tag = uniqueTagFor(TARGET_CUSTOM, 0L, reminderId)
        scheduler.cancelReminder(tag)
        NotificationHelper.cancelNotification(
            appContext,
            notificationIdFor(TARGET_CUSTOM, 0L, reminderId)
        )
        repository.deleteReminderById(reminderId)
    }

    suspend fun rescheduleAllActiveRemindersOnBoot(nowMillis: Long = System.currentTimeMillis()): Int {
        var rescheduledCount = 0
        val reminders = repository.getAllRemindersOnce()
        for (rem in reminders) {
            if (!rem.isEnabled) continue
            val normalizedType = rem.targetType.uppercase(Locale.ROOT)
            val tag = uniqueTagFor(normalizedType, rem.targetId, rem.id)
            val notificationId = notificationIdFor(normalizedType, rem.targetId, rem.id)

            if (rem.isRepeatingDaily) {
                val token = scheduler.scheduleDailyReminder(
                    uniqueTag = tag,
                    notificationId = notificationId,
                    title = rem.title,
                    message = rem.message,
                    hour = rem.hour,
                    minute = rem.minute,
                    second = rem.second,
                    alarmSoundKey = rem.alarmSoundKey,
                    alarmSoundUri = rem.alarmSoundUri,
                    targetType = normalizedType,
                    targetId = rem.targetId,
                    reminderId = rem.id,
                    epochDay = rem.epochDay
                )
                if (rem.workRequestUuid != token) {
                    repository.updateReminderWorkToken(rem.id, token)
                }
                rescheduledCount++
            } else {
                val scheduledMillis = JalaliCalendar.millisAtDateAndTime(
                    epochDay = rem.epochDay,
                    hour = rem.hour,
                    minute = rem.minute,
                    second = rem.second
                )
                if (scheduledMillis > nowMillis) {
                    val token = scheduler.scheduleOneTimeReminder(
                        uniqueTag = tag,
                        notificationId = notificationId,
                        title = rem.title,
                        message = rem.message,
                        epochDay = rem.epochDay,
                        hour = rem.hour,
                        minute = rem.minute,
                        second = rem.second,
                        alarmSoundKey = rem.alarmSoundKey,
                        alarmSoundUri = rem.alarmSoundUri,
                        targetType = normalizedType,
                        targetId = rem.targetId,
                        reminderId = rem.id
                    )
                    if (rem.workRequestUuid != token) {
                        repository.updateReminderWorkToken(rem.id, token)
                    }
                    rescheduledCount++
                } else {
                    scheduler.cancelReminder(tag)
                    repository.setReminderEnabled(rem.id, false)
                }
            }
        }
        return rescheduledCount
    }

    private suspend fun scheduleTargetReminder(
        targetType: String,
        targetId: Long,
        title: String,
        message: String,
        epochDay: Long,
        hour: Int,
        minute: Int,
        second: Int,
        isRepeatingDaily: Boolean,
        soundKey: String,
        soundUri: String?
    ): AlarmScheduleOutcome {
        val normalizedType = targetType.uppercase(Locale.ROOT)
        val cleanHour = hour.coerceIn(0, 23)
        val cleanMinute = minute.coerceIn(0, 59)
        val cleanSecond = second.coerceIn(0, 59)
        val uniqueTag = uniqueTagFor(normalizedType, targetId, 0L)
        val notificationId = notificationIdFor(normalizedType, targetId, 0L)

        scheduler.cancelReminder(uniqueTag)
        val dispatch = if (isRepeatingDaily) {
            scheduler.scheduleDailyReminderWithStatus(
                uniqueTag = uniqueTag,
                notificationId = notificationId,
                title = title,
                message = message,
                hour = cleanHour,
                minute = cleanMinute,
                second = cleanSecond,
                alarmSoundKey = soundKey,
                alarmSoundUri = soundUri,
                targetType = normalizedType,
                targetId = targetId,
                epochDay = epochDay
            )
        } else {
            scheduler.scheduleOneTimeReminderWithStatus(
                uniqueTag = uniqueTag,
                notificationId = notificationId,
                title = title,
                message = message,
                epochDay = epochDay,
                hour = cleanHour,
                minute = cleanMinute,
                second = cleanSecond,
                alarmSoundKey = soundKey,
                alarmSoundUri = soundUri,
                targetType = normalizedType,
                targetId = targetId
            )
        }

        val reminderId = repository.replaceReminderForTarget(
            ReminderEntity(
                targetType = normalizedType,
                targetId = targetId,
                title = title,
                message = message,
                hour = cleanHour,
                minute = cleanMinute,
                second = cleanSecond,
                epochDay = epochDay,
                isRepeatingDaily = isRepeatingDaily,
                isEnabled = true,
                workRequestUuid = dispatch.workToken,
                alarmSoundKey = soundKey,
                alarmSoundUri = soundUri
            )
        )

        return AlarmScheduleOutcome(
            reminderId = reminderId,
            uniqueTag = uniqueTag,
            workToken = dispatch.workToken,
            permissionStatus = inspectPermissions(),
            scheduledEpochDay = epochDay,
            scheduledHour = cleanHour,
            scheduledMinute = cleanMinute,
            scheduledSecond = cleanSecond,
            isRepeatingDaily = isRepeatingDaily,
            alarmSoundKey = soundKey,
            alarmSoundUri = soundUri,
            usedExactAlarm = dispatch.usedExactAlarm
        )
    }

    companion object {
        const val TARGET_GOAL = "GOAL"
        const val TARGET_HABIT = "HABIT"
        const val TARGET_ACTIVITY = "ACTIVITY"
        const val TARGET_ROUTINE = "ROUTINE"
        const val TARGET_DAILY_PLAN = "DAILY_PLAN"
        const val TARGET_CUSTOM = "CUSTOM"

        const val DAILY_PLAN_TARGET_ID = 1L
        const val DAILY_SUMMARY_TAG = "daily_summary_reminder"
        const val DAILY_PLAN_NOTIFICATION_ID = 8001

        fun uniqueTagFor(targetType: String, targetId: Long, reminderId: Long): String {
            return when (val normalized = targetType.uppercase(Locale.ROOT)) {
                TARGET_CUSTOM -> "reminder_$reminderId"
                TARGET_DAILY_PLAN -> DAILY_SUMMARY_TAG
                else -> "${normalized.lowercase(Locale.ROOT)}_$targetId"
            }
        }

        fun notificationIdFor(targetType: String, targetId: Long, reminderId: Long): Int {
            return when (targetType.uppercase(Locale.ROOT)) {
                TARGET_GOAL -> 10_000 + (targetId.toInt() and 0x1FFF)
                TARGET_HABIT -> 20_000 + (targetId.toInt() and 0x1FFF)
                TARGET_ACTIVITY -> 30_000 + (targetId.toInt() and 0x1FFF)
                TARGET_ROUTINE -> 40_000 + (targetId.toInt() and 0x1FFF)
                TARGET_DAILY_PLAN -> DAILY_PLAN_NOTIFICATION_ID
                else -> 50_000 + (reminderId.toInt() and 0x3FFF)
            }
        }

        data class ParsedAlarmTarget(
            val targetType: String,
            val targetId: Long,
            val reminderId: Long
        )

        fun parseTargetFromTag(uniqueTag: String?): ParsedAlarmTarget {
            val raw = uniqueTag?.trim().orEmpty().removePrefix("snooze_")
            if (raw == DAILY_SUMMARY_TAG) {
                return ParsedAlarmTarget(TARGET_DAILY_PLAN, DAILY_PLAN_TARGET_ID, 0L)
            }
            val parts = raw.split("_", limit = 2)
            if (parts.size == 2) {
                val id = parts[1].toLongOrNull() ?: 0L
                return when (parts[0].uppercase(Locale.ROOT)) {
                    "GOAL" -> ParsedAlarmTarget(TARGET_GOAL, id, 0L)
                    "HABIT" -> ParsedAlarmTarget(TARGET_HABIT, id, 0L)
                    "ACTIVITY" -> ParsedAlarmTarget(TARGET_ACTIVITY, id, 0L)
                    "ROUTINE" -> ParsedAlarmTarget(TARGET_ROUTINE, id, 0L)
                    "REMINDER" -> ParsedAlarmTarget(TARGET_CUSTOM, 0L, id)
                    else -> ParsedAlarmTarget(TARGET_CUSTOM, 0L, 0L)
                }
            }
            return ParsedAlarmTarget(TARGET_CUSTOM, 0L, 0L)
        }
    }
}
