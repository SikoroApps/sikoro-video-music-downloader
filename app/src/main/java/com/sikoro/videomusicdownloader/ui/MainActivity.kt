package com.sikoro.videomusicdownloader.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sikoro.videomusicdownloader.model.DownloadStatus

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: MainViewModel = viewModel()
            SikoroTheme(darkTheme = vm.isDark) {
                val context = LocalContext.current
                val permissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { }
                LaunchedEffect(Unit) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                        PackageManager.PERMISSION_GRANTED
                    ) {
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
                SikoroRoot(vm)
            }
        }
    }
}

@Composable
private fun SikoroRoot(vm: MainViewModel) {
    var tab by rememberSaveable { mutableStateOf("home") }
    val downloads by vm.downloadManager.downloads.collectAsState()
    val isPlaying by vm.playback.isPlaying.collectAsState()
    val positionMs by vm.playback.positionMs.collectAsState()
    val durationMs by vm.playback.durationMs.collectAsState()
    val activeDownloads = downloads.count {
        it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.DOWNLOADING
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Column {
                val track = vm.currentTrack
                if (track != null && tab != "player") {
                    MiniPlayer(
                        track = track,
                        isPlaying = isPlaying,
                        positionMs = positionMs,
                        durationMs = durationMs,
                        onOpen = { tab = "player" },
                        onTogglePlay = { vm.playback.togglePlayPause() },
                        onNext = { vm.playback.next() }
                    )
                }
                NavigationBar {
                    NavigationBarItem(
                        selected = tab == "home",
                        onClick = { tab = "home" },
                        icon = { Icon(Icons.Filled.Home, contentDescription = "Home") },
                        label = { Text("Home", maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp)) }
                    )
                    NavigationBarItem(
                        selected = tab == "search",
                        onClick = { tab = "search" },
                        icon = { Icon(Icons.Filled.Search, contentDescription = "Search") },
                        label = { Text("Search", maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp)) }
                    )
                    NavigationBarItem(
                        selected = tab == "downloads",
                        onClick = { tab = "downloads" },
                        icon = {
                            BadgedBox(
                                badge = {
                                    if (activeDownloads > 0) {
                                        Badge { Text(activeDownloads.toString()) }
                                    }
                                }
                            ) {
                                Icon(AppIcons.Download, contentDescription = "Downloads")
                            }
                        },
                        label = { Text("Downloads", maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp)) }
                    )
                    NavigationBarItem(
                        selected = tab == "library",
                        onClick = { tab = "library" },
                        icon = { Icon(Icons.Filled.Favorite, contentDescription = "Library") },
                        label = { Text("Library", maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp)) }
                    )
                    NavigationBarItem(
                        selected = tab == "settings",
                        onClick = { tab = "settings" },
                        icon = { Icon(Icons.Filled.Settings, contentDescription = "Settings") },
                        label = { Text("Settings", maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp)) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (tab) {
                "home" -> HomeScreen(vm = vm, onNavigate = { tab = it }, onSearch = { query ->
                    tab = "search"
                    vm.search(query)
                })
                "search" -> SearchScreen(vm = vm)
                "downloads" -> DownloadsScreen(vm = vm, onGoSearch = { tab = "search" })
                "library" -> LibraryScreen(vm = vm, onGoSearch = { tab = "search" })
                "player" -> PlayerScreen(vm = vm, onBack = { tab = "home" })
                "settings" -> SettingsScreen(vm = vm)
            }
        }
    }
}
