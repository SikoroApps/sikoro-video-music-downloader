package com.sikoro.videomusicdownloader

import com.sikoro.videomusicdownloader.logic.DownloadResolver
import com.sikoro.videomusicdownloader.model.FormatOption
import com.sikoro.videomusicdownloader.model.MediaFormat
import com.sikoro.videomusicdownloader.model.OptionKind
import com.sikoro.videomusicdownloader.model.ProviderId
import com.sikoro.videomusicdownloader.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadResolverTest {
    private fun fullOption(url: String) = FormatOption(
        id = "full",
        kind = OptionKind.AUDIO,
        format = MediaFormat.MP3,
        qualityLabel = "128kbps MP3",
        isPreviewOnly = false,
        url = url,
        filename = "full.mp3",
        licenseNote = "full"
    )

    private fun previewTrack() = Track(
        id = "dz-1",
        title = "Asambeni Washesha",
        artist = "Mcabangeleni",
        primarySource = ProviderId.DEEZER
    )

    @Test
    fun cleanTitleStripsFeaturedAndOfficialDecorators() {
        assertEquals("Asambeni Washesha", DownloadResolver.cleanTitle("Asambeni Washesha (feat. Someone) (Official Video)"))
    }

    @Test
    fun resolveFromCandidatesFindsFullUrlNotPreviewUrl() {
        val original = previewTrack()
        val candidate = Track(
            id = "yt-1",
            title = "Asambeni",
            artist = "Mcabangeleni",
            primarySource = ProviderId.YTMUSIC,
            downloadOptions = listOf(fullOption("https://example.com/full.mp3"))
        )
        val resolved = DownloadResolver.resolveFromCandidates(original, listOf(candidate))
        assertNotNull(resolved)
        assertEquals("https://example.com/full.mp3", resolved?.url)
        assertEquals(false, resolved?.isPreviewOnly)
    }

    @Test
    fun resolveTriesProvidersInOrderAndUsesFirstMatch() {
        val original = previewTrack()
        val firstProviderTrack = Track(
            id = "audius-1",
            title = "No match here",
            artist = "Someone else",
            primarySource = ProviderId.AUDIUS,
            downloadOptions = listOf(fullOption("https://example.com/wrong.mp3"))
        )
        val secondProviderTrack = Track(
            id = "archive-1",
            title = "Asambeni",
            artist = "Mcabangeleni",
            primarySource = ProviderId.ARCHIVE,
            downloadOptions = listOf(fullOption("https://example.com/right.mp3"))
        )
        val resolved = DownloadResolver.resolveFromProviderResults(
            original,
            listOf(
                ProviderId.AUDIUS to listOf(firstProviderTrack),
                ProviderId.ARCHIVE to listOf(secondProviderTrack)
            )
        )
        assertEquals("https://example.com/right.mp3", resolved?.url)
    }

    @Test
    fun resolveReturnsNullWhenNoProviderHasMatch() {
        val original = previewTrack()
        val candidate = Track(
            id = "x-1",
            title = "Completely different",
            artist = "Nobody",
            primarySource = ProviderId.OPENVERSE,
            downloadOptions = listOf(fullOption("https://example.com/other.mp3"))
        )
        assertNull(DownloadResolver.resolveFromCandidates(original, listOf(candidate)))
    }

    @Test
    fun normalizeNumberWordsMatchesDigitsAndWords() {
        assertEquals("jackpot 15000", DownloadResolver.normalizeNumberWords("Jackpot 15,000"))
        assertEquals("jackpot 15000", DownloadResolver.normalizeNumberWords("Jackpot Fifteen Thousand"))
        assertEquals("1", DownloadResolver.normalizeNumberWords("One"))
    }

    @Test
    fun digitAndWordTitlesMatch() {
        val original = Track(
            id = "dz-2",
            title = "Jackpot 15,000",
            artist = "Jerry Mhlanganyelwa",
            primarySource = ProviderId.DEEZER
        )
        val candidate = Track(
            id = "yt-2",
            title = "Jack Pot Fifteen Thousand",
            artist = "Jerry Mhlanga",
            primarySource = ProviderId.YTMUSIC,
            downloadOptions = listOf(fullOption("https://example.com/full.mp3"))
        )
        assertTrue(DownloadResolver.matchScore(original, candidate) >= 45)
        assertNotNull(DownloadResolver.resolveFromCandidates(original, listOf(candidate)))
    }

    @Test
    fun durationSanityRejectsShortClip() {
        assertFalse(DownloadResolver.isDurationCompatible(141, 30))
        assertTrue(DownloadResolver.isDurationCompatible(141, 138))
        assertTrue(DownloadResolver.isDurationCompatible(0, 30))
    }

    @Test
    fun queryFormsIncludeCleanedAndTitleOnly() {
        val original = Track(
            id = "dz-3",
            title = "Jackpot 15,000",
            artist = "Jerry Mhlanganyelwa",
            primarySource = ProviderId.DEEZER,
            durationSec = 141
        )
        val forms = DownloadResolver.queryForms(original)
        assertTrue(forms.contains("Jackpot 15,000"))
        assertTrue(forms.any { it.contains("Jerry Mhlanganyelwa") })
    }
}
