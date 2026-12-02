package com.ravi7mech.yify.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

private val GradientViolet = Color(0xFF6A11CB)
private val GradientMagenta = Color(0xFFD62F8C)
private val GradientOrange = Color(0xFFFF8A00)

/**
 * Colourful scrim for image headers: a diagonal violet → magenta → orange tint over the image,
 * a dark band at the top for status-bar legibility, and a fade into the background at the bottom.
 */
@Composable
fun Modifier.headerGradient(fadeStart: Float = 0.6f): Modifier {
    val bg = MaterialTheme.colorScheme.background
    return drawWithCache {
        val tint = Brush.linearGradient(
            0f to GradientViolet.copy(alpha = 0.75f),
            0.5f to GradientMagenta.copy(alpha = 0.35f),
            1f to GradientOrange.copy(alpha = 0.6f),
            start = Offset.Zero,
            end = Offset(size.width, size.height * 0.75f),
        )
        val fade = Brush.verticalGradient(
            0f to Color.Black.copy(alpha = 0.45f),
            0.25f to Color.Transparent,
            fadeStart to bg.copy(alpha = 0.5f),
            1f to bg,
        )
        onDrawBehind {
            drawRect(tint)
            drawRect(fade)
        }
    }
}
