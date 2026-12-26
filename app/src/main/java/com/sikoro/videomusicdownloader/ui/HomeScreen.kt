package com.sikoro.videomusicdownloader.ui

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sikoro.videomusicdownloader.logic.SearchEngine
import com.sikoro.videomusicdownloader.model.DownloadStatus
import com.sikoro.videomusicdownloader.model.Track

@Composable
fun HomeScreen(vm: MainViewModel, onNavigate: (String) -> Unit, onSearch: (String) -> Unit) {
    var input by rememberSaveable { mutableStateOf("") }
    val focusManager = LocalFocusManager.current
    val downloads by vm.downloadManager.downloads.collectAsState()
    val completed = downloads.filter { it.status == DownloadStatus.COMPLETED }.take(4)

    val popular = listOf("Mahlathini", "Ladysmith Black Mambazo", "Miriam Makeba", "Hugh Masekela", "Soul Brothers")
    val featured = listOf(
        Triple("Mahlathini", "Mahlathini & Mahotella Queens", "Classic mbaqanga tracks and archived live video"),
        Triple("Miriam Makeba", "Miriam Makeba", "Uploaded songs and official music videos"),
        Triple("Hugh Masekela", "Hugh Masekela", "Studio discography and archived brass recordings")
    )

    fun submit(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        focusManager.clearFocus()
        input = ""
        onSearch(clean)
    }

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Column(Modifier.padding(18.dp)) {
                    Text(
                        text = "Sikoro Video Music Downloader",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Search artists, songs and albums across free music catalogues. The music-only filter keeps out speech, podcasts, sermons and noise.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = input,
                            onValueChange = { input = it },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            placeholder = { Text("Artist, song, album or group") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { submit(input) })
                        )
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = { submit(input) },
                            modifier = Modifier.height(56.dp)
                        ) {
                            Text("Search")
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Popular:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        for (term in popular) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.clickable { submit(term) }
                            ) {
                                Text(
                                    text = term,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            SectionHeader(title = "Featured catalogues", actionLabel = "Browse Mahlathini") { submit("Mahlathini") }
            Column(Modifier.padding(horizontal = 16.dp)) {
                for ((query, title, subtitle) in featured) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp)
                            .clickable { submit(query) }
                    ) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = "Recently played",
                actionLabel = if (vm.recentlyPlayed.isNotEmpty()) "View library" else null,
                onAction = { onNavigate("library") }
            )
        }
        if (vm.recentlyPlayed.isEmpty()) {
            item {
                Text(
                    text = "Songs you preview or play offline will appear here for quick replay.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }
        } else {
            items(vm.recentlyPlayed.take(5).size) { index ->
                val track = vm.recentlyPlayed[index]
                CompactTrackRow(track = track, onPlay = { vm.playTrack(track, vm.recentlyPlayed) })
            }
        }

        item {
            SectionHeader(
                title = "Recent downloads",
                actionLabel = "Open downloads",
                onAction = { onNavigate("downloads") }
            )
        }
        if (completed.isEmpty()) {
            item {
                Text(
                    text = "No downloaded files yet. Search for a song or music video to preview and save authorized files locally.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }
        } else {
            items(completed.size) { index ->
                val item = completed[index]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigate("downloads") }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Artwork(
                        url = item.artworkUrl,
                        title = item.title,
                        kind = if (item.option.kind == com.sikoro.videomusicdownloader.model.OptionKind.VIDEO) com.sikoro.videomusicdownloader.model.MediaKind.MUSIC_VIDEO else com.sikoro.videomusicdownloader.model.MediaKind.SONG,
                        modifier = Modifier.size(44.dp)
                    )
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
                }
            }
        }

        if (vm.recentSearches.isNotEmpty()) {
            item {
                SectionHeader(title = "Recent searches")
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (query in vm.recentSearches) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.clickable { submit(query) }
                        ) {
                            Text(
                                query,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun CompactTrackRow(track: Track, onPlay: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Artwork(
            url = track.artworkUrl,
            title = track.title,
            kind = track.kind,
            modifier = Modifier.size(44.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                track.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "${track.artist} · ${SearchEngine.formatDuration(track.durationSec)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onPlay) {
            Icon(Icons.Filled.PlayArrow, contentDescription = "Play ${track.title}", tint = MaterialTheme.colorScheme.primary)
        }
    }
}
