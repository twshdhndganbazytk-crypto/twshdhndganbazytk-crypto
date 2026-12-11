package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.components.MyketReviewHelper
import com.example.navigation.PlanYarApp
import com.example.notifications.AlarmSoundService
import com.example.notifications.NotificationHelper
import com.example.notifications.ReviewReminderWorker
import com.example.presentation.PlannerViewModel
import com.example.ui.theme.AccentThemePreset
import com.example.ui.theme.PlanYarTheme
import com.example.ui.theme.ThemeMode
import com.example.utilities.configureAppCheck

class MainActivity : ComponentActivity() {
    private val viewModel: PlannerViewModel by viewModels {
        PlannerViewModel.factory(application as PlanYarApplication)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIncomingIntent(intent, allowNavigation = savedInstanceState == null)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val accentPreset = AccentThemePreset.fromKey(uiState.preferences.accentThemeKey)
            val themeMode = ThemeMode.fromKey(uiState.preferences.themeModeKey)
            val isDark = when (themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            LaunchedEffect(isDark) {
                val style = if (isDark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            PlanYarTheme(
                accentPreset = accentPreset,
                themeMode = themeMode
            ) {
                PlanYarApp(
                    viewModel = viewModel,
                    state = uiState,
                    onExitApp = { finish() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent, allowNavigation = true)
    }

    private fun handleIncomingIntent(intent: Intent?, allowNavigation: Boolean) {
        configureAppCheck(this, intent)
        if (intent?.getBooleanExtra(ReviewReminderWorker.EXTRA_OPEN_MYKET_REVIEW, false) == true) {
            NotificationHelper.cancelNotification(applicationContext, ReviewReminderWorker.NOTIFICATION_ID)
            viewModel.markReviewPromptHandled()
            MyketReviewHelper.openMyketReview(this)
        } else if (intent?.getBooleanExtra(ReviewReminderWorker.EXTRA_SHOW_REVIEW_DIALOG, false) == true) {
            NotificationHelper.cancelNotification(applicationContext, ReviewReminderWorker.NOTIFICATION_ID)
            viewModel.setShowReviewDialog(true)
        }
        AlarmSoundService.dismissAlarmFromNotificationTap(applicationContext, intent)
        if (allowNavigation && intent?.action == AlarmSoundService.ACTION_NOTIFICATION_TAP) {
            viewModel.handleAlarmNotificationIntent(intent)
        }
    }
}
