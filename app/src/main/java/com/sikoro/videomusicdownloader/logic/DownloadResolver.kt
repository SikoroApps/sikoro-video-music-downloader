package com.sikoro.videomusicdownloader.logic

import com.sikoro.videomusicdownloader.model.FormatOption
import com.sikoro.videomusicdownloader.model.MediaFormat
import com.sikoro.videomusicdownloader.model.OptionKind
import com.sikoro.videomusicdownloader.model.ProviderId
import com.sikoro.videomusicdownloader.model.Track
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
        ProviderId.CCMIXTER,
        ProviderId.AUDIOMACK
    )

    private val unitWords = mapOf(
        "zero" to 0L, "one" to 1L, "two" to 2L, "three" to 3L, "four" to 4L,
        "five" to 5L, "six" to 6L, "seven" to 7L, "eight" to 8L, "nine" to 9L,
        "ten" to 10L, "eleven" to 11L, "twelve" to 12L, "thirteen" to 13L,
        "fourteen" to 14L, "fifteen" to 15L, "sixteen" to 16L, "seventeen" to 17L,
        "eighteen" to 18L, "nineteen" to 19L
    )

    private val tensWords = mapOf(
        "twenty" to 20L, "thirty" to 30L, "forty" to 40L, "fifty" to 50L,
        "sixty" to 60L, "seventy" to 70L, "eighty" to 80L, "ninety" to 90L
    )

    fun cleanTitle(title: String): String {
        var value = title
        value = value.replace(Regex("\\((?:feat|ft|featuring|remaster(?:ed)?|live|official[^)]*|radio\\s*edit|single\\s*version|album\\s*version|deluxe|bonus\\s*track)[^)]*\\)", RegexOption.IGNORE_CASE), " ")
        value = value.replace(Regex("\\[[^]]*\\]"), " ")
        value = value.replace(Regex("\\b(?:feat|ft|featuring)\\b.*$", RegexOption.IGNORE_CASE), " ")
        return value.replace(Regex("\\s+"), " ").trim()
    }

    /** Convert English number words to digits so "Fifteen Thousand" and "15,000" compare equal. */
    fun normalizeNumberWords(value: String): String {
        val tokens = value.lowercase(Locale.ROOT).replace("-", " ").split(Regex("\\s+")).filter { it.isNotBlank() }
        val result = StringBuilder()
        var i = 0
        while (i < tokens.size) {
            val (number, consumed) = parseNumberPhrase(tokens, i)
            if (consumed > 0 && number != null) {
                result.append(number)
                i += consumed
            } else {
                result.append(tokens[i].replace(",", ""))
                i += 1
            }
            result.append(' ')
        }
        return result.toString().replace(Regex("\\s+"), " ").trim()
    }

    private fun parseNumberPhrase(tokens: List<String>, start: Int): Pair<Long?, Int> {
        var total = 0L
        var current = 0L
        var consumed = 0
        var i = start
        while (i < tokens.size) {
            val token = tokens[i].lowercase(Locale.ROOT).replace(",", "")
            when {
                unitWords.containsKey(token) -> {
                    current += unitWords[token] ?: 0L
                    consumed += 1
                    i += 1
                }
                tensWords.containsKey(token) -> {
                    current += tensWords[token] ?: 0L
                    consumed += 1
                    i += 1
                    if (i < tokens.size) {
                        val next = tokens[i].lowercase(Locale.ROOT).replace(",", "")
                        if (unitWords.containsKey(next)) {
                            current += unitWords[next] ?: 0L
                            consumed += 1
                            i += 1
                        }
                    }
                }
                token == "hundred" -> {
                    if (current == 0L) current = 1L
                    current *= 100L
                    consumed += 1
                    i += 1
                }
                token == "thousand" -> {
                    if (current == 0L) current = 1L
                    total += current * 1000L
                    current = 0L
                    consumed += 1
                    i += 1
                }
                token == "million" -> {
                    if (current == 0L) current = 1L
                    total += current * 1000000L
                    current = 0L
                    consumed += 1
                    i += 1
                }
                else -> break
            }
            if (consumed > 0 && i < tokens.size) {
                val next = tokens[i].lowercase(Locale.ROOT).replace(",", "")
                if (!unitWords.containsKey(next) && !tensWords.containsKey(next) &&
                    next != "hundred" && next != "thousand" && next != "million"
                ) break
            }
        }
        if (consumed == 0) return null to 0
        return (total + current) to consumed
    }

    fun normalize(value: String): String =
        normalizeNumberWords(SearchEngine.normalizeText(cleanTitle(value)))

    fun primaryArtist(artist: String): String =
        SearchEngine.extractPrimaryArtist(artist)

    fun collapsed(value: String): String =
        normalize(value).replace(" ", "")

    private fun artistTokens(value: String): List<String> =
        normalize(value).split(" ").filter { it.length >= 3 }

    private fun fuzzyTokenMatch(left: String, right: String): Boolean {
        if (left == right) return true
        if (left.length < 4 || right.length < 4) return false
        return left.startsWith(right) || right.startsWith(left) || left.contains(right) || right.contains(left)
    }

    fun matchScore(original: Track, candidate: Track): Int {
        val originalTitle = normalize(original.title)
        val candidateTitle = normalize(candidate.title)
        val originalArtist = normalize(primaryArtist(original.artist))
        val candidateArtist = normalize(primaryArtist(candidate.artist))

        var score = 0
        if (originalTitle.isNotEmpty() && candidateTitle.isNotEmpty()) {
            if (originalTitle == candidateTitle) score += 100
            else if (collapsed(original.title) == collapsed(candidate.title) && collapsed(original.title).isNotEmpty()) score += 90
            else if (originalTitle.contains(candidateTitle) || candidateTitle.contains(originalTitle)) score += 60
            else {
                val originalTokens = originalTitle.split(" ").filter { it.length > 2 }
                val candidateTokens = candidateTitle.split(" ").filter { it.length > 2 }
                val common = originalTokens.count { ot -> candidateTokens.any { ct -> fuzzyTokenMatch(ot, ct) } }
                score += (common * 15).coerceAtMost(45)
            }
        }
        if (originalArtist.isNotEmpty() && candidateArtist.isNotEmpty()) {
            if (originalArtist == candidateArtist) score += 80
            else {
                val originalTokens = originalArtist.split(" ").filter { it.length >= 3 }
                val candidateTokens = candidateArtist.split(" ").filter { it.length >= 3 }
                val common = originalTokens.count { ot -> candidateTokens.any { ct -> fuzzyTokenMatch(ot, ct) } }
                if (common > 0) score += (common * 25).coerceAtMost(60)
            }
        }
        if (original.durationSec > 0 && candidate.durationSec > 0) {
            val diff = kotlin.math.abs(original.durationSec - candidate.durationSec)
            if (diff <= 20) score += 40
            else if (diff <= 45) score += 20
            else if (diff <= 90) score += 8
        }
        if (candidate.downloadOptions.any { !it.isPreviewOnly && it.url.isNotBlank() }) score += 15
        // Album bonus for accurate matching.
        val originalAlbum = normalize(original.album)
        val candidateAlbum = normalize(candidate.album)
        if (originalAlbum.isNotEmpty() && candidateAlbum.isNotEmpty() &&
            originalAlbum != "single" && originalAlbum != "unknown album" &&
            (originalAlbum == candidateAlbum || originalAlbum.contains(candidateAlbum) || candidateAlbum.contains(originalAlbum))
        ) score += 10
        return score
    }

    fun isMatch(original: Track, candidate: Track): Boolean =
        matchScore(original, candidate) >= 45

    fun isDurationCompatible(originalDurationSec: Int, candidateDurationSec: Int): Boolean {
        if (originalDurationSec <= 0 || candidateDurationSec <= 0) return true
        if (originalDurationSec > 60 && candidateDurationSec < 60) return false
        return kotlin.math.abs(originalDurationSec - candidateDurationSec) <= 30
    }

    fun hasArtistOverlap(original: Track, candidate: Track): Boolean {
        val originalArtist = normalize(primaryArtist(original.artist))
        val candidateArtist = normalize(primaryArtist(candidate.artist))
        if (originalArtist.isBlank() || candidateArtist.isBlank()) return true
        val originalTokens = originalArtist.split(" ").filter { it.length >= 3 }
        val candidateTokens = candidateArtist.split(" ").filter { it.length >= 3 }
        if (originalTokens.isEmpty() || candidateTokens.isEmpty()) return true
        return originalTokens.any { ot -> candidateTokens.any { ct -> fuzzyTokenMatch(ot, ct) } }
    }

    fun hasStrongTitleMatch(original: Track, candidate: Track): Boolean {
        val originalTitle = normalize(original.title)
        val candidateTitle = normalize(candidate.title)
        if (originalTitle.isBlank() || candidateTitle.isBlank()) return false
        if (originalTitle == candidateTitle) return true
        if (collapsed(original.title) == collapsed(candidate.title) && collapsed(original.title).isNotEmpty()) return true
        if (originalTitle.contains(candidateTitle) || candidateTitle.contains(originalTitle)) return true
        val originalTokens = originalTitle.split(" ").filter { it.length > 2 }
        val candidateTokens = candidateTitle.split(" ").filter { it.length > 2 }
        val common = originalTokens.count { ot -> candidateTokens.any { ct -> fuzzyTokenMatch(ot, ct) } }
        return common >= 2 || (originalTokens.size <= 2 && common >= 1)
    }

    fun bestCandidate(original: Track, candidates: List<Track>): Track? {
        if (candidates.isEmpty()) return null
        return candidates
            .filter { isDurationCompatible(original.durationSec, it.durationSec) }
            .filter { hasArtistOverlap(original, it) || hasStrongTitleMatch(original, it) }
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

    fun queryForms(track: Track): List<String> {
        val cleaned = cleanTitle(track.title)
        val artist = track.artist.trim()
        val album = track.album.trim()
        val forms = mutableListOf(
            "$cleaned $artist".trim(),
            cleaned,
            track.title.trim()
        )
        if (album.isNotBlank() && album.lowercase() !in setOf("single", "unknown album", "unknown", "")) {
            forms.add("$cleaned $artist $album".trim())
        }
        return forms.filter { it.isNotBlank() }.distinct()
    }

    /** True when the URL is a known 30-second preview clip. */
    fun isPreviewUrl(url: String): Boolean {
        if (url.isBlank()) return false
        val lower = url.lowercase()
        if (lower.contains("preview")) return true
        if (lower.contains("dzcdn.net") && lower.contains("/preview")) return true
        if (lower.contains("itunes.apple.com") || lower.contains("audio-ssl.itunes") || lower.contains("mzstatic.com") && lower.contains("preview")) return true
        if (lower.contains("cdns-preview")) return true
        return false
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
