package com.fastorderpro.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fastorderpro.app.navigation.FastOrderNavHost
import com.fastorderpro.core.designsystem.theme.FastOrderTheme
import com.fastorderpro.core.designsystem.theme.ThemePreferenceStore
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var themePreferenceStore: ThemePreferenceStore

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val themePreference by themePreferenceStore.preference.collectAsStateWithLifecycle()
            FastOrderTheme(themePreference = themePreference) {
                FastOrderNavHost(
                    themePreference = themePreference,
                    onSelectThemePreference = themePreferenceStore::setPreference
                )
            }
        }
    }
}
