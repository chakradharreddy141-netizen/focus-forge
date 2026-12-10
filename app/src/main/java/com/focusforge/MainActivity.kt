package com.focusforge

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.focusforge.data.prefs.FocusForgePreferences
import com.focusforge.data.prefs.FocusForgeSettings
import com.focusforge.ui.FocusForgeNavHost
import com.focusforge.ui.theme.FocusForgeTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var preferences: FocusForgePreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settingsState by preferences.settings.collectAsState(initial = null)
            val currentSettings = settingsState

            if (currentSettings != null) {
                FocusForgeTheme(
                    appThemeMode = currentSettings.appThemeMode,
                    amoledDark = currentSettings.amoledDarkMode,
                    dynamicColor = currentSettings.dynamicColors
                ) {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        FocusForgeNavHost(
                            onboardingCompleted = currentSettings.onboardingCompleted,
                            onCompleteOnboarding = {
                                lifecycleScope.launch {
                                    preferences.setOnboardingCompleted(true)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
