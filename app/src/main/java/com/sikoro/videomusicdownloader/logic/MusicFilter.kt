package com.sikoro.videomusicdownloader.logic

import com.sikoro.videomusicdownloader.model.ClassificationStatus
import com.sikoro.videomusicdownloader.model.MediaKind
import com.sikoro.videomusicdownloader.model.ProviderId

data class ClassifiableItem(
    val title: String,
    val artist: String = "",
    val album: String = "",
    val genre: String = "",
    val description: String = "",
    val collection: String = "",
    val source: ProviderId,
    val durationSec: Int = 0,
    val mediaKind: MediaKind = MediaKind.SONG,
    val hasExplicitMusicCategory: Boolean = false
)

data class ClassificationResult(
    val status: ClassificationStatus,
    val reasons: List<String>,
    val score: Int
)

/**
 * Port of the web app's music-only filter. Spoken word, podcasts, interviews,
 * sermons, audiobooks, news and similar recordings are excluded or marked uncertain.
 */
object MusicFilter {

    private val strongNonMusicPatterns: List<Pair<Regex, String>> = listOf(
        Regex("\\b(interview|interviews|entretien|entrevue|q\\s*&\\s*a|press\\s+conference|press\\s+briefing)\\b", RegexOption.IGNORE_CASE) to "Interview or press Q&A",
        Regex("\\b(podcast|podcasts|episode\\s*#?\\d+|ep\\.?\\s*\\d{1,4}\\b|talk\\s*show|radio\\s+show|call[\\s-]*in\\s+show)\\b", RegexOption.IGNORE_CASE) to "Podcast or talk show",
        Regex("\\b(sermon|sermons|homily|bible\\s+study|sunday\\s+message|devotional|preaching|ministry\\s+message|pastor\\s+\\w+.*message)\\b", RegexOption.IGNORE_CASE) to "Sermon or spoken religious teaching",
        Regex("\\b(audiobook|audio\\s+book|unabridged|chapter\\s+\\d+|read\\s+by\\s+[a-z]+|narrated\\s+by)\\b", RegexOption.IGNORE_CASE) to "Audiobook or narrated chapter",
        Regex("\\b(speech|speeches|keynote|lecture|commencement\\s+address|inaugural\\s+address|discours|conf[ée]rence|ted\\s*talk|address\\s+to\\s+the)\\b", RegexOption.IGNORE_CASE) to "Speech or lecture",
        Regex("\\b(spoken[\\s-]*word|poetry\\s+reading|book\\s+reading|monologue|commentary\\s+track|director'?s?\\s+commentary)\\b", RegexOption.IGNORE_CASE) to "Spoken-word or commentary",
        Regex("\\b(news\\s+report|news\\s+broadcast|evening\\s+news|breaking\\s+news|morning\\s+edition|newscast|daily\\s+briefing|headlines)\\b", RegexOption.IGNORE_CASE) to "News broadcast",
        Regex("\\b(documentary|panel\\s+discussion|roundtable|debate|fireside\\s+chat|oral\\s+history|town\\s+hall|conversation\\s+with)\\b", RegexOption.IGNORE_CASE) to "Documentary, debate, or conversation",
        Regex("\\b(voice\\s+memo|voice\\s+recording|field\\s+recording\\s+of\\s+conversation|dictation|meeting\\s+recording|webinar)\\b", RegexOption.IGNORE_CASE) to "Voice or meeting recording",
        Regex("\\b(full\\s+episode|live\\s+qa|behind\\s+the\\s+scenes\\s+talk|making\\s+of\\s+documentary|trailer\\b)\\b", RegexOption.IGNORE_CASE) to "Non-music episode or trailer"
    )

    private val nonMusicGenres = listOf(
        "spoken word", "podcast", "podcasts", "audiobook", "audiobooks", "comedy", "news",
        "politics", "religion & spirituality", "speech", "speeches", "lecture", "lectures",
        "education", "talk", "radio", "documentary", "interview", "non-fiction", "self-help",
        "business", "technology", "sports talk", "books & spoken"
    )

    private val nonMusicCollections = listOf(
        "librivox", "podcasts", "oldtimeradio", "newsandpublicaffairs", "speeches", "sermons",
        "opensource_movies", "tvnews", "cspan", "democracy_now", "npr", "spoken", "radio", "audiobooks"
    )

    private val musicCollections = listOf(
        "etree", "audio_music", "opensource_audio", "jamendo", "netlabels", "78rpm",
        "georgeblood", "musicvideos", "live_music", "freemusicarchive"
    )

    private val musicGenreHints = listOf(
        "music", "pop", "rock", "jazz", "blues", "soul", "funk", "r&b", "hip-hop", "rap",
        "gospel", "afrobeat", "afropop", "african", "world", "worldwide", "mbaqanga",
        "maskandi", "kwaito", "amapiano", "reggae", "folk", "classical", "electronic",
        "dance", "house", "country", "latin", "metal", "punk", "indie", "alternative",
        "singer/songwriter", "soundtrack", "choral", "vocal", "instrumental", "acoustic",
        "oldies", "disco", "ska", "highlife", "kwela", "isicathamiya", "mbube"
    )

    private fun isExplicitlyMusicSource(source: ProviderId): Boolean =
        source == ProviderId.ITUNES || source == ProviderId.ITUNES_VIDEO ||
            source == ProviderId.DEEZER || source == ProviderId.MUSICBRAINZ ||
            source == ProviderId.AUDIUS || source == ProviderId.YTMUSIC ||
            source == ProviderId.YTVIDEO || source == ProviderId.FREE_TO_USE ||
            source == ProviderId.CCMIXTER || source == ProviderId.AUDIOMACK ||
            source == ProviderId.SPOTIFY || source == ProviderId.AMAZON_MUSIC

    fun classifyMusicItem(item: ClassifiableItem): ClassificationResult {
        val title = item.title.trim()
        val artist = item.artist.trim()
        val album = item.album.trim()
        val genre = item.genre.trim().lowercase()
        val collection = item.collection.trim().lowercase()
        val description = item.description.trim()

        val reasons = mutableListOf<String>()
        var score = 0

        if (isExplicitlyMusicSource(item.source)) score += 3
        if (item.hasExplicitMusicCategory) score += 2

        if (genre.isNotEmpty()) {
            val matchedNonMusicGenre = nonMusicGenres.firstOrNull { genre == it || genre.contains(it) }
            if (matchedNonMusicGenre != null) {
                val isMusicException = matchedNonMusicGenre == "religion & spirituality" &&
                    Regex("\\b(gospel|music|praise|worship|hymn|choral)\\b", RegexOption.IGNORE_CASE)
                        .containsMatchIn("$genre $title $album")
                if (!isMusicException) {
                    score -= 6
                    reasons.add("Non-music genre: $matchedNonMusicGenre")
                }
            } else if (musicGenreHints.any { genre.contains(it) }) {
                score += 2
            }
        }

        if (collection.isNotEmpty()) {
            if (nonMusicCollections.any { collection.contains(it) }) {
                score -= 5
                reasons.add("Non-music collection: $collection")
            }
            if (musicCollections.any { collection.contains(it) }) {
                score += 2
            }
        }

        val titleAlbumText = "$title — $album"
        for ((regex, reason) in strongNonMusicPatterns) {
            if (regex.containsMatchIn(titleAlbumText)) {
                score -= if (isExplicitlyMusicSource(item.source)) 4 else 6
                reasons.add(reason)
            }
        }

        if (item.source == ProviderId.ARCHIVE) {
            val archiveText = "$title $artist ${description.take(300)}"
            if (Regex("\\b(interview|entretien|discours|sermon|podcast|audiobook|news\\s+broadcast|documentaire|talk\\s+show)\\b", RegexOption.IGNORE_CASE)
                    .containsMatchIn(archiveText)
            ) {
                score -= 5
                reasons.add("Interview, speech, or spoken recording in archive metadata")
            }
            if (item.durationSec > 2400 &&
                Regex("\\b(fm|radio|mix|show|episode|podcast|broadcast)\\b", RegexOption.IGNORE_CASE).containsMatchIn(archiveText)
            ) {
                score -= 3
                reasons.add("Extended radio broadcast or DJ mix rather than an individual song")
            }
            if (!Regex("\\b(song|music|album|live|concert|lp|ep|track|single|band|orchestra|queens|mbaqanga|jazz|blues|rock|pop|soul|folk|gospel|choir|singers|ina\\s+arditube|video\\s+clip|clip|official)\\b", RegexOption.IGNORE_CASE)
                    .containsMatchIn("$title $collection $genre ${description.take(200)}")
            ) {
                if (item.durationSec > 1800) {
                    score -= 2
                    reasons.add("Long uncategorized archive recording")
                } else if (score <= 0) {
                    score -= 1
                    reasons.add("Unclear whether recording is music")
                }
            }
            if (Regex("[\"«»][^\"«»]{2,}[\"«»]").containsMatchIn(title) &&
                !Regex("\\b(interview|entretien|discours)\\b", RegexOption.IGNORE_CASE).containsMatchIn(title)
            ) {
                score += 3
            }
        }

        if (Regex("\\b(ordinary\\s+conversation|full\\s+interview|audio\\s+interview|news\\s+clip|sermon\\s+part)\\b", RegexOption.IGNORE_CASE)
                .containsMatchIn("$title ${description.take(200)}")
        ) {
            score -= 6
            reasons.add("Spoken conversation or non-music clip")
        }

        if (isExplicitlyMusicSource(item.source) && item.durationSec in 20..1500) {
            score += 1
        }

        if (item.durationSec in 1..11 &&
            Regex("\\b(intro|skit|interlude|message|hello|announcement)\\b", RegexOption.IGNORE_CASE).containsMatchIn(title)
        ) {
            score -= 4
            reasons.add("Short spoken skit or announcement")
        }

        val uniqueReasons = reasons.distinct()
        return when {
            score <= -2 -> ClassificationResult(
                ClassificationStatus.EXCLUDED_NON_MUSIC,
                uniqueReasons.ifEmpty { listOf("Classified as non-music audio") },
                score
            )
            score < 2 -> ClassificationResult(
                ClassificationStatus.UNCERTAIN,
                uniqueReasons.ifEmpty { listOf("Insufficient music metadata to confirm") },
                score
            )
            else -> ClassificationResult(
                ClassificationStatus.CONFIRMED_MUSIC,
                uniqueReasons.ifEmpty { listOf("Verified music metadata") },
                score
            )
        }
    }
}
