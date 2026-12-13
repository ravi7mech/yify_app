package com.ravi7mech.yify.ui.tv

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.composed
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.ravi7mech.yify.data.remote.Movie
import com.ravi7mech.yify.ui.components.PosterImage
import com.ravi7mech.yify.ui.theme.StarYellow
import java.util.Locale

/** TV palette: near-black canvas, white focus, translucent "glass" for unfocused controls. */
object TvColors {
    val Background = Color(0xFF0E0E10)
    val Surface = Color(0xFF1C1C1F)
    val Glass = Color.White.copy(alpha = 0.16f)
    val Text = Color.White
    val TextDim = Color.White.copy(alpha = 0.72f)
    val TextFaint = Color.White.copy(alpha = 0.45f)
    val Focus = Color.White
    val OnFocus = Color(0xFF111111)
    val Accent = Color(0xFF6AC045)
}

object TvType {
    val Display = TextStyle(fontSize = 52.sp, fontWeight = FontWeight.Black, lineHeight = 54.sp, letterSpacing = (-1).sp)
    val Title = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
    val Body = TextStyle(fontSize = 16.sp, lineHeight = 22.sp)
    val Label = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium)
    val Small = TextStyle(fontSize = 13.sp)
}

/** Screen edge padding used by every TV screen, so rows line up with the banner and top menu. */
val TvGutter = 48.dp

/**
 * A focusable surface that grows and gets a white outline when the remote focuses it.
 * [content] receives whether it is focused, to restyle its text.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TvFocusCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    focusedScale: Float = 1.06f,
    onLongClick: (() -> Unit)? = null,
    focusKey: String? = null,
    content: @Composable (focused: Boolean) -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) focusedScale else 1f, label = "tvCardScale")
    Box(
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(if (focused) Modifier.border(3.dp, TvColors.Focus, shape) else Modifier)
            .clip(shape)
            .then(if (focusKey != null) Modifier.tvFocusKey(focusKey) else Modifier)
            .combinedClickable(interactionSource = interaction, indication = null, onLongClick = onLongClick, onClick = onClick),
    ) { content(focused) }
}

/** Pill button from the design: white when focused, translucent glass otherwise. */
@Composable
fun TvPillButton(
    text: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    contentDescription: String? = text,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val bg by animateColorAsState(if (focused) TvColors.Focus else TvColors.Glass, label = "pillBg")
    val fg = if (focused) TvColors.OnFocus else TvColors.Text.copy(alpha = if (enabled) 1f else 0.4f)
    val scale by animateFloatAsState(if (focused) 1.08f else 1f, label = "pillScale")
    Row(
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .height(52.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick)
            .padding(horizontal = if (text == null) 14.dp else 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) Icon(icon, contentDescription, tint = fg, modifier = Modifier.size(24.dp))
        if (text != null) {
            Text(
                text,
                color = fg,
                style = TvType.Label.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
                modifier = Modifier.padding(start = if (icon != null) 10.dp else 0.dp),
                maxLines = 1,
            )
        }
    }
}

/** Section heading above a row. */
@Composable
fun TvSectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = TvType.Title,
        color = TvColors.TextDim,
        modifier = modifier.padding(start = TvGutter, bottom = 6.dp),
    )
}

/**
 * Horizontal row of focusable items. Remembers which item was focused, so coming back to the row
 * (e.g. pressing up from the next row) lands on the same item, like on tvOS.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TvRow(
    title: String?,
    modifier: Modifier = Modifier,
    spacing: Dp = 20.dp,
    content: LazyListScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth()) {
        if (title != null) TvSectionTitle(title)
        LazyRow(
            modifier = Modifier.focusRestorer(),
            contentPadding = PaddingValues(horizontal = TvGutter, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(spacing),
            content = content,
        )
    }
}

/** Portrait poster with title underneath, used in rows and grids. */
@Composable
fun TvPosterCard(movie: Movie, onClick: () -> Unit, modifier: Modifier = Modifier, width: Dp = 150.dp, focusKey: String? = null) {
    Column(modifier.width(width)) {
        TvFocusCard(onClick = onClick, focusKey = focusKey, modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f)) {
            Box {
                PosterImage(movie.poster, contentDescription = movie.title, modifier = Modifier.fillMaxSize())
                if (movie.rating > 0) RatingBadge(movie.rating, Modifier.align(Alignment.TopEnd).padding(8.dp))
            }
        }
        Text(
            movie.title,
            style = TvType.Label,
            color = TvColors.TextDim,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 10.dp, start = 2.dp),
        )
    }
}

/** 16:9 card (backdrops, screenshots, continue-watching) with an optional label and progress bar. */
@Composable
fun TvLandscapeCard(
    image: String,
    title: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 320.dp,
    badge: String? = null,
    progress: Float? = null,
    onLongClick: (() -> Unit)? = null,
    focusKey: String? = null,
) {
    Column(modifier.width(width)) {
        TvFocusCard(onClick = onClick, onLongClick = onLongClick, focusKey = focusKey, modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
            Box {
                PosterImage(image, contentDescription = title, modifier = Modifier.fillMaxSize())
                if (badge != null) {
                    Text(
                        badge,
                        style = TvType.Label,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp)
                            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                if (progress != null) {
                    Box(
                        Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(5.dp)
                            .background(Color.White.copy(alpha = 0.25f)),
                    ) {
                        Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(5.dp).background(TvColors.Accent))
                    }
                }
            }
        }
        if (title != null) {
            Text(
                title,
                style = TvType.Label.copy(fontSize = 17.sp),
                color = TvColors.TextDim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 10.dp, start = 2.dp),
            )
        }
    }
}

@Composable
fun RatingBadge(rating: Double, modifier: Modifier = Modifier) {
    Row(
        modifier
            .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("★", color = StarYellow, style = TvType.Small)
        Text(String.format(Locale.US, " %.1f", rating), color = Color.White, style = TvType.Small.copy(fontWeight = FontWeight.Bold))
    }
}

/** Movie facts as one "2024  ·  1h 43m  ·  Action  ·  ★ 7.1 IMDb" line. */
fun Movie.tvMetaLine(): String = listOfNotNull(
    year.takeIf { it > 0 }?.toString(),
    runtimeText,
    genres.take(2).takeIf { it.isNotEmpty() }?.joinToString(", "),
    mpaRating.takeIf { it.isNotBlank() },
    rating.takeIf { it > 0 }?.let { String.format(Locale.US, "★ %.1f IMDb", it) },
).joinToString("  ·  ")

/**
 * For dialogs opened by holding OK: the held key keeps repeating and its release would "click" the
 * dialog's focused button straight away, closing it. OK is ignored until it's pressed afresh.
 */
fun Modifier.ignoreHeldOk(): Modifier = composed {
    var armed by remember { mutableStateOf(false) }
    onPreviewKeyEvent { event ->
        val ok = event.key == Key.DirectionCenter || event.key == Key.Enter || event.key == Key.NumPadEnter
        when {
            !ok || armed -> false
            event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0 -> {
                armed = true
                false
            }
            else -> true
        }
    }
}

/** Left-to-right and bottom-up darkening so text stays readable over any backdrop. */
fun Modifier.tvScrim(): Modifier = this
    .background(Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.85f), 0.55f to Color.Black.copy(alpha = 0.25f), 1f to Color.Transparent))
    .background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.75f)))

/**
 * Hero image: YTS's blurred backdrop shows at once, then a sharp still from the movie (if known)
 * fades in over it. Images are decoded at screen size at most, so this stays light on TV memory.
 */
@Composable
fun TvBackdrop(blurred: String, sharp: String?, modifier: Modifier = Modifier) {
    Box(modifier) {
        PosterImage(blurred, contentDescription = null, modifier = Modifier.fillMaxSize())
        if (!sharp.isNullOrBlank() && sharp != blurred) {
            AsyncImage(
                model = sharp,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** Fades scrolling content out under the top menu instead of cutting it off with a hard edge. */
fun Modifier.tvFadeTop(height: Dp = 28.dp): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawRect(
            Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black, startY = 0f, endY = height.toPx()),
            size = Size(size.width, height.toPx()),
            blendMode = BlendMode.DstIn,
        )
    }

@Composable
fun TvEmpty(icon: ImageVector, title: String, message: String, modifier: Modifier = Modifier, action: (@Composable RowScope.() -> Unit)? = null) {
    Column(modifier.fillMaxWidth().padding(64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = TvColors.TextFaint, modifier = Modifier.size(56.dp))
        Text(title, style = TvType.Title, color = TvColors.Text, modifier = Modifier.padding(top = 16.dp))
        Text(message, style = TvType.Body, color = TvColors.TextDim, modifier = Modifier.padding(top = 6.dp))
        if (action != null) Row(Modifier.padding(top = 24.dp), content = action)
    }
}
