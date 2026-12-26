package com.sikoro.videomusicdownloader

import com.sikoro.videomusicdownloader.logic.ClassifiableItem
import com.sikoro.videomusicdownloader.logic.MusicFilter
import com.sikoro.videomusicdownloader.model.ClassificationStatus
import com.sikoro.videomusicdownloader.model.MediaKind
import com.sikoro.videomusicdownloader.model.ProviderId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class MusicFilterTest {

    @Test
    fun confirmsRealMahlathiniMusicTracksFromItunesAndDeezer() {
        val itunes = MusicFilter.classifyMusicItem(
            ClassifiableItem(
                title = "Awuthule Kancane",
                artist = "Mahlathini & Mahotella Queens",
                album = "Paris-Soweto",
                genre = "Worldwide",
                source = ProviderId.ITUNES,
                durationSec = 265,
                hasExplicitMusicCategory = true
            )
        )
        assertEquals(ClassificationStatus.CONFIRMED_MUSIC, itunes.status)

        val deezer = MusicFilter.classifyMusicItem(
            ClassifiableItem(
                title = "Yebo! (feat. Mahlathini and the Mahotella Queens)",
                artist = "Art of Noise",
                album = "Below the Waste",
                source = ProviderId.DEEZER,
                durationSec = 431
            )
        )
        assertEquals(ClassificationStatus.CONFIRMED_MUSIC, deezer.status)
    }

    @Test
    fun confirmsArchivedMahlathiniMusicVideoPerformance() {
        val result = MusicFilter.classifyMusicItem(
            ClassifiableItem(
                title = "Simon Mahlathini et les Mahotella Queens \"Kazet\" | INA Arditube",
                artist = "INA Arditube",
                source = ProviderId.ARCHIVE,
                durationSec = 215,
                mediaKind = MediaKind.MUSIC_VIDEO
            )
        )
        assertEquals(ClassificationStatus.CONFIRMED_MUSIC, result.status)
    }

    @Test
    fun excludesRealWorldFrenchInterviewAboutMahlathiniFromInternetArchive() {
        val result = MusicFilter.classifyMusicItem(
            ClassifiableItem(
                title = "Interview du producteur de Simon Mahlathini et des Mahotella Queens - Archive INA",
                artist = "INA Arditube",
                source = ProviderId.ARCHIVE,
                durationSec = 180,
                mediaKind = MediaKind.MUSIC_VIDEO
            )
        )
        assertEquals(ClassificationStatus.EXCLUDED_NON_MUSIC, result.status)
    }

    @Test
    fun excludesSpeechesPodcastsSermonsAudiobooksAndNewsBroadcasts() {
        val samples = listOf(
            ClassifiableItem(title = "Nelson Mandela Inaugural Speech", genre = "Spoken Word", source = ProviderId.ARCHIVE),
            ClassifiableItem(title = "Episode 42: History of Mbaqanga Podcast", genre = "Podcasts", source = ProviderId.ITUNES),
            ClassifiableItem(title = "Sunday Morning Sermon - Walking in Faith", genre = "Religion & Spirituality", source = ProviderId.ARCHIVE),
            ClassifiableItem(title = "The History of Jazz Audiobook Chapter 1", genre = "Audiobooks", source = ProviderId.ARCHIVE),
            ClassifiableItem(title = "Evening News Broadcast - June 12", genre = "News", source = ProviderId.ARCHIVE),
            ClassifiableItem(title = "Panel Discussion & Press Conference", source = ProviderId.ARCHIVE)
        )
        for (sample in samples) {
            val result = MusicFilter.classifyMusicItem(sample)
            assertEquals(
                "Expected ${sample.title} to be excluded",
                ClassificationStatus.EXCLUDED_NON_MUSIC,
                result.status
            )
        }
    }

    @Test
    fun doesNotFalsePositiveExcludeSongsWithNormalMusicWords() {
        val songs = listOf(
            ClassifiableItem(title = "Speechless", artist = "Lady Gaga", album = "The Fame Monster", genre = "Pop", source = ProviderId.ITUNES, durationSec = 270),
            ClassifiableItem(title = "Good News", artist = "Mac Miller", album = "Circles", genre = "Hip-Hop", source = ProviderId.DEEZER, durationSec = 342),
            ClassifiableItem(title = "Talk to Me", artist = "Run the Jewels", album = "RTJ3", genre = "Hip-Hop", source = ProviderId.DEEZER, durationSec = 195)
        )
        for (song in songs) {
            val result = MusicFilter.classifyMusicItem(song)
            assertEquals("Expected ${song.title} to stay confirmed music", ClassificationStatus.CONFIRMED_MUSIC, result.status)
        }
    }

    @Test
    fun flagsExtendedUncategorizedRadioMixesInsteadOfConfirmingAsSongs() {
        val result = MusicFilter.classifyMusicItem(
            ClassifiableItem(
                title = "Gabz FM 96.2 Botswana - 96 Minute Mix - May' 10",
                artist = "Deep House Cat",
                source = ProviderId.ARCHIVE,
                durationSec = 5760
            )
        )
        assertNotEquals(ClassificationStatus.CONFIRMED_MUSIC, result.status)
    }
}
