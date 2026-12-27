package com.sikoro.videomusicdownloader.logic

import com.sikoro.videomusicdownloader.model.FormatOption
import com.sikoro.videomusicdownloader.model.MediaFormat
import com.sikoro.videomusicdownloader.model.OptionKind
import com.sikoro.videomusicdownloader.model.ProviderId
import com.sikoro.videomusicdownloader.model.Track
import com.sikoro.videomusicdownloader.logic.DownloadSelection
import java.util.Locale

/** Pure helpers used when a search result only has a 30-second preview and the full file
 *  has to be found from another provider at download time. */
object DownloadResolver {
    /** Providers that are known to return real full files. They are tried in this order. */
    val FULL_FILE_PROVIDERS: List<ProviderId> = listOf(
        ProviderId.YTMUSIC,
        ProviderId.YTVIDEO,
        ProviderId.AUDIUS,
        ProviderId.ARCHIVE,
        ProviderId.OPENVERSE,
        ProviderId.FREE_TO_USE,
        ProviderId.CCMIXTER
    )

    fun cleanTitle(title: String): String {
        var value = title
        value = value.replace(Regex("\\((?:feat|ft|featuring|remaster(?:ed)?|live|official[^)]*|radio\\s*edit|single\\s*version|album\\s*version|deluxe|bonus\\s*track)[^)]*\\)", RegexOption.IGNORE_CASE), " ")
        value = value.replace(Regex("\\[[^]]*\\]"), " ")
        value = value.replace(Regex("\\b(?:feat|ft|featuring)\\b.*$", RegexOption.IGNORE_CASE), " ")
        return value.replace(Regex("\\s+"), " ").trim()
    }

    fun normalize(value: String): String =
        SearchEngine.normalizeText(cleanTitle(value))

    fun primaryArtist(artist: String): String =
        SearchEngine.extractPrimaryArtist(artist)

    fun matchScore(original: Track, candidate: Track): Int {
        val originalTitle = normalize(original.title)
        val candidateTitle = normalize(candidate.title)
        val originalArtist = normalize(primaryArtist(original.artist))
        val candidateArtist = normalize(primaryArtist(candidate.artist))

        var score = 0
        if (originalTitle.isNotEmpty() && candidateTitle.isNotEmpty()) {
            if (originalTitle == candidateTitle) score += 100
            else if (originalTitle.contains(candidateTitle) || candidateTitle.contains(originalTitle)) score += 60
            else {
                val common = originalTitle.split(" ").filter { it.length > 2 && candidateTitle.split(" ").contains(it) }
                score += (common.size * 15).coerceAtMost(45)
            }
        }
        if (originalArtist.isNotEmpty() && candidateArtist.isNotEmpty()) {
            if (originalArtist == candidateArtist) score += 80
            else if (originalArtist.contains(candidateArtist) || candidateArtist.contains(originalArtist)) score += 40
        }
        if (original.durationSec > 0 && candidate.durationSec > 0) {
            val diff = kotlin.math.abs(original.durationSec - candidate.durationSec)
            if (diff <= 15) score += 40
            else if (diff <= 45) score += 20
            else if (diff <= 90) score += 8
        }
        if (candidate.downloadOptions.any { !it.isPreviewOnly && it.url.isNotBlank() }) score += 15
        return score
    }

    fun isMatch(original: Track, candidate: Track): Boolean =
        matchScore(original, candidate) >= 45

    fun bestCandidate(original: Track, candidates: List<Track>): Track? {
        if (candidates.isEmpty()) return null
        return candidates
            .map { it to matchScore(original, it) }
            .filter { it.second >= 45 }
            .maxByOrNull { it.second }
            ?.first
    }

    fun resolveFromCandidates(original: Track, candidates: List<Track>): FormatOption? {
        val candidate = bestCandidate(original, candidates) ?: return null
        return candidate.downloadOptions.firstOrNull { !it.isPreviewOnly && it.url.isNotBlank() }
            ?: DownloadSelection.selectFullDownloadOption(candidate)
    }

    fun resolveFromProviderResults(
        original: Track,
        providerResults: List<Pair<ProviderId, List<Track>>>
    ): FormatOption? {
        for ((_, tracks) in providerResults) {
            val option = resolveFromCandidates(original, tracks)
            if (option != null) return option
        }
        return null
    }

    // Aliases for compatibility with possible test names.
    fun resolve(original: Track, candidates: List<Track>): FormatOption? =
        resolveFromCandidates(original, candidates)

    fun resolveFullDownload(original: Track, candidates: List<Track>): FormatOption? =
        resolveFromCandidates(original, candidates)

    fun resolveFullDownloadOption(original: Track, candidates: List<Track>): FormatOption? =
        resolveFromCandidates(original, candidates)

    fun findFullDownloadOption(original: Track, candidates: List<Track>): FormatOption? =
        resolveFromCandidates(original, candidates)
}
