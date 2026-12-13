package com.ravi7mech.yify.stream

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.text.format.Formatter
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.ravi7mech.yify.MainActivity
import com.ravi7mech.yify.YifyApp
import com.ravi7mech.yify.data.local.StreamEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Foreground service behind "Stream later": downloads queued streams one at a time until the whole
 * video is on the device, showing progress in a notification. Stops itself when the queue is empty.
 */
class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var queueJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val container get() = (application as YifyApp).container
    private val notifications by lazy { NotificationManagerCompat.from(this) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createChannels()
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            progressNotification("Preparing downloads…", null, null),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0,
        )
        if (intent?.action == ACTION_CANCEL) {
            intent.getStringExtra(EXTRA_HASH)?.let { hash -> scope.launch { container.streamLibrary.cancelDownload(hash) } }
        }
        if (queueJob?.isActive != true) queueJob = scope.launch { runQueue() }
        return START_STICKY
    }

    private suspend fun runQueue() {
        // Keep the CPU awake while downloading with the screen off; the foreground service keeps the process alive.
        wakeLock = (getSystemService(POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "yify:download")
            .apply { setReferenceCounted(false); acquire(WAKE_LOCK_TIMEOUT_MS) }
        val library = container.streamLibrary
        while (true) {
            val next = library.nextPendingDownload() ?: break
            if (!library.downloadsAllowed.value) {
                // Wi-Fi only and on mobile data: idle (without holding the CPU) until that changes.
                wakeLock?.release()
                notifications.notifySafely(NOTIFICATION_ID, progressNotification("Waiting for Wi-Fi", "${library.pendingCount()} queued — downloads continue on Wi-Fi", NO_PROGRESS))
                library.downloadsAllowed.first { it }
                wakeLock?.acquire(WAKE_LOCK_TIMEOUT_MS)
                continue
            }
            download(next)
        }
        wakeLock?.release()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /** Downloads one entry, stopping early if it is cancelled or removed from the library. */
    private suspend fun download(entry: StreamEntity) {
        val library = container.streamLibrary
        val engine = container.torrentEngine
        val hash = entry.hash
        library.liveDownloads.update { it + (hash to DownloadProgress(null, connecting = true)) }
        val work = scope.launch {
            val stream = try {
                notifyProgress(entry, null)
                engine.open(entry.magnet) {}
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Download of ${entry.title} failed", e)
                library.downloadErrors.update { it + (hash to (e.message ?: "Download failed")) }
                return@launch
            }
            try {
                while (true) {
                    val stats = withContext(Dispatchers.IO) { runCatching { stream.stats() }.getOrNull() }
                    val done = withContext(Dispatchers.IO) { stream.isComplete() }
                    if (stats != null) {
                        library.saveDownload(hash, stream, if (done) stream.fileSize else stats.downloadedBytes)
                        library.liveDownloads.update { it + (hash to DownloadProgress(stats, connecting = false)) }
                    }
                    if (done) {
                        notifyFinished(entry)
                        break
                    }
                    notifyProgress(entry, stats)
                    delay(1000)
                }
            } finally {
                withContext(NonCancellable) { engine.close(stream) }
            }
        }
        val watcher = scope.launch {
            library.observe(hash).first { it == null || !it.offline }
            work.cancel()
        }
        // Switching to mobile data with "Wi-Fi only" on pauses this download; the queue loop resumes it later.
        val networkWatcher = scope.launch {
            library.downloadsAllowed.first { !it }
            work.cancel()
        }
        work.join()
        watcher.cancel()
        networkWatcher.cancel()
        library.liveDownloads.update { it - hash }
    }

    private suspend fun notifyProgress(entry: StreamEntity, stats: StreamStats?) {
        val queued = container.streamLibrary.let { lib -> runCatching { lib.pendingCount() }.getOrDefault(1) } - 1
        val text = when {
            stats == null -> "Connecting to peers…"
            else -> "${(stats.progress * 100).toInt()}%  •  ${Formatter.formatShortFileSize(this, stats.downloadRate)}/s  •  ${stats.peers} peers" +
                if (queued > 0) "  •  $queued queued" else ""
        }
        notifications.notifySafely(NOTIFICATION_ID, progressNotification(entry.title, text, stats?.progress, entry.hash))
    }

    private fun notifyFinished(entry: StreamEntity) {
        val notification = NotificationCompat.Builder(this, CHANNEL_DONE)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("${entry.title} is ready")
            .setContentText("Downloaded — watch it anytime from Streams, even offline")
            .setContentIntent(openAppIntent())
            .setAutoCancel(true)
            .build()
        notifications.notifySafely(entry.hash.hashCode(), notification)
    }

    private fun progressNotification(title: String, text: String?, progress: Float?, hash: String? = null) =
        NotificationCompat.Builder(this, CHANNEL_PROGRESS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(if (hash == null) title else "Downloading $title")
            .setContentText(text)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openAppIntent())
            .apply { if (progress != NO_PROGRESS) setProgress(1000, ((progress ?: 0f) * 1000).toInt(), progress == null) }
            .apply {
                if (hash != null) {
                    val cancel = Intent(this@DownloadService, DownloadService::class.java)
                        .setAction(ACTION_CANCEL)
                        .putExtra(EXTRA_HASH, hash)
                    addAction(
                        0,
                        "Cancel",
                        PendingIntent.getService(this@DownloadService, hash.hashCode(), cancel, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
                    )
                }
            }
            .build()

    private fun openAppIntent() = PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE,
    )

    private fun createChannels() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_PROGRESS, "Downloads in progress", NotificationManager.IMPORTANCE_LOW),
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_DONE, "Finished downloads", NotificationManager.IMPORTANCE_DEFAULT),
        )
    }

    /** Android 15 caps dataSync services at 6 h/day; stop cleanly, progress is kept and resumes next time. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        Log.w(TAG, "Foreground service time limit reached; pausing downloads")
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        wakeLock?.takeIf { it.isHeld }?.release()
        container.streamLibrary.liveDownloads.value = emptyMap()
        super.onDestroy()
    }

    @Suppress("MissingPermission")
    private fun NotificationManagerCompat.notifySafely(id: Int, notification: android.app.Notification) {
        // Without the POST_NOTIFICATIONS permission the download still runs; it just isn't shown.
        if (areNotificationsEnabled()) notify(id, notification)
    }

    companion object {
        private const val TAG = "DownloadService"
        private const val NOTIFICATION_ID = 41
        private const val NO_PROGRESS = -1f
        private const val CHANNEL_PROGRESS = "downloads"
        private const val CHANNEL_DONE = "downloads_done"
        private const val ACTION_CANCEL = "com.ravi7mech.yify.CANCEL_DOWNLOAD"
        private const val EXTRA_HASH = "hash"
        private const val WAKE_LOCK_TIMEOUT_MS = 6 * 60 * 60 * 1000L

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java))
        }
    }
}
