package com.sikoro.videomusicdownloader

import com.sikoro.videomusicdownloader.logic.SearchCache
import com.sikoro.videomusicdownloader.logic.SearchEngine
import com.sikoro.videomusicdownloader.logic.SearchQuery
import com.sikoro.videomusicdownloader.model.AvailabilityFilter
import com.sikoro.videomusicdownloader.model.DownloadAvailability
import com.sikoro.videomusicdownloader.model.FormatOption
import com.sikoro.videomusicdownloader.model.KindFilter
import com.sikoro.videomusicdownloader.model.MediaFormat
import com.sikoro.videomusicdownloader.model.MediaKind
import com.sikoro.videomusicdownloader.model.OptionKind
import com.sikoro.videomusicdownloader.model.ProviderId
import com.sikoro.videomusicdownloader.model.SearchFilters
import com.sikoro.videomusicdownloader.model.SortKey
import com.sikoro.videomusicdownloader.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchEngineTest {

    private fun makeTrack(overrides: Track): Track {
        val base = overrides.copy(
            canonicalKey = overrides.canonicalKey.ifEmpty { SearchEngine.buildCanonicalKey(overrides) }
        )
        return base
    }

    private fun baseTrack(
        id: String,
        title: String = "Kazet",
        artist: String = "Mahlathini & The Mahotella Queens",
        album: String = "Paris-Soweto",
        durationSec: Int = 338,
        releaseDate: String = "1989-01-01",
        kind: MediaKind = MediaKind.SONG,
        primarySource: ProviderId = ProviderId.DEEZER,
        availability: DownloadAvailability = DownloadAvailability.AUTHORIZED_PREVIEW,
        sources: List<ProviderId> = listOf(primarySource),
        options: List<FormatOption> = emptyList(),
        artworkUrl: String = "",
        previewUrl: String? = null
    ) = makeTrack(
        Track(
            id = id,
            title = title,
            artist = artist,
            album = album,
            genre = "Mbaqanga",
            releaseDate = releaseDate,
            durationSec = durationSec,
            artworkUrl = artworkUrl,
            kind = kind,
            primarySource = primarySource,
            sources = sources,
            availability = availability,
            downloadOptions = options,
            previewUrl = previewUrl,
            classification = com.sikoro.videomusicdownloader.model.ClassificationStatus.CONFIRMED_MUSIC
        )
    )

    @Test
    fun extractsFeaturedArtistsFromTitleAndArtistFields() {
        val featured = SearchEngine.extractFeaturedArtists(
            "Yebo! (feat. Mahlathini and the Mahotella Queens)",
            "Art of Noise"
        )
        assertTrue(featured.any { it.contains("Mahlathini") })
    }

    @Test
    fun deduplicatesIdenticalTracksAcrossDeezerItunesAndMusicBrainzAndMergesMetadata() {
        val deezer = baseTrack(
            id = "dz-1",
            title = "Kazet",
            album = "Paris – Soweto",
            durationSec = 338,
            artworkUrl = "https://example.com/art.jpg",
            previewUrl = "https://cdns-preview.dzcdn.net/kazet.mp3",
            primarySource = ProviderId.DEEZER,
            sources = listOf(ProviderId.DEEZER)
        )
        val mb = baseTrack(
            id = "mb-1",
            title = "Kazet (Remastered)",
            artist = "Mahlathini and the Mahotella Queens",
            album = "Unknown Album",
            durationSec = 340,
            primarySource = ProviderId.MUSICBRAINZ,
            sources = listOf(ProviderId.MUSICBRAINZ),
            availability = DownloadAvailability.METADATA_ONLY
        )
        val distinct = baseTrack(
            id = "dz-2",
            title = "Awuthule Kancane",
            durationSec = 265,
            primarySource = ProviderId.ITUNES,
            sources = listOf(ProviderId.ITUNES)
        )

        val (tracks, duplicatesRemoved) = SearchEngine.deduplicateTracks(listOf(deezer, mb, distinct))
        assertEquals(2, tracks.size)
        assertEquals(1, duplicatesRemoved)
        val merged = tracks.firstOrNull { it.title.contains("Kazet") }
        assertNotNull(merged)
        assertTrue(merged!!.sources.contains(ProviderId.DEEZER))
        assertTrue(merged.sources.contains(ProviderId.MUSICBRAINZ))
        assertEquals("https://example.com/art.jpg", merged.artworkUrl)
    }

    @Test
    fun filtersAndSortsTracksAccurately() {
        val tracks = listOf(
            baseTrack(id = "1", title = "Sihambile", artist = "Mahlathini", album = "Rhythm Riot", releaseDate = "1999-08-26", durationSec = 305, kind = MediaKind.SONG),
            baseTrack(id = "2", title = "Awuthule Kancane", artist = "Mahlathini", album = "Paris-Soweto", releaseDate = "1989-01-01", durationSec = 265, kind = MediaKind.SONG),
            baseTrack(
                id = "3",
                title = "Kazet (Live Video)",
                artist = "Mahlathini",
                album = "INA Archive",
                releaseDate = "2014-06-23",
                durationSec = 215,
                kind = MediaKind.MUSIC_VIDEO,
                availability = DownloadAvailability.FREE_FULL_VIDEO,
                options = listOf(
                    FormatOption(
                        id = "vid-360",
                        kind = OptionKind.VIDEO,
                        format = MediaFormat.MP4,
                        qualityLabel = "360p MP4",
                        resolutionHeight = 360,
                        isPreviewOnly = false,
                        url = "https://archive.org/download/youtube-g2TZdD83nk0/g2TZdD83nk0.mp4",
                        filename = "Kazet.mp4",
                        licenseNote = "Internet Archive stream"
                    )
                )
            )
        )

        assertEquals("Awuthule Kancane", SearchEngine.sortTracks(tracks, SortKey.TITLE).first().title)
        assertEquals("3", SearchEngine.sortTracks(tracks, SortKey.RELEASE_DATE).first().id)

        val videosOnly = SearchEngine.filterTracks(
            tracks,
            SearchFilters(
                kind = KindFilter.MUSIC_VIDEO,
                availability = AvailabilityFilter.DOWNLOADABLE_VIDEO
            )
        )
        assertEquals(1, videosOnly.size)
        assertEquals("3", videosOnly[0].id)
    }

    @Test
    fun formatsDurationsBytesAndSanitizesFilenamesSafely() {
        assertEquals("3:35", SearchEngine.formatDuration(215))
        assertEquals("1:01:01", SearchEngine.formatDuration(3661))
        assertEquals("--:--", SearchEngine.formatDuration(0))
        assertEquals("20.3 MB", SearchEngine.formatBytes(21257466))
        assertEquals("Mahlathini Kazet Live", SearchEngine.sanitizeFilename("Mahlathini: \"Kazet\" / Live?"))
    }

    // ---- Search query handling ----

    @Test
    fun cleansAndTruncatesSearchQueries() {
        assertEquals("Mahlathini queens", SearchQuery.clean("  Mahlathini   queens  "))
        assertEquals("", SearchQuery.clean(null))
        assertEquals("", SearchQuery.clean("   "))
        assertEquals(SearchQuery.MAX_QUERY_LENGTH, SearchQuery.clean("a".repeat(300)).length)
        assertTrue(SearchQuery.isValid("  miriam makeba "))
        assertFalse(SearchQuery.isValid("   "))
    }

    @Test
    fun clampsSearchPagesToOneThroughFifteen() {
        assertEquals(1, SearchQuery.page(null))
        assertEquals(1, SearchQuery.page(0))
        assertEquals(1, SearchQuery.page(-4))
        assertEquals(7, SearchQuery.page(7))
        assertEquals(15, SearchQuery.page(99))
    }

    @Test
    fun buildsStableCacheKeysIndependentOfSourceOrderAndCase() {
        val first = SearchQuery.cacheKey("  Mahlathini ", 2, listOf(ProviderId.DEEZER, ProviderId.ITUNES))
        val second = SearchQuery.cacheKey("mahlathini", 2, listOf(ProviderId.ITUNES, ProviderId.DEEZER))
        assertEquals(first, second)
        assertEquals("mahlathini::p2::deezer,itunes", first)
        assertFalse(first == SearchQuery.cacheKey("mahlathini", 3, listOf(ProviderId.DEEZER, ProviderId.ITUNES)))
    }

    @Test
    fun sanitizesArchiveLuceneQueries() {
        val query = SearchQuery.archiveLuceneQuery("Mahlathini (live) [1964]")
        assertEquals(
            "(title:(Mahlathini live 1964) OR creator:(Mahlathini live 1964) OR subject:(Mahlathini live 1964)) AND mediatype:(audio OR movies)",
            query
        )
    }

    @Test
    fun keepsFirstProviderInFixedOrderAndRemovesDuplicateSongs() {
        val deezer = baseTrack(id = "dz", primarySource = ProviderId.DEEZER)
        val archive = baseTrack(id = "ia", primarySource = ProviderId.ARCHIVE)
        val (tracks, removed) = SearchEngine.deduplicateByProviderOrder(
            listOf(archive, deezer),
            listOf(ProviderId.DEEZER, ProviderId.ARCHIVE)
        )
        assertEquals(1, tracks.size)
        assertEquals(ProviderId.DEEZER, tracks[0].primarySource)
        assertEquals(1, removed)
    }

    @Test
    fun providerOrderDedupMergesFullDownloadFromLaterProvider() {
        val previewOption = FormatOption(
            id = "preview",
            kind = OptionKind.AUDIO,
            format = MediaFormat.MP3,
            qualityLabel = "MP3 Preview",
            isPreviewOnly = true,
            url = "https://example.com/preview.mp3",
            filename = "preview.mp3",
            licenseNote = "preview"
        )
        val fullOption = FormatOption(
            id = "full",
            kind = OptionKind.AUDIO,
            format = MediaFormat.MP3,
            qualityLabel = "128kbps MP3",
            isPreviewOnly = false,
            url = "https://example.com/full.mp3",
            filename = "full.mp3",
            licenseNote = "full"
        )
        val deezer = baseTrack(
            id = "dz",
            primarySource = ProviderId.DEEZER,
            availability = DownloadAvailability.AUTHORIZED_PREVIEW,
            options = listOf(previewOption)
        )
        val archive = baseTrack(
            id = "ia",
            primarySource = ProviderId.ARCHIVE,
            availability = DownloadAvailability.FREE_FULL_AUDIO,
            options = listOf(fullOption)
        )
        val (tracks, removed) = SearchEngine.deduplicateByProviderOrder(
            listOf(archive, deezer),
            listOf(ProviderId.DEEZER, ProviderId.ARCHIVE)
        )
        assertEquals(1, tracks.size)
        assertEquals(ProviderId.DEEZER, tracks[0].primarySource)
        assertTrue(tracks[0].downloadOptions.any { !it.isPreviewOnly && it.url == "https://example.com/full.mp3" })
        assertEquals(1, removed)
    }

    @Test
    fun searchCacheExpiresEntriesAfterTtl() {
        val cache = SearchCache(ttlMillis = 1000L, maxEntries = 2)
        cache.set("a", "value-a", now = 0L)
        assertEquals("value-a", cache.get<String>("a", now = 500L))
        assertNull(cache.get<String>("a", now = 1500L))
        cache.set("b", "b", now = 0L)
        cache.set("c", "c", now = 0L)
        cache.set("d", "d", now = 0L)
        assertEquals(2, cache.size())
    }
}
