package com.yehor.finora

import android.content.Context
import android.os.Bundle
import com.yehor.finora.data.settings.LocaleResolution
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yehor.finora.ui.navigation.FinoraShell
import com.yehor.finora.ui.settings.SettingsViewModel
import com.yehor.finora.ui.update.UpdatePrompt
import com.yehor.finora.designsystem.theme.FinoraTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleResolution.wrap(newBase))
    }

    override fun onStart() {
        super.onStart()
        // Re-check staleness when the app returns to the foreground.
        val app = application as FinoraApp
        app.rates.requestRefresh()
        app.recurring.requestGenerate()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settingsViewModel: SettingsViewModel = hiltViewModel()
            val state by settingsViewModel.state.collectAsStateWithLifecycle()
            FinoraTheme(themeMode = state.themeMode) {
                FinoraShell()
                UpdatePrompt()
            }
        }
    }
}
