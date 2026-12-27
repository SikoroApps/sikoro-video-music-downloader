package com.sikoro.videomusicdownloader.data

import com.sikoro.videomusicdownloader.logic.ClassifiableItem
import com.sikoro.videomusicdownloader.logic.MusicFilter
import com.sikoro.videomusicdownloader.logic.DownloadResolver
import com.sikoro.videomusicdownloader.logic.DownloadSelection
import com.sikoro.videomusicdownloader.logic.SearchEngine
import com.sikoro.videomusicdownloader.logic.UrlEncoding
import com.sikoro.videomusicdownloader.logic.SearchQuery
import com.sikoro.videomusicdownloader.model.ClassificationStatus
import com.sikoro.videomusicdownloader.model.DownloadAvailability
import com.sikoro.videomusicdownloader.model.FormatOption
import com.sikoro.videomusicdownloader.model.MediaFormat
import com.sikoro.videomusicdownloader.model.MediaKind
import com.sikoro.videomusicdownloader.model.OptionKind
import com.sikoro.videomusicdownloader.model.ProviderId
import com.sikoro.videomusicdownloader.model.ProviderStatus
import com.sikoro.videomusicdownloader.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

data class ProviderResult(
    val status: ProviderStatus,
    val tracks: List<Track>,
    val uncertain: List<Track>,
    val excluded: List<Track>
)

class SourceHttpException(message: String, val statusCode: Int = -1) : IOException(message)

/**
 * Free music catalogue clients. No API key is needed for any source here.
 * Jamendo was dropped because it needs a client id; Gemini was never used by the web server.
 */
object CatalogSources {
    private const val USER_AGENT = "SikoroVideoMusicDownloader/1.0 (Android)"

    private suspend fun fetchJson(url: String, timeoutMs: Int = 9000): JSONObject = withContext(Dispatchers.IO) {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = timeoutMs
        connection.readTimeout = timeoutMs
        connection.requestMethod = "GET"
        connection.setRequestProperty("User-Agent", USER_AGENT)
        connection.setRequestProperty("Accept", "application/json")
        try {
            val code = connection.responseCode
            if (code == 429 || code == 503) {
                throw SourceHttpException("Provider rate limited ($code)", code)
            }
            if (code !in 200..299) {
                throw SourceHttpException("HTTP $code", code)
            }
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            JSONObject(body)
        } finally {
            connection.disconnect()
        }
    }

    private fun encode(value: String): String = UrlEncoding.encodeQuery(value)

    private fun encodeQuery(value: String): String = UrlEncoding.encodeQuery(value)

    private fun encodePath(value: String): String = UrlEncoding.encodePath(value)

    private fun baseStatus(id: ProviderId, coverageName: String = id.label): ProviderStatus =
        ProviderStatus(id = id, status = "searching")

    private fun finalizeClassified(track: Track, hasExplicitMusicCategory: Boolean): Track {
        val result = MusicFilter.classifyMusicItem(
            ClassifiableItem(
                title = track.title,
                artist = track.artist,
                album = track.album,
                genre = track.genre,
                description = track.description ?: "",
                collection = track.collection ?: "",
                source = track.primarySource,
                durationSec = track.durationSec,
                mediaKind = track.kind,
                hasExplicitMusicCategory = hasExplicitMusicCategory
            )
        )
        return track.copy(
            canonicalKey = SearchEngine.buildCanonicalKey(track),
            classification = result.status,
            classificationReasons = result.reasons
        )
    }

    private fun bucket(status: ProviderStatus, items: List<Track>, hasMore: Boolean): ProviderResult {
        val tracks = items.filter { it.classification == ClassificationStatus.CONFIRMED_MUSIC }
        val uncertain = items.filter { it.classification == ClassificationStatus.UNCERTAIN }
        val excluded = items.filter { it.classification == ClassificationStatus.EXCLUDED_NON_MUSIC }
        return ProviderResult(
            status = status.copy(
                status = "complete",
                collected = items.size,
                acceptedMusic = tracks.size,
                excludedCount = excluded.size,
                uncertainCount = uncertain.size,
                hasMore = hasMore
            ),
            tracks = tracks,
            uncertain = uncertain,
            excluded = excluded
        )
    }

    private fun errorResult(status: ProviderStatus, error: Throwable): ProviderResult {
        val code = (error as? SourceHttpException)?.statusCode
        val state = if (code == 429 || code == 503) "rate_limited" else "error"
        val message = (error as? SourceHttpException)?.message ?: "Provider unreachable."
        return ProviderResult(status.copy(status = state, message = message), emptyList(), emptyList(), emptyList())
    }

    suspend fun search(id: ProviderId, query: String, page: Int): ProviderResult = try {
        when (id) {
            ProviderId.DEEZER -> searchDeezer(query, page)
            ProviderId.ITUNES -> searchItunesSongs(query, page)
            ProviderId.ITUNES_VIDEO -> searchItunesVideos(query, page)
            ProviderId.AUDIUS -> searchAudius(query, page)
            ProviderId.YTMUSIC -> searchYouTubeMusic(query, page)
            ProviderId.YTVIDEO -> searchYouTubeVideo(query, page)
            ProviderId.ARCHIVE -> searchInternetArchive(query, page)
            ProviderId.OPENVERSE -> searchOpenverse(query, page)
            ProviderId.WIKIMEDIA -> searchWikimedia(query, page)
            ProviderId.MUSICBRAINZ -> searchMusicBrainz(query, page)
            ProviderId.FREE_TO_USE -> searchFreeToUse(query, page)
            ProviderId.CCMIXTER -> searchCcMixter(query, page)
            ProviderId.AUDIOMACK -> searchAudiomack(query, page)
            ProviderId.WEB -> searchWeb(query, page)
            ProviderId.SPOTIFY -> searchSpotify(query, page)
            ProviderId.AMAZON_MUSIC -> searchAmazonMusic(query, page)
        }
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        errorResult(baseStatus(id), e)
    }

    // ---- Deezer (free search API, 30 second previews) ----

    private suspend fun searchDeezer(query: String, page: Int): ProviderResult {
        val status = baseStatus(ProviderId.DEEZER)
        val limit = 50
        val index = (page - 1) * limit
        val url = "https://api.deezer.com/search?q=${encode(query)}&limit=$limit&index=$index"
        val json = fetchJson(url, 8500)
        if (json.has("error")) {
            val err = json.optJSONObject("error")
            val code = err?.optInt("code", 0) ?: 0
            return ProviderResult(
                status.copy(
                    status = if (code == 4) "rate_limited" else "error",
                    message = err?.optString("message") ?: "Deezer API error."
                ),
                emptyList(), emptyList(), emptyList()
            )
        }
        val data = json.optJSONArray("data") ?: JSONArray()
        val total = if (json.has("total")) json.optInt("total") else null
        val items = mutableListOf<Track>()
        for (i in 0 until data.length()) {
            val row = data.optJSONObject(i) ?: continue
            val title = row.optString("title").ifBlank { "Untitled" }
            val artist = row.optJSONObject("artist")?.optString("name").orEmpty().ifBlank { "Unknown Artist" }
            val albumObj = row.optJSONObject("album")
            val album = albumObj?.optString("title").orEmpty().ifBlank { "Single" }
            val preview = row.optString("preview").takeIf { it.startsWith("https://") }
            val options = if (preview != null) listOf(
                FormatOption(
                    id = "dz-prev-${row.optString("id")}",
                    kind = OptionKind.AUDIO,
                    format = MediaFormat.MP3,
                    qualityLabel = "MP3 Preview · 128kbps (30s)",
                    bitrateKbps = 128,
                    isPreviewOnly = true,
                    url = preview,
                    filename = "${SearchEngine.sanitizeFilename("$artist - $title (Preview)")}.mp3",
                    licenseNote = "Authorized 30-second MP3 preview from Deezer"
                )
            ) else emptyList()

            val track = Track(
                id = "deezer:${row.optString("id")}",
                title = title,
                artist = artist,
                featuredArtists = SearchEngine.extractFeaturedArtists(title, artist),
                album = album,
                durationSec = row.optInt("duration", 0),
                artworkUrl = albumObj?.optString("cover_big")
                    ?: albumObj?.optString("cover_medium")
                    ?: albumObj?.optString("cover").orEmpty(),
                kind = MediaKind.SONG,
                primarySource = ProviderId.DEEZER,
                sources = listOf(ProviderId.DEEZER),
                sourceTrackIds = mapOf(ProviderId.DEEZER to row.optString("id")),
                sourceUrl = row.optString("link").takeIf { it.isNotBlank() },
                previewUrl = preview,
                previewType = if (preview != null) OptionKind.AUDIO else null,
                previewDurationSec = if (preview != null) 30 else null,
                availability = if (preview != null) DownloadAvailability.AUTHORIZED_PREVIEW else DownloadAvailability.METADATA_ONLY,
                downloadOptions = options
            )
            items.add(finalizeClassified(track, true))
        }
        val hasMore = json.optString("next").isNotBlank() || (total != null && index + data.length() < total)
        return bucket(status, items, hasMore)
    }

    // ---- iTunes Search API (free, 30 second audio previews and video previews) ----

    private fun highResArtwork(url: String): String =
        url.replace("100x100bb", "600x600bb").replace("60x60bb", "600x600bb").replace("30x30bb", "600x600bb")

    private suspend fun searchItunesSongs(query: String, page: Int): ProviderResult {
        val status = baseStatus(ProviderId.ITUNES)
        val limit = 100
        val offset = (page - 1) * limit
        val url = "https://itunes.apple.com/search?term=${encode(query)}&entity=song&limit=$limit&offset=$offset"
        val json = fetchJson(url, 8500)
        val results = json.optJSONArray("results") ?: JSONArray()
        val items = mutableListOf<Track>()
        for (i in 0 until results.length()) {
            val row = results.optJSONObject(i) ?: continue
            if (row.optString("wrapperType") != "track") continue
            val kind = row.optString("kind")
            if (kind.isNotBlank() && kind != "song") continue
            val title = row.optString("trackName").ifBlank { "Untitled" }
            val artist = row.optString("artistName").ifBlank { "Unknown Artist" }
            val album = row.optString("collectionName").ifBlank { "Single" }
            val preview = row.optString("previewUrl").takeIf { it.startsWith("https://") }
            val trackId = row.optString("trackId")
            val options = if (preview != null) listOf(
                FormatOption(
                    id = "it-prev-$trackId",
                    kind = OptionKind.AUDIO,
                    format = MediaFormat.M4A,
                    qualityLabel = "M4A Preview · AAC (30s)",
                    bitrateKbps = 256,
                    isPreviewOnly = true,
                    url = preview,
                    filename = "${SearchEngine.sanitizeFilename("$artist - $title (Preview)")}.m4a",
                    licenseNote = "Authorized 30-second audio preview from iTunes"
                )
            ) else emptyList()
            val track = Track(
                id = "itunes:$trackId",
                title = title,
                artist = artist,
                featuredArtists = SearchEngine.extractFeaturedArtists(title, artist),
                album = album,
                genre = row.optString("primaryGenreName"),
                releaseDate = row.optString("releaseDate"),
                durationSec = (row.optLong("trackTimeMillis", 0) / 1000).toInt(),
                artworkUrl = highResArtwork(row.optString("artworkUrl100")),
                kind = MediaKind.SONG,
                primarySource = ProviderId.ITUNES,
                sources = listOf(ProviderId.ITUNES),
                sourceTrackIds = mapOf(ProviderId.ITUNES to trackId),
                sourceUrl = row.optString("trackViewUrl").takeIf { it.isNotBlank() },
                previewUrl = preview,
                previewType = if (preview != null) OptionKind.AUDIO else null,
                previewDurationSec = if (preview != null) 30 else null,
                availability = if (preview != null) DownloadAvailability.AUTHORIZED_PREVIEW else DownloadAvailability.METADATA_ONLY,
                downloadOptions = options
            )
            items.add(finalizeClassified(track, true))
        }
        val hasMore = results.length() >= limit && offset + limit < 1000
        return bucket(status, items, hasMore)
    }

    private suspend fun searchItunesVideos(query: String, page: Int): ProviderResult {
        val status = baseStatus(ProviderId.ITUNES_VIDEO)
        val limit = 30
        val offset = (page - 1) * limit
        val url = "https://itunes.apple.com/search?term=${encode(query)}&entity=musicVideo&limit=$limit&offset=$offset"
        val json = fetchJson(url, 8000)
        val results = json.optJSONArray("results") ?: JSONArray()
        val items = mutableListOf<Track>()
        for (i in 0 until results.length()) {
            val row = results.optJSONObject(i) ?: continue
            val title = row.optString("trackName").ifBlank { "Untitled Video" }
            val artist = row.optString("artistName").ifBlank { "Unknown Artist" }
            val preview = row.optString("previewUrl").takeIf { it.startsWith("https://") }
            val trackId = row.optString("trackId")
            val options = if (preview != null) listOf(
                FormatOption(
                    id = "itv-prev-$trackId",
                    kind = OptionKind.VIDEO,
                    format = MediaFormat.MP4,
                    qualityLabel = "MP4 Video Preview",
                    isPreviewOnly = true,
                    url = preview,
                    filename = "${SearchEngine.sanitizeFilename("$artist - $title (Video Preview)")}.mp4",
                    licenseNote = "Authorized video preview clip from iTunes"
                )
            ) else emptyList()
            val track = Track(
                id = "itunes_video:$trackId",
                title = title,
                artist = artist,
                featuredArtists = SearchEngine.extractFeaturedArtists(title, artist),
                album = row.optString("collectionName").ifBlank { "Music Video" },
                genre = row.optString("primaryGenreName"),
                releaseDate = row.optString("releaseDate"),
                durationSec = (row.optLong("trackTimeMillis", 0) / 1000).toInt(),
                artworkUrl = highResArtwork(row.optString("artworkUrl100")),
                kind = MediaKind.MUSIC_VIDEO,
                primarySource = ProviderId.ITUNES_VIDEO,
                sources = listOf(ProviderId.ITUNES_VIDEO),
                sourceTrackIds = mapOf(ProviderId.ITUNES_VIDEO to trackId),
                sourceUrl = row.optString("trackViewUrl").takeIf { it.isNotBlank() },
                previewUrl = preview,
                previewType = if (preview != null) OptionKind.VIDEO else null,
                previewDurationSec = if (preview != null) 30 else null,
                availability = if (preview != null) DownloadAvailability.AUTHORIZED_PREVIEW else DownloadAvailability.METADATA_ONLY,
                downloadOptions = options
            )
            items.add(finalizeClassified(track, true))
        }
        return bucket(status, items, results.length() >= limit)
    }

    // ---- Internet Archive (free, real full MP3 and MP4 downloads) ----

    private fun archiveDuration(raw: Any?): Int {
        return when (raw) {
            is Number -> raw.toDouble().toInt()
            is String -> {
                if (raw.contains(":")) {
                    val parts = raw.split(":").map { it.toIntOrNull() ?: 0 }
                    when (parts.size) {
                        3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
                        2 -> parts[0] * 60 + parts[1]
                        else -> 0
                    }
                } else raw.toDoubleOrNull()?.toInt() ?: 0
            }
            else -> 0
        }
    }

    private data class ArchiveMedia(
        val options: List<FormatOption>,
        val previewUrl: String? = null,
        val previewType: OptionKind? = null,
        val durationSec: Int = 0,
        val kindHint: MediaKind? = null
    )

    private fun isValidArchiveId(id: String): Boolean =
        Regex("^[A-Za-z0-9._-]{1,180}$").matches(id) && !id.contains("..")

    private suspend fun resolveArchiveMedia(identifier: String, title: String, artist: String): ArchiveMedia {
        if (!isValidArchiveId(identifier)) return ArchiveMedia(emptyList())
        return try {
            val meta = fetchJson("https://archive.org/metadata/${encodePath(identifier)}", 8000)
            val files = meta.optJSONArray("files") ?: JSONArray()
            val mp3Files = mutableListOf<JSONObject>()
            val mp4Files = mutableListOf<JSONObject>()
            for (i in 0 until files.length()) {
                val f = files.optJSONObject(i) ?: continue
                if (f.optString("source") == "private") continue
                val name = f.optString("name")
                if (name.endsWith(".mp3", true)) mp3Files.add(f)
                else if (name.endsWith(".mp4", true)) mp4Files.add(f)
            }
            val options = mutableListOf<FormatOption>()
            var bestAudio: String? = null
            var bestVideo: String? = null
            var durationSec = 0

            val sortedMp3 = mp3Files.sortedBy { kotlin.math.abs((it.optString("bitrate").toDoubleOrNull() ?: 0.0) - 128.0) }
            sortedMp3.firstOrNull()?.let { f ->
                val name = f.optString("name")
                val url = "https://archive.org/download/${encodePath(identifier)}/${encodePath(name)}"
                val bitrate = f.optString("bitrate").toDoubleOrNull()?.toInt() ?: 128
                if (durationSec == 0) durationSec = archiveDuration(f.opt("length"))
                bestAudio = url
                options.add(
                    FormatOption(
                        id = "ia-mp3-$identifier",
                        kind = OptionKind.AUDIO,
                        format = MediaFormat.MP3,
                        qualityLabel = "${bitrate}kbps MP3",
                        bitrateKbps = bitrate,
                        isPreviewOnly = false,
                        url = url,
                        filename = "${SearchEngine.sanitizeFilename("$artist - $title")}.mp3",
                        sizeBytes = f.optString("size").toLongOrNull(),
                        licenseNote = "Public or archived full audio file on Internet Archive"
                    )
                )
            }

            val sortedMp4 = mp4Files.sortedBy { kotlin.math.abs((it.optString("height").toIntOrNull() ?: 480) - 360) }
            for (f in sortedMp4.take(2)) {
                val name = f.optString("name")
                val url = "https://archive.org/download/${encodePath(identifier)}/${encodePath(name)}"
                val height = f.optString("height").toIntOrNull()
                if (durationSec == 0) durationSec = archiveDuration(f.opt("length"))
                if (bestVideo == null) bestVideo = url
                options.add(
                    FormatOption(
                        id = "ia-mp4-$identifier-${height ?: "std"}",
                        kind = OptionKind.VIDEO,
                        format = MediaFormat.MP4,
                        qualityLabel = if (height != null) "${height}p MP4" else "MP4 Video",
                        resolutionHeight = height,
                        isPreviewOnly = false,
                        url = url,
                        filename = "${SearchEngine.sanitizeFilename("$artist - $title${if (height != null) " (${height}p)" else ""}")}.mp4",
                        sizeBytes = f.optString("size").toLongOrNull(),
                        licenseNote = "Public or archived full video file on Internet Archive"
                    )
                )
            }

            if (bestVideo != null && bestAudio == null) {
                ArchiveMedia(options, bestVideo, OptionKind.VIDEO, durationSec, MediaKind.MUSIC_VIDEO)
            } else {
                ArchiveMedia(
                    options = options,
                    previewUrl = bestAudio ?: bestVideo,
                    previewType = if (bestAudio != null) OptionKind.AUDIO else if (bestVideo != null) OptionKind.VIDEO else null,
                    durationSec = durationSec,
                    kindHint = if (mp4Files.isNotEmpty() && mp3Files.isEmpty()) MediaKind.MUSIC_VIDEO else MediaKind.SONG
                )
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            ArchiveMedia(emptyList())
        }
    }

    private fun archiveString(doc: JSONObject, key: String): String {
        val value = doc.opt(key) ?: return ""
        return when (value) {
            is JSONArray -> (0 until value.length()).joinToString(", ") { value.optString(it) }
            else -> value.toString()
        }
    }

    private suspend fun searchInternetArchive(query: String, page: Int): ProviderResult {
        val status = baseStatus(ProviderId.ARCHIVE)
        val rowsPerPage = 12
        val lucene = SearchQuery.archiveLuceneQuery(query)
        val url = buildString {
            append("https://archive.org/advancedsearch.php?q=")
            append(encode(lucene))
            append("&output=json&rows=$rowsPerPage&page=$page&sort=")
            append(encode("downloads desc"))
            for (field in listOf("identifier", "title", "creator", "mediatype", "date", "subject", "collection", "description")) {
                append("&fl[]=").append(encode(field))
            }
        }
        val json = fetchJson(url, 9000)
        val response = json.optJSONObject("response") ?: JSONObject()
        val docs = response.optJSONArray("docs") ?: JSONArray()
        val found = response.optInt("numFound", 0)

        data class PreItem(
            val identifier: String,
            val title: String,
            val artist: String,
            val collection: String,
            val subject: String,
            val description: String,
            val date: String,
            val kind: MediaKind,
            val preClassification: ClassificationStatus
        )

        val preItems = mutableListOf<PreItem>()
        for (i in 0 until docs.length()) {
            val doc = docs.optJSONObject(i) ?: continue
            val identifier = doc.optString("identifier")
            if (identifier.isBlank()) continue
            val title = archiveString(doc, "title").ifBlank { identifier }
            val artist = archiveString(doc, "creator").ifBlank { "Internet Archive Contributor" }
            val collection = archiveString(doc, "collection")
            val subject = archiveString(doc, "subject")
            val description = archiveString(doc, "description")
            val kind = if (doc.optString("mediatype") == "movies") MediaKind.MUSIC_VIDEO else MediaKind.SONG
            val pre = MusicFilter.classifyMusicItem(
                ClassifiableItem(
                    title = title,
                    artist = artist,
                    genre = subject,
                    collection = collection,
                    description = description,
                    source = ProviderId.ARCHIVE,
                    mediaKind = kind
                )
            )
            preItems.add(PreItem(identifier, title, artist, collection, subject, description, doc.optString("date"), kind, pre.status))
        }

        val resolved = mutableMapOf<String, ArchiveMedia>()
        coroutineScope {
            preItems.filter { it.preClassification != ClassificationStatus.EXCLUDED_NON_MUSIC }
                .take(8)
                .map { item ->
                    async {
                        val media = resolveArchiveMedia(item.identifier, item.title, item.artist)
                        synchronized(resolved) { resolved[item.identifier] = media }
                    }
                }.awaitAll()
        }

        val items = preItems.map { pre ->
            val media = resolved[pre.identifier]
            val options = media?.options ?: emptyList()
            val hasFullAudio = options.any { it.kind == OptionKind.AUDIO && !it.isPreviewOnly }
            val hasFullVideo = options.any { it.kind == OptionKind.VIDEO && !it.isPreviewOnly }
            val kind = media?.kindHint ?: pre.kind
            val track = Track(
                id = "archive:${pre.identifier}",
                title = pre.title,
                artist = pre.artist,
                featuredArtists = SearchEngine.extractFeaturedArtists(pre.title, pre.artist),
                album = pre.collection.split(",").firstOrNull()?.trim().orEmpty().ifBlank { "Internet Archive" },
                genre = pre.subject.split(",").firstOrNull()?.trim().orEmpty(),
                releaseDate = pre.date,
                durationSec = media?.durationSec ?: 0,
                artworkUrl = "https://archive.org/services/img/${encodePath(pre.identifier)}",
                kind = kind,
                primarySource = ProviderId.ARCHIVE,
                sources = listOf(ProviderId.ARCHIVE),
                sourceTrackIds = mapOf(ProviderId.ARCHIVE to pre.identifier),
                archiveIdentifier = pre.identifier,
                sourceUrl = "https://archive.org/details/${encodePath(pre.identifier)}",
                previewUrl = media?.previewUrl,
                previewType = media?.previewType,
                availability = when {
                    hasFullAudio -> DownloadAvailability.FREE_FULL_AUDIO
                    hasFullVideo -> DownloadAvailability.FREE_FULL_VIDEO
                    else -> DownloadAvailability.METADATA_ONLY
                },
                downloadOptions = options,
                description = pre.description.take(400),
                collection = pre.collection
            )
            finalizeClassified(track, false)
        }
        val hasMore = page * rowsPerPage < found && page < 10
        return bucket(status, items, hasMore)
    }

    // ---- MusicBrainz (free metadata index, no audio files) ----

    private suspend fun searchMusicBrainz(query: String, page: Int): ProviderResult {
        val status = baseStatus(ProviderId.MUSICBRAINZ)
        val limit = 50
        val offset = (page - 1) * limit
        val url = "https://musicbrainz.org/ws/2/recording/?query=${encode(query)}&fmt=json&limit=$limit&offset=$offset"
        val json = try {
            fetchJson(url, 8000)
        } catch (e: SourceHttpException) {
            if (e.statusCode == 503) {
                delay(750)
                fetchJson(url, 8000)
            } else throw e
        }
        val recordings = json.optJSONArray("recordings") ?: JSONArray()
        val total = json.optInt("count", 0)
        val items = mutableListOf<Track>()
        for (i in 0 until recordings.length()) {
            val rec = recordings.optJSONObject(i) ?: continue
            val title = rec.optString("title").ifBlank { "Untitled" }
            val credits = rec.optJSONArray("artist-credit")
            val artist = buildString {
                if (credits != null) {
                    for (c in 0 until credits.length()) {
                        val credit = credits.optJSONObject(c) ?: continue
                        append(credit.optString("name").ifBlank { credit.optJSONObject("artist")?.optString("name").orEmpty() })
                        append(credit.optString("joinphrase"))
                    }
                }
            }.trim().ifBlank { "Unknown Artist" }
            val firstRelease = rec.optJSONArray("releases")?.optJSONObject(0)
            val tags = rec.optJSONArray("tags")
            var topTag = ""
            var topCount = -1
            if (tags != null) {
                for (t in 0 until tags.length()) {
                    val tag = tags.optJSONObject(t) ?: continue
                    val count = tag.optInt("count", 0)
                    if (count > topCount) {
                        topCount = count
                        topTag = tag.optString("name")
                    }
                }
            }
            val id = rec.optString("id")
            val track = Track(
                id = "musicbrainz:$id",
                title = title,
                artist = artist,
                featuredArtists = SearchEngine.extractFeaturedArtists(title, artist),
                album = firstRelease?.optString("title").orEmpty().ifBlank { "Unknown Album" },
                genre = topTag,
                releaseDate = rec.optString("first-release-date").ifBlank { firstRelease?.optString("date").orEmpty() },
                durationSec = (rec.optLong("length", 0) / 1000).toInt(),
                kind = MediaKind.SONG,
                primarySource = ProviderId.MUSICBRAINZ,
                sources = listOf(ProviderId.MUSICBRAINZ),
                sourceTrackIds = mapOf(ProviderId.MUSICBRAINZ to id),
                sourceUrl = "https://musicbrainz.org/recording/${encode(id)}",
                availability = DownloadAvailability.METADATA_ONLY,
                downloadOptions = emptyList()
            )
            items.add(finalizeClassified(track, true))
        }
        val hasMore = total > 0 && offset + recordings.length() < total
        return bucket(status, items, hasMore)
    }

    // ---- Fresh URL resolution at download time ----

    suspend fun resolveArchiveDownloadUrl(identifier: String, kind: OptionKind): String? {
        if (!isValidArchiveId(identifier)) return null
        return try {
            val meta = fetchJson("https://archive.org/metadata/${encodePath(identifier)}", 8000)
            val files = meta.optJSONArray("files") ?: JSONArray()
            val candidates = mutableListOf<JSONObject>()
            for (i in 0 until files.length()) {
                val f = files.optJSONObject(i) ?: continue
                if (f.optString("source") == "private") continue
                val name = f.optString("name")
                val matches = if (kind == OptionKind.AUDIO) {
                    name.endsWith(".mp3", true)
                } else {
                    name.endsWith(".mp4", true)
                }
                if (matches) candidates.add(f)
            }
            val chosen = if (kind == OptionKind.AUDIO) {
                candidates.minByOrNull { kotlin.math.abs((it.optString("bitrate").toDoubleOrNull() ?: 0.0) - 128.0) }
            } else {
                candidates.minByOrNull { kotlin.math.abs((it.optString("height").toIntOrNull() ?: 480) - 360) }
            }
            chosen?.let { f ->
                "https://archive.org/download/${encodePath(identifier)}/${encodePath(f.optString("name"))}"
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun resolveDeezerPreviewUrl(trackId: String): String? = try {
        val json = fetchJson("https://api.deezer.com/track/${encodePath(trackId)}", 8000)
        json.optString("preview").takeIf { it.startsWith("https://") }
    } catch (_: Exception) {
        null
    }

    suspend fun resolveItunesPreviewUrl(trackId: String): String? = try {
        val json = fetchJson("https://itunes.apple.com/lookup?id=${encodeQuery(trackId)}", 8000)
        val results = json.optJSONArray("results") ?: JSONArray()
        val row = results.optJSONObject(0)
        row?.optString("previewUrl")?.takeIf { it.startsWith("https://") }
    } catch (_: Exception) {
        null
    }

    // ---- Audiomack (free full audio via signed stream URLs) ----

    private fun strictEncode(value: String): String {
        return java.net.URLEncoder.encode(value, "UTF-8")
            .replace("+", "%20")
            .replace("%7E", "~")
            .replace("!", "%21")
            .replace("'", "%27")
            .replace("(", "%28")
            .replace(")", "%29")
            .replace("*", "%2A")
    }

    private fun signAudiomackUrl(method: String, url: String, params: Map<String, String>): String {
        val all = java.util.LinkedHashMap(params)
        all["oauth_consumer_key"] = "audiomack-web"
        all["oauth_nonce"] = java.util.UUID.randomUUID().toString().replace("-", "")
        all["oauth_signature_method"] = "HMAC-SHA1"
        all["oauth_timestamp"] = (System.currentTimeMillis() / 1000).toString()
        all["oauth_version"] = "1.0"
        val paramString = all.toSortedMap().entries.joinToString("&") { (k, v) ->
            "${strictEncode(k)}=${strictEncode(v)}"
        }
        val base = "${method.uppercase()}&${strictEncode(url)}&${strictEncode(paramString)}"
        val key = "${strictEncode("bd8a07e9f23fbe9d808646b730f89b8e")}&"
        val mac = javax.crypto.Mac.getInstance("HmacSHA1")
        mac.init(javax.crypto.spec.SecretKeySpec(key.toByteArray(Charsets.UTF_8), "HmacSHA1"))
        val sig = android.util.Base64.encodeToString(
            mac.doFinal(base.toByteArray(Charsets.UTF_8)),
            android.util.Base64.NO_WRAP
        )
        return "$url?$paramString&oauth_signature=${strictEncode(sig)}"
    }

    private suspend fun resolveAudiomackStreamUrl(trackId: String): String? = try {
        val url = "https://api.audiomack.com/v1/music/play/$trackId"
        val signed = signAudiomackUrl(
            "GET", url, mapOf(
                "environment" to "desktop-web",
                "hq" to "true",
                "section" to "/search"
            )
        )
        val json = fetchJson(signed, 10000)
        json.optString("signedUrl").takeIf { it.startsWith("https://") }
            ?: json.optString("signed_url").takeIf { it.startsWith("https://") }
            ?: json.optString("url").takeIf { it.startsWith("https://") }
    } catch (_: Exception) {
        null
    }

    private suspend fun searchAudiomack(query: String, page: Int): ProviderResult {
        val status = baseStatus(ProviderId.AUDIOMACK)
        val url = "https://api.audiomack.com/v1/search"
        val signed = signAudiomackUrl(
            "GET", url, mapOf(
                "q" to query,
                "show" to "music",
                "limit" to "20",
                "page" to page.toString(),
                "sort" to "popular",
                "section" to "/search"
            )
        )
        val json = fetchJson(signed, 9000)
        val results = json.optJSONArray("results") ?: JSONArray()
        val items = mutableListOf<Track>()
        for (i in 0 until results.length()) {
            val row = results.optJSONObject(i) ?: continue
            if (row.optString("type") != "song") continue
            val title = row.optString("title").ifBlank { "Untitled" }
            val artist = row.optString("artist").ifBlank {
                row.optJSONObject("uploader")?.optString("name").orEmpty()
            }.ifBlank { "Unknown Artist" }
            val id = row.optString("id").ifBlank { row.optInt("id", 0).toString() }
            val duration = row.optString("duration").toIntOrNull() ?: row.optInt("duration", 0)
            val artwork = row.optString("image").ifBlank { row.optString("image_base") }
            val track = Track(
                id = "audiomack:$id",
                title = title,
                artist = artist,
                featuredArtists = SearchEngine.extractFeaturedArtists(title, artist),
                album = row.optString("album").ifBlank { "Audiomack" },
                genre = row.optString("genre"),
                releaseDate = row.optString("released"),
                durationSec = duration,
                artworkUrl = artwork,
                kind = MediaKind.SONG,
                primarySource = ProviderId.AUDIOMACK,
                sources = listOf(ProviderId.AUDIOMACK),
                sourceTrackIds = mapOf(ProviderId.AUDIOMACK to id),
                sourceUrl = "https://audiomack.com/${row.optJSONObject("uploader")?.optString("url_slug").orEmpty()}/song/${row.optString("url_slug")}".takeIf { row.optString("url_slug").isNotBlank() },
                previewUrl = null,
                availability = DownloadAvailability.FREE_FULL_AUDIO,
                downloadOptions = emptyList()
            )
            items.add(finalizeClassified(track, true))
        }
        val hasMore = results.length() >= 20
        return bucket(status, items, hasMore)
    }

    // ---- Spotify (public anonymous web search, metadata only, no audio) ----

    private suspend fun searchSpotify(query: String, page: Int): ProviderResult = withContext(Dispatchers.IO) {
        val status = baseStatus(ProviderId.SPOTIFY)
        try {
            val embedConnection = URL("https://open.spotify.com/embed/track/4uLU6hMCjMI75M1A2tKUQC").openConnection() as HttpURLConnection
            embedConnection.connectTimeout = 9000
            embedConnection.readTimeout = 9000
            embedConnection.requestMethod = "GET"
            embedConnection.setRequestProperty("User-Agent", "Mozilla/5.0")
            embedConnection.setRequestProperty("Accept", "text/html")
            val html = embedConnection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            embedConnection.disconnect()

            val nextDataMatch = Regex("""<script id="__NEXT_DATA__" type="application/json">(.*?)</script>""", RegexOption.DOT_MATCHES_ALL).find(html)
                ?: throw IllegalStateException("Spotify embed page did not contain session data.")
            val nextData = JSONObject(nextDataMatch.groupValues[1])
            val props = nextData.optJSONObject("props")
            val pageProps = props?.optJSONObject("pageProps")
            val state = pageProps?.optJSONObject("state")
            val settings = state?.optJSONObject("settings")
            val session = settings?.optJSONObject("session")
            val token = session?.optString("accessToken").orEmpty()
            if (token.isBlank()) throw IllegalStateException("Spotify embed page did not contain a session token.")

            val body = JSONObject()
            body.put("operationName", "searchDesktop")
            val variables = JSONObject()
            variables.put("searchTerm", query)
            variables.put("offset", (page - 1) * 10)
            variables.put("limit", 10)
            variables.put("numberOfTopResults", 5)
            variables.put("includeAudiobooks", true)
            variables.put("includePreReleases", true)
            variables.put("includeAlbumPreReleases", false)
            variables.put("includeAuthors", false)
            variables.put("includeEpisodeContentRatingsV2", false)
            body.put("variables", variables)
            val extensions = JSONObject()
            val persisted = JSONObject()
            persisted.put("version", 1)
            persisted.put("sha256Hash", "eff59fa0a3d026b88b56fddbcf4bdfa16a186b8175a5c1a358c072e053c2e5b0")
            extensions.put("persistedQuery", persisted)
            body.put("extensions", extensions)

            val connection = URL("https://api-partner.spotify.com/pathfinder/v1/query").openConnection() as HttpURLConnection
            connection.connectTimeout = 10000
            connection.readTimeout = 10000
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("User-Agent", "Mozilla/5.0")
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Authorization", "Bearer $token")
            connection.setRequestProperty("app-platform", "WebPlayer")
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            if (code == 429 || code == 503) {
                throw SourceHttpException("Provider rate limited ($code)", code)
            }
            if (code !in 200..299) {
                throw SourceHttpException("HTTP $code", code)
            }
            val text = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            connection.disconnect()

            val json = JSONObject(text)
            val items = json.optJSONObject("data")
                ?.optJSONObject("searchV2")
                ?.optJSONObject("tracksV2")
                ?.optJSONArray("items") ?: JSONArray()

            val tracks = mutableListOf<Track>()
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i)
                    ?.optJSONObject("item")
                    ?.optJSONObject("data") ?: continue
                val title = item.optString("name").ifBlank { "Untitled" }
                val artistsArray = item.optJSONObject("artists")?.optJSONArray("items")
                val artistNames = mutableListOf<String>()
                if (artistsArray != null) {
                    for (j in 0 until artistsArray.length()) {
                        val name = artistsArray.optJSONObject(j)
                            ?.optJSONObject("profile")
                            ?.optString("name")
                            .orEmpty()
                        if (name.isNotBlank()) artistNames.add(name)
                    }
                }
                val artist = artistNames.joinToString(", ").ifBlank { "Unknown Artist" }
                val albumObj = item.optJSONObject("albumOfTrack")
                val album = albumObj?.optString("name").orEmpty().ifBlank { "Single" }
                val durationSec = ((item.optJSONObject("duration")?.optInt("totalMilliseconds", 0) ?: 0) + 999) / 1000
                val artwork = run {
                    val sources = albumObj?.optJSONObject("coverArt")?.optJSONArray("sources")
                    if (sources == null || sources.length() == 0) ""
                    else {
                        var best = sources.optJSONObject(0)
                        for (j in 1 until sources.length()) {
                            val candidate = sources.optJSONObject(j)
                            if ((candidate?.optInt("height", 0) ?: 0) > (best?.optInt("height", 0) ?: 0)) {
                                best = candidate
                            }
                        }
                        best?.optString("url").orEmpty()
                    }
                }
                val id = item.optString("id")
                val track = Track(
                    id = "spotify:$id",
                    title = title,
                    artist = artist,
                    featuredArtists = SearchEngine.extractFeaturedArtists(title, artist),
                    album = album,
                    durationSec = durationSec,
                    artworkUrl = artwork,
                    kind = MediaKind.SONG,
                    primarySource = ProviderId.SPOTIFY,
                    sources = listOf(ProviderId.SPOTIFY),
                    sourceTrackIds = mapOf(ProviderId.SPOTIFY to id),
                    sourceUrl = if (id.isNotBlank()) "https://open.spotify.com/track/$id" else null,
                    previewUrl = null,
                    previewType = null,
                    previewDurationSec = null,
                    availability = DownloadAvailability.METADATA_ONLY,
                    downloadOptions = emptyList()
                )
                tracks.add(finalizeClassified(track, true))
            }

            val hasMore = items.length() >= 10
            bucket(status, tracks, hasMore)
        } catch (e: Exception) {
            errorResult(status, e)
        }
    }

    // ---- Amazon Music (no public keyless search API) ----

    private suspend fun searchAmazonMusic(query: String, page: Int): ProviderResult {
        val status = baseStatus(ProviderId.AMAZON_MUSIC)
        return ProviderResult(
            status.copy(
                status = "error",
                message = "Amazon Music has no public keyless search API (closed beta). No results can be fetched without registered credentials."
            ),
            emptyList(),
            emptyList(),
            emptyList()
        )
    }

    // ---- HTTP helpers ----

    private suspend fun fetchJsonPost(url: String, body: JSONObject, timeoutMs: Int = 9000): JSONObject = withContext(Dispatchers.IO) {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = timeoutMs
        connection.readTimeout = timeoutMs
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.setRequestProperty("User-Agent", USER_AGENT)
        connection.setRequestProperty("Content-Type", "application/json")
        connection.setRequestProperty("Accept", "application/json")
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            if (code == 429 || code == 503) {
                throw SourceHttpException("Provider rate limited ($code)", code)
            }
            if (code !in 200..299) {
                throw SourceHttpException("HTTP $code", code)
            }
            val text = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            JSONObject(text)
        } finally {
            connection.disconnect()
        }
    }

    private suspend fun searchWeb(query: String, page: Int): ProviderResult {
        val status = baseStatus(ProviderId.WEB)
        val items = mutableListOf<Track>()
        val seenMedia = mutableSetOf<String>()
        val pageUrls = mutableListOf<String>()

        val searches = listOf(
            "$query mp3 download full track",
            "$query site:archive.org",
            "$query site:jamendo.com",
            "$query site:freemusicarchive.org",
            "$query site:ccmixter.org"
        )
        for (q in searches) {
            pageUrls += bingResultUrls(q).take(6)
        }
        pageUrls += bingResultUrls(query).take(6)

        for (pageUrl in pageUrls.distinct().take(20)) {
            val html = fetchTextOrNull(pageUrl, 8000) ?: continue
            val mediaUrls = Regex("""https?://[^"'<>\s]+\.(?:mp3|m4a|ogg|opus|wav|flac)(?:\?[^"'<>\s]*)?""", RegexOption.IGNORE_CASE)
                .findAll(html).map { it.value }.distinct().toList()
            for (media in mediaUrls.take(4)) {
                if (!seenMedia.add(media)) continue
                if (!headIsAudio(media, 8000)) continue
                val host = try { java.net.URL(media).host } catch (_: Exception) { "web" }
                val track = Track(
                    id = "web:${media.hashCode()}",
                    title = query,
                    artist = "Web result",
                    album = host,
                    durationSec = 0,
                    artworkUrl = "",
                    kind = MediaKind.SONG,
                    primarySource = ProviderId.WEB,
                    sources = listOf(ProviderId.WEB),
                    sourceTrackIds = mapOf(ProviderId.WEB to media),
                    sourceUrl = media,
                    previewUrl = media,
                    previewType = OptionKind.AUDIO,
                    availability = DownloadAvailability.FREE_FULL_AUDIO,
                    downloadOptions = listOf(
                        FormatOption(
                            id = "web-audio-${media.hashCode()}",
                            kind = OptionKind.AUDIO,
                            format = MediaFormat.MP3,
                            qualityLabel = "Web · full audio",
                            isPreviewOnly = false,
                            url = media,
                            filename = "${SearchEngine.sanitizeFilename(query)}.mp3",
                            licenseNote = "Found on the open web: $host"
                        )
                    )
                )
                items.add(finalizeClassified(track, false))
                if (items.size >= 12) break
            }
            if (items.size >= 12) break
        }

        return bucket(status, items, false)
    }

    private suspend fun bingResultUrls(query: String): List<String> = withContext(Dispatchers.IO) {
        val result = mutableListOf<String>()
        try {
            val url = "https://www.bing.com/search?q=" + URLEncoder.encode(query, "UTF-8")
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 10000
            conn.readTimeout = 10000
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
            val html = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            conn.disconnect()
            val b64Regex = Regex("""u=a1([A-Za-z0-9_-]+)""")
            for (m in b64Regex.findAll(html)) {
                val encoded = m.groupValues[1]
                try {
                    val padded = encoded + "=".repeat((4 - encoded.length % 4) % 4)
                    val decoded = String(android.util.Base64.decode(padded, android.util.Base64.URL_SAFE), Charsets.UTF_8)
                    if (decoded.startsWith("http")) result += decoded
                } catch (_: Exception) {
                }
            }
        } catch (_: Exception) {
        }
        result.distinct()
    }

    private suspend fun fetchTextOrNull(url: String, timeoutMs: Int): String? = withContext(Dispatchers.IO) {
        try {
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.setRequestProperty("User-Agent", USER_AGENT)
            if (conn.responseCode !in 200..299) { conn.disconnect(); return@withContext null }
            val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            conn.disconnect()
            text
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun headIsAudio(url: String, timeoutMs: Int): Boolean = withContext(Dispatchers.IO) {
        try {
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.requestMethod = "HEAD"
            conn.setRequestProperty("User-Agent", USER_AGENT)
            val code = conn.responseCode
            val type = conn.contentType.orEmpty()
            val len = conn.contentLengthLong
            conn.disconnect()
            code in 200..299 && (type.startsWith("audio/") || type.contains("octet-stream")) && len > 200_000
        } catch (_: Exception) {
            false
        }
    }

    // ---- Download-time full track resolution ----

    @Volatile
    var lastResolutionError: String? = null

    suspend fun resolveFullDownloadOption(track: Track): FormatOption? {
        val (option, error) = resolveFullDownloadOptionWithReason(track)
        lastResolutionError = error
        return option
    }

    suspend fun resolveFullDownloadOptionWithReason(track: Track): Pair<FormatOption?, String?> {
        DownloadSelection.selectFullDownloadOption(track)?.let { return it to null }

        // Direct YouTube track resolution when the track itself came from YouTube search.
        val directVid = when {
            track.id.startsWith("ytmusic:") -> track.id.removePrefix("ytmusic:")
            track.id.startsWith("ytvideo:") -> track.id.removePrefix("ytvideo:")
            track.id.startsWith("yt:") -> track.id.removePrefix("yt:")
            track.id.startsWith("youtube:") -> track.id.removePrefix("youtube:")
            else -> null
        }
        if (!directVid.isNullOrBlank()) {
            try {
                val url = tryExtractYouTubeAudio(directVid).first
                if (!url.isNullOrBlank()) {
                    val option = FormatOption(
                        id = "yt-direct-$directVid",
                        kind = OptionKind.AUDIO,
                        format = MediaFormat.M4A,
                        qualityLabel = "YouTube · full audio",
                        isPreviewOnly = false,
                        url = url,
                        filename = "${SearchEngine.sanitizeFilename("${track.artist} - ${track.title}")}.m4a",
                        licenseNote = "Full track resolved from YouTube"
                    )
                    return option to null
                }
            } catch (_: Exception) {
            }
        }

        val queries = DownloadResolver.queryForms(track)
        val errors = mutableListOf<String>()

        // Try normal full-file providers first.
        for (query in queries) {
            for (provider in DownloadResolver.FULL_FILE_PROVIDERS) {
                if (provider == ProviderId.YTMUSIC || provider == ProviderId.YTVIDEO || provider == ProviderId.AUDIOMACK) continue
                val result = try {
                    search(provider, query, 1)
                } catch (e: Exception) {
                    errors += "${provider.shortLabel}: ${e.message ?: "unreachable"}"
                    null
                } ?: continue
                val option = DownloadResolver.resolveFromCandidates(track, result.tracks)
                if (option != null) return option to null
            }
        }

        // Audiomack fallback: signed full-track stream URL resolved at download time.
        for (query in queries) {
            val result = try {
                search(ProviderId.AUDIOMACK, query, 1)
            } catch (e: Exception) {
                errors += "Audiomack: ${e.message ?: "unreachable"}"
                null
            } ?: continue
            val candidate = DownloadResolver.bestCandidate(track, result.tracks)
            if (candidate != null) {
                val amId = candidate.sourceTrackIds[ProviderId.AUDIOMACK]
                    ?: candidate.id.removePrefix("audiomack:")
                val streamUrl = resolveAudiomackStreamUrl(amId)
                if (!streamUrl.isNullOrBlank()) {
                    val option = FormatOption(
                        id = "am-resolved-$amId",
                        kind = OptionKind.AUDIO,
                        format = MediaFormat.M4A,
                        qualityLabel = "Audiomack · full audio",
                        isPreviewOnly = false,
                        url = streamUrl,
                        filename = "${SearchEngine.sanitizeFilename("${track.artist} - ${track.title}")}.m4a",
                        licenseNote = "Full track resolved from Audiomack"
                    )
                    return option to null
                }
            }
        }

        // xcasper YouTube providers (full audio/video) tried directly.
        for (query in queries) {
            for (provider in listOf(ProviderId.YTMUSIC, ProviderId.YTVIDEO)) {
                val result = try {
                    search(provider, query, 1)
                } catch (e: Exception) {
                    errors += "${provider.shortLabel}: ${e.message ?: "unreachable"}"
                    null
                } ?: continue
                val option = DownloadResolver.resolveFromCandidates(track, result.tracks)
                if (option != null) return option to null
            }
        }

        // YouTube fallback.
        val (ytOption, ytError) = resolveYouTubeFullDownload(track, queries)
        if (ytOption != null) return ytOption to null
        if (ytError != null) errors += ytError
        if (errors.isEmpty()) errors += "No matching full track found."
        return null to errors.lastOrNull()
    }

    private suspend fun resolveYouTubeFullDownload(track: Track, queries: List<String>): Pair<FormatOption?, String?> {
        var lastError: String? = null
        for (query in queries) {
            try {
                val collected = searchYouTubeInnerTube(query)
                val backupCandidates = searchYouTubeBackup(query)
                val unique = (collected + backupCandidates).distinctBy { it.first }

                val scored = unique.map { (vid, title, duration) ->
                    val candidateTrack = Track(
                        id = "yt:$vid",
                        title = title.ifBlank { track.title },
                        artist = track.artist,
                        primarySource = ProviderId.YTMUSIC,
                        kind = track.kind,
                        durationSec = duration ?: 0
                    )
                    val score = DownloadResolver.matchScore(track, candidateTrack)
                    val durationOk = if (track.durationSec > 0 && (duration ?: 0) > 0) {
                        DownloadResolver.isDurationCompatible(track.durationSec, duration ?: 0)
                    } else {
                        true
                    }
                    val titleStrong = DownloadResolver.hasStrongTitleMatch(track, candidateTrack)
                    (Triple(vid, title, duration) to (score to (durationOk || titleStrong)))
                }

                val matching = scored
                    .filter { it.second.second }
                    .filter { it.second.first >= 40 || DownloadResolver.hasStrongTitleMatch(track, Track(id = "x", title = it.first.second, artist = track.artist, primarySource = ProviderId.YTMUSIC, kind = track.kind, durationSec = it.first.third ?: 0)) }
                    .sortedByDescending { it.second.first }
                    .take(5)
                    .map { it.first }

                if (matching.isEmpty()) {
                    lastError = "YouTube lookup found no matching video."
                    continue
                }

                for ((vid, title, duration) in matching) {
                    val candidateDuration = duration ?: 0
                    if (track.durationSec > 60 && candidateDuration in 1..59) {
                        lastError = "YouTube result was only a short clip."
                        continue
                    }
                    if (track.durationSec > 0 && candidateDuration > 0 &&
                        kotlin.math.abs(track.durationSec - candidateDuration) > 20
                    ) {
                        lastError = "YouTube result length did not match (${candidateDuration}s vs ${track.durationSec}s)."
                        continue
                    }

                    val (extractedUrl, extractError) = tryExtractYouTubeAudio(vid)
                    if (!extractedUrl.isNullOrBlank()) {
                        val isVideo = track.kind == MediaKind.MUSIC_VIDEO
                        val option = FormatOption(
                            id = "yt-resolved-$vid",
                            kind = if (isVideo) OptionKind.VIDEO else OptionKind.AUDIO,
                            format = if (isVideo) MediaFormat.MP4 else MediaFormat.MP3,
                            qualityLabel = if (isVideo) "MP4 Video" else "MP3 · 128kbps",
                            bitrateKbps = if (isVideo) null else 128,
                            resolutionHeight = if (isVideo) 360 else null,
                            isPreviewOnly = false,
                            url = extractedUrl!!,
                            filename = "${SearchEngine.sanitizeFilename("${track.artist} - ${track.title}")}.${if (isVideo) "mp4" else "mp3"}",
                            licenseNote = "Full file resolved from YouTube"
                        )
                        return option to null
                    }
                    if (extractError != null) lastError = extractError
                }
            } catch (e: Exception) {
                lastError = "YouTube lookup failed: ${e.message ?: e.javaClass.simpleName}"
            }
        }
        return null to (lastError ?: "YouTube lookup failed.")
    }

    private suspend fun tryExtractYouTubeAudio(videoId: String): Pair<String?, String?> {
        var lastError: String? = null

        // 1. Working hf.space extractor.
        try {
            val extractUrl = "https://crrvvh33-hteeg.hf.space/ffx/" + java.net.URLEncoder.encode("https://www.youtube.com/watch?v=$videoId", "UTF-8").replace("+", "%20")
            val extracted = fetchJson(extractUrl, 15000)
            val links = extracted.optJSONArray("links")
            var audioUrl: String? = null
            var videoUrl: String? = null
            if (links != null) {
                for (i in 0 until links.length()) {
                    val link = links.optJSONObject(i) ?: continue
                    when (link.optString("kind")) {
                        "audio" -> if (audioUrl == null) audioUrl = link.optString("url")
                        "video_no_watermark" -> if (videoUrl == null) videoUrl = link.optString("url")
                    }
                }
            }
            val chosen = audioUrl ?: videoUrl
            if (!chosen.isNullOrBlank()) return chosen to null
            lastError = "YouTube extractor returned no media link."
        } catch (e: Exception) {
            lastError = "hf.space extractor failed: ${e.message ?: e.javaClass.simpleName}"
        }

        // 2. Direct InnerTube player clients.
        val clients = listOf(
            Triple("ANDROID_VR", "1.43.40", "AIzaSyAO_FJ2SlqU8Q4STEHLGCilw_Y9_11qcW8"),
            Triple("ANDROID", "20.10.38", "AIzaSyA8eiZmM1FaDVjRy-df2KTyQ_vz_yYM39w"),
            Triple("IOS", "20.20.7", "AIzaSyB-63vPrdThhKuerbB2N_l7Kwwcxj6yUAc")
        )
        for ((clientName, version, key) in clients) {
            try {
                val url = resolveInnerTubePlayerUrl(videoId, clientName, version, key)
                if (!url.isNullOrBlank()) return url to null
            } catch (e: Exception) {
                lastError = "$clientName InnerTube failed: ${e.message ?: e.javaClass.simpleName}"
            }
        }

        return null to (lastError ?: "YouTube extraction failed.")
    }

    private suspend fun resolveInnerTubePlayerUrl(
        videoId: String,
        clientName: String,
        clientVersion: String,
        key: String
    ): String? { return try {
        val body = JSONObject()
        val context = JSONObject()
        val client = JSONObject()
        client.put("clientName", clientName)
        client.put("clientVersion", clientVersion)
        if (clientName == "ANDROID") {
            client.put("androidSdkVersion", 32)
            client.put("osName", "Android")
            client.put("osVersion", "15")
        } else if (clientName == "IOS") {
            client.put("deviceMake", "Apple")
            client.put("deviceModel", "iPhone16,2")
            client.put("osName", "iPhone")
            client.put("osVersion", "18.5.0.22F76")
        } else if (clientName == "ANDROID_VR") {
            client.put("deviceMake", "Oculus")
            client.put("deviceModel", "Quest 3")
            client.put("osName", "Android")
            client.put("osVersion", "12L")
        }
        context.put("client", client)
        body.put("context", context)
        body.put("videoId", videoId)

        val host = "https://www.youtube.com"
        val json = fetchJsonPost("$host/youtubei/v1/player?key=$key", body, 12000)
        val status = json.optJSONObject("playabilityStatus")?.optString("status").orEmpty()
        if (status.isNotBlank() && status != "OK") return null
        val sd = json.optJSONObject("streamingData") ?: return null
        val formats = mutableListOf<JSONObject>()
        sd.optJSONArray("adaptiveFormats")?.let { for (i in 0 until it.length()) it.optJSONObject(i)?.let(formats::add) }
        sd.optJSONArray("formats")?.let { for (i in 0 until it.length()) it.optJSONObject(i)?.let(formats::add) }

        val audio = formats
            .filter { it.optString("mimeType").startsWith("audio/") && it.optString("url").startsWith("https://") }
            .maxByOrNull { it.optInt("bitrate", 0).coerceAtLeast(it.optInt("averageBitrate", 0)) }
        if (audio != null) return audio.optString("url")

        formats
            .filter { it.optString("url").startsWith("https://") }
            .maxByOrNull { it.optInt("bitrate", 0) }
            ?.optString("url")
    } catch (_: Exception) {
        null
    }
    }

    private suspend fun searchYouTubeInnerTube(query: String): List<Triple<String, String, Int?>> {
        val out = mutableListOf<Triple<String, String, Int?>>()
        val seen = mutableSetOf<String>()
        val add: (String, String, Int?) -> Unit = { vid, title, duration ->
            if (vid.length == 11 && !seen.contains(vid)) {
                seen.add(vid)
                out.add(Triple(vid, title.ifBlank { query }, duration))
            }
        }

        val browseIds = mutableListOf<String>()

        // YouTube Music search.
        try {
            val innerTubeUrl = "https://music.youtube.com/youtubei/v1/search?key=AIzaSyC9XL3ZjWddXya6X74dJoCTL-WEYFDNX30"
            val body = JSONObject()
            val client = JSONObject()
            client.put("clientName", "WEB_REMIX")
            client.put("clientVersion", "1.20240101.01.00")
            client.put("hl", "en")
            client.put("gl", "US")
            val context = JSONObject()
            context.put("client", client)
            body.put("context", context)
            body.put("query", query)
            val json = fetchJsonPost(innerTubeUrl, body, 12000)
            collectYouTubeCandidates(json, add)
            collectBrowseIds(json, browseIds)
        } catch (_: Exception) {
        }

        // Normal YouTube web search.
        try {
            val webUrl = "https://www.youtube.com/youtubei/v1/search?key=AIzaSyAO_FJ2SlqU8Q4STEHLGCilw_Y9_11qcW8"
            val body = JSONObject()
            val client = JSONObject()
            client.put("clientName", "WEB")
            client.put("clientVersion", "2.20260114.08.00")
            client.put("hl", "en")
            client.put("gl", "US")
            val context = JSONObject()
            context.put("client", client)
            body.put("context", context)
            body.put("query", query)
            val json = fetchJsonPost(webUrl, body, 12000)
            collectYouTubeCandidates(json, add)
            collectBrowseIds(json, browseIds)
        } catch (_: Exception) {
        }

        // YouTube Music album/playlist browse for discovered browse ids.
        for (browseId in browseIds.distinct().take(3)) {
            try {
                val browseUrl = "https://music.youtube.com/youtubei/v1/browse?key=AIzaSyC9XL3ZjWddXya6X74dJoCTL-WEYFDNX30"
                val body = JSONObject()
                val client = JSONObject()
                client.put("clientName", "WEB_REMIX")
                client.put("clientVersion", "1.20240101.01.00")
                client.put("hl", "en")
                client.put("gl", "US")
                val context = JSONObject()
                context.put("client", client)
                body.put("context", context)
                body.put("browseId", browseId)
                val json = fetchJsonPost(browseUrl, body, 12000)
                collectYouTubeCandidates(json, add)
            } catch (_: Exception) {
            }
        }

        return out
    }

    private fun collectYouTubeCandidates(node: Any?, add: (String, String, Int?) -> Unit) {
        when (node) {
            is JSONObject -> {
                if (node.has("musicResponsiveListItemRenderer")) {
                    val r = node.getJSONObject("musicResponsiveListItemRenderer")
                    val vid = when {
                        r.has("playlistItemData") -> r.optJSONObject("playlistItemData")?.optString("videoId").orEmpty()
                        r.has("navigationEndpoint") -> r.optJSONObject("navigationEndpoint")?.optJSONObject("watchEndpoint")?.optString("videoId").orEmpty()
                        else -> ""
                    }
                    val title = buildString {
                        val cols = r.optJSONArray("flexColumns")
                        if (cols != null) {
                            for (i in 0 until cols.length()) {
                                val runs = cols.optJSONObject(i)?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                                    ?.optJSONObject("text")?.optJSONArray("runs")
                                if (runs != null) for (j in 0 until runs.length()) append(runs.optJSONObject(j)?.optString("text").orEmpty())
                            }
                        }
                    }
                    val duration = parseDurationText(findDurationString(r))
                    if (vid.isNotBlank()) add(vid, title, duration)
                }

                if (node.has("videoRenderer")) {
                    val r = node.getJSONObject("videoRenderer")
                    val vid = r.optString("videoId")
                    val titleRuns = r.optJSONObject("title")?.optJSONArray("runs")
                    val title = if (titleRuns != null) buildString { for (i in 0 until titleRuns.length()) append(titleRuns.optJSONObject(i)?.optString("text").orEmpty()) } else r.optJSONObject("title")?.optString("simpleText").orEmpty()
                    val duration = parseDurationText(r.optJSONObject("lengthText")?.optString("simpleText"))
                    if (vid.isNotBlank()) add(vid, title, duration)
                }

                if (node.has("gridVideoRenderer")) {
                    val r = node.getJSONObject("gridVideoRenderer")
                    val vid = r.optString("videoId")
                    val titleRuns = r.optJSONObject("title")?.optJSONArray("runs")
                    val title = if (titleRuns != null) buildString { for (i in 0 until titleRuns.length()) append(titleRuns.optJSONObject(i)?.optString("text").orEmpty()) } else r.optJSONObject("title")?.optString("simpleText").orEmpty()
                    val duration = parseDurationText(r.optJSONObject("thumbnailOverlay")?.optJSONObject("timeStatusRenderer")?.optJSONObject("text")?.optString("simpleText"))
                    if (vid.isNotBlank()) add(vid, title, duration)
                }

                // Generic fallback for objects that directly carry a video id.
                val genericVid = node.optString("videoId").ifBlank { node.optString("contentId") }
                if (genericVid.length == 11 && !node.has("musicResponsiveListItemRenderer") && !node.has("videoRenderer") && !node.has("gridVideoRenderer")) {
                    val title = findTitle(node)
                    val duration = parseDurationText(findDurationString(node))
                    if (title.isNotBlank()) add(genericVid, title, duration)
                }

                val keys = node.keys()
                while (keys.hasNext()) collectYouTubeCandidates(node.opt(keys.next()), add)
            }
            is JSONArray -> for (i in 0 until node.length()) collectYouTubeCandidates(node.opt(i), add)
        }
    }

    private fun findTitle(node: JSONObject): String {
        node.optJSONObject("title")?.let { titleObj ->
            titleObj.optJSONArray("runs")?.let { runs ->
                val text = buildString { for (i in 0 until runs.length()) append(runs.optJSONObject(i)?.optString("text").orEmpty()) }
                if (text.isNotBlank()) return text
            }
            val simple = titleObj.optString("simpleText")
            if (simple.isNotBlank()) return simple
        }
        node.optString("title").takeIf { it.isNotBlank() }?.let { return it }
        return ""
    }

    private fun findDurationString(node: Any?): String? {
        when (node) {
            is JSONObject -> {
                val keys = node.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val value = node.opt(key)
                    if (value is String && Regex("^\\d{1,2}:\\d{2}(:\\d{2})?$").matches(value)) return value
                    val found = findDurationString(value)
                    if (found != null) return found
                }
            }
            is JSONArray -> for (i in 0 until node.length()) {
                val found = findDurationString(node.opt(i))
                if (found != null) return found
            }
        }
        return null
    }

    private fun parseDurationText(text: String?): Int? {
        if (text.isNullOrBlank()) return null
        val clean = text.trim()
        val parts = clean.split(":").map { it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0 }
        return when (parts.size) {
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> null
        }
    }

    private fun collectBrowseIds(node: Any?, sink: MutableList<String>) {
        when (node) {
            is JSONObject -> {
                val browseId = node.optJSONObject("navigationEndpoint")
                    ?.optJSONObject("browseEndpoint")
                    ?.optString("browseId").orEmpty()
                if (browseId.isNotBlank() && (browseId.startsWith("MPRE") || browseId.startsWith("VLPL") || browseId.startsWith("PL"))) {
                    sink.add(browseId)
                }
                val keys = node.keys()
                while (keys.hasNext()) collectBrowseIds(node.opt(keys.next()), sink)
            }
            is JSONArray -> for (i in 0 until node.length()) collectBrowseIds(node.opt(i), sink)
        }
    }

    private suspend fun searchYouTubeBackup(query: String): List<Triple<String, String, Int?>> {
        val instances = listOf(
            "https://invidious.tiekoetter.com",
            "https://inv.nadeko.net",
            "https://yt.chocolatemoo53.com"
        )
        for (base in instances) {
            try {
                val url = "$base/api/v1/search?q=${encodeQuery(query)}&type=video"
                val json = fetchJson(url, 8000)
                if (json is org.json.JSONArray) {
                    val result = mutableListOf<Triple<String, String, Int?>>()
                    for (i in 0 until json.length()) {
                        val row = json.optJSONObject(i) ?: continue
                        val vid = row.optString("videoId")
                        if (vid.isBlank()) continue
                        result.add(Triple(vid, row.optString("title"), row.optInt("lengthSeconds", 0).takeIf { it > 0 }))
                    }
                    if (result.isNotEmpty()) return result
                }
            } catch (_: Exception) {
                // Try the next instance.
            }
        }
        return emptyList()
    }

    // ---- Audius (free streaming catalogue) ----

    private suspend fun searchAudius(query: String, page: Int): ProviderResult {
        val status = baseStatus(ProviderId.AUDIUS)
        val limit = 20
        val offset = (page - 1) * limit
        val url = "https://api.audius.co/v1/tracks/search?query=${encodeQuery(query)}&limit=$limit&offset=$offset&sort_method=relevant"
        val json = fetchJson(url, 9000)
        val data = json.optJSONArray("data") ?: JSONArray()
        val items = mutableListOf<Track>()
        for (i in 0 until data.length()) {
            val row = data.optJSONObject(i) ?: continue
            val title = row.optString("title").ifBlank { "Untitled" }
            val artist = row.optJSONObject("user")?.optString("name")?.ifBlank { null } ?: "Unknown Artist"
            val id = row.optString("id").ifBlank { row.optString("track_id") }
            val streamUrl = row.optJSONObject("stream")?.optString("url")?.takeIf { it.startsWith("https://") }
            val artwork = row.optJSONObject("artwork")?.let { art ->
                art.optString("480x480").ifBlank { art.optString("150x150") }
            }?.takeIf { it.startsWith("https://") }.orEmpty()
            val options = if (streamUrl != null) listOf(
                FormatOption(
                    id = "audius-stream-$id",
                    kind = OptionKind.AUDIO,
                    format = MediaFormat.MP3,
                    qualityLabel = "MP3 Stream",
                    isPreviewOnly = false,
                    url = streamUrl,
                    filename = "${SearchEngine.sanitizeFilename("$artist - $title")}.mp3",
                    licenseNote = "Free stream from Audius"
                )
            ) else emptyList()
            val track = Track(
                id = "audius:$id",
                title = title,
                artist = artist,
                featuredArtists = SearchEngine.extractFeaturedArtists(title, artist),
                album = "Audius",
                genre = row.optString("genre"),
                durationSec = row.optInt("duration", 0),
                artworkUrl = artwork,
                kind = MediaKind.SONG,
                primarySource = ProviderId.AUDIUS,
                sources = listOf(ProviderId.AUDIUS),
                sourceTrackIds = mapOf(ProviderId.AUDIUS to id),
                sourceUrl = "https://audius.co/tracks/$id".takeIf { id.isNotBlank() },
                previewUrl = streamUrl,
                previewType = if (streamUrl != null) OptionKind.AUDIO else null,
                availability = if (streamUrl != null) DownloadAvailability.FREE_FULL_AUDIO else DownloadAvailability.METADATA_ONLY,
                downloadOptions = options
            )
            items.add(finalizeClassified(track, false))
        }
        val hasMore = data.length() >= limit
        return bucket(status, items, hasMore)
    }

    // ---- YouTube Music via X Casper (free, no key) ----

    private suspend fun searchYouTubeMusic(query: String, page: Int): ProviderResult {
        val status = baseStatus(ProviderId.YTMUSIC)
        try {
            val url = "https://ytm.xcasper.space/api/search?q=${encodeQuery(query)}"
            val json = fetchJson(url, 9000)
            val results = json.optJSONArray("results")
                ?: json.optJSONObject("result")?.optJSONArray("results")
                ?: json.optJSONObject("data")?.optJSONArray("results")
                ?: JSONArray()
            val items = mutableListOf<Track>()
            for (i in 0 until results.length()) {
                val row = results.optJSONObject(i) ?: continue
                val title = row.optString("title").ifBlank { row.optString("name") }.ifBlank { "Untitled" }
                val artist = row.optString("artist").ifBlank { row.optString("author") }.ifBlank { "Unknown Artist" }
                val id = row.optString("videoId").ifBlank { row.optString("id") }
                if (id.isBlank()) continue
                val downloadUrl = "https://ytm.xcasper.space/api/download/$id"
                val options = listOf(
                    FormatOption(
                        id = "ytm-mp3-$id",
                        kind = OptionKind.AUDIO,
                        format = MediaFormat.MP3,
                        qualityLabel = "MP3 · 128kbps",
                        bitrateKbps = 128,
                        isPreviewOnly = false,
                        url = downloadUrl,
                        filename = "${SearchEngine.sanitizeFilename("$artist - $title")}.mp3",
                        licenseNote = "YouTube Music stream via free API"
                    )
                )
                val track = Track(
                    id = "ytmusic:$id",
                    title = title,
                    artist = artist,
                    featuredArtists = SearchEngine.extractFeaturedArtists(title, artist),
                    album = "YouTube Music",
                    durationSec = row.optInt("duration", 0),
                    artworkUrl = row.optString("thumbnail").ifBlank { row.optString("image") },
                    kind = MediaKind.SONG,
                    primarySource = ProviderId.YTMUSIC,
                    sources = listOf(ProviderId.YTMUSIC),
                    sourceTrackIds = mapOf(ProviderId.YTMUSIC to id),
                    sourceUrl = "https://music.youtube.com/watch?v=$id",
                    previewUrl = downloadUrl,
                    previewType = OptionKind.AUDIO,
                    availability = DownloadAvailability.FREE_FULL_AUDIO,
                    downloadOptions = options
                )
                items.add(finalizeClassified(track, false))
            }
            if (items.isNotEmpty()) return bucket(status, items, false)
        } catch (_: Exception) {
        }

        val candidates = searchYouTubeInnerTube(query)
        val items = mutableListOf<Track>()
        for ((vid, title, duration) in candidates) {
            val track = Track(
                id = "ytmusic:$vid",
                title = title,
                artist = "YouTube",
                featuredArtists = emptyList(),
                album = "YouTube Music",
                durationSec = duration ?: 0,
                artworkUrl = "https://i.ytimg.com/vi/$vid/hqdefault.jpg",
                kind = MediaKind.SONG,
                primarySource = ProviderId.YTMUSIC,
                sources = listOf(ProviderId.YTMUSIC),
                sourceTrackIds = mapOf(ProviderId.YTMUSIC to vid),
                sourceUrl = "https://music.youtube.com/watch?v=$vid",
                previewUrl = null,
                previewType = null,
                availability = DownloadAvailability.METADATA_ONLY,
                downloadOptions = emptyList()
            )
            items.add(finalizeClassified(track, false))
        }
        return bucket(status, items, false)
    }

    // ---- YouTube Video via X Casper (free, no key) ----

    private suspend fun searchYouTubeVideo(query: String, page: Int): ProviderResult {
        val status = baseStatus(ProviderId.YTVIDEO)
        try {
            val url = "https://ytv.xcasper.space/api/search?q=${encodeQuery(query)}&type=video"
            val json = fetchJson(url, 9000)
            val results = json.optJSONArray("results")
                ?: json.optJSONObject("data")?.optJSONArray("results")
                ?: JSONArray()
            val items = mutableListOf<Track>()
            for (i in 0 until results.length()) {
                val row = results.optJSONObject(i) ?: continue
                val title = row.optString("title").ifBlank { "Untitled Video" }
                val artist = row.optString("channel").ifBlank { row.optString("author") }.ifBlank { "YouTube" }
                val id = row.optString("id").ifBlank { row.optString("videoId") }
                if (id.isBlank()) continue
                val downloadUrl = "https://ytv.xcasper.space/api/download/$id?format=mp4&quality=360"
                val options = listOf(
                    FormatOption(
                        id = "ytv-mp4-$id",
                        kind = OptionKind.VIDEO,
                        format = MediaFormat.MP4,
                        qualityLabel = "360p MP4",
                        resolutionHeight = 360,
                        isPreviewOnly = false,
                        url = downloadUrl,
                        filename = "${SearchEngine.sanitizeFilename("$artist - $title")}.mp4",
                        licenseNote = "YouTube video via free API"
                    )
                )
                val track = Track(
                    id = "ytvideo:$id",
                    title = title,
                    artist = artist,
                    featuredArtists = SearchEngine.extractFeaturedArtists(title, artist),
                    album = "YouTube Video",
                    durationSec = row.optInt("duration", 0),
                    artworkUrl = row.optString("thumbnail").ifBlank { row.optString("image") },
                    kind = MediaKind.MUSIC_VIDEO,
                    primarySource = ProviderId.YTVIDEO,
                    sources = listOf(ProviderId.YTVIDEO),
                    sourceTrackIds = mapOf(ProviderId.YTVIDEO to id),
                    sourceUrl = "https://www.youtube.com/watch?v=$id",
                    previewUrl = downloadUrl,
                    previewType = OptionKind.VIDEO,
                    availability = DownloadAvailability.FREE_FULL_VIDEO,
                    downloadOptions = options
                )
                items.add(finalizeClassified(track, false))
            }
            if (items.isNotEmpty()) return bucket(status, items, false)
        } catch (_: Exception) {
        }

        val candidates = searchYouTubeInnerTube(query)
        val items = mutableListOf<Track>()
        for ((vid, title, duration) in candidates) {
            val track = Track(
                id = "ytvideo:$vid",
                title = title,
                artist = "YouTube",
                featuredArtists = emptyList(),
                album = "YouTube Video",
                durationSec = duration ?: 0,
                artworkUrl = "https://i.ytimg.com/vi/$vid/hqdefault.jpg",
                kind = MediaKind.MUSIC_VIDEO,
                primarySource = ProviderId.YTVIDEO,
                sources = listOf(ProviderId.YTVIDEO),
                sourceTrackIds = mapOf(ProviderId.YTVIDEO to vid),
                sourceUrl = "https://www.youtube.com/watch?v=$vid",
                previewUrl = null,
                previewType = null,
                availability = DownloadAvailability.METADATA_ONLY,
                downloadOptions = emptyList()
            )
            items.add(finalizeClassified(track, false))
        }
        return bucket(status, items, false)
    }

    // ---- Openverse (free audio search) ----

    private suspend fun searchOpenverse(query: String, page: Int): ProviderResult {
        val status = baseStatus(ProviderId.OPENVERSE)
        val url = "https://api.openverse.org/v1/audio/?q=${encodeQuery(query)}&page=$page&page_size=20"
        val json = fetchJson(url, 9000)
        val results = json.optJSONArray("results") ?: JSONArray()
        val items = mutableListOf<Track>()
        for (i in 0 until results.length()) {
            val row = results.optJSONObject(i) ?: continue
            val title = row.optString("title").ifBlank { "Untitled" }
            val artist = row.optString("creator").ifBlank { "Openverse Contributor" }
            val mediaUrl = row.optString("url").takeIf { it.startsWith("https://") } ?: continue
            val ext = mediaUrl.substringAfterLast('.').lowercase().substringBefore('?')
            val isVideo = ext == "mp4" || ext == "webm" || ext == "mov"
            val kind = if (isVideo) MediaKind.MUSIC_VIDEO else MediaKind.SONG
            val optionKind = if (isVideo) OptionKind.VIDEO else OptionKind.AUDIO
            val format = when (ext) {
                "mp4" -> MediaFormat.MP4
                "m4a" -> MediaFormat.M4A
                "ogg", "oga" -> MediaFormat.OGG
                else -> MediaFormat.MP3
            }
            val options = listOf(
                FormatOption(
                    id = "openverse-$i-$ext",
                    kind = optionKind,
                    format = format,
                    qualityLabel = if (isVideo) "MP4 Video" else "Audio",
                    bitrateKbps = if (!isVideo) 128 else null,
                    resolutionHeight = if (isVideo) 360 else null,
                    isPreviewOnly = false,
                    url = mediaUrl,
                    filename = "${SearchEngine.sanitizeFilename("$artist - $title")}.${ext.ifBlank { "mp3" }}",
                    licenseNote = "Openverse / Creative Commons audio"
                )
            )
            val track = Track(
                id = "openverse:$page:$i",
                title = title,
                artist = artist,
                featuredArtists = SearchEngine.extractFeaturedArtists(title, artist),
                album = "Openverse",
                genre = row.optString("category"),
                durationSec = (row.optDouble("length", 0.0)).toInt(),
                artworkUrl = "",
                kind = kind,
                primarySource = ProviderId.OPENVERSE,
                sources = listOf(ProviderId.OPENVERSE),
                sourceTrackIds = mapOf(ProviderId.OPENVERSE to row.optString("id")),
                sourceUrl = row.optString("foreign_landing_url").takeIf { it.startsWith("http") },
                previewUrl = mediaUrl,
                previewType = optionKind,
                availability = if (isVideo) DownloadAvailability.FREE_FULL_VIDEO else DownloadAvailability.FREE_FULL_AUDIO,
                downloadOptions = options
            )
            items.add(finalizeClassified(track, false))
        }
        val hasMore = json.optString("next").isNotBlank()
        return bucket(status, items, hasMore)
    }

    // ---- Wikimedia Commons (free media search) ----

    private suspend fun searchWikimedia(query: String, page: Int): ProviderResult {
        val status = baseStatus(ProviderId.WIKIMEDIA)
        val url = buildString {
            append("https://commons.wikimedia.org/w/api.php?action=query&format=json")
            append("&generator=search&gsrnamespace=6&gsrlimit=20")
            append("&gsrsearch=${encodeQuery(query)}")
            append("&prop=imageinfo&iiprop=url|extmetadata")
        }
        val json = fetchJson(url, 9000)
        val pages = json.optJSONObject("query")?.optJSONObject("pages") ?: JSONObject()
        val items = mutableListOf<Track>()
        val keys = pages.keys()
        while (keys.hasNext()) {
            val pageObj = pages.optJSONObject(keys.next()) ?: continue
            val titleRaw = pageObj.optString("title")
            val title = titleRaw.removePrefix("File:").trim().ifBlank { titleRaw }
            val info = pageObj.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
            val mediaUrl = info.optString("url").takeIf { it.startsWith("https://") } ?: continue
            val ext = mediaUrl.substringAfterLast('.').lowercase().substringBefore('?')
            val isAudio = ext in setOf("mp3", "ogg", "oga", "wav", "flac", "m4a")
            val isVideo = ext in setOf("mp4", "webm", "ogv", "mov")
            if (!isAudio && !isVideo) continue
            val meta = info.optJSONObject("extmetadata")
            val artist = meta?.optJSONObject("Artist")?.optString("value")
                ?.replace(Regex("<[^>]*>"), "")?.trim()
                ?.ifBlank { null } ?: "Wikimedia Commons"
            val kind = if (isVideo) MediaKind.MUSIC_VIDEO else MediaKind.SONG
            val optionKind = if (isVideo) OptionKind.VIDEO else OptionKind.AUDIO
            val format = when (ext) {
                "mp4" -> MediaFormat.MP4
                "m4a" -> MediaFormat.M4A
                "ogg", "oga" -> MediaFormat.OGG
                else -> MediaFormat.MP3
            }
            val options = listOf(
                FormatOption(
                    id = "wikimedia-$title",
                    kind = optionKind,
                    format = format,
                    qualityLabel = if (isVideo) "MP4 Video" else "${ext.uppercase()} Audio",
                    bitrateKbps = if (!isVideo) 128 else null,
                    resolutionHeight = if (isVideo) 360 else null,
                    isPreviewOnly = false,
                    url = mediaUrl,
                    filename = "${SearchEngine.sanitizeFilename("$artist - $title")}.$ext",
                    licenseNote = "Wikimedia Commons media"
                )
            )
            val track = Track(
                id = "wikimedia:${titleRaw}",
                title = title,
                artist = artist,
                featuredArtists = SearchEngine.extractFeaturedArtists(title, artist),
                album = "Wikimedia Commons",
                genre = "",
                durationSec = 0,
                artworkUrl = "",
                kind = kind,
                primarySource = ProviderId.WIKIMEDIA,
                sources = listOf(ProviderId.WIKIMEDIA),
                sourceTrackIds = mapOf(ProviderId.WIKIMEDIA to titleRaw),
                sourceUrl = "https://commons.wikimedia.org/wiki/${encodePath(titleRaw)}",
                previewUrl = mediaUrl,
                previewType = optionKind,
                availability = if (isVideo) DownloadAvailability.FREE_FULL_VIDEO else DownloadAvailability.FREE_FULL_AUDIO,
                downloadOptions = options
            )
            items.add(finalizeClassified(track, false))
        }
        return bucket(status, items, false)
    }

    // ---- Free To Use (free royalty-free music, full MP3 downloads) ----

    private suspend fun searchFreeToUse(query: String, page: Int): ProviderResult {
        val status = baseStatus(ProviderId.FREE_TO_USE)
        val limit = 20
        val offset = (page - 1) * limit
        val url = "https://api.freetouse.com/v3/music/tracks/search?query=${encodeQuery(query)}&limit=$limit&offset=$offset"
        val json = fetchJson(url, 9000)
        val data = json.optJSONArray("data") ?: JSONArray()
        val items = mutableListOf<Track>()
        for (i in 0 until data.length()) {
            val row = data.optJSONObject(i) ?: continue
            val title = row.optString("title").ifBlank { "Untitled" }
            val artistsArr = row.optJSONArray("artists")
            val artist = buildString {
                if (artistsArr != null) {
                    for (a in 0 until artistsArr.length()) {
                        val artistObj = artistsArr.optJSONArray(a)?.optJSONObject(1)
                        val name = artistObj?.optString("name").orEmpty()
                        if (name.isNotBlank()) {
                            if (isNotEmpty()) append(", ")
                            append(name)
                        }
                    }
                }
            }.ifBlank { "Free To Use Artist" }
            val audioUrl = row.optJSONObject("files")?.optString("mp3")?.takeIf { it.startsWith("https://") }
            val artwork = row.optJSONObject("thumbnails")?.let { t ->
                t.optString("md").ifBlank { t.optString("lg") }.ifBlank { t.optString("sm") }
            }?.takeIf { it.startsWith("https://") }.orEmpty()
            val genre = row.optString("genre").ifBlank { "" }
            val options = if (audioUrl != null) listOf(
                FormatOption(
                    id = "ftu-mp3-${row.optString("id")}",
                    kind = OptionKind.AUDIO,
                    format = MediaFormat.MP3,
                    qualityLabel = "MP3 · 128kbps",
                    bitrateKbps = 128,
                    isPreviewOnly = false,
                    url = audioUrl,
                    filename = "${SearchEngine.sanitizeFilename("$artist - $title")}.mp3",
                    licenseNote = "Free To Use royalty-free full audio"
                )
            ) else emptyList()
            val track = Track(
                id = "freetouse:${row.optString("id")}",
                title = title,
                artist = artist,
                featuredArtists = SearchEngine.extractFeaturedArtists(title, artist),
                album = "Free To Use",
                genre = genre,
                releaseDate = row.optString("release_date"),
                durationSec = row.optDouble("duration", 0.0).toInt(),
                artworkUrl = artwork,
                kind = MediaKind.SONG,
                primarySource = ProviderId.FREE_TO_USE,
                sources = listOf(ProviderId.FREE_TO_USE),
                sourceTrackIds = mapOf(ProviderId.FREE_TO_USE to row.optString("id")),
                sourceUrl = "https://freetouse.com".takeIf { true },
                previewUrl = audioUrl,
                previewType = if (audioUrl != null) OptionKind.AUDIO else null,
                availability = if (audioUrl != null) DownloadAvailability.FREE_FULL_AUDIO else DownloadAvailability.METADATA_ONLY,
                downloadOptions = options
            )
            items.add(finalizeClassified(track, true))
        }
        val pagination = json.optJSONObject("pagination")
        val count = pagination?.optInt("count", 0) ?: 0
        val hasMore = offset + data.length() < count
        return bucket(status, items, hasMore)
    }

    // ---- ccMixter (free Creative Commons audio, full downloads) ----

    private suspend fun searchCcMixter(query: String, page: Int): ProviderResult {
        val status = baseStatus(ProviderId.CCMIXTER)
        val limit = 15
        val offset = (page - 1) * limit
        val url = "https://ccmixter.org/api/query?f=json&search=${encodeQuery(query)}&limit=$limit&offset=$offset"
        val connection = URL(url).openConnection() as HttpURLConnection
        // fetchJson expects JSONObject; ccMixter returns JSONArray, so parse manually.
        val body = withContext(Dispatchers.IO) {
            connection.connectTimeout = 9000
            connection.readTimeout = 9000
            connection.setRequestProperty("User-Agent", USER_AGENT)
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        }
        val arr = JSONArray(body)
        val items = mutableListOf<Track>()
        for (i in 0 until arr.length()) {
            val row = arr.optJSONObject(i) ?: continue
            val title = row.optString("upload_name").ifBlank { "Untitled" }
            val artist = row.optString("user_real_name").ifBlank { row.optString("user_name") }.ifBlank { "ccMixter Artist" }
            val files = row.optJSONArray("files") ?: JSONArray()
            var audioUrl: String? = null
            var audioExt = "mp3"
            for (f in 0 until files.length()) {
                val fileObj = files.optJSONObject(f) ?: continue
                val mediaType = fileObj.optJSONObject("file_format_info")?.optString("media-type").orEmpty()
                val name = fileObj.optString("file_name")
                if (mediaType == "audio" && (name.endsWith(".mp3", true) || name.endsWith(".ogg", true) || name.endsWith(".flac", true))) {
                    audioUrl = fileObj.optString("download_url").takeIf { it.startsWith("https://") }
                    audioExt = name.substringAfterLast('.').lowercase().ifBlank { "mp3" }
                    break
                }
            }
            val options = if (audioUrl != null) listOf(
                FormatOption(
                    id = "ccmixter-$i",
                    kind = OptionKind.AUDIO,
                    format = if (audioExt == "mp3") MediaFormat.MP3 else if (audioExt == "m4a") MediaFormat.M4A else MediaFormat.OGG,
                    qualityLabel = "${audioExt.uppercase()} Audio",
                    bitrateKbps = 128,
                    isPreviewOnly = false,
                    url = audioUrl,
                    filename = "${SearchEngine.sanitizeFilename("$artist - $title")}.$audioExt",
                    licenseNote = row.optString("license_name").ifBlank { "Creative Commons audio from ccMixter" }
                )
            ) else emptyList()
            val track = Track(
                id = "ccmixter:${row.optLong("upload_id")}",
                title = title,
                artist = artist,
                featuredArtists = SearchEngine.extractFeaturedArtists(title, artist),
                album = "ccMixter",
                genre = row.optJSONObject("upload_extra")?.optString("usertags").orEmpty().split(",").firstOrNull()?.trim().orEmpty(),
                durationSec = 0,
                artworkUrl = "",
                kind = MediaKind.SONG,
                primarySource = ProviderId.CCMIXTER,
                sources = listOf(ProviderId.CCMIXTER),
                sourceTrackIds = mapOf(ProviderId.CCMIXTER to row.optLong("upload_id").toString()),
                sourceUrl = row.optString("file_page_url").takeIf { it.startsWith("http") },
                previewUrl = audioUrl,
                previewType = if (audioUrl != null) OptionKind.AUDIO else null,
                availability = if (audioUrl != null) DownloadAvailability.FREE_FULL_AUDIO else DownloadAvailability.METADATA_ONLY,
                downloadOptions = options
            )
            items.add(finalizeClassified(track, false))
        }
        connection.disconnect()
        val hasMore = arr.length() >= limit
        return bucket(status, items, hasMore)
    }

}
