package com.sikoro.videomusicdownloader.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.ContentValues
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.sikoro.videomusicdownloader.logic.DownloadQueue
import com.sikoro.videomusicdownloader.model.DownloadItem
import com.sikoro.videomusicdownloader.model.DownloadStatus
import com.sikoro.videomusicdownloader.model.FormatOption
import com.sikoro.videomusicdownloader.model.OptionKind
import com.sikoro.videomusicdownloader.model.ProviderId
import com.sikoro.videomusicdownloader.R
import com.sikoro.videomusicdownloader.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/**
 * Real download manager. Bytes and progress come only from the network stream.
 * Files go to the app's private media folder for offline playback.
 */
class DownloadManager(private val context: Context, private val storage: Storage) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queue = DownloadQueue(maxConcurrent = 2)
    private val jobs = ConcurrentHashMap<String, Job>()

    private val _downloads = MutableStateFlow(storage.loadDownloads())
    val downloads: StateFlow<List<DownloadItem>> = _downloads

    private val mediaDir: File
        get() = File(context.filesDir, "media").apply { mkdirs() }

    init {
        persist()
    }

    fun enqueue(track: Track, option: FormatOption) {
        if (option.url.isBlank()) return
        val id = "${track.id}|${option.id}"
        val existing = _downloads.value.firstOrNull { it.id == id }
        if (existing != null && existing.status == DownloadStatus.COMPLETED &&
            existing.filePath != null && File(existing.filePath).exists()
        ) return
        if (jobs[id]?.isActive == true) return

        queue.remove(id)
        val item = DownloadItem(
            id = id,
            trackId = track.id,
            title = track.title,
            artist = track.artist,
            album = track.album,
            artworkUrl = track.artworkUrl,
            source = track.primarySource,
            option = option,
            status = DownloadStatus.QUEUED,
            totalBytes = option.sizeBytes,
            startedAt = System.currentTimeMillis(),
            durationSec = track.durationSec
        )
        _downloads.update { current -> current.filterNot { it.id == id } + item }
        persist()
        startIds(queue.add(id))
        startService()
    }

    fun cancel(id: String) {
        jobs[id]?.cancel()
        jobs.remove(id)
        deletePartialFiles(id)
        val promoted = queue.cancel(id)
        updateItem(id) { it.copy(status = DownloadStatus.CANCELLED, speedBps = 0, error = null) }
        startIds(promoted)
        stopServiceIfIdle()
    }

    fun retry(id: String) {
        val item = _downloads.value.firstOrNull { it.id == id } ?: return
        if (item.status == DownloadStatus.QUEUED || item.status == DownloadStatus.DOWNLOADING) return
        updateItem(id) {
            it.copy(
                status = DownloadStatus.QUEUED,
                bytesDownloaded = 0,
                progressPct = 0,
                speedBps = 0,
                error = null,
                startedAt = System.currentTimeMillis(),
                completedAt = null
            )
        }
        startIds(queue.retry(id))
        startService()
    }

    fun remove(id: String) {
        jobs[id]?.cancel()
        jobs.remove(id)
        queue.remove(id)
        deleteDownloadFiles(id)
        _downloads.update { list -> list.filterNot { it.id == id } }
        persist()
        stopServiceIfIdle()
    }

    fun clearFinished() {
        val finished = _downloads.value.filter {
            it.status == DownloadStatus.COMPLETED || it.status == DownloadStatus.FAILED || it.status == DownloadStatus.CANCELLED
        }
        for (item in finished) {
            queue.remove(item.id)
            deleteDownloadFiles(item.id)
        }
        _downloads.update { list -> list.filterNot { it.status == DownloadStatus.COMPLETED || it.status == DownloadStatus.FAILED || it.status == DownloadStatus.CANCELLED } }
        persist()
    }

    fun clearAll() {
        for (job in jobs.values) job.cancel()
        jobs.clear()
        for (item in _downloads.value) {
            queue.remove(item.id)
            deleteDownloadFiles(item.id)
        }
        _downloads.update { emptyList() }
        persist()
        stopServiceIfIdle()
    }

    fun findCompletedForTrack(trackId: String): DownloadItem? =
        _downloads.value.firstOrNull {
            it.trackId == trackId && it.status == DownloadStatus.COMPLETED &&
                it.filePath != null && File(it.filePath).exists()
        }

    private fun startIds(ids: List<String>) {
        for (id in ids) startJob(id)
    }

    private fun startJob(id: String) {
        if (jobs[id]?.isActive == true) return
        jobs[id] = scope.launch {
            val item = _downloads.value.firstOrNull { it.id == id } ?: return@launch
            updateItem(id) {
                it.copy(
                    status = DownloadStatus.DOWNLOADING,
                    bytesDownloaded = 0,
                    progressPct = 0,
                    speedBps = 0,
                    error = null,
                    startedAt = System.currentTimeMillis()
                )
            }
            try {
                val path = performDownload(item)
                val finalItem = _downloads.value.firstOrNull { it.id == id }
                updateItem(id) {
                    it.copy(
                        status = DownloadStatus.COMPLETED,
                        progressPct = 100,
                        speedBps = 0,
                        completedAt = System.currentTimeMillis(),
                        filePath = path,
                        bytesDownloaded = finalItem?.bytesDownloaded ?: it.bytesDownloaded,
                        totalBytes = it.totalBytes ?: finalItem?.bytesDownloaded ?: it.bytesDownloaded
                    )
                }
                startIds(queue.complete(id))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                updateItem(id) {
                    it.copy(
                        status = DownloadStatus.FAILED,
                        speedBps = 0,
                        error = friendlyError(e)
                    )
                }
                startIds(queue.fail(id))
            } finally {
                jobs.remove(id)
                stopServiceIfIdle()
            }
        }
    }

    private suspend fun performDownload(item: DownloadItem): String {
        val archiveId = if (item.source == ProviderId.ARCHIVE) archiveIdentifierFrom(item) else null
        val firstFresh = resolveFreshUrl(item)
        var url = firstFresh ?: item.option.url
        var attempts = 0
        while (true) {
            try {
                return downloadToFile(item, url)
            } catch (e: IOException) {
                val is404 = e.message?.contains("HTTP 404") == true
                if (attempts == 0 && is404) {
                    attempts++
                    val retryUrl = if (archiveId != null) {
                        CatalogSources.resolveArchiveDownloadUrl(archiveId, item.option.kind)
                    } else {
                        resolveFreshUrl(item)
                    }
                    if (!retryUrl.isNullOrBlank() && retryUrl != url) {
                        url = retryUrl
                        continue
                    }
                }
                throw e
            }
        }
    }

    private suspend fun resolveFreshUrl(item: DownloadItem): String? {
        return when (item.source) {
            ProviderId.ARCHIVE -> {
                val id = archiveIdentifierFrom(item) ?: return null
                CatalogSources.resolveArchiveDownloadUrl(id, item.option.kind)
            }
            ProviderId.DEEZER -> {
                val trackId = item.trackId.removePrefix("deezer:").ifBlank { item.option.id.removePrefix("dz-prev-") }
                if (trackId.isBlank()) null else CatalogSources.resolveDeezerPreviewUrl(trackId)
            }
            ProviderId.ITUNES, ProviderId.ITUNES_VIDEO -> {
                val trackId = item.trackId
                    .removePrefix("itunes:")
                    .removePrefix("itunes_video:")
                    .ifBlank { item.option.id.removePrefix("it-prev-").removePrefix("itv-prev-") }
                if (trackId.isBlank()) null else CatalogSources.resolveItunesPreviewUrl(trackId)
            }
            else -> null
        }
    }

    private fun archiveIdentifierFrom(item: DownloadItem): String? {
        if (item.trackId.startsWith("archive:")) {
            return item.trackId.removePrefix("archive:").takeIf { it.isNotBlank() }
        }
        val match = Regex("archive\\.org/download/([^/]+)/", RegexOption.IGNORE_CASE).find(item.option.url)
        val encoded = match?.groupValues?.get(1) ?: return null
        return try {
            java.net.URLDecoder.decode(encoded, "UTF-8")
        } catch (_: Exception) {
            encoded
        }
    }

    private fun downloadToFile(item: DownloadItem, url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 20_000
        connection.readTimeout = 30_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "SikoroVideoMusicDownloader/1.0 (Android)")
        connection.setRequestProperty("Accept", "*/*")
        try {
            val code = connection.responseCode
            if (code != 200 && code != 206) {
                throw IOException("Source server returned HTTP $code.")
            }
            val contentType = connection.contentType.orEmpty()
            if (contentType.contains("text/html", ignoreCase = true) ||
                contentType.contains("application/json", ignoreCase = true)
            ) {
                throw IOException("Source did not return a media file.")
            }
            val total = connection.contentLengthLong.takeIf { it > 0 } ?: item.option.sizeBytes
            updateItem(item.id) { it.copy(totalBytes = total) }

            val extension = item.option.format.name.lowercase()
            val baseName = "dl-${kotlin.math.abs(item.id.hashCode())}"
            val partFile = File(mediaDir, "$baseName.part")
            val finalFile = File(mediaDir, "$baseName.$extension")

            var received = 0L
            val startTime = System.currentTimeMillis()
            connection.inputStream.use { input ->
                partFile.outputStream().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var lastEmit = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        received += read
                        val now = System.currentTimeMillis()
                        if (now - lastEmit >= 200) {
                            lastEmit = now
                            val elapsedSec = ((now - startTime).coerceAtLeast(1)) / 1000.0
                            val speed = (received / elapsedSec).toLong()
                            val pct = if (total != null && total > 0) {
                                ((received * 100) / total).toInt().coerceIn(0, 99)
                            } else 0
                            updateItem(item.id, persist = false) {
                                it.copy(
                                    status = DownloadStatus.DOWNLOADING,
                                    bytesDownloaded = received,
                                    totalBytes = total,
                                    progressPct = pct,
                                    speedBps = speed
                                )
                            }
                        }
                    }
                }
            }
            if (received <= 0L) {
                partFile.delete()
                throw IOException("Downloaded file was empty.")
            }
            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }
            updateItem(item.id, persist = false) {
                it.copy(bytesDownloaded = received, totalBytes = total ?: received)
            }
            saveToPublicDownloads(item, finalFile)
            showCompletionNotification(item.title)
            return finalFile.absolutePath
        } finally {
            connection.disconnect()
        }
    }

    private fun friendlyError(error: Throwable): String {
        val message = error.message.orEmpty()
        return when {
            message.isNotBlank() -> message
            error is java.net.SocketTimeoutException -> "The source took too long to respond."
            error is java.net.UnknownHostException -> "No internet connection or the source could not be found."
            else -> "Network error interrupted the download."
        }
    }

    private fun updateItem(id: String, persist: Boolean = true, transform: (DownloadItem) -> DownloadItem) {
        _downloads.update { list -> list.map { if (it.id == id) transform(it) else it } }
        if (persist) persist()
    }

    private fun persist() {
        storage.saveDownloads(_downloads.value)
    }

    private fun deletePartialFiles(id: String) {
        val baseName = "dl-${kotlin.math.abs(id.hashCode())}"
        File(mediaDir, "$baseName.part").delete()
    }

    private fun deleteDownloadFiles(id: String) {
        val baseName = "dl-${kotlin.math.abs(id.hashCode())}"
        File(mediaDir, "$baseName.part").delete()
        for (format in listOf("mp3", "m4a", "mp4", "ogg")) {
            File(mediaDir, "$baseName.$format").delete()
        }
        _downloads.value.firstOrNull { it.id == id }?.filePath?.let { path ->
            val file = File(path)
            if (file.exists() && file.parentFile?.absolutePath == mediaDir.absolutePath) file.delete()
        }
    }

    private fun startService() {
        val intent = Intent(context, DownloadService::class.java)
        ContextCompat.startForegroundService(context, intent)
    }

    private fun stopServiceIfIdle() {
        if (_downloads.value.none { it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.DOWNLOADING }) {
            context.stopService(Intent(context, DownloadService::class.java))
        }
    }

    fun hasActiveDownloads(): Boolean =
        _downloads.value.any { it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.DOWNLOADING }

    fun mediaDirectory(): File = mediaDir

    private fun saveToPublicDownloads(item: DownloadItem, file: File) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        try {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, item.option.filename)
                put(MediaStore.Downloads.MIME_TYPE, mimeTypeFor(item))
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Music")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return
            resolver.openOutputStream(uri)?.use { output ->
                file.inputStream().use { input -> input.copyTo(output) }
            }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (_: Exception) {
            // Keep the app-private copy even if the public export fails.
        }
    }

    private fun mimeTypeFor(item: DownloadItem): String = when (item.option.format) {
        com.sikoro.videomusicdownloader.model.MediaFormat.MP3 -> "audio/mpeg"
        com.sikoro.videomusicdownloader.model.MediaFormat.M4A -> "audio/mp4"
        com.sikoro.videomusicdownloader.model.MediaFormat.MP4 -> "video/mp4"
        com.sikoro.videomusicdownloader.model.MediaFormat.OGG -> "audio/ogg"
    }

    private fun showCompletionNotification(title: String) {
        try {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val channelId = "sikoro_download_complete"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                manager.createNotificationChannel(
                    NotificationChannel(channelId, "Downloads", NotificationManager.IMPORTANCE_DEFAULT)
                )
            }
            val notification = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("Download complete")
                .setContentText(title)
                .setAutoCancel(true)
                .build()
            manager.notify(title.hashCode(), notification)
        } catch (_: SecurityException) {
            // Notification permission may be denied; the in-app state still updates.
        }
    }

}
