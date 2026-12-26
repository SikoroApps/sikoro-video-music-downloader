package com.sikoro.videomusicdownloader.ui

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.sikoro.videomusicdownloader.logic.SearchEngine
import com.sikoro.videomusicdownloader.model.DownloadItem
import com.sikoro.videomusicdownloader.model.DownloadStatus
import com.sikoro.videomusicdownloader.model.MediaFormat
import com.sikoro.videomusicdownloader.model.OptionKind
import java.io.File

@Composable
fun DownloadsScreen(vm: MainViewModel, onGoSearch: () -> Unit) {
    var tab by remember { mutableStateOf(0) }
    var notice by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val downloads by vm.downloadManager.downloads.collectAsState()

    val music = downloads.filter { it.option.kind == OptionKind.AUDIO }
    val videos = downloads.filter { it.option.kind == OptionKind.VIDEO }
    val visible = when (tab) {
        0 -> music
        1 -> videos
        else -> downloads
    }
    val hasFinished = downloads.any {
        it.status == DownloadStatus.COMPLETED || it.status == DownloadStatus.FAILED || it.status == DownloadStatus.CANCELLED
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Downloads", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            if (hasFinished) {
                TextButton(onClick = { vm.clearFinishedDownloads() }) { Text("Clear finished & failed") }
            }
        }
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(selected = tab == 0, onClick = { tab = 0 }, label = { Text("Music (${music.size})") })
            FilterChip(selected = tab == 1, onClick = { tab = 1 }, label = { Text("Videos (${videos.size})") })
            FilterChip(selected = tab == 2, onClick = { tab = 2 }, label = { Text("History (${downloads.size})") })
        }
        if (notice != null) {
            Text(
                notice ?: "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }
        if (visible.isEmpty()) {
            EmptyState(
                title = "No downloads yet",
                message = "Search for a song or music video and pick a preview or full file to start a real download.",
                modifier = Modifier.fillMaxSize()
            )
            Button(
                onClick = onGoSearch,
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .align(Alignment.CenterHorizontally)
            ) {
                Text("Search music")
            }
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(visible, key = { it.id }) { item ->
                    DownloadRow(
                        item = item,
                        onPlay = { vm.playDownload(item) },
                        onCancel = { vm.cancelDownload(item.id) },
                        onRetry = { vm.retryDownload(item.id) },
                        onDelete = { vm.removeDownload(item.id) },
                        onShare = { shareDownload(context, item, { notice = it }) },
                        onExport = { exportDownload(context, item) { notice = it } }
                    )
                }
                item { Spacer(Modifier.height(20.dp)) }
            }
        }
    }
}

@Composable
private fun DownloadRow(
    item: DownloadItem,
    onPlay: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit,
    onExport: () -> Unit
) {
    val active = item.status == DownloadStatus.DOWNLOADING || item.status == DownloadStatus.QUEUED
    val completed = item.status == DownloadStatus.COMPLETED
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Artwork(
                url = item.artworkUrl,
                title = item.title,
                kind = if (item.option.kind == OptionKind.VIDEO) com.sikoro.videomusicdownloader.model.MediaKind.MUSIC_VIDEO else com.sikoro.videomusicdownloader.model.MediaKind.SONG,
                modifier = Modifier.size(48.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    item.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "${item.artist} · ${item.option.qualityLabel} · ${item.source.shortLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = when (item.status) {
                        DownloadStatus.COMPLETED -> "Saved · ${SearchEngine.formatBytes(item.bytesDownloaded.coerceAtLeast(item.totalBytes ?: 0))}"
                        DownloadStatus.DOWNLOADING -> buildString {
                            append("Downloading ${item.progressPct}% · ${SearchEngine.formatBytes(item.bytesDownloaded)}")
                            item.totalBytes?.let { append(" / ${SearchEngine.formatBytes(it)}") }
                            if (item.speedBps > 0) append(" · ${SearchEngine.formatBytes(item.speedBps)}/s")
                        }
                        DownloadStatus.QUEUED -> "Queued"
                        DownloadStatus.PAUSED -> "Paused — ${item.error ?: "Tap Retry to restart."}"
                        DownloadStatus.FAILED -> "Failed — ${item.error ?: "Unknown error"}"
                        DownloadStatus.CANCELLED -> "Cancelled"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = when (item.status) {
                        DownloadStatus.COMPLETED -> MaterialTheme.colorScheme.tertiary
                        DownloadStatus.FAILED -> MaterialTheme.colorScheme.error
                        DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
        if (active) {
            Spacer(Modifier.height(6.dp))
            if (item.totalBytes != null && item.totalBytes!! > 0) {
                LinearProgressIndicator(
                    progress = { item.progressPct / 100f },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (completed) {
                TextButton(onClick = onPlay) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Text("Play offline")
                }
                IconButton(onClick = onShare) {
                    Icon(Icons.Filled.Share, contentDescription = "Share file")
                }
                IconButton(onClick = onExport) {
                    Icon(AppIcons.Download, contentDescription = "Export to Downloads")
                }
            }
            if (active) {
                TextButton(onClick = onCancel) {
                    Icon(Icons.Filled.Close, contentDescription = null)
                    Text("Cancel")
                }
            }
            if (item.status == DownloadStatus.FAILED || item.status == DownloadStatus.CANCELLED || item.status == DownloadStatus.PAUSED) {
                TextButton(onClick = onRetry) {
                    Icon(Icons.Filled.Refresh, contentDescription = null)
                    Text("Retry")
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete download", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun mimeTypeFor(item: DownloadItem): String = when (item.option.format) {
    MediaFormat.MP3 -> "audio/mpeg"
    MediaFormat.M4A -> "audio/mp4"
    MediaFormat.MP4 -> "video/mp4"
    MediaFormat.OGG -> "audio/ogg"
}

private fun shareDownload(context: Context, item: DownloadItem, onResult: (String) -> Unit) {
    val path = item.filePath ?: return
    val file = File(path)
    if (!file.exists()) {
        onResult("File is missing on this device.")
        return
    }
    try {
        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeTypeFor(item)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share ${item.option.filename}"))
    } catch (_: Exception) {
        onResult("Could not share this file.")
    }
}

private fun exportDownload(context: Context, item: DownloadItem, onResult: (String) -> Unit) {
    val path = item.filePath
    if (path == null) return
    val source = File(path)
    if (!source.exists()) {
        onResult("File is missing on this device.")
        return
    }
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
        onResult("Saving to public Downloads needs Android 10 or newer. Use Share instead.")
        return
    }
    try {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, item.option.filename)
            put(MediaStore.Downloads.MIME_TYPE, mimeTypeFor(item))
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        if (uri == null) {
            onResult("Could not create the file in Downloads.")
            return
        }
        resolver.openOutputStream(uri)?.use { output ->
            source.inputStream().use { input -> input.copyTo(output) }
        }
        values.clear()
        values.put(MediaStore.Downloads.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        onResult("Saved ${item.option.filename} to public Downloads.")
    } catch (_: Exception) {
        onResult("Could not save the file to Downloads.")
    }
}
