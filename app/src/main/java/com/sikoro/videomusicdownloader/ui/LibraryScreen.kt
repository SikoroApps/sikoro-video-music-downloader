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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sikoro.videomusicdownloader.logic.SearchEngine
import com.sikoro.videomusicdownloader.model.DownloadStatus

@Composable
fun LibraryScreen(vm: MainViewModel, onGoSearch: () -> Unit) {
    var tab by remember { mutableStateOf(0) }
    var newName by remember { mutableStateOf("") }
    var nameError by remember { mutableStateOf<String?>(null) }
    var selectedPlaylistId by remember { mutableStateOf<String?>(null) }
    val downloads by vm.downloadManager.downloads.collectAsState()
    val completed = downloads.filter { it.status == DownloadStatus.COMPLETED }
    val activePlaylist = vm.playlists.firstOrNull { it.id == selectedPlaylistId } ?: vm.playlists.firstOrNull()

    Column(Modifier.fillMaxSize()) {
        Text(
            "Library",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
        )
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val labels = listOf(
                "Favorites (${vm.favorites.size})",
                "Playlists (${vm.playlists.size})",
                "Recent (${vm.recentlyPlayed.size})",
                "Downloaded (${completed.size})"
            )
            for ((index, label) in labels.withIndex()) {
                FilterChip(
                    selected = tab == index,
                    onClick = { tab = index },
                    label = { Text(label) }
                )
            }
        }

        when (tab) {
            0 -> FavoritesTab(vm)
            1 -> PlaylistsTab(
                vm = vm,
                newName = newName,
                onNewNameChange = {
                    newName = it
                    if (nameError != null) nameError = null
                },
                nameError = nameError,
                onCreate = {
                    val error = vm.createPlaylist(newName)
                    if (error == null) {
                        newName = ""
                        nameError = null
                    } else {
                        nameError = error
                    }
                },
                activePlaylistId = activePlaylist?.id,
                onSelectPlaylist = { selectedPlaylistId = it }
            )
            2 -> RecentTab(vm)
            else -> DownloadedTab(vm, completed)
        }
    }
}

@Composable
private fun FavoritesTab(vm: MainViewModel) {
    if (vm.favorites.isEmpty()) {
        EmptyState(
            title = "No favorites yet",
            message = "Tap the heart on any song in Search to save it here.",
            modifier = Modifier.fillMaxSize()
        )
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Button(
                onClick = { vm.playTrack(vm.favorites.first(), vm.favorites) },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Play all favorites")
            }
        }
        items(vm.favorites, key = { it.id }) { track ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { vm.playTrack(track, vm.favorites) }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Artwork(track.artworkUrl, track.title, track.kind, Modifier.size(46.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(track.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${track.artist} · ${SearchEngine.formatDuration(track.durationSec)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { vm.toggleFavorite(track) }) {
                    Icon(Icons.Filled.Favorite, contentDescription = "Remove from favorites", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun PlaylistsTab(
    vm: MainViewModel,
    newName: String,
    onNewNameChange: (String) -> Unit,
    nameError: String?,
    onCreate: () -> Unit,
    activePlaylistId: String?,
    onSelectPlaylist: (String) -> Unit
) {
    val activePlaylist = vm.playlists.firstOrNull { it.id == activePlaylistId } ?: vm.playlists.firstOrNull()
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newName,
                    onValueChange = onNewNameChange,
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = { Text("New playlist name") },
                    isError = nameError != null
                )
                Spacer(Modifier.width(8.dp))
                Button(onClick = onCreate, modifier = Modifier.height(56.dp)) {
                    Icon(Icons.Filled.Add, contentDescription = "Create playlist")
                }
            }
            if (nameError != null) {
                Text(
                    nameError,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }
        if (vm.playlists.isEmpty()) {
            item {
                Text(
                    "No playlists yet. Create your first playlist above.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
        items(vm.playlists, key = { it.id }) { playlist ->
            val selected = playlist.id == activePlaylist?.id
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectPlaylist(playlist.id) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        playlist.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        "${playlist.tracks.size} ${if (playlist.tracks.size == 1) "track" else "tracks"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        if (activePlaylist != null) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        activePlaylist.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (activePlaylist.tracks.isNotEmpty()) {
                        TextButton(onClick = { vm.playTrack(activePlaylist.tracks.first(), activePlaylist.tracks) }) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null)
                            Text("Play all")
                        }
                    }
                    TextButton(onClick = { vm.deletePlaylist(activePlaylist.id) }) {
                        Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            if (activePlaylist.tracks.isEmpty()) {
                item {
                    Text(
                        "Add songs from Search using the playlist icon on any track.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
            items(activePlaylist.tracks.size) { index ->
                val track = activePlaylist.tracks[index]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { vm.playTrack(track, activePlaylist.tracks) }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${index + 1}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(8.dp))
                    Artwork(track.artworkUrl, track.title, track.kind, Modifier.size(42.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(track.title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(track.artist, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { vm.movePlaylistTrack(activePlaylist.id, index, -1) }, enabled = index > 0, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Move up", modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = { vm.movePlaylistTrack(activePlaylist.id, index, 1) }, enabled = index < activePlaylist.tracks.lastIndex, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Move down", modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = { vm.removeFromPlaylist(activePlaylist.id, track.id) }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Filled.Delete, contentDescription = "Remove from playlist", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
private fun RecentTab(vm: MainViewModel) {
    if (vm.recentlyPlayed.isEmpty()) {
        BoxedEmpty("No recently played tracks yet", "Songs you play will appear here.")
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(vm.recentlyPlayed, key = { it.id }) { track ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { vm.playTrack(track, vm.recentlyPlayed) }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Artwork(track.artworkUrl, track.title, track.kind, Modifier.size(46.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(track.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${track.artist} · ${SearchEngine.formatDuration(track.durationSec)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadedTab(vm: MainViewModel, completed: List<com.sikoro.videomusicdownloader.model.DownloadItem>) {
    if (completed.isEmpty()) {
        BoxedEmpty("No offline files yet", "Downloaded audio and video files appear here for offline playback.")
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(completed, key = { it.id }) { item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Artwork(item.artworkUrl, item.title, com.sikoro.videomusicdownloader.model.MediaKind.SONG, Modifier.size(46.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${item.artist} · ${item.option.qualityLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TextButton(onClick = { vm.playDownload(item) }) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Text("Play offline")
                }
            }
        }
    }
}

@Composable
private fun BoxedEmpty(title: String, message: String) {
    EmptyState(title = title, message = message, modifier = Modifier.fillMaxSize())
}
