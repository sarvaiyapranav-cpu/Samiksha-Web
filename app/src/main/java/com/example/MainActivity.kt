package com.example

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.SamikshaRepository
import com.example.data.ThemePreferencesRepository
import com.example.data.cloud.SamikshaCloudSync
import com.example.data.local.SamikshaDatabase
import com.example.ui.SamikshaApp
import com.example.ui.SamikshaViewModel
import com.example.ui.theme.SamikshaTheme

class MainActivity : ComponentActivity() {

    private val viewModel: SamikshaViewModel by viewModels {
        val db = SamikshaDatabase.getInstance(applicationContext)
        val themePrefs = ThemePreferencesRepository(applicationContext)
        val cloudSync = SamikshaCloudSync(
            context = applicationContext,
            dao = db.samikshaDao(),
            themePreferencesRepository = themePrefs
        )
        val repository = SamikshaRepository(db.samikshaDao(), cloudSync)
        SamikshaViewModel.Factory(repository, themePrefs, cloudSync)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val isDark = uiState.isWarmDarkMode

            LaunchedEffect(isDark) {
                val barStyle = if (isDark) {
                    SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                } else {
                    SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle
                )
            }

            SamikshaTheme(darkTheme = isDark) {
                SamikshaApp(viewModel = viewModel)
            }
        }
    }
}
