package com.ravi7mech.yify.ui.tv

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.ravi7mech.yify.R
import com.ravi7mech.yify.YifyApp
import com.ravi7mech.yify.data.remote.Movie

/** Condensed poster-style display face (Bebas Neue, SIL Open Font License) for titles without a logo. */
val TvPosterFont = FontFamily(Font(R.font.bebas_neue))

private sealed interface LogoState {
    data object Loading : LogoState
    data class Found(val url: String) : LogoState
    data object None : LogoState
}

/**
 * A movie's title as it appears on its poster: the official title logo from TMDB when a key is set
 * in Settings and the movie has one, otherwise the title in a poster-style font. Used on the home
 * screen and the movie page so both look the same.
 */
@Composable
fun TvMovieTitle(
    movie: Movie,
    modifier: Modifier = Modifier,
    maxWidth: Dp = 520.dp,
    maxLogoHeight: Dp = 150.dp,
    fontSize: TextUnit = 76.sp,
    maxLines: Int = 2,
) {
    val context = LocalContext.current
    val logos = remember { (context.applicationContext as YifyApp).container.titleLogoRepository }
    val state by produceState<LogoState>(LogoState.Loading, movie.imdbCode) {
        value = logos.logoUrl(movie.imdbCode)?.let { LogoState.Found(it) } ?: LogoState.None
    }
    var imageFailed by remember(movie.imdbCode) { mutableStateOf(false) }

    Box(modifier) {
        val current = state
        if (current is LogoState.Found && !imageFailed) {
            AsyncImage(
                model = current.url,
                contentDescription = movie.title,
                contentScale = ContentScale.Fit,
                alignment = Alignment.BottomStart,
                onError = { imageFailed = true },
                modifier = Modifier.sizeIn(maxWidth = maxWidth, maxHeight = maxLogoHeight),
            )
        } else {
            Text(
                movie.title.uppercase(),
                style = TextStyle(
                    fontFamily = TvPosterFont,
                    fontSize = fontSize,
                    lineHeight = fontSize * 0.92f,
                    letterSpacing = 1.sp,
                    color = Color.White,
                    shadow = Shadow(Color.Black.copy(alpha = 0.55f), Offset(0f, 4f), blurRadius = 16f),
                ),
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
                // Keeps its space but stays hidden for the moment the logo lookup takes, to avoid a flash.
                modifier = Modifier
                    .sizeIn(maxWidth = maxWidth)
                    .alpha(if (current is LogoState.Loading) 0f else 1f),
            )
        }
    }
}
