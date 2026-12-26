package com.sikoro.videomusicdownloader.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.sikoro.videomusicdownloader.logic.SearchEngine

@Composable
fun PlayerScreen(vm: MainViewModel, onBack: () -> Unit) {
    val isPlaying by vm.playback.isPlaying.collectAsState()
    val positionMs by vm.playback.positionMs.collectAsState()
    val durationMs by vm.playback.durationMs.collectAsState()
    val shuffle by vm.playback.shuffle.collectAsState()
    val repeatMode by vm.playback.repeatMode.collectAsState()
    val volume by vm.playback.volume.collectAsState()
    val track = vm.currentTrack

    if (track == null) {
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(8.dp)) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                }
                Text("Player", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            EmptyState(
                title = "No track playing",
                message = "Preview a song from Search, or play a downloaded file from Downloads or Library.",
                modifier = Modifier.fillMaxSize()
            )
        }
        return
    }

    val effectiveDuration = when {
        durationMs > 0 -> durationMs
        track.durationSec > 0 -> track.durationSec * 1000L
        else -> 30_000L
    }
    var dragValue by remember { mutableStateOf<Float?>(null) }
    val sliderValue = dragValue ?: positionMs.coerceIn(0L, effectiveDuration).toFloat()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
            }
            Text("Player", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(8.dp))
        Artwork(
            url = track.artworkUrl,
            title = track.title,
            kind = track.kind,
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp),
            iconSize = 72.dp
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = if (vm.currentIsOffline) "Offline file · ${track.primarySource.shortLabel}" else "Authorized preview stream · ${track.primarySource.shortLabel}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = track.title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 4.dp)
        )
        Text(
            text = track.artist,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (track.album.isNotBlank() && track.album != "Unknown Album") {
            Text(
                text = track.album,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(10.dp))

        Slider(
            value = sliderValue,
            onValueChange = { dragValue = it },
            onValueChangeFinished = {
                dragValue?.let { vm.playback.seekTo(it.toLong()) }
                dragValue = null
            },
            valueRange = 0f..effectiveDuration.toFloat().coerceAtLeast(1f)
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                SearchEngine.formatDuration(((dragValue ?: positionMs).toLong() / 1000).toInt()),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                SearchEngine.formatDuration((effectiveDuration / 1000).toInt()),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { vm.playback.toggleShuffle() }) {
                Icon(
                    AppIcons.Shuffle,
                    contentDescription = "Toggle shuffle",
                    tint = if (shuffle) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = { vm.playback.previous() }) {
                Icon(AppIcons.SkipPrevious, contentDescription = "Previous")
            }
            FilledIconButton(
                onClick = { vm.playback.togglePlayPause() },
                modifier = Modifier.size(64.dp)
            ) {
                Icon(
                    imageVector = if (isPlaying) AppIcons.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    modifier = Modifier.size(32.dp)
                )
            }
            IconButton(onClick = { vm.playback.next() }) {
                Icon(AppIcons.SkipNext, contentDescription = "Next")
            }
            IconButton(onClick = { vm.playback.cycleRepeat() }) {
                Icon(
                    if (repeatMode == Player.REPEAT_MODE_ONE) AppIcons.RepeatOne else AppIcons.Repeat,
                    contentDescription = "Repeat mode",
                    tint = if (repeatMode != Player.REPEAT_MODE_OFF) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { vm.toggleFavorite(track) }) {
                Icon(
                    if (vm.isFavorite(track.id)) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = null
                )
                Spacer(Modifier.width(6.dp))
                Text(if (vm.isFavorite(track.id)) "Favorited" else "Favorite")
            }
            TextButton(onClick = { vm.stopPlayback() }) {
                Icon(AppIcons.Stop, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Stop")
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.playback.setVolume(if (volume > 0f) 0f else 0.85f) }) {
                Icon(
                    if (volume == 0f) AppIcons.VolumeOff else AppIcons.VolumeUp,
                    contentDescription = if (volume == 0f) "Unmute" else "Mute"
                )
            }
            Slider(
                value = volume,
                onValueChange = { vm.playback.setVolume(it) },
                valueRange = 0f..1f,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Playback queue (${vm.queueTracks.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            if (vm.queueTracks.isNotEmpty()) {
                TextButton(onClick = { vm.clearQueue() }) { Text("Clear") }
            }
        }
        if (vm.queueTracks.isEmpty()) {
            Text(
                "The queue is empty.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            for (item in vm.queueTracks) {
                val active = item.id == track.id
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { vm.playTrack(item, vm.queueTracks) }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Artwork(item.artworkUrl, item.title, item.kind, Modifier.size(40.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            item.title,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            item.artist,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { vm.removeFromQueue(item.id) }) {
                        Icon(AppIcons.Stop, contentDescription = "Remove from queue", modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
