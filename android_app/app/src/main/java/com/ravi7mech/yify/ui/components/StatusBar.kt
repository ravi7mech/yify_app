package com.ravi7mech.yify.ui.components

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/**
 * Sets status-bar icon colour for the current screen. Screens drawing an image behind the
 * status bar pass [overImage] = true to force light icons regardless of theme.
 */
@Composable
fun StatusBarIcons(overImage: Boolean = false) {
    val view = LocalView.current
    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    LaunchedEffect(overImage, darkTheme) {
        val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
        WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !overImage && !darkTheme
    }
}
