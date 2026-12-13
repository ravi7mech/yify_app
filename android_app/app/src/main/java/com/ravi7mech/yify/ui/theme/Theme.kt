package com.ravi7mech.yify.ui.theme

import com.ravi7mech.yify.DeviceProfile
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material.ripple.RippleAlpha
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.ravi7mech.yify.data.ThemeMode

val YtsGreen = Color(0xFF6AC045)
val StarYellow = Color(0xFFF5C518)
val ImdbYellow = Color(0xFFF5C518)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF7FD65A),
    onPrimary = Color(0xFF0B3900),
    primaryContainer = Color(0xFF1E5210),
    onPrimaryContainer = Color(0xFFA6F57F),
    secondary = Color(0xFFBCCBB0),
    onSecondary = Color(0xFF273421),
    secondaryContainer = Color(0xFF2E3A2A),
    onSecondaryContainer = Color(0xFFD8E7CB),
    tertiary = Color(0xFFA0CFD0),
    onTertiary = Color(0xFF003738),
    background = Color(0xFF0E1110),
    onBackground = Color(0xFFE2E3DD),
    surface = Color(0xFF0E1110),
    onSurface = Color(0xFFE2E3DD),
    surfaceVariant = Color(0xFF2A2F28),
    onSurfaceVariant = Color(0xFFC2C9BB),
    surfaceContainerLowest = Color(0xFF0A0C0B),
    surfaceContainerLow = Color(0xFF151917),
    surfaceContainer = Color(0xFF1A1E1B),
    surfaceContainerHigh = Color(0xFF232825),
    surfaceContainerHighest = Color(0xFF2E332F),
    outline = Color(0xFF8C9387),
    outlineVariant = Color(0xFF42493F),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF2F6B1B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB0F489),
    onPrimaryContainer = Color(0xFF062100),
    secondary = Color(0xFF55624C),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD8E7CB),
    onSecondaryContainer = Color(0xFF131F0D),
    tertiary = Color(0xFF386667),
    background = Color(0xFFF8FAF0),
    onBackground = Color(0xFF191D16),
    surface = Color(0xFFF8FAF0),
    onSurface = Color(0xFF191D16),
    surfaceVariant = Color(0xFFDFE4D7),
    onSurfaceVariant = Color(0xFF43483F),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF2F5EA),
    surfaceContainer = Color(0xFFECEFE4),
    surfaceContainerHigh = Color(0xFFE6E9DF),
    surfaceContainerHighest = Color(0xFFE1E4D9),
    outline = Color(0xFF73796E),
    outlineVariant = Color(0xFFC3C8BC),
)

private val base = Typography()
private val AppTypography = base.copy(
    displaySmall = base.displaySmall.copy(fontWeight = FontWeight.Bold),
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Bold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.2.sp),
)

@Composable
fun isAppInDarkTheme(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@OptIn(ExperimentalMaterial3Api::class)
private val TvRipple = RippleConfiguration(
    color = Color.White,
    rippleAlpha = RippleAlpha(draggedAlpha = 0.16f, focusedAlpha = 0.3f, hoveredAlpha = 0.08f, pressedAlpha = 0.24f),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YifyTheme(
    darkTheme: Boolean,
    dynamicColor: Boolean,
    content: @Composable () -> Unit,
) {
    val colors = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val ctx = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }
    val tv = LocalContext.current.let { remember { DeviceProfile.isTv(it) } }
    MaterialTheme(colorScheme = colors, typography = AppTypography) {
        if (tv) {
            // Across a room the default focus tint is barely visible; make D-pad focus obvious.
            CompositionLocalProvider(LocalRippleConfiguration provides TvRipple, content = content)
        } else {
            content()
        }
    }
}
