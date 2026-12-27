package com.sikoro.videomusicdownloader

import com.sikoro.videomusicdownloader.logic.DownloadSelection
import com.sikoro.videomusicdownloader.model.FormatOption
import com.sikoro.videomusicdownloader.model.MediaFormat
import com.sikoro.videomusicdownloader.model.OptionKind
import com.sikoro.videomusicdownloader.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DownloadSelectionTest {
    @Test
    fun selectFullDownloadOptionReturnsFullTrackUrlNotPreviewUrl() {
        val preview = FormatOption(
            id = "preview",
            kind = OptionKind.AUDIO,
            format = MediaFormat.MP3,
            qualityLabel = "MP3 Preview",
            isPreviewOnly = true,
            url = "https://example.com/preview.mp3",
            filename = "preview.mp3",
            licenseNote = "preview"
        )
        val full = FormatOption(
            id = "full",
            kind = OptionKind.AUDIO,
            format = MediaFormat.MP3,
            qualityLabel = "128kbps MP3",
            isPreviewOnly = false,
            url = "https://example.com/full.mp3",
            filename = "full.mp3",
            licenseNote = "full"
        )
        val track = Track(
            id = "track-1",
            title = "Kazet",
            artist = "Mahlathini",
            primarySource = com.sikoro.videomusicdownloader.model.ProviderId.DEEZER,
            downloadOptions = listOf(preview, full)
        )
        val selected = DownloadSelection.selectFullDownloadOption(track)
        assertEquals("https://example.com/full.mp3", selected?.url)
        assertEquals(false, selected?.isPreviewOnly)
    }

    @Test
    fun selectFullDownloadOptionReturnsNullWhenOnlyPreviewExists() {
        val preview = FormatOption(
            id = "preview",
            kind = OptionKind.AUDIO,
            format = MediaFormat.MP3,
            qualityLabel = "MP3 Preview",
            isPreviewOnly = true,
            url = "https://example.com/preview.mp3",
            filename = "preview.mp3",
            licenseNote = "preview"
        )
        val track = Track(
            id = "track-2",
            title = "Kazet",
            artist = "Mahlathini",
            primarySource = com.sikoro.videomusicdownloader.model.ProviderId.DEEZER,
            downloadOptions = listOf(preview)
        )
        assertNull(DownloadSelection.selectFullDownloadOption(track))
    }
}