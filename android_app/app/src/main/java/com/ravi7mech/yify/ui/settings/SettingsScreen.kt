package com.ravi7mech.yify.ui.settings

import com.ravi7mech.yify.ui.components.rememberIsTv
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import com.ravi7mech.yify.YifyApp
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil3.SingletonImageLoader
import com.ravi7mech.yify.BuildConfig
import com.ravi7mech.yify.data.AppSettings
import com.ravi7mech.yify.data.SettingsRepository
import com.ravi7mech.yify.data.ThemeMode
import com.ravi7mech.yify.data.remote.MirrorInterceptor
import com.ravi7mech.yify.ui.appViewModel
import com.ravi7mech.yify.stream.TorrentEngine
import com.ravi7mech.yify.ui.components.StatusBarIcons
import com.ravi7mech.yify.ui.navigation.PlayerRoute
import com.ravi7mech.yify.ui.streams.rememberStreamLater
import com.ravi7mech.yify.util.Links
import com.ravi7mech.yify.util.openInBrowser
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val repo: SettingsRepository,
    private val mirrors: MirrorInterceptor,
) : ViewModel() {
    val settings: StateFlow<AppSettings> =
        repo.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val activeMirror: String get() = mirrors.activeMirror

    fun setTheme(mode: ThemeMode) = viewModelScope.launch { repo.setThemeMode(mode) }
    fun setDynamic(enabled: Boolean) = viewModelScope.launch { repo.setDynamicColor(enabled) }
    fun clearHistory() = viewModelScope.launch { repo.clearRecentSearches() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onPlayMagnet: (PlayerRoute) -> Unit) {
    val vm = appViewModel { SettingsViewModel(it.settingsRepository, it.mirrorInterceptor) }
    val settings by vm.settings.collectAsStateWithLifecycle()
    StatusBarIcons()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var magnetDialog by rememberSaveable { mutableStateOf(false) }
    val isTv = remember { (context.applicationContext as YifyApp).container.isTv }
    val streamLater = rememberStreamLater { msg -> scope.launch { snackbar.showSnackbar(msg) } }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
        topBar = { LargeTopAppBar(title = { Text("Settings") }, scrollBehavior = scrollBehavior) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            Group("Appearance") {
                ListItem(
                    headlineContent = { Text("Theme") },
                    leadingContent = { Icon(Icons.Rounded.Palette, null) },
                    colors = transparent(),
                )
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
                    ThemeMode.entries.forEachIndexed { i, mode ->
                        SegmentedButton(
                            selected = settings.themeMode == mode,
                            onClick = { vm.setTheme(mode) },
                            shape = SegmentedButtonDefaults.itemShape(i, ThemeMode.entries.size),
                        ) { Text(mode.label) }
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    ListItem(
                        headlineContent = { Text("Dynamic colour") },
                        supportingContent = { Text("Match your wallpaper colours") },
                        trailingContent = { Switch(checked = settings.dynamicColor, onCheckedChange = vm::setDynamic) },
                        colors = transparent(),
                        modifier = Modifier.clickable { vm.setDynamic(!settings.dynamicColor) },
                    )
                }
            }
            Group("Streaming") {
                ListItem(
                    headlineContent = { Text("Stream a magnet link") },
                    supportingContent = {
                        Text(if (isTv) "Play any torrent you have the rights to share" else "Play now or download for later — any torrent you have the rights to share")
                    },
                    leadingContent = { Icon(Icons.Rounded.PlayCircle, null) },
                    colors = transparent(),
                    modifier = Modifier.clickable { magnetDialog = true },
                )
            }
            Group("Data") {
                ListItem(
                    headlineContent = { Text("Clear search history") },
                    supportingContent = { Text("${settings.recentSearches.size} recent searches") },
                    leadingContent = { Icon(Icons.Rounded.History, null) },
                    colors = transparent(),
                    modifier = Modifier.clickable {
                        vm.clearHistory()
                        scope.launch { snackbar.showSnackbar("Search history cleared") }
                    },
                )
                ListItem(
                    headlineContent = { Text("Clear image cache") },
                    supportingContent = { Text("Free up storage used by posters") },
                    leadingContent = { Icon(Icons.Rounded.DeleteSweep, null) },
                    colors = transparent(),
                    modifier = Modifier.clickable {
                        val loader = SingletonImageLoader.get(context)
                        loader.memoryCache?.clear()
                        loader.diskCache?.clear()
                        scope.launch { snackbar.showSnackbar("Image cache cleared") }
                    },
                )
                ListItem(
                    headlineContent = { Text("Movie source") },
                    supportingContent = { Text(vm.activeMirror + " (switches automatically if unavailable)") },
                    leadingContent = { Icon(Icons.Rounded.Cloud, null) },
                    colors = transparent(),
                )
            }
            Group("About") {
                ListItem(
                    headlineContent = { Text("YIFY Browser") },
                    supportingContent = { Text("Version ${BuildConfig.VERSION_NAME}") },
                    leadingContent = { Icon(Icons.Rounded.Info, null) },
                    colors = transparent(),
                )
                ListItem(
                    headlineContent = { Text("Source code") },
                    supportingContent = { Text("github.com/ravi7mech/yify_app") },
                    leadingContent = { Icon(Icons.Rounded.Code, null) },
                    colors = transparent(),
                    modifier = Modifier.clickable { context.openInBrowser(Links.REPO) },
                )
            }
            Text(
                "This app only browses the public YTS API and does not host any content. " +
                    "Please respect the copyright laws of your country.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 16.dp),
            )
        }
    }

    if (magnetDialog) {
        MagnetDialog(
            onDismiss = { magnetDialog = false },
            onPlay = onPlayMagnet,
            onLater = if (isTv) null else { route -> streamLater(route, 0) },
        )
    }
}

@Composable
private fun MagnetDialog(onDismiss: () -> Unit, onPlay: (PlayerRoute) -> Unit, onLater: ((PlayerRoute) -> Unit)?) {
    var text by rememberSaveable { mutableStateOf("") }
    val valid = TorrentEngine.infoHashHex(text.trim()) != null
    val tv = rememberIsTv()
    fun route(): PlayerRoute {
        val magnet = text.trim()
        val name = Regex("[?&]dn=([^&]+)").find(magnet)?.groupValues?.get(1)
            ?.let { runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrNull() }
        return PlayerRoute(magnet = magnet, title = name ?: "Magnet link")
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.PlayCircle, null) },
        title = { Text("Stream a magnet link") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("magnet:?xt=urn:btih:…") },
                isError = text.isNotBlank() && !valid,
                supportingText = { if (text.isNotBlank() && !valid) Text("Not a valid magnet link") },
                // On TV a multi-line field would keep the D-pad inside it; single-line lets "down" reach the buttons.
                singleLine = tv,
                maxLines = if (tv) 1 else 4,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { if (valid) { onDismiss(); onPlay(route()) } }),
            )
        },
        confirmButton = {
            if (onLater != null) TextButton(enabled = valid, onClick = { onDismiss(); onLater(route()) }) { Text("Later") }
            TextButton(enabled = valid, onClick = { onDismiss(); onPlay(route()) }) { Text("Play") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun transparent() = ListItemDefaults.colors(containerColor = Color.Transparent)

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    Text(
        title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 28.dp, top = 16.dp, bottom = 8.dp),
    )
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) { content() }
}
