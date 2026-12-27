package com.sikoro.videomusicdownloader.model

enum class ProviderId(val label: String, val shortLabel: String) {
    DEEZER("Deezer", "Deezer"),
    ITUNES("iTunes Audio", "iTunes"),
    ITUNES_VIDEO("iTunes Video", "iTunes Video"),
    AUDIUS("Audius", "Audius"),
    YTMUSIC("YouTube Music", "YT Music"),
    YTVIDEO("YouTube Video", "YT Video"),
    ARCHIVE("Internet Archive", "Archive.org"),
    OPENVERSE("Openverse Audio", "Openverse"),
    WIKIMEDIA("Wikimedia Commons", "Wikimedia"),
    MUSICBRAINZ("MusicBrainz", "MusicBrainz"),
    FREE_TO_USE("Free To Use", "Free To Use"),
    CCMIXTER("ccMixter", "ccMixter"),
    AUDIOMACK("Audiomack", "Audiomack"),
    SPOTIFY("Spotify", "Spotify"),
    AMAZON_MUSIC("Amazon Music", "Amazon Music"),
    WEB("Open Web", "Web")
}

enum class ClassificationStatus { CONFIRMED_MUSIC, UNCERTAIN, EXCLUDED_NON_MUSIC }

enum class MediaKind { SONG, MUSIC_VIDEO }

enum class DownloadAvailability {
    FREE_FULL_AUDIO,
    FREE_FULL_VIDEO,
    AUTHORIZED_PREVIEW,
    METADATA_ONLY
}

enum class OptionKind { AUDIO, VIDEO }

enum class MediaFormat { MP3, M4A, MP4, OGG }

enum class DownloadStatus { QUEUED, DOWNLOADING, PAUSED, COMPLETED, FAILED, CANCELLED }

data class FormatOption(
    val id: String,
    val kind: OptionKind,
    val format: MediaFormat,
    val qualityLabel: String,
    val bitrateKbps: Int? = null,
    val resolutionHeight: Int? = null,
    val isPreviewOnly: Boolean,
    val url: String,
    val filename: String,
    val sizeBytes: Long? = null,
    val licenseNote: String
)

data class Track(
    val id: String,
    val canonicalKey: String = "",
    val title: String,
    val artist: String,
    val featuredArtists: List<String> = emptyList(),
    val album: String = "",
    val genre: String = "",
    val releaseDate: String = "",
    val durationSec: Int = 0,
    val artworkUrl: String = "",
    val kind: MediaKind = MediaKind.SONG,
    val primarySource: ProviderId,
    val sources: List<ProviderId> = listOf(primarySource),
    val sourceTrackIds: Map<ProviderId, String> = emptyMap(),
    val sourceUrl: String? = null,
    val archiveIdentifier: String? = null,
    val previewUrl: String? = null,
    val previewType: OptionKind? = null,
    val previewDurationSec: Int? = null,
    val availability: DownloadAvailability = DownloadAvailability.METADATA_ONLY,
    val downloadOptions: List<FormatOption> = emptyList(),
    val classification: ClassificationStatus = ClassificationStatus.UNCERTAIN,
    val classificationReasons: List<String> = emptyList(),
    val description: String? = null,
    val collection: String? = null
)

data class ProviderStatus(
    val id: ProviderId,
    val status: String,
    val message: String = "",
    val collected: Int = 0,
    val acceptedMusic: Int = 0,
    val excludedCount: Int = 0,
    val uncertainCount: Int = 0,
    val hasMore: Boolean = false
)

data class SearchResponse(
    val query: String,
    val page: Int,
    val tracks: List<Track>,
    val uncertain: List<Track>,
    val excluded: List<Track>,
    val statuses: List<ProviderStatus>,
    val duplicatesRemoved: Int
)

data class DownloadItem(
    val id: String,
    val trackId: String,
    val title: String,
    val artist: String,
    val album: String,
    val artworkUrl: String,
    val source: ProviderId,
    val option: FormatOption,
    val status: DownloadStatus,
    val progressPct: Int = 0,
    val bytesDownloaded: Long = 0,
    val totalBytes: Long? = null,
    val speedBps: Long = 0,
    val startedAt: Long = 0,
    val completedAt: Long? = null,
    val error: String? = null,
    val filePath: String? = null,
    val durationSec: Int = 0
)

data class Playlist(
    val id: String,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
    val tracks: List<Track> = emptyList()
)

data class AppSettings(
    val strictMusicFilter: Boolean = true,
    val showUncertainQueue: Boolean = false,
    val preferredAudioQuality: String = "128kbps_mp3",
    val preferredVideoQuality: String = "360p_mp4",
    val autoPlayNext: Boolean = true,
    val enabledSources: Map<ProviderId, Boolean> = ProviderId.entries.associateWith { true }
)

enum class KindFilter { ALL, SONG, MUSIC_VIDEO }

enum class AvailabilityFilter { ALL, DOWNLOADABLE_AUDIO, DOWNLOADABLE_VIDEO, PREVIEW_ONLY, METADATA_ONLY }

enum class DurationBucket { ALL, SHORT, MEDIUM, LONG }

enum class SortKey { RELEVANCE, TITLE, ARTIST, ALBUM, RELEASE_DATE, DURATION }

data class SearchFilters(
    val kind: KindFilter = KindFilter.ALL,
    val availability: AvailabilityFilter = AvailabilityFilter.ALL,
    val source: ProviderId? = null,
    val genre: String = "",
    val duration: DurationBucket = DurationBucket.ALL,
    val searchWithin: String = ""
)

enum class SearchMode { TITLE, ARTIST, ALBUM }
