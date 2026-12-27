package com.sikoro.videomusicdownloader

import com.sikoro.videomusicdownloader.logic.DownloadResolver
import com.sikoro.videomusicdownloader.model.FormatOption
import com.sikoro.videomusicdownloader.model.MediaFormat
import com.sikoro.videomusicdownloader.model.OptionKind
import com.sikoro.videomusicdownloader.model.ProviderId
import com.sikoro.videomusicdownloader.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
}
