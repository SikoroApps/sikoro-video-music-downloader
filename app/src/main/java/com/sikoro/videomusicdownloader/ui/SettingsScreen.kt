package com.sikoro.videomusicdownloader.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sikoro.videomusicdownloader.model.ProviderId

@Composable
fun SettingsScreen(vm: MainViewModel) {
    val downloads by vm.downloadManager.downloads.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))

        SettingsCard(title = "Appearance") {
            SwitchRow(
                title = "Dark mode",
                subtitle = "Saved across restarts. Switch off for the light theme.",
                checked = vm.isDark,
                onCheckedChange = { vm.setDarkTheme(it) }
            )
        }
        Spacer(Modifier.height(10.dp))

        SettingsCard(title = "Music-only filter and playback") {
            SwitchRow(
                title = "Strict music filter",
                subtitle = "Hide spoken word, podcasts, interviews, sermons, audiobooks and news.",
                checked = vm.settings.strictMusicFilter,
                onCheckedChange = { value -> vm.updateSettings { it.copy(strictMusicFilter = value) } }
            )
            SwitchRow(
                title = "Show uncertain tracks",
                subtitle = "Also list tracks that the filter could not confirm as music.",
                checked = vm.settings.showUncertainQueue || !vm.settings.strictMusicFilter,
                onCheckedChange = { value -> vm.updateSettings { it.copy(showUncertainQueue = value) } }
            )
            SwitchRow(
                title = "Auto-advance the queue",
                subtitle = "Start the next preview or file when the current one finishes.",
                checked = vm.settings.autoPlayNext,
                onCheckedChange = { value -> vm.updateSettings { it.copy(autoPlayNext = value) } }
            )
            Spacer(Modifier.height(6.dp))
            Text("Preferred audio quality", style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = vm.settings.preferredAudioQuality == "128kbps_mp3",
                    onClick = { vm.updateSettings { it.copy(preferredAudioQuality = "128kbps_mp3") } },
                    label = { Text("128kbps MP3 when available") }
                )
                FilterChip(
                    selected = vm.settings.preferredAudioQuality == "source_best",
                    onClick = { vm.updateSettings { it.copy(preferredAudioQuality = "source_best") } },
                    label = { Text("Best bitrate") }
                )
            }
            Text("Preferred video quality", style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = vm.settings.preferredVideoQuality == "360p_mp4",
                    onClick = { vm.updateSettings { it.copy(preferredVideoQuality = "360p_mp4") } },
                    label = { Text("360p MP4 when available") }
                )
                FilterChip(
                    selected = vm.settings.preferredVideoQuality == "source_best",
                    onClick = { vm.updateSettings { it.copy(preferredVideoQuality = "source_best") } },
                    label = { Text("Best MP4 quality") }
                )
            }
        }
        Spacer(Modifier.height(10.dp))

        SettingsCard(title = "Music catalogues") {
            Text(
                "Choose which free catalogues Sikoro searches. Sources that fail or rate limit are reported in the search results.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            for (id in ProviderId.entries) {
                SwitchRow(
                    title = id.label,
                    subtitle = when (id) {
                        ProviderId.DEEZER -> "Search and authorized 30-second MP3 previews. No key needed."
                        ProviderId.ITUNES -> "Search and authorized 30-second M4A previews. No key needed."
                        ProviderId.ITUNES_VIDEO -> "Music video search and video preview clips. No key needed."
                        ProviderId.ARCHIVE -> "Public music and concert videos with real full MP3 and MP4 files. No key needed."
                        ProviderId.AUDIUS -> "Free streaming catalogue with full tracks. No key needed."
                        ProviderId.YTMUSIC -> "YouTube Music search via free API. No key needed."
                        ProviderId.YTVIDEO -> "YouTube video search via free API. No key needed."
                        ProviderId.OPENVERSE -> "Creative Commons audio files. No key needed."
                        ProviderId.WIKIMEDIA -> "Wikimedia Commons audio and video files. No key needed."
                        ProviderId.MUSICBRAINZ -> "Open recording metadata only. No audio files. No key needed."
                        ProviderId.FREE_TO_USE -> "Free royalty-free music with full MP3 files. No key needed."
                        ProviderId.CCMIXTER -> "Creative Commons remixes and full audio files. No key needed."
                        ProviderId.AUDIOMACK -> "Full audio tracks via public Audiomack API. No key needed."
                        ProviderId.SPOTIFY -> "Metadata and 30s previews are not available without credentials; search uses Spotify public web data. No key needed. Restricted: tap download to resolve a full track elsewhere."
                        ProviderId.AMAZON_MUSIC -> "No public keyless search API (closed beta). No results can be fetched without registered credentials."
                        ProviderId.WEB -> "Open-web discovery: searches the internet for direct audio files. No key needed."
                    },
                    checked = vm.settings.enabledSources[id] ?: true,
                    onCheckedChange = { vm.toggleSource(id) }
                )
            }
        }
        Spacer(Modifier.height(10.dp))

        SettingsCard(title = "Local storage") {
            Text(
                "Downloads are stored in private app storage for offline playback. Active downloads: ${downloads.count { it.status == com.sikoro.videomusicdownloader.model.DownloadStatus.QUEUED || it.status == com.sikoro.videomusicdownloader.model.DownloadStatus.DOWNLOADING }}.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { vm.clearAllDownloads() }) {
                    Text("Clear offline downloads (${downloads.size})", color = MaterialTheme.colorScheme.error)
                }
            }
            OutlinedButton(onClick = { vm.clearRecentSearches() }) {
                Text("Clear search history")
            }
        }
        Spacer(Modifier.height(10.dp))

        SettingsCard(title = "About Sikoro Video Music Downloader") {
            Text(
                "Version 1.0.0 · com.sikoro.videomusicdownloader\nNative Kotlin and Jetpack Compose app. No WebView.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Free services only. The app needs no API key, no account and no paid SDK. It starts and works without any secret.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Download limits are shown honestly. Deezer and iTunes provide only 30-second previews. Full MP3 and MP4 files come only from Internet Archive items. MusicBrainz has metadata only and no audio.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Changes from the web app: Jamendo was removed because it needs JAMENDO_CLIENT_ID, which is not available in a key-free app. Gemini was listed as a web capability, but the web server never called it, so no AI feature is included.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Only download media that you have the right to save. Respect the license shown in each download option.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
