package com.sikoro.videomusicdownloader.logic

import com.sikoro.videomusicdownloader.model.AvailabilityFilter
import com.sikoro.videomusicdownloader.model.DownloadAvailability
import com.sikoro.videomusicdownloader.model.DurationBucket
import com.sikoro.videomusicdownloader.model.FormatOption
import com.sikoro.videomusicdownloader.model.KindFilter
import com.sikoro.videomusicdownloader.model.MediaKind
import com.sikoro.videomusicdownloader.model.OptionKind
import com.sikoro.videomusicdownloader.model.ProviderId
import com.sikoro.videomusicdownloader.model.SearchFilters
import com.sikoro.videomusicdownloader.model.SortKey
import com.sikoro.videomusicdownloader.model.Track
import java.text.Normalizer
import java.util.Locale

/** Port of the web app's search engine: normalisation, dedupe, filter and sort helpers. */
object SearchEngine {

    private val diacriticRegex = Regex("[\\u0300-\\u036f]")
    private val nonAlphaNumRegex = Regex("[^\\p{L}\\p{N}\\s]")

    fun normalizeText(value: String): String =
        value.lowercase(Locale.ROOT)
            .let { Normalizer.normalize(it, Normalizer.Form.NFD) }
            .replace(diacriticRegex, "")
            .replace("&", " and ")
            .replace(nonAlphaNumRegex, " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    fun stripVersionDecorators(title: String): String {
        val cleaned = title
            .replace(
                Regex("\\((?:feat|ft|featuring|remaster(?:ed)?|live|radio\\s*edit|single\\s*version|album\\s*version|mono|stereo|deluxe|bonus\\s*track)[^)]*\\)", RegexOption.IGNORE_CASE),
                " "
            )
            .replace(
                Regex("\\[(?:feat|ft|featuring|remaster(?:ed)?|live|official[^]]*)[^]]*\\]", RegexOption.IGNORE_CASE),
                " "
            )
            .replace(Regex("\\b(?:feat|ft|featuring)\\b.*$", RegexOption.IGNORE_CASE), " ")
        return normalizeText(cleaned)
    }

    fun extractPrimaryArtist(artist: String): String {
        val cleaned = normalizeText(artist)
        val parts = cleaned.split(Regex("\\b(?:and|feat|ft|featuring|with|vs|x|et|les)\\b"))
        return (parts.firstOrNull() ?: cleaned).trim()
    }

    fun extractFeaturedArtists(title: String, artist: String): List<String> {
        val found = LinkedHashSet<String>()
        val combined = "$title $artist"
        val regex = Regex("(?:feat\\.?|ft\\.?|featuring)\\s+([^()\\[\\]|—–-]+)", RegexOption.IGNORE_CASE)
        for (match in regex.findAll(combined)) {
            val names = match.groupValues[1]
                .split(Regex(",|&|\\band\\b|\\bwith\\b", RegexOption.IGNORE_CASE))
                .map { it.trim() }
                .filter { it.length in 2..60 }
            found.addAll(names)
        }
        return found.toList()
    }

    fun buildCanonicalKey(track: Track): String {
        val baseTitle = stripVersionDecorators(track.title).ifEmpty { normalizeText(track.title) }
        val baseArtist = extractPrimaryArtist(track.artist).ifEmpty { normalizeText(track.artist) }
        return "${track.kind.name.lowercase()}::$baseTitle::$baseArtist"
    }

    private fun sourcePriority(id: ProviderId): Int = when (id) {
        ProviderId.ARCHIVE -> 5
        ProviderId.DEEZER -> 4
        ProviderId.ITUNES -> 3
        ProviderId.ITUNES_VIDEO -> 3
        ProviderId.AUDIUS -> 3
        ProviderId.YTMUSIC -> 2
        ProviderId.YTVIDEO -> 2
        ProviderId.OPENVERSE -> 1
        ProviderId.WIKIMEDIA -> 1
        ProviderId.MUSICBRAINZ -> 0
        ProviderId.FREE_TO_USE -> 3
        ProviderId.CCMIXTER -> 2
        ProviderId.AUDIOMACK -> 3
        ProviderId.SPOTIFY -> 0
        ProviderId.AMAZON_MUSIC -> 0
        ProviderId.WEB -> 6
    }

    private fun availabilityPriority(a: DownloadAvailability): Int = when (a) {
        DownloadAvailability.FREE_FULL_AUDIO, DownloadAvailability.FREE_FULL_VIDEO -> 4
        DownloadAvailability.AUTHORIZED_PREVIEW -> 2
        DownloadAvailability.METADATA_ONLY -> 1
    }

    private fun mergeFormatOptions(existing: List<FormatOption>, incoming: List<FormatOption>): List<FormatOption> {
        val map = LinkedHashMap<String, FormatOption>()
        for (opt in existing + incoming) {
            val key = "${opt.kind}:${opt.format}:${opt.qualityLabel}:${if (opt.isPreviewOnly) "prev" else "full"}"
            val prev = map[key]
            if (prev == null || (!prev.sizeBytes.let { it != null && it > 0 } && opt.sizeBytes != null)) {
                map[key] = opt
            }
        }
        return map.values.sortedWith(
            compareBy<FormatOption> { it.isPreviewOnly }
                .thenBy { if (it.kind == OptionKind.AUDIO) 0 else 1 }
                .thenByDescending { it.bitrateKbps ?: it.resolutionHeight ?: 0 }
        )
    }

    private fun mergeTracks(base: Track, extra: Track): Track {
        val baseScore = sourcePriority(base.primarySource) + (if (base.previewUrl != null) 2 else 0) + (if (base.artworkUrl.isNotEmpty()) 1 else 0)
        val extraScore = sourcePriority(extra.primarySource) + (if (extra.previewUrl != null) 2 else 0) + (if (extra.artworkUrl.isNotEmpty()) 1 else 0)
        val primary = if (extraScore > baseScore) extra else base
        val secondary = if (extraScore > baseScore) base else extra

        fun keepAlbum(a: String, b: String): String =
            if (a.isNotEmpty() && a != "Single" && a != "Unknown Album") a else b.ifEmpty { a }

        return primary.copy(
            album = keepAlbum(primary.album, secondary.album),
            genre = primary.genre.ifEmpty { secondary.genre },
            releaseDate = primary.releaseDate.ifEmpty { secondary.releaseDate },
            durationSec = if (primary.durationSec > 0) primary.durationSec else secondary.durationSec,
            artworkUrl = primary.artworkUrl.ifEmpty { secondary.artworkUrl },
            previewUrl = primary.previewUrl ?: secondary.previewUrl,
            previewType = if (primary.previewUrl != null) primary.previewType else secondary.previewType,
            previewDurationSec = primary.previewDurationSec ?: secondary.previewDurationSec,
            archiveIdentifier = primary.archiveIdentifier ?: secondary.archiveIdentifier,
            sourceUrl = primary.sourceUrl ?: secondary.sourceUrl,
            availability = if (availabilityPriority(extra.availability) > availabilityPriority(base.availability)) extra.availability else base.availability,
            sources = (base.sources + extra.sources).distinct(),
            sourceTrackIds = base.sourceTrackIds + extra.sourceTrackIds,
            featuredArtists = (base.featuredArtists + extra.featuredArtists).distinct(),
            downloadOptions = mergeFormatOptions(base.downloadOptions, extra.downloadOptions),
            classificationReasons = (base.classificationReasons + extra.classificationReasons).distinct()
        )
    }

    fun deduplicateTracks(tracks: List<Track>): Pair<List<Track>, Int> {
        val buckets = LinkedHashMap<String, MutableList<Track>>()
        var duplicatesRemoved = 0

        for (raw in tracks) {
            val key = raw.canonicalKey.ifEmpty { buildCanonicalKey(raw) }
            val track = raw.copy(canonicalKey = key)
            val bucket = buckets.getOrPut(key) { mutableListOf() }
            val matchIndex = bucket.indexOfFirst { existing ->
                existing.durationSec <= 0 || track.durationSec <= 0 ||
                    kotlin.math.abs(existing.durationSec - track.durationSec) <= 12
            }
            if (matchIndex >= 0) {
                bucket[matchIndex] = mergeTracks(bucket[matchIndex], track)
                duplicatesRemoved += 1
            } else {
                bucket.add(track)
            }
        }
        return buckets.values.flatten() to duplicatesRemoved
    }

    /** Keeps the first occurrence of each song, ordered by the supplied provider order.
     *  Download options and useful metadata from later providers are merged into the
     *  first provider's track so full downloads are not lost to deduplication. */
    fun deduplicateByProviderOrder(
        tracks: List<Track>,
        providerOrder: List<ProviderId> = ProviderId.entries.toList()
    ): Pair<List<Track>, Int> {
        val priority = providerOrder.withIndex().associate { it.value to it.index }
        val ordered = tracks.sortedBy { priority[it.primarySource] ?: Int.MAX_VALUE }
        val seen = LinkedHashMap<String, Track>()
        var removed = 0
        for (raw in ordered) {
            val key = raw.canonicalKey.ifEmpty { buildCanonicalKey(raw) }
            val track = raw.copy(canonicalKey = key)
            val existing = seen[key]
            if (existing == null) {
                seen[key] = track
            } else {
                seen[key] = mergeKeptTrack(existing, track)
                removed += 1
            }
        }
        return seen.values.toList() to removed
    }

    private fun mergeKeptTrack(primary: Track, extra: Track): Track {
        val mergedOptions = mergeFormatOptions(primary.downloadOptions, extra.downloadOptions)
        val hasFullAudio = mergedOptions.any { !it.isPreviewOnly && it.kind == OptionKind.AUDIO }
        val hasFullVideo = mergedOptions.any { !it.isPreviewOnly && it.kind == OptionKind.VIDEO }
        val availability = when {
            hasFullAudio -> DownloadAvailability.FREE_FULL_AUDIO
            hasFullVideo -> DownloadAvailability.FREE_FULL_VIDEO
            availabilityPriority(extra.availability) > availabilityPriority(primary.availability) -> extra.availability
            else -> primary.availability
        }
        return primary.copy(
            album = if (primary.album.isBlank() || primary.album == "Single" || primary.album == "Unknown Album") {
                extra.album.ifBlank { primary.album }
            } else primary.album,
            genre = primary.genre.ifBlank { extra.genre },
            releaseDate = primary.releaseDate.ifBlank { extra.releaseDate },
            durationSec = if (primary.durationSec > 0) primary.durationSec else extra.durationSec,
            artworkUrl = primary.artworkUrl.ifBlank { extra.artworkUrl },
            previewUrl = primary.previewUrl ?: extra.previewUrl,
            previewType = if (primary.previewUrl != null) primary.previewType else extra.previewType,
            previewDurationSec = primary.previewDurationSec ?: extra.previewDurationSec,
            archiveIdentifier = primary.archiveIdentifier ?: extra.archiveIdentifier,
            sourceUrl = primary.sourceUrl ?: extra.sourceUrl,
            availability = availability,
            sources = (primary.sources + extra.sources).distinct(),
            sourceTrackIds = primary.sourceTrackIds + extra.sourceTrackIds,
            featuredArtists = (primary.featuredArtists + extra.featuredArtists).distinct(),
            downloadOptions = mergedOptions,
            classificationReasons = (primary.classificationReasons + extra.classificationReasons).distinct(),
            canonicalKey = primary.canonicalKey
        )
    }

    fun deduplicateTracks(tracks: List<Track>, providerOrder: List<ProviderId>): Pair<List<Track>, Int> =
        deduplicateByProviderOrder(tracks, providerOrder)

    fun deduplicateByProvider(tracks: List<Track>, providerOrder: List<ProviderId> = ProviderId.entries.toList()): Pair<List<Track>, Int> =
        deduplicateByProviderOrder(tracks, providerOrder)

    fun deduplicateTracksByProviderOrder(tracks: List<Track>, providerOrder: List<ProviderId> = ProviderId.entries.toList()): Pair<List<Track>, Int> =
        deduplicateByProviderOrder(tracks, providerOrder)

    fun matchesQueryRelevance(track: Track, query: String): Int {
        val q = normalizeText(query)
        if (q.isEmpty()) return 0
        val qTokens = q.split(" ").filter { it.isNotEmpty() }
        val title = normalizeText(track.title)
        val artist = normalizeText(track.artist)
        val album = normalizeText(track.album)
        val featured = normalizeText(track.featuredArtists.joinToString(" "))
        val haystack = "$title $artist $album $featured"

        var score = 0
        if (artist == q) score += 100 else if (artist.contains(q)) score += 70
        if (title == q) score += 95 else if (title.contains(q)) score += 60
        if (featured.contains(q)) score += 50
        if (album.contains(q)) score += 35
        score += qTokens.count { haystack.contains(it) } * 12

        if (track.availability == DownloadAvailability.FREE_FULL_AUDIO ||
            track.availability == DownloadAvailability.FREE_FULL_VIDEO
        ) score += 20 else if (track.previewUrl != null) score += 15
        if (track.artworkUrl.isNotEmpty()) score += 5
        score += (track.sources.size * 4).coerceAtMost(12)
        return score
    }

    fun filterTracks(tracks: List<Track>, filters: SearchFilters): List<Track> {
        val innerQuery = normalizeText(filters.searchWithin)
        return tracks.filter { track ->
            if (filters.kind != KindFilter.ALL) {
                val wanted = if (filters.kind == KindFilter.SONG) MediaKind.SONG else MediaKind.MUSIC_VIDEO
                if (track.kind != wanted) return@filter false
            }
            when (filters.availability) {
                AvailabilityFilter.DOWNLOADABLE_AUDIO ->
                    if (track.downloadOptions.none { it.kind == OptionKind.AUDIO && it.url.isNotEmpty() }) return@filter false
                AvailabilityFilter.DOWNLOADABLE_VIDEO ->
                    if (track.downloadOptions.none { it.kind == OptionKind.VIDEO && it.url.isNotEmpty() }) return@filter false
                AvailabilityFilter.PREVIEW_ONLY ->
                    if (track.previewUrl == null) return@filter false
                AvailabilityFilter.METADATA_ONLY ->
                    if (track.availability != DownloadAvailability.METADATA_ONLY) return@filter false
                AvailabilityFilter.ALL -> Unit
            }
            if (filters.source != null && !track.sources.contains(filters.source)) return@filter false
            if (filters.genre.isNotEmpty() && filters.genre != "all" &&
                !track.genre.equals(filters.genre, ignoreCase = true)
            ) return@filter false
            when (filters.duration) {
                DurationBucket.SHORT -> if (track.durationSec <= 0 || track.durationSec >= 120) return@filter false
                DurationBucket.MEDIUM -> if (track.durationSec < 120 || track.durationSec > 300) return@filter false
                DurationBucket.LONG -> if (track.durationSec <= 300) return@filter false
                DurationBucket.ALL -> Unit
            }
            if (innerQuery.isNotEmpty()) {
                val text = normalizeText(
                    "${track.title} ${track.artist} ${track.album} ${track.genre} ${track.featuredArtists.joinToString(" ")}"
                )
                if (!text.contains(innerQuery)) return@filter false
            }
            true
        }
    }

    fun sortTracks(tracks: List<Track>, sortKey: SortKey, query: String = ""): List<Track> {
        return when (sortKey) {
            SortKey.TITLE -> tracks.sortedBy { it.title.lowercase(Locale.ROOT) }
            SortKey.ARTIST -> tracks.sortedWith(
                compareBy<Track> { it.artist.lowercase(Locale.ROOT) }.thenBy { it.title.lowercase(Locale.ROOT) }
            )
            SortKey.ALBUM -> tracks.sortedWith(
                compareBy<Track> { (it.album.ifEmpty { "zzz" }).lowercase(Locale.ROOT) }.thenBy { it.title.lowercase(Locale.ROOT) }
            )
            SortKey.RELEASE_DATE -> tracks.sortedWith(
                compareByDescending<Track> { parseDateMillis(it.releaseDate) }.thenBy { it.title.lowercase(Locale.ROOT) }
            )
            SortKey.DURATION -> tracks.sortedByDescending { it.durationSec }
            SortKey.RELEVANCE -> tracks.sortedWith(
                compareByDescending<Track> { matchesQueryRelevance(it, query) }.thenBy { it.title.lowercase(Locale.ROOT) }
            )
        }
    }

    private fun parseDateMillis(value: String): Long {
        if (value.isEmpty()) return 0L
        return try {
            val datePart = value.take(10)
            if (datePart.length == 10) {
                val parts = datePart.split("-")
                if (parts.size == 3) {
                    val year = parts[0].toIntOrNull() ?: return 0L
                    val month = parts[1].toIntOrNull() ?: return 0L
                    val day = parts[2].toIntOrNull() ?: return 0L
                    return java.util.GregorianCalendar(year, month - 1, day).timeInMillis
                }
            }
            0L
        } catch (_: Exception) {
            0L
        }
    }

    fun formatDuration(seconds: Int): String {
        if (seconds <= 0) return "--:--"
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return if (h > 0) {
            String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%d:%02d", m, s)
        }
    }

    fun formatBytes(bytes: Long?): String {
        if (bytes == null || bytes <= 0) return "—"
        val units = arrayOf("B", "KB", "MB", "GB")
        var value = bytes.toDouble()
        var index = 0
        while (value >= 1024 && index < units.size - 1) {
            value /= 1024
            index += 1
        }
        return if (value >= 100 || index == 0) {
            "${Math.round(value)} ${units[index]}"
        } else {
            String.format(Locale.US, "%.1f %s", value, units[index])
        }
    }

    fun formatYear(dateStr: String): String =
        Regex("\\b(19|20)\\d{2}\\b").find(dateStr)?.value ?: ""

    fun sanitizeFilename(raw: String): String =
        raw.ifBlank { "sikoro-track" }
            .replace(Regex("[<>:\"/\\\\|?*\\u0000-\\u001f]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(110)
            .ifEmpty { "sikoro-track" }
}
