package com.sikoro.videomusicdownloader.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sikoro.videomusicdownloader.SikoroApp
import com.sikoro.videomusicdownloader.logic.DownloadSelection
import com.sikoro.videomusicdownloader.logic.SearchEngine
import com.sikoro.videomusicdownloader.logic.SearchQuery
import com.sikoro.videomusicdownloader.model.AppSettings
import com.sikoro.videomusicdownloader.model.DownloadItem
import com.sikoro.videomusicdownloader.model.FormatOption
import com.sikoro.videomusicdownloader.model.MediaKind
import com.sikoro.videomusicdownloader.model.Playlist
import com.sikoro.videomusicdownloader.model.ProviderId
import com.sikoro.videomusicdownloader.model.ProviderStatus
import com.sikoro.videomusicdownloader.model.SearchFilters
import com.sikoro.videomusicdownloader.model.SearchMode
import com.sikoro.videomusicdownloader.model.SearchResponse
import com.sikoro.videomusicdownloader.model.SortKey
import com.sikoro.videomusicdownloader.model.Track
import com.sikoro.videomusicdownloader.data.CatalogSources
import com.sikoro.videomusicdownloader.playback.PlaybackController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as SikoroApp).container
    val storage = container.storage
    val downloadManager = container.downloadManager
    private val repository = container.searchRepository
    val playback = PlaybackController(application.applicationContext)

    var isDark by mutableStateOf(storage.loadDarkTheme())
    var settings by mutableStateOf(storage.loadSettings())

    var favorites by mutableStateOf(storage.loadFavorites())
    var playlists by mutableStateOf(storage.loadPlaylists())
    var recentlyPlayed by mutableStateOf(storage.loadRecentlyPlayed())
    var recentSearches by mutableStateOf(storage.loadRecentSearches())

    var searchQuery by mutableStateOf("")
    var searchMode by mutableStateOf(SearchMode.TITLE)
    var results by mutableStateOf<List<Track>>(emptyList())
    var uncertainResults by mutableStateOf<List<Track>>(emptyList())
    var excludedCount by mutableStateOf(0)
    var sourceStatuses by mutableStateOf<List<ProviderStatus>>(emptyList())
    var searchLoading by mutableStateOf(false)
    var searchError by mutableStateOf<String?>(null)
    var searchMessage by mutableStateOf<String?>(null)
    var lastQuery by mutableStateOf("")
    var currentPage by mutableStateOf(1)
    var hasMore by mutableStateOf(false)
    var filters by mutableStateOf(SearchFilters())
    var sortKey by mutableStateOf(SortKey.RELEVANCE)

    var currentTrack by mutableStateOf<Track?>(null)
    var currentIsOffline by mutableStateOf(false)
    var queueTracks by mutableStateOf<List<Track>>(emptyList())

    private val trackById = mutableMapOf<String, Track>()
    private val offlineByMediaId = mutableMapOf<String, DownloadItem>()
    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            playback.currentMediaId.collect { mediaId ->
                if (mediaId == null) {
                    currentTrack = null
                    currentIsOffline = false
                } else {
                    val offline = offlineByMediaId[mediaId]
                    if (offline != null) {
                        currentTrack = offline.toSyntheticTrack(mediaId)
                        currentIsOffline = true
                    } else {
                        trackById[mediaId]?.let {
                            currentTrack = it
                            currentIsOffline = false
                        }
                    }
                }
            }
        }
    }

    // ---- Theme and settings ----

    fun setDarkTheme(dark: Boolean) {
        isDark = dark
        storage.saveDarkTheme(dark)
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        settings = transform(settings)
        storage.saveSettings(settings)
    }

    fun toggleSource(id: ProviderId) {
        updateSettings {
            val current = it.enabledSources[id] ?: true
            it.copy(enabledSources = it.enabledSources + (id to !current))
        }
    }

    // ---- Search ----

    private fun enabledSources(): List<ProviderId> =
        ProviderId.entries.filter { settings.enabledSources[it] != false }

    fun search(rawQuery: String, mode: SearchMode = searchMode) {
        searchMode = mode
        val clean = SearchQuery.clean(rawQuery)
        if (clean.isEmpty()) {
            searchMessage = "Type an artist, song, album, or group to search."
            return
        }
        val sources = enabledSources()
        if (sources.isEmpty()) {
            searchError = "No music sources are turned on. Turn one on in Settings."
            return
        }
        searchJob?.cancel()
        searchQuery = clean
        lastQuery = clean
        searchMessage = null
        searchError = null
        searchLoading = true
        filters = filters.copy(searchWithin = "")
        addRecentSearch(clean)
        searchJob = viewModelScope.launch {
            try {
                val response = repository.search(clean, 1, sources)
                applyResponse(response, replace = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                searchError = e.message ?: "Search failed. Check your internet connection."
                results = emptyList()
                uncertainResults = emptyList()
                excludedCount = 0
                sourceStatuses = emptyList()
                hasMore = false
            } finally {
                searchLoading = false
            }
        }
    }

    fun loadMore() {
        if (searchLoading || !hasMore || lastQuery.isEmpty()) return
        val sources = enabledSources()
        if (sources.isEmpty()) return
        val nextPage = currentPage + 1
        searchLoading = true
        searchJob = viewModelScope.launch {
            try {
                val response = repository.search(lastQuery, nextPage, sources)
                applyResponse(response, replace = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                searchMessage = e.message ?: "Could not load more results."
            } finally {
                searchLoading = false
            }
        }
    }

    private fun applyResponse(response: SearchResponse, replace: Boolean) {
        if (replace) {
            results = response.tracks
            uncertainResults = response.uncertain
            excludedCount = response.excluded.size
        } else {
            results = SearchEngine.deduplicateTracks(results + response.tracks).first
            uncertainResults = (uncertainResults + response.uncertain).distinctBy { it.id }
            excludedCount += response.excluded.size
        }
        sourceStatuses = response.statuses
        currentPage = response.page
        hasMore = response.statuses.any { it.hasMore }
        if (response.tracks.isEmpty() && response.uncertain.isEmpty() && replace) {
            searchMessage = "No music results found for \"${response.query}\". Try an artist name or a different spelling."
        }
    }

    /** Tracks that pass the strict music filter or, if allowed, include the uncertain queue. */
    fun displayableTracks(): List<Track> {
        val extra = if (!settings.strictMusicFilter || settings.showUncertainQueue) uncertainResults else emptyList()
        return results + extra
    }

    fun filteredSortedTracks(): List<Track> {
        val base = displayableTracks()
        return SearchEngine.sortTracks(SearchEngine.filterTracks(base, filters), sortKey, lastQuery)
    }

    private fun addRecentSearch(query: String) {
        recentSearches = (listOf(query) + recentSearches.filterNot { it.equals(query, ignoreCase = true) }).take(12)
        storage.saveRecentSearches(recentSearches)
    }

    fun clearRecentSearches() {
        recentSearches = emptyList()
        storage.saveRecentSearches(emptyList())
    }

    // ---- Favorites ----

    fun isFavorite(trackId: String): Boolean = favorites.any { it.id == trackId }

    fun toggleFavorite(track: Track) {
        favorites = if (isFavorite(track.id)) {
            favorites.filterNot { it.id == track.id }
        } else {
            listOf(track) + favorites
        }
        storage.saveFavorites(favorites)
    }

    // ---- Playlists ----

    fun createPlaylist(name: String): String? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return "Enter a name for the playlist."
        val now = System.currentTimeMillis()
        val playlist = Playlist(
            id = UUID.randomUUID().toString(),
            name = trimmed.take(80),
            createdAt = now,
            updatedAt = now
        )
        playlists = playlists + playlist
        storage.savePlaylists(playlists)
        return null
    }

    fun deletePlaylist(playlistId: String) {
        playlists = playlists.filterNot { it.id == playlistId }
        storage.savePlaylists(playlists)
    }

    fun addToPlaylist(playlistId: String, track: Track) {
        playlists = playlists.map { playlist ->
            if (playlist.id != playlistId) return@map playlist
            if (playlist.tracks.any { it.id == track.id }) {
                playlist
            } else {
                playlist.copy(tracks = playlist.tracks + track, updatedAt = System.currentTimeMillis())
            }
        }
        storage.savePlaylists(playlists)
    }

    fun removeFromPlaylist(playlistId: String, trackId: String) {
        playlists = playlists.map { playlist ->
            if (playlist.id != playlistId) return@map playlist
            playlist.copy(
                tracks = playlist.tracks.filterNot { it.id == trackId },
                updatedAt = System.currentTimeMillis()
            )
        }
        storage.savePlaylists(playlists)
    }

    fun movePlaylistTrack(playlistId: String, index: Int, direction: Int) {
        playlists = playlists.map { playlist ->
            if (playlist.id != playlistId) return@map playlist
            val target = index + direction
            if (index !in playlist.tracks.indices || target !in playlist.tracks.indices) return@map playlist
            val mutable = playlist.tracks.toMutableList()
            val item = mutable.removeAt(index)
            mutable.add(target, item)
            playlist.copy(tracks = mutable.toList(), updatedAt = System.currentTimeMillis())
        }
        storage.savePlaylists(playlists)
    }

    // ---- Downloads ----

    fun enqueueDownload(track: Track, option: FormatOption? = null) {
        viewModelScope.launch {
            val hasFullOption = option != null && !option.isPreviewOnly
            if (!hasFullOption && DownloadSelection.selectFullDownloadOption(track) == null) {
                searchMessage = "Finding full song..."
            }
            val chosen = when {
                hasFullOption -> option
                else -> DownloadSelection.selectFullDownloadOption(track)
                    ?: CatalogSources.resolveFullDownloadOption(track)
            }
            if (chosen == null || chosen.isPreviewOnly) {
                searchMessage = CatalogSources.lastResolutionError
                    ?: "Full track unavailable"
                return@launch
            }
            downloadManager.enqueue(track, chosen)
            searchMessage = "Downloading the full track \"${track.title}\"."
        }
    }

    fun cancelDownload(id: String) = downloadManager.cancel(id)

    fun retryDownload(id: String) = downloadManager.retry(id)

    fun removeDownload(id: String) = downloadManager.remove(id)

    fun clearFinishedDownloads() = downloadManager.clearFinished()

    fun clearAllDownloads() = downloadManager.clearAll()

    // ---- Playback ----

    private fun resolveUri(track: Track): String? {
        offlineByMediaId[track.id]?.filePath?.let { path ->
            if (File(path).exists()) return Uri.fromFile(File(path)).toString()
        }
        val offline = downloadManager.findCompletedForTrack(track.id)
        if (offline?.filePath != null && File(offline.filePath).exists()) {
            return Uri.fromFile(File(offline.filePath)).toString()
        }
        return track.previewUrl?.takeIf { it.startsWith("https://") }
    }

    fun playTrack(track: Track, list: List<Track>) {
        searchMessage = null
        val baseList = if (settings.autoPlayNext) {
            list.ifEmpty { listOf(track) }
        } else {
            listOf(track)
        }
        val entries = mutableListOf<Pair<String, String>>()
        val titles = mutableMapOf<String, Pair<String, String>>()
        for (item in baseList) {
            val uri = resolveUri(item) ?: continue
            trackById[item.id] = item
            entries.add(item.id to uri)
            titles[item.id] = item.title to item.artist
        }
        val startIndex = entries.indexOfFirst { it.first == track.id }
        if (startIndex < 0) {
            queueTracks = baseList
            currentTrack = track
            currentIsOffline = false
            searchMessage = "No preview or downloaded file is available for \"${track.title}\"."
            return
        }
        queueTracks = baseList.filter { item -> entries.any { it.first == item.id } }
        addToRecentlyPlayed(track)
        playback.playTracks(entries, startIndex, titles)
    }

    fun playDownload(item: DownloadItem) {
        val path = item.filePath ?: return
        val file = File(path)
        if (!file.exists()) return
        val mediaId = "offline:${item.id}"
        offlineByMediaId[mediaId] = item
        val synthetic = item.toSyntheticTrack(mediaId)
        trackById[mediaId] = synthetic
        queueTracks = listOf(synthetic)
        playback.playTracks(
            listOf(mediaId to Uri.fromFile(file).toString()),
            0,
            mapOf(mediaId to (item.title to item.artist))
        )
    }

    fun removeFromQueue(mediaId: String) {
        playback.removeFromQueue(mediaId)
        queueTracks = queueTracks.filterNot { it.id == mediaId }
    }

    fun clearQueue() {
        playback.clearQueue()
        queueTracks = emptyList()
    }

    fun stopPlayback() {
        playback.stop()
        queueTracks = emptyList()
        currentTrack = null
        currentIsOffline = false
    }

    private fun addToRecentlyPlayed(track: Track) {
        recentlyPlayed = (listOf(track) + recentlyPlayed.filterNot { it.id == track.id }).take(40)
        storage.saveRecentlyPlayed(recentlyPlayed)
    }

    private fun DownloadItem.toSyntheticTrack(mediaId: String): Track = Track(
        id = mediaId,
        title = title,
        artist = artist,
        album = album,
        artworkUrl = artworkUrl,
        kind = if (option.kind == com.sikoro.videomusicdownloader.model.OptionKind.VIDEO) MediaKind.MUSIC_VIDEO else MediaKind.SONG,
        primarySource = source,
        sources = listOf(source),
        durationSec = durationSec
    )

    override fun onCleared() {
        playback.release()
        super.onCleared()
    }
}
