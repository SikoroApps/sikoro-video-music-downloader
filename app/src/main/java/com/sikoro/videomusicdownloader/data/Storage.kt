package com.sikoro.videomusicdownloader.data

import android.content.Context
import com.sikoro.videomusicdownloader.model.AppSettings
import com.sikoro.videomusicdownloader.model.DownloadItem
import com.sikoro.videomusicdownloader.model.DownloadStatus
import com.sikoro.videomusicdownloader.model.FormatOption
import com.sikoro.videomusicdownloader.model.MediaFormat
import com.sikoro.videomusicdownloader.model.MediaKind
import com.sikoro.videomusicdownloader.model.OptionKind
import com.sikoro.videomusicdownloader.model.Playlist
import com.sikoro.videomusicdownloader.model.ProviderId
import com.sikoro.videomusicdownloader.model.Track
import org.json.JSONArray
import org.json.JSONObject

/** Local persistence with SharedPreferences and JSON. No account or server is needed. */
class Storage(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("sikoro_store", Context.MODE_PRIVATE)

    private fun readString(key: String): String? = prefs.getString(key, null)

    private fun writeString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    // ---- Theme ----

    fun loadDarkTheme(): Boolean = prefs.getBoolean("dark_theme", true)

    fun saveDarkTheme(dark: Boolean) {
        prefs.edit().putBoolean("dark_theme", dark).apply()
    }

    // ---- Settings ----

    fun loadSettings(): AppSettings {
        val raw = readString("settings")
        if (raw.isNullOrBlank()) return AppSettings()
        return try {
            val json = JSONObject(raw)
            val sources = mutableMapOf<ProviderId, Boolean>()
            for (id in ProviderId.entries) sources[id] = json.optBoolean("source_${id.name}", true)
            AppSettings(
                strictMusicFilter = json.optBoolean("strict_music_filter", true),
                showUncertainQueue = json.optBoolean("show_uncertain_queue", false),
                preferredAudioQuality = json.optString("preferred_audio_quality", "128kbps_mp3"),
                preferredVideoQuality = json.optString("preferred_video_quality", "360p_mp4"),
                autoPlayNext = json.optBoolean("auto_play_next", true),
                enabledSources = sources
            )
        } catch (_: Exception) {
            AppSettings()
        }
    }

    fun saveSettings(settings: AppSettings) {
        val json = JSONObject()
        json.put("strict_music_filter", settings.strictMusicFilter)
        json.put("show_uncertain_queue", settings.showUncertainQueue)
        json.put("preferred_audio_quality", settings.preferredAudioQuality)
        json.put("preferred_video_quality", settings.preferredVideoQuality)
        json.put("auto_play_next", settings.autoPlayNext)
        for ((id, enabled) in settings.enabledSources) json.put("source_${id.name}", enabled)
        writeString("settings", json.toString())
    }

    // ---- Favorites / recent / playlists ----

    fun loadFavorites(): List<Track> = readTracks("favorites")

    fun saveFavorites(tracks: List<Track>) = writeTracks("favorites", tracks)

    fun loadRecentlyPlayed(): List<Track> = readTracks("recent_played")

    fun saveRecentlyPlayed(tracks: List<Track>) = writeTracks("recent_played", tracks.take(40))

    fun loadPlaylists(): List<Playlist> {
        val raw = readString("playlists") ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { index ->
                val obj = arr.getJSONObject(index)
                Playlist(
                    id = obj.optString("id"),
                    name = obj.optString("name"),
                    createdAt = obj.optLong("createdAt"),
                    updatedAt = obj.optLong("updatedAt"),
                    tracks = trackArrayFromJson(obj.optJSONArray("tracks"))
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun savePlaylists(playlists: List<Playlist>) {
        val arr = JSONArray()
        for (playlist in playlists) {
            arr.put(
                JSONObject().apply {
                    put("id", playlist.id)
                    put("name", playlist.name)
                    put("createdAt", playlist.createdAt)
                    put("updatedAt", playlist.updatedAt)
                    put("tracks", tracksToJsonArray(playlist.tracks))
                }
            )
        }
        writeString("playlists", arr.toString())
    }

    fun loadRecentSearches(): List<String> {
        val raw = readString("recent_searches") ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { arr.optString(it, "").takeIf { s -> s.isNotBlank() } }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveRecentSearches(searches: List<String>) {
        writeString("recent_searches", JSONArray(searches.take(12)).toString())
    }

    // ---- Downloads ----

    fun loadDownloads(): List<DownloadItem> {
        val raw = readString("downloads") ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { index ->
                try {
                    val obj = arr.getJSONObject(index)
                    val sourceName = obj.optString("source")
                    val source = ProviderId.entries.firstOrNull { it.name == sourceName } ?: ProviderId.ARCHIVE
                    val statusName = obj.optString("status")
                    val storedStatus = DownloadStatus.entries.firstOrNull { it.name == statusName } ?: DownloadStatus.PAUSED
                    val status = if (storedStatus == DownloadStatus.QUEUED || storedStatus == DownloadStatus.DOWNLOADING) {
                        DownloadStatus.PAUSED
                    } else storedStatus
                    DownloadItem(
                        id = obj.optString("id"),
                        trackId = obj.optString("trackId"),
                        title = obj.optString("title"),
                        artist = obj.optString("artist"),
                        album = obj.optString("album"),
                        artworkUrl = obj.optString("artworkUrl"),
                        source = source,
                        option = formatOptionFromJson(obj.getJSONObject("option")),
                        status = status,
                        progressPct = obj.optInt("progressPct", 0),
                        bytesDownloaded = obj.optLong("bytesDownloaded", 0),
                        totalBytes = if (obj.has("totalBytes") && !obj.isNull("totalBytes")) obj.optLong("totalBytes") else null,
                        speedBps = if (status == DownloadStatus.DOWNLOADING) 0 else obj.optLong("speedBps", 0),
                        startedAt = obj.optLong("startedAt", 0),
                        completedAt = if (obj.has("completedAt") && !obj.isNull("completedAt")) obj.optLong("completedAt") else null,
                        error = if (status == DownloadStatus.PAUSED) {
                            "Interrupted when app closed. Tap Retry to restart."
                        } else if (obj.has("error") && !obj.isNull("error")) obj.optString("error") else null,
                        filePath = if (obj.has("filePath") && !obj.isNull("filePath")) obj.optString("filePath") else null,
                        durationSec = obj.optInt("durationSec", 0)
                    )
                } catch (_: Exception) {
                    null
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveDownloads(items: List<DownloadItem>) {
        val arr = JSONArray()
        for (item in items.take(200)) {
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("trackId", item.trackId)
                    put("title", item.title)
                    put("artist", item.artist)
                    put("album", item.album)
                    put("artworkUrl", item.artworkUrl)
                    put("source", item.source.name)
                    put("option", formatOptionToJson(item.option))
                    put("status", item.status.name)
                    put("progressPct", item.progressPct)
                    put("bytesDownloaded", item.bytesDownloaded)
                    if (item.totalBytes != null) put("totalBytes", item.totalBytes) else put("totalBytes", JSONObject.NULL)
                    put("speedBps", item.speedBps)
                    put("startedAt", item.startedAt)
                    if (item.completedAt != null) put("completedAt", item.completedAt) else put("completedAt", JSONObject.NULL)
                    if (item.error != null) put("error", item.error) else put("error", JSONObject.NULL)
                    if (item.filePath != null) put("filePath", item.filePath) else put("filePath", JSONObject.NULL)
                    put("durationSec", item.durationSec)
                }
            )
        }
        writeString("downloads", arr.toString())
    }

    // ---- JSON helpers ----

    private fun readTracks(key: String): List<Track> {
        val raw = readString(key) ?: return emptyList()
        return try {
            trackArrayFromJson(JSONArray(raw))
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun writeTracks(key: String, tracks: List<Track>) {
        writeString(key, tracksToJsonArray(tracks).toString())
    }

    private fun tracksToJsonArray(tracks: List<Track>): JSONArray {
        val arr = JSONArray()
        for (track in tracks) arr.put(trackToJson(track))
        return arr
    }

    private fun trackArrayFromJson(arr: JSONArray?): List<Track> {
        if (arr == null) return emptyList()
        val result = mutableListOf<Track>()
        for (i in 0 until arr.length()) {
            try {
                result.add(trackFromJson(arr.getJSONObject(i)))
            } catch (_: Exception) {
                // Skip a malformed entry instead of losing the whole list.
            }
        }
        return result
    }

    private fun trackToJson(track: Track): JSONObject = JSONObject().apply {
        put("id", track.id)
        put("canonicalKey", track.canonicalKey)
        put("title", track.title)
        put("artist", track.artist)
        put("featuredArtists", JSONArray(track.featuredArtists))
        put("album", track.album)
        put("genre", track.genre)
        put("releaseDate", track.releaseDate)
        put("durationSec", track.durationSec)
        put("artworkUrl", track.artworkUrl)
        put("kind", track.kind.name)
        put("primarySource", track.primarySource.name)
        put("sources", JSONArray(track.sources.map { it.name }))
        put("sourceTrackIds", JSONObject().apply {
            for ((key, value) in track.sourceTrackIds) put(key.name, value)
        })
        put("sourceUrl", track.sourceUrl ?: JSONObject.NULL)
        put("archiveIdentifier", track.archiveIdentifier ?: JSONObject.NULL)
        put("previewUrl", track.previewUrl ?: JSONObject.NULL)
        put("previewType", track.previewType?.name ?: JSONObject.NULL)
        put("previewDurationSec", track.previewDurationSec ?: JSONObject.NULL)
        put("availability", track.availability.name)
        put("downloadOptions", JSONArray().apply { track.downloadOptions.forEach { put(formatOptionToJson(it)) } })
        put("classification", track.classification.name)
        put("classificationReasons", JSONArray(track.classificationReasons))
        put("description", track.description ?: JSONObject.NULL)
        put("collection", track.collection ?: JSONObject.NULL)
    }

    private fun trackFromJson(obj: JSONObject): Track {
        val kind = MediaKind.entries.firstOrNull { it.name == obj.optString("kind") } ?: MediaKind.SONG
        val primarySource = ProviderId.entries.firstOrNull { it.name == obj.optString("primarySource") } ?: ProviderId.ARCHIVE
        val sourcesArr = obj.optJSONArray("sources")
        val sources = if (sourcesArr != null) {
            (0 until sourcesArr.length()).mapNotNull { i ->
                ProviderId.entries.firstOrNull { it.name == sourcesArr.optString(i) }
            }
        } else listOf(primarySource)
        val sourceTrackIds = mutableMapOf<ProviderId, String>()
        obj.optJSONObject("sourceTrackIds")?.let { ids ->
            for (key in ids.keys()) {
                ProviderId.entries.firstOrNull { it.name == key }?.let { id ->
                    sourceTrackIds[id] = ids.optString(key)
                }
            }
        }
        val optionsArr = obj.optJSONArray("downloadOptions")
        val options = if (optionsArr != null) {
            (0 until optionsArr.length()).mapNotNull { i ->
                try {
                    formatOptionFromJson(optionsArr.getJSONObject(i))
                } catch (_: Exception) {
                    null
                }
            }
        } else emptyList()

        return Track(
            id = obj.optString("id"),
            canonicalKey = obj.optString("canonicalKey"),
            title = obj.optString("title"),
            artist = obj.optString("artist"),
            featuredArtists = stringList(obj.optJSONArray("featuredArtists")),
            album = obj.optString("album"),
            genre = obj.optString("genre"),
            releaseDate = obj.optString("releaseDate"),
            durationSec = obj.optInt("durationSec", 0),
            artworkUrl = obj.optString("artworkUrl"),
            kind = kind,
            primarySource = primarySource,
            sources = sources,
            sourceTrackIds = sourceTrackIds,
            sourceUrl = obj.optStringOrNull("sourceUrl"),
            archiveIdentifier = obj.optStringOrNull("archiveIdentifier"),
            previewUrl = obj.optStringOrNull("previewUrl"),
            previewType = OptionKind.entries.firstOrNull { it.name == obj.optStringOrNull("previewType") },
            previewDurationSec = if (obj.has("previewDurationSec") && !obj.isNull("previewDurationSec")) obj.optInt("previewDurationSec") else null,
            availability = com.sikoro.videomusicdownloader.model.DownloadAvailability.entries.firstOrNull { it.name == obj.optString("availability") }
                ?: com.sikoro.videomusicdownloader.model.DownloadAvailability.METADATA_ONLY,
            downloadOptions = options,
            classification = com.sikoro.videomusicdownloader.model.ClassificationStatus.entries.firstOrNull { it.name == obj.optString("classification") }
                ?: com.sikoro.videomusicdownloader.model.ClassificationStatus.UNCERTAIN,
            classificationReasons = stringList(obj.optJSONArray("classificationReasons")),
            description = obj.optStringOrNull("description"),
            collection = obj.optStringOrNull("collection")
        )
    }

    private fun stringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).map { arr.optString(it) }
    }

    private fun JSONObject.optStringOrNull(key: String): String? =
        if (has(key) && !isNull(key)) optString(key) else null

    private fun formatOptionToJson(option: FormatOption): JSONObject = JSONObject().apply {
        put("id", option.id)
        put("kind", option.kind.name)
        put("format", option.format.name)
        put("qualityLabel", option.qualityLabel)
        put("bitrateKbps", option.bitrateKbps ?: JSONObject.NULL)
        put("resolutionHeight", option.resolutionHeight ?: JSONObject.NULL)
        put("isPreviewOnly", option.isPreviewOnly)
        put("url", option.url)
        put("filename", option.filename)
        put("sizeBytes", option.sizeBytes ?: JSONObject.NULL)
        put("licenseNote", option.licenseNote)
    }

    private fun formatOptionFromJson(obj: JSONObject): FormatOption = FormatOption(
        id = obj.optString("id"),
        kind = OptionKind.entries.firstOrNull { it.name == obj.optString("kind") } ?: OptionKind.AUDIO,
        format = MediaFormat.entries.firstOrNull { it.name == obj.optString("format") } ?: MediaFormat.MP3,
        qualityLabel = obj.optString("qualityLabel"),
        bitrateKbps = if (obj.has("bitrateKbps") && !obj.isNull("bitrateKbps")) obj.optInt("bitrateKbps") else null,
        resolutionHeight = if (obj.has("resolutionHeight") && !obj.isNull("resolutionHeight")) obj.optInt("resolutionHeight") else null,
        isPreviewOnly = obj.optBoolean("isPreviewOnly", true),
        url = obj.optString("url"),
        filename = obj.optString("filename"),
        sizeBytes = if (obj.has("sizeBytes") && !obj.isNull("sizeBytes")) obj.optLong("sizeBytes") else null,
        licenseNote = obj.optString("licenseNote")
    )
}
