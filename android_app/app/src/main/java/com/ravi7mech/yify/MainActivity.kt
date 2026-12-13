package com.ravi7mech.yify

import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import com.ravi7mech.yify.data.ThemeMode
import com.ravi7mech.yify.stream.DownloadService
import com.ravi7mech.yify.ui.navigation.AppNavHost
import com.ravi7mech.yify.ui.tv.TvApp
import com.ravi7mech.yify.ui.theme.YifyTheme
import com.ravi7mech.yify.ui.theme.isAppInDarkTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class MainActivity : ComponentActivity() {

    /** Set by the player to handle remote keys before the view hierarchy does. */
    var keyInterceptor: ((KeyEvent) -> Boolean)? = null

    override fun dispatchKeyEvent(event: KeyEvent): Boolean =
        keyInterceptor?.invoke(event) == true || super.dispatchKeyEvent(event)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val container = (application as YifyApp).container
        val settingsRepo = container.settingsRepository
        // Pick up "Stream later" downloads that were interrupted (app killed, reboot, time limit).
        if (!container.isTv) lifecycleScope.launch {
            if (container.streamLibrary.hasPendingDownloads()) DownloadService.start(this@MainActivity)
        }
        // Read once synchronously (tiny local file) so the first frame uses the right theme.
        val initial = runBlocking { settingsRepo.settings.first() }

        setContent {
            val settings by settingsRepo.settings.collectAsState(initial = initial)
            // TVs are used in dim rooms; "System" means dark there.
            val dark = if (container.isTv && settings.themeMode == ThemeMode.SYSTEM) true else isAppInDarkTheme(settings.themeMode)

            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(LIGHT_SCRIM, DARK_SCRIM) { dark },
                )
                onDispose {}
            }

            YifyTheme(darkTheme = dark, dynamicColor = settings.dynamicColor) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    // TVs get their own remote-first interface on top of the same services.
                    if (container.isTv) TvApp() else AppNavHost()
                }
            }
        }
    }

    private companion object {
        val LIGHT_SCRIM = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
        val DARK_SCRIM = Color.argb(0x80, 0x1b, 0x1b, 0x1b)
    }
}
