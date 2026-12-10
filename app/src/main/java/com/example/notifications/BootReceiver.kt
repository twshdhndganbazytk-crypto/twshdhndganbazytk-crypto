package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.local.AppDatabase
import com.example.data.repository.PlannerRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == ACTION_QUICKBOOT_POWERON ||
            intent.action == Intent.ACTION_TIMEZONE_CHANGED ||
            intent.action == Intent.ACTION_DATE_CHANGED
        ) {
            val pendingResult = goAsync()
            val appContext = context.applicationContext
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
                    runCatching { pendingResult?.finish() }
                }
            }
        }
    }

    companion object {
        private const val ACTION_QUICKBOOT_POWERON = "android.intent.action.QUICKBOOT_POWERON"
    }
}
