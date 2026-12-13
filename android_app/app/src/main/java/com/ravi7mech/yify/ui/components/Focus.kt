package com.ravi7mech.yify.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import com.ravi7mech.yify.DeviceProfile
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/**
 * D-pad focus highlight for cards (TV remotes): slightly enlarges the element and outlines it.
 * Place before the `clickable` it should react to.
 */
fun Modifier.focusGlow(shape: Shape): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.06f else 1f, label = "focusScale")
    val color = MaterialTheme.colorScheme.primary
    this
        .onFocusChanged { focused = it.hasFocus }
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .then(if (focused) Modifier.border(3.dp, color, shape) else Modifier)
}

/** Whether the app runs in TV mode (see [com.ravi7mech.yify.DeviceProfile]). */
@Composable
fun rememberIsTv(): Boolean {
    val context = LocalContext.current
    return remember { DeviceProfile.isTv(context) }
}

/**
 * On TV, moves D-pad focus to [requester] once [ready] becomes true (first time only), so the remote
 * starts on the main content instead of the back button.
 */
@Composable
fun TvInitialFocus(requester: FocusRequester, ready: Boolean) {
    val tv = rememberIsTv()
    var done by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(ready) {
        if (tv && ready && !done) {
            // Let the target be laid out (lazy lists compose items a frame later).
            withFrameNanos { }
            if (runCatching { requester.requestFocus() }.isSuccess) done = true
        }
    }
}
