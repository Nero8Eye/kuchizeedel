package io.github.nero8eye.kuchizeedel

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nero8eye.kuchizeedel.data.settings.AppSettings
import io.github.nero8eye.kuchizeedel.ui.KuchizeedelNavHost
import io.github.nero8eye.kuchizeedel.ui.theme.KuchizeedelTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as KuchizeedelApp
        setContent {
            val settings by app.settings.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
            KuchizeedelTheme(themeMode = settings.themeMode) {
                KuchizeedelNavHost(app = app, settings = settings)
            }
        }
    }
}
