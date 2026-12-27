package com.sikoro.videomusicdownloader.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sikoro.videomusicdownloader.model.AppSettings
import com.sikoro.videomusicdownloader.model.AvailabilityFilter
import com.sikoro.videomusicdownloader.model.FormatOption
import com.sikoro.videomusicdownloader.model.KindFilter
import com.sikoro.videomusicdownloader.model.OptionKind
import com.sikoro.videomusicdownloader.model.ProviderId
import com.sikoro.videomusicdownloader.model.SearchFilters
import com.sikoro.videomusicdownloader.model.SortKey
import com.sikoro.videomusicdownloader.model.Track
import kotlin.math.abs

@Composable
fun SearchScreen(vm: MainViewModel) {
    var input by remember { mutableStateOf(vm.searchQuery) }
    var optionTrack by remember { mutableStateOf<Track?>(null) }
    var playlistTrack by remember { mutableStateOf<Track?>(null) }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(vm.searchQuery) {
        if (vm.searchQuery.isNotBlank()) input = vm.searchQuery
    }

    val shown = vm.filteredSortedTracks()

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                placeholder = { Text("Artist, song, album or group") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    focusManager.clearFocus()
                    vm.search(input)
                })
            )
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = {
                    focusManager.clearFocus()
                    vm.search(input)
                },
                modifier = Modifier.height(56.dp)
            ) {
                Text("Search")
            }
        }

        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = vm.filters.kind != KindFilter.ALL,
                onClick = {
                    val next = when (vm.filters.kind) {
                        KindFilter.ALL -> KindFilter.SONG
                        KindFilter.SONG -> KindFilter.MUSIC_VIDEO
                        KindFilter.MUSIC_VIDEO -> KindFilter.ALL
                    }
                    vm.filters = vm.filters.copy(kind = next)
                },
                label = {
                    Text(
                        "Kind: " + when (vm.filters.kind) {
                            KindFilter.ALL -> "All"
                            KindFilter.SONG -> "Songs"
                            KindFilter.MUSIC_VIDEO -> "Videos"
                        }
                    )
                }
            )
            FilterChip(
                selected = vm.filters.availability != AvailabilityFilter.ALL,
                onClick = {
                    val values = AvailabilityFilter.entries
                    val next = values[(values.indexOf(vm.filters.availability) + 1) % values.size]
                    vm.filters = vm.filters.copy(availability = next)
                },
                label = {
                    Text(
                        "Format: " + when (vm.filters.availability) {
                            AvailabilityFilter.ALL -> "All"
                            AvailabilityFilter.DOWNLOADABLE_AUDIO -> "Download audio"
                            AvailabilityFilter.DOWNLOADABLE_VIDEO -> "Download video"
                            AvailabilityFilter.PREVIEW_ONLY -> "Preview only"
                            AvailabilityFilter.METADATA_ONLY -> "Metadata only"
                        }
                    )
                }
            )
            FilterChip(
                selected = vm.filters.source != null,
                onClick = {
                    val ids: List<ProviderId?> = listOf<ProviderId?>(null) + ProviderId.entries
                    val next = ids[(ids.indexOf(vm.filters.source) + 1) % ids.size]
                    vm.filters = vm.filters.copy(source = next)
                },
                label = { Text("Source: ${vm.filters.source?.shortLabel ?: "All"}") }
            )
            FilterChip(
                selected = vm.sortKey != SortKey.RELEVANCE,
                onClick = {
                    val values = SortKey.entries
                    vm.sortKey = values[(values.indexOf(vm.sortKey) + 1) % values.size]
                },
                label = {
                    Text(
                        "Sort: " + when (vm.sortKey) {
                            SortKey.RELEVANCE -> "Relevance"
                            SortKey.TITLE -> "Title"
                            SortKey.ARTIST -> "Artist"
                            SortKey.ALBUM -> "Album"
                            SortKey.RELEASE_DATE -> "Newest"
                            SortKey.DURATION -> "Longest"
                        }
                    )
                }
            )
        }

        if (vm.lastQuery.isNotBlank()) {
            OutlinedTextField(
                value = vm.filters.searchWithin,
                onValueChange = { vm.filters = vm.filters.copy(searchWithin = it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                singleLine = true,
                placeholder = { Text("Filter results by title, artist or album") }
            )
        }

        if (vm.sourceStatuses.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (status in vm.sourceStatuses) {
                    val label = when (status.status) {
                        "complete" -> "${status.id.shortLabel}: ${status.acceptedMusic} music"
                        "rate_limited" -> "${status.id.shortLabel}: rate limited"
                        "error" -> "${status.id.shortLabel}: unavailable"
                        else -> status.id.shortLabel
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        if (vm.searchError != null) {
            Text(
                text = vm.searchError ?: "",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }
        if (vm.searchMessage != null) {
            Text(
                text = vm.searchMessage ?: "",
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }

        if (!vm.searchLoading && vm.lastQuery.isNotBlank() && shown.isNotEmpty()) {
            val extra = buildString {
                append("${shown.size} tracks · searched ${vm.sourceStatuses.size} providers")
                if (vm.excludedCount > 0) append(" · ${vm.excludedCount} non-music filtered out")
                if (vm.uncertainResults.isNotEmpty()) {
                    append(
                        if (vm.settings.strictMusicFilter && !vm.settings.showUncertainQueue) {
                            " · ${vm.uncertainResults.size} uncertain hidden"
                        } else {
                            " · ${vm.uncertainResults.size} uncertain"
                        }
                    )
                }
            }
            Text(
                text = extra,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        Box(Modifier.weight(1f)) {
            if (vm.searchLoading && shown.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(10.dp))
                    Text("Searching free music catalogues…", style = MaterialTheme.typography.bodySmall)
                }
            } else if (vm.lastQuery.isBlank()) {
                EmptyState(
                    title = "Search for music",
                    message = "Type an artist, song, album, or group above. Non-music audio is filtered automatically.",
                    modifier = Modifier.fillMaxSize()
                )
            } else if (shown.isEmpty() && !vm.searchLoading) {
                EmptyState(
                    title = "No tracks to show",
                    message = "Try another spelling, a different artist name, or clear a filter.",
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(shown, key = { it.id }) { track ->
                        TrackRow(
                            track = track,
                            isFavorite = vm.isFavorite(track.id),
                            isCurrent = vm.currentTrack?.let { current ->
                                current.id == track.id || current.title == track.title && current.artist == track.artist
                            } == true,
                            onPlay = { vm.playTrack(track, shown) },
                            onDownload = { optionTrack = track },
                            onToggleFavorite = { vm.toggleFavorite(track) },
                            onAddToPlaylist = { playlistTrack = track }
                        )
                    }
                    if (vm.hasMore) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                OutlinedButton(
                                    onClick = { vm.loadMore() },
                                    enabled = !vm.searchLoading
                                ) {
                                    Text(if (vm.searchLoading) "Loading…" else "Load more results")
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
    }

    optionTrack?.let { track ->
        val options = sortedOptions(track, vm.settings).filter { !it.isPreviewOnly }
        AlertDialog(
            onDismissRequest = { optionTrack = null },
            title = { Text("Download \"${track.title}\"") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = "Pick a file. Preview files are 30-second authorized clips. Full files are public archive recordings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    if (options.isEmpty()) {
                        Text(
                            text = "No full file was found in search results. Try to resolve one now from full-file providers.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {
                                vm.enqueueDownload(track, null)
                                optionTrack = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Find full track")
                        }
                    } else {
                        for (option in options) {
                            val recommended = option == options.firstOrNull()
                            OutlinedButton(
                                onClick = {
                                    vm.enqueueDownload(track, option)
                                    optionTrack = null
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp)
                            ) {
                                Column(Modifier.fillMaxWidth()) {
                                    Text(
                                        text = option.qualityLabel + if (recommended) "  (Recommended)" else "",
                                        fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Text(
                                        text = option.licenseNote,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { optionTrack = null }) { Text("Close") }
            }
        )
    }

    playlistTrack?.let { track ->
        AlertDialog(
            onDismissRequest = { playlistTrack = null },
            title = { Text("Add to playlist") },
            text = {
                Column {
                    if (vm.playlists.isEmpty()) {
                        Text(
                            "No playlists yet. Create one in Library, then add this track.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        for (playlist in vm.playlists) {
                            TextButton(
                                onClick = {
                                    vm.addToPlaylist(playlist.id, track)
                                    playlistTrack = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("${playlist.name} (${playlist.tracks.size})")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { playlistTrack = null }) { Text("Close") }
            }
        )
    }
}

/** Orders options so the preferred audio or video quality from Settings comes first. */
fun sortedOptions(track: Track, settings: AppSettings): List<FormatOption> {
    return track.downloadOptions.sortedWith(
        compareBy<FormatOption> { it.isPreviewOnly }
            .thenBy { if (it.kind == OptionKind.AUDIO) 0 else 1 }
            .thenBy { opt ->
                if (opt.kind == OptionKind.AUDIO) {
                    if (settings.preferredAudioQuality == "128kbps_mp3") {
                        abs((opt.bitrateKbps ?: 128) - 128)
                    } else {
                        -(opt.bitrateKbps ?: 0)
                    }
                } else {
                    if (settings.preferredVideoQuality == "360p_mp4") {
                        abs((opt.resolutionHeight ?: 360) - 360)
                    } else {
                        -(opt.resolutionHeight ?: 0)
                    }
                }
            }
    )
}
