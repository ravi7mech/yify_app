package com.ravi7mech.yify.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.ravi7mech.yify.ui.navigation.BrowseRoute
import com.ravi7mech.yify.ui.navigation.PlayerRoute
import com.ravi7mech.yify.ui.player.PlayerScreen
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable

@Serializable data object TvMainRoute
@Serializable data class TvDetailsRoute(val movieId: Int)

/** Destinations the TV screens can open. Implemented once in [TvApp] with the nav controller. */
interface TvNavigator {
    fun openMovie(movieId: Int)
    fun browse(route: BrowseRoute)
    fun play(route: PlayerRoute)
    fun back()
}

/**
 * Remembers the last focused element (by key) so that coming back from a details page or the
 * player puts the remote's focus back where it was, as on tvOS / Google TV.
 */
class TvFocusMemory {
    var lastKey: String? = null
    var pendingRestore: String? = null
}

val LocalTvFocusMemory = staticCompositionLocalOf { TvFocusMemory() }

/** Records focus under [key] and takes focus back when returning to this screen (see [TvFocusMemory]). */
fun Modifier.tvFocusKey(key: String): Modifier = composed {
    val memory = LocalTvFocusMemory.current
    val requester = remember { FocusRequester() }
    LaunchedEffect(key) {
        if (memory.pendingRestore == key) {
            if (requester.requestFocusWhenReady()) memory.pendingRestore = null
        }
    }
    this
        .focusRequester(requester)
        .onFocusChanged { if (it.isFocused) memory.lastKey = key }
}

/** Requests focus once [this] is attached to a laid-out node; retries for a short while instead of failing. */
suspend fun FocusRequester.requestFocusWhenReady(): Boolean {
    repeat(30) {
        withFrameNanos { }
        if (runCatching { requestFocus() }.getOrDefault(false)) return true
        delay(16)
    }
    return false
}

/** Separate TV interface; shares repositories, ViewModels, the torrent engine and the player with the phone UI. */
@Composable
fun TvApp() {
    val nav = rememberNavController()
    val memory = remember { TvFocusMemory() }
    val navigator = remember(nav) {
        object : TvNavigator {
            override fun openMovie(movieId: Int) {
                memory.pendingRestore = memory.lastKey
                nav.navigate(TvDetailsRoute(movieId))
            }

            override fun browse(route: BrowseRoute) {
                memory.pendingRestore = memory.lastKey
                nav.navigate(route)
            }

            override fun play(route: PlayerRoute) {
                memory.pendingRestore = memory.lastKey
                nav.navigate(route)
            }

            override fun back() {
                nav.popBackStack()
            }
        }
    }
    CompositionLocalProvider(LocalTvFocusMemory provides memory) {
        Box(Modifier.fillMaxSize().background(TvColors.Background)) {
            NavHost(
                navController = nav,
                startDestination = TvMainRoute,
                enterTransition = { fadeIn(tween(220)) },
                exitTransition = { fadeOut(tween(160)) },
                popEnterTransition = { fadeIn(tween(220)) },
                popExitTransition = { fadeOut(tween(160)) },
            ) {
                composable<TvMainRoute> { TvMainScreen(navigator) }
                composable<TvDetailsRoute> { TvDetailsScreen(it.toRoute<TvDetailsRoute>().movieId, navigator) }
                composable<BrowseRoute> { TvBrowseScreen(it.toRoute<BrowseRoute>(), navigator) }
                composable<PlayerRoute> { PlayerScreen(it.toRoute<PlayerRoute>(), onBack = navigator::back) }
            }
        }
    }
}

enum class TvTab(val label: String) {
    SEARCH("Search"), HOME("For you"), CATEGORIES("Categories"), YOURS("Yours"), SETTINGS("Settings")
}

@Composable
private fun TvMainScreen(navigator: TvNavigator) {
    val memory = LocalTvFocusMemory.current
    var tab by rememberSaveable { mutableStateOf(TvTab.HOME) }
    var menuFocused by remember { mutableStateOf(false) }
    val tabFocus = remember { TvTab.entries.associateWith { FocusRequester() } }
    var started by rememberSaveable { mutableStateOf(false) }

    // First launch: start on the menu. Coming back from a page: restore focus, or fall back to the menu.
    LaunchedEffect(Unit) {
        if (!started) {
            started = true
            tabFocus.getValue(tab).requestFocusWhenReady()
        } else {
            delay(400)
            if (memory.pendingRestore != null) {
                memory.pendingRestore = null
                tabFocus.getValue(tab).requestFocusWhenReady()
            }
        }
    }
    // Back from the content goes up to the menu first; from the menu it leaves the app.
    BackHandler(enabled = !menuFocused) { runCatching { tabFocus.getValue(tab).requestFocus() } }

    // Home's featured movie fills the whole screen, behind the menu too.
    var homeBackdrop by remember { mutableStateOf<HomeBackdrop?>(null) }
    Box(Modifier.fillMaxSize()) {
    if (tab == TvTab.HOME) homeBackdrop?.let { TvHomeBackground(it) }

    Column(Modifier.fillMaxSize()) {
        TvTopMenu(
            selected = tab,
            tabFocus = tabFocus,
            onSelect = { tab = it },
            modifier = Modifier.onFocusChanged { menuFocused = it.hasFocus },
        )
        Box(Modifier.fillMaxSize()) {
            when (tab) {
                TvTab.SEARCH -> TvSearchScreen(navigator)
                TvTab.HOME -> TvHomeScreen(navigator, onBackdrop = { homeBackdrop = it })
                TvTab.CATEGORIES -> TvCategoriesScreen(navigator)
                TvTab.YOURS -> TvYoursScreen(navigator)
                TvTab.SETTINGS -> TvSettingsScreen(navigator)
            }
        }
    }
    }
}

/** The design's top navigation: logo on the left, pill tabs centred. Tabs switch as focus moves. */
@Composable
private fun TvTopMenu(
    selected: TvTab,
    tabFocus: Map<TvTab, FocusRequester>,
    onSelect: (TvTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .fillMaxWidth()
            .height(76.dp)
            .background(Brush.verticalGradient(listOf(Color.Black, Color.Black.copy(alpha = 0.6f), Color.Transparent))),
    ) {
        Row(Modifier.align(Alignment.CenterStart).padding(start = TvGutter), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF6A11CB), Color(0xFFD62F8C), Color(0xFFFF8A00)))),
                contentAlignment = Alignment.Center,
            ) { Text("▶", color = Color.White, fontSize = 14.sp) }
            Text(
                "YIFY",
                color = TvColors.Accent,
                fontWeight = FontWeight.Black,
                fontSize = 20.sp,
                modifier = Modifier.padding(start = 10.dp),
            )
        }
        Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TvTab.entries.forEach { t ->
                TvMenuPill(
                    label = t.label,
                    selected = t == selected,
                    onFocused = { onSelect(t) },
                    modifier = Modifier.focusRequester(tabFocus.getValue(t)),
                )
            }
        }
        Spacer(Modifier.width(1.dp))
    }
}

@Composable
private fun TvMenuPill(label: String, selected: Boolean, onFocused: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    LaunchedEffect(focused) { if (focused) onFocused() }
    val bg by animateColorAsState(
        when {
            focused -> TvColors.Focus
            selected -> TvColors.Glass
            else -> Color.Transparent
        },
        label = "menuBg",
    )
    Text(
        label,
        color = if (focused) TvColors.OnFocus else if (selected) TvColors.Text else TvColors.TextDim,
        fontSize = 16.sp,
        fontWeight = if (focused || selected) FontWeight.Bold else FontWeight.Medium,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .clickable(interactionSource = interaction, indication = null) { onFocused() }
            .padding(horizontal = 18.dp, vertical = 8.dp),
    )
}
