package com.ravi7mech.yify.ui.player

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.KeyEvent
import android.view.View
import android.widget.ImageButton
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.DefaultTimeBar
import androidx.media3.ui.PlayerView
import androidx.media3.ui.R as Media3R

/**
 * [PlayerView] tuned for a TV remote. Media3's own D-pad focus search doesn't work inside Compose,
 * so navigation between the controls is done here:
 *
 * - centre row (−10 / play-pause / +10): left/right move between them, OK presses, down goes to the seek bar;
 * - seek bar: left/right jump through the movie (faster while held), shown via [onSeekPreview] and
 *   applied once the keys are released; OK applies it at once;
 * - up from the centre row calls [onExitUp] (the app's top bar: subtitles, picture size);
 * - hidden controls: left/right seek straight away, any other D-pad key shows the controls;
 * - remote media keys (fast-forward / rewind) seek at any time.
 */
@OptIn(UnstableApi::class)
class RemotePlayerView(context: Context) : PlayerView(context) {

    var onExitUp: () -> Boolean = { false }

    /** Target position of a pending remote seek (null when there is none) and how far it is from now. */
    var onSeekPreview: (targetMs: Long?, deltaMs: Long) -> Unit = { _, _ -> }

    private val rew: View? = findViewById(Media3R.id.exo_rew_with_amount)
    private val playPause: ImageButton? = findViewById(Media3R.id.exo_play_pause)
    private val ffwd: View? = findViewById(Media3R.id.exo_ffwd_with_amount)
    private val timeBar: DefaultTimeBar? = findViewById(Media3R.id.exo_progress)
    private val settings: View? = findViewById(Media3R.id.exo_settings)
    private val density = resources.displayMetrics.density

    private var pendingSeek: Long? = null
    private val commitSeek = Runnable { applyPendingSeek() }

    init {
        styleFocus()
    }

    /** Shows the controls with play/pause focused (e.g. coming back down from the top bar). */
    fun focusControls() {
        showController()
        if (playPause?.requestFocus() != true) requestFocus()
    }

    /** Called by the activity before normal dispatch (PlayerView's controller consumes D-pad keys first). */
    fun interceptKey(event: KeyEvent): Boolean = handleRemoteKey(event)

    override fun dispatchKeyEvent(event: KeyEvent): Boolean = handleRemoteKey(event) || super.dispatchKeyEvent(event)

    override fun onDetachedFromWindow() {
        removeCallbacks(commitSeek)
        super.onDetachedFromWindow()
    }

    private fun handleRemoteKey(event: KeyEvent): Boolean {
        val player = player ?: return false
        if (!hasFocus()) return false
        val code = event.keyCode
        if (event.action != KeyEvent.ACTION_DOWN) {
            // Swallow the release of keys whose press we handled, so buttons don't also "click".
            return code in HANDLED_UP && consumedDown == code && run { consumedDown = -1; true }
        }
        val handled = when (code) {
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> seekBy(+SEEK_STEP_MS, event.repeatCount)
            KeyEvent.KEYCODE_MEDIA_REWIND -> seekBy(-SEEK_STEP_MS, event.repeatCount)
            else -> if (!isControllerFullyVisible) hiddenKey(code, event.repeatCount) else visibleKey(code, event.repeatCount)
        }
        consumedDown = if (handled) code else -1
        return handled
    }

    private var consumedDown = -1

    private fun hiddenKey(code: Int, repeat: Int): Boolean = when (code) {
        KeyEvent.KEYCODE_DPAD_LEFT -> seekBy(-SEEK_STEP_MS, repeat)
        KeyEvent.KEYCODE_DPAD_RIGHT -> seekBy(+SEEK_STEP_MS, repeat)
        in DPAD_KEYS -> {
            showController()
            playPause?.requestFocus()
            true
        }
        else -> false
    }

    private fun visibleKey(code: Int, repeat: Int): Boolean {
        val focused = findFocus()
        val row = listOfNotNull(rew, playPause, ffwd).filter { it.isShown && it.isEnabled }
        showController()
        return when {
            focused === timeBar -> when (code) {
                KeyEvent.KEYCODE_DPAD_LEFT -> seekBy(-scrubStep(repeat), 0)
                KeyEvent.KEYCODE_DPAD_RIGHT -> seekBy(+scrubStep(repeat), 0)
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                    if (pendingSeek != null) applyPendingSeek() else togglePlay()
                    true
                }
                KeyEvent.KEYCODE_DPAD_UP -> focus(playPause)
                KeyEvent.KEYCODE_DPAD_DOWN -> focus(settings?.takeIf { it.isShown })
                else -> false
            }
            focused === settings -> when (code) {
                KeyEvent.KEYCODE_DPAD_UP -> focus(timeBar)
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_DOWN -> true
                else -> false
            }
            focused != null && focused in row -> {
                val i = row.indexOf(focused)
                when (code) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> focus(row.getOrNull(i - 1)) || true
                    KeyEvent.KEYCODE_DPAD_RIGHT -> focus(row.getOrNull(i + 1)) || true
                    KeyEvent.KEYCODE_DPAD_DOWN -> focus(timeBar)
                    KeyEvent.KEYCODE_DPAD_UP -> exitUp(focused) || true
                    else -> false // OK: the focused button handles the click itself
                }
            }
            // The player view itself (or something unexpected) has focus: put it on play/pause.
            else -> when (code) {
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> togglePlay()
                KeyEvent.KEYCODE_DPAD_LEFT -> seekBy(-SEEK_STEP_MS, repeat)
                KeyEvent.KEYCODE_DPAD_RIGHT -> seekBy(+SEEK_STEP_MS, repeat)
                KeyEvent.KEYCODE_DPAD_UP -> exitUp(focused) || focus(playPause)
                in DPAD_KEYS -> focus(playPause)
                else -> false
            }
        }
    }

    /**
     * Compose won't take focus from a view focused inside this AndroidView, so the focused control
     * lets go first; if the top bar still can't take it, focus goes back where it was.
     */
    private fun exitUp(focused: View?): Boolean {
        focused?.clearFocus()
        if (onExitUp()) return true
        focus(focused?.takeIf { it !== this } ?: playPause)
        return false
    }

    private fun focus(view: View?): Boolean = view != null && view.requestFocus()

    private fun togglePlay(): Boolean {
        val player = player ?: return false
        if (player.isPlaying) player.pause() else player.play()
        return true
    }

    /** Seek-bar jumps grow while the key is held: 10 s, then 30 s, then a minute. */
    private fun scrubStep(repeat: Int) = when {
        repeat < 6 -> SEEK_STEP_MS
        repeat < 20 -> 30_000L
        else -> 60_000L
    }

    private fun seekBy(step: Long, repeat: Int): Boolean {
        val player = player ?: return false
        val duration = player.duration.takeIf { it > 0 } ?: return true
        val multiplier = 1 + repeat / 5
        val base = pendingSeek ?: player.currentPosition
        val target = (base + step * multiplier).coerceIn(0, duration)
        pendingSeek = target
        timeBar?.setPosition(target)
        onSeekPreview(target, target - player.currentPosition)
        showController()
        removeCallbacks(commitSeek)
        postDelayed(commitSeek, SEEK_COMMIT_DELAY_MS)
        return true
    }

    private fun applyPendingSeek() {
        removeCallbacks(commitSeek)
        val target = pendingSeek ?: return
        pendingSeek = null
        player?.seekTo(target)
        onSeekPreview(null, 0)
    }

    /** Clear focus states for a TV: a white ring on the centre buttons, solid white settings, a green seek bar. */
    private fun styleFocus() {
        fun oval(fill: Int, stroke: Int = Color.TRANSPARENT) = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(fill)
            if (stroke != Color.TRANSPARENT) setStroke((2 * density).toInt(), stroke)
        }
        fun states(focused: android.graphics.drawable.Drawable, normal: android.graphics.drawable.Drawable?) =
            StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_focused), focused)
                addState(intArrayOf(), normal ?: oval(Color.TRANSPARENT))
            }
        settings?.let { it as? ImageButton }?.let {
            it.background = states(oval(Color.WHITE), oval(Color.TRANSPARENT))
            it.imageTintList = ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_focused), intArrayOf()),
                intArrayOf(Color.BLACK, Color.WHITE),
            )
        }
        // Play/pause (a white disc) and −10 / +10 (icon drawn as the background) get a ring instead.
        playPause?.background = oval(Color.TRANSPARENT)
        listOfNotNull(rew, playPause, ffwd).forEach { it.foreground = states(oval(0x40FFFFFF, Color.WHITE), null) }
        listOfNotNull(rew, playPause, ffwd, settings).forEach { view ->
            view.setOnFocusChangeListener { v, hasFocus ->
                val scale = if (hasFocus) 1.18f else 1f
                v.animate().scaleX(scale).scaleY(scale).setDuration(120).start()
            }
        }
        timeBar?.apply {
            val idle = { setPlayedColor(Color.WHITE); setScrubberColor(Color.WHITE) }
            idle()
            setBufferedColor(0x66FFFFFF)
            setUnplayedColor(0x33FFFFFF)
            setOnFocusChangeListener { _, hasFocus ->
                if (hasFocus) {
                    setPlayedColor(ACCENT)
                    setScrubberColor(ACCENT)
                } else {
                    idle()
                }
            }
        }
    }

    private companion object {
        const val SEEK_STEP_MS = 10_000L
        const val SEEK_COMMIT_DELAY_MS = 700L
        const val ACCENT = 0xFF6AC045.toInt()
        val DPAD_KEYS = setOf(
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER,
        )
        val HANDLED_UP = DPAD_KEYS + setOf(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, KeyEvent.KEYCODE_MEDIA_REWIND)
    }
}
