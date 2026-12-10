package com.example.notifications

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import com.example.data.local.AppDatabase
import com.example.data.repository.PlannerRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        val isPermissionStateChanged = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            action == AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
        } else {
            action == ACTION_EXACT_ALARM_PERMISSION_CHANGED
        }
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == ACTION_QUICKBOOT_POWERON ||
            action == Intent.ACTION_TIMEZONE_CHANGED ||
            action == Intent.ACTION_DATE_CHANGED ||
            action == Intent.ACTION_TIME_CHANGED ||
            isPermissionStateChanged
        ) {
            val pendingResult = goAsync()
            val appContext = context.applicationContext
            val wakeLock = runCatching {
                val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
                pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Tak1PlanYar::BootRescheduleLock")?.apply {
                    setReferenceCounted(false)
                    acquire(15_000L)
                }
            }.getOrNull()

            val coordinator = Tak1AlarmCoordinator(
                context = appContext,
                repository = PlannerRepository(AppDatabase.getInstance(appContext)),
                scheduler = ReminderScheduler(appContext)
            )

            CoroutineScope(Dispatchers.IO).launch {
                try {
                    coordinator.rescheduleAllActiveRemindersOnBoot()
                } catch (e: Exception) {
                    e.printStackTrace()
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
    }

    companion object {
        private const val ACTION_QUICKBOOT_POWERON = "android.intent.action.QUICKBOOT_POWERON"
        private const val ACTION_EXACT_ALARM_PERMISSION_CHANGED =
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"
    }
}
