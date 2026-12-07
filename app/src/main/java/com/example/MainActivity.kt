package com.example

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
import com.example.navigation.PlanYarApp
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
        configureAppCheck(this, intent)
        if (intent?.getBooleanExtra("SHOW_REVIEW_DIALOG", false) == true) {
            viewModel.setShowReviewDialog(true)
        }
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
}
