package com.ravi7mech.yify.ui.streams

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.ravi7mech.yify.YifyApp
import com.ravi7mech.yify.ui.navigation.PlayerRoute
import kotlinx.coroutines.launch

/** Keep some room free so a download never fills the device completely. */
private const val MIN_FREE_BYTES = 500L * 1024 * 1024

/**
 * Returns a "Stream later" action: checks free space, asks for the notification permission (Android 13+)
 * so progress is visible, then queues the background download. [size] is the advertised size in bytes, or 0.
 */
@Composable
fun rememberStreamLater(onMessage: (String) -> Unit): (route: PlayerRoute, size: Long) -> Unit {
    val context = LocalContext.current
    val library = remember { (context.applicationContext as YifyApp).container.streamLibrary }
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<Pair<PlayerRoute, Long>?>(null) }

    fun start(route: PlayerRoute, size: Long) {
        val free = context.filesDir.usableSpace
        if (size > 0 && free < size + MIN_FREE_BYTES) {
            onMessage(
                "Not enough storage: needs ${Formatter.formatShortFileSize(context, size)}, " +
                    "${Formatter.formatShortFileSize(context, free)} free",
            )
            return
        }
        scope.launch { library.download(route, size) }
        onMessage(
            if (library.downloadsAllowed.value) "Downloading in the background — find it in Streams"
            else "Queued — it will download when you're on Wi-Fi",
        )
    }

    // The download runs either way; the permission only controls whether its progress is visible.
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        pending?.let { (route, size) -> start(route, size) }
        pending = null
    }
    return { route, size ->
        val needsPermission = Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            pending = route to size
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            start(route, size)
        }
    }
}
