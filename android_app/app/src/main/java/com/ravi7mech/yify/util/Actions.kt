package com.ravi7mech.yify.util

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.browser.customtabs.CustomTabsIntent
import com.ravi7mech.yify.data.remote.Movie
import com.ravi7mech.yify.data.remote.Torrent

object Links {
    private val trackers = listOf(
        "udp://tracker.opentrackr.org:1337/announce",
        "udp://tracker.torrent.eu.org:451/announce",
        "udp://tracker.dler.org:6969/announce",
        "udp://open.stealth.si:80/announce",
        "udp://open.demonii.com:1337/announce",
        "https://tracker.moeblog.cn:443/announce",
        "udp://open.dstud.io:6969/announce",
        "udp://tracker.srv00.com:6969/announce",
        "https://tracker.zhuqiy.com:443/announce",
        "https://tracker.pmman.tech:443/announce",
    )

    fun magnet(movie: Movie, torrent: Torrent): String {
        val name = Uri.encode("${movie.displayTitle} [${torrent.quality}] [YTS]")
        val tr = trackers.joinToString("") { "&tr=" + Uri.encode(it) }
        return "magnet:?xt=urn:btih:${torrent.hash}&dn=$name$tr"
    }

    fun imdbTitle(code: String) = "https://www.imdb.com/title/$code/"
    fun imdbReviews(code: String) = "https://www.imdb.com/title/$code/reviews/"
    fun imdbPerson(code: String) =
        if (code.startsWith("nm")) "https://www.imdb.com/name/$code/" else "https://www.imdb.com/name/nm$code/"
    fun youtube(code: String) = "https://www.youtube.com/watch?v=$code"
    fun yifySubtitles(imdb: String) = "https://yifysubtitles.ch/movie-imdb/$imdb"
    fun openSubtitles(imdb: String) = "https://www.opensubtitles.org/en/search/imdbid-${imdb.removePrefix("tt")}"
    fun ytsSubs(imdb: String) = "https://yts-subs.com/movie-imdb/$imdb"
    const val REPO = "https://github.com/ravi7mech/yify_app"
}

fun Context.openInBrowser(url: String) {
    try {
        CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(this, Uri.parse(url))
    } catch (_: ActivityNotFoundException) {
        openExternal(url)
    }
}

/** Opens [url] with whatever app handles it. Returns false if no app is available. */
fun Context.openExternal(url: String): Boolean = try {
    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
} catch (_: ActivityNotFoundException) {
    false
}

fun Context.copyToClipboard(label: String, text: String) {
    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
    // Android 13+ shows its own clipboard confirmation.
    if (android.os.Build.VERSION.SDK_INT < 33) Toast.makeText(this, "Copied to clipboard", Toast.LENGTH_SHORT).show()
}

fun Context.shareText(subject: String, text: String) {
    val intent = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, subject)
        .putExtra(Intent.EXTRA_TEXT, text)
    startActivity(Intent.createChooser(intent, "Share via"))
}
