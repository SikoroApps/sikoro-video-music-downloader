package com.sikoro.videomusicdownloader.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.sikoro.videomusicdownloader.R
import com.sikoro.videomusicdownloader.SikoroApp
import com.sikoro.videomusicdownloader.model.DownloadStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** Keeps real downloads running while the app is in the background. */
class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var collectJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        val initial = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Sikoro Video Music Downloader")
            .setContentText("Preparing downloads…")
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, initial, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, initial)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (collectJob?.isActive != true) {
            val manager = (application as SikoroApp).container.downloadManager
            collectJob = scope.launch {
                manager.downloads.collectLatest { items ->
                    val active = items.filter {
                        it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.DOWNLOADING
                    }
                    if (active.isEmpty()) {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                        return@collectLatest
                    }
                    val current = active.firstOrNull { it.status == DownloadStatus.DOWNLOADING } ?: active.first()
                    val total = current.totalBytes
                    val builder = NotificationCompat.Builder(this@DownloadService, CHANNEL_ID)
                        .setSmallIcon(R.drawable.ic_notification)
                        .setContentTitle(
                            if (active.size == 1) "Downloading ${current.title}"
                            else "Downloading ${active.size} files"
                        )
                        .setContentText(
                            buildString {
                                append(current.qualityLabelText())
                                if (total != null && total > 0) {
                                    append(" · ")
                                    append(current.progressPct)
                                    append("%")
                                }
                            }
                        )
                        .setOngoing(true)
                        .setOnlyAlertOnce(true)
                    if (total != null && total > 0) {
                        builder.setProgress(100, current.progressPct.coerceIn(0, 100), false)
                    }
                    notifySafely(builder.build())
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun com.sikoro.videomusicdownloader.model.DownloadItem.qualityLabelText(): String =
        option.qualityLabel

    private fun notifySafely(notification: Notification) {
        try {
            val manager = getSystemService(NotificationManager::class.java)
            manager?.notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Notification permission was denied. Downloads still run in the foreground service.
        }
    }

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Downloads",
            NotificationManager.IMPORTANCE_LOW
        ).apply { description = "Progress of active Sikoro media downloads" }
        getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
    }

    override fun onDestroy() {
        collectJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "sikoro_downloads"
        const val NOTIFICATION_ID = 4201
    }
}
