package com.sikoro.videomusicdownloader.logic

import com.sikoro.videomusicdownloader.model.AppSettings
import com.sikoro.videomusicdownloader.model.FormatOption
import com.sikoro.videomusicdownloader.model.Track

/** Pure helpers for choosing a real full-track download instead of a 30-second preview. */
object DownloadSelection {
    fun fullDownloadOptions(track: Track): List<FormatOption> =
        track.downloadOptions.filter { !it.isPreviewOnly && it.url.isNotBlank() }

    fun fullOptions(track: Track): List<FormatOption> = fullDownloadOptions(track)

    fun hasFullDownload(track: Track): Boolean = fullDownloadOptions(track).isNotEmpty()

    fun isPreviewOnly(option: FormatOption): Boolean = option.isPreviewOnly

    fun isFullDownload(option: FormatOption): Boolean = !option.isPreviewOnly

    fun selectFullDownloadOption(track: Track, settings: AppSettings? = null): FormatOption? {
        val full = fullDownloadOptions(track)
        if (full.isEmpty()) return null
        return full.first()
    }

    fun chooseFullDownloadOption(track: Track, settings: AppSettings? = null): FormatOption? =
        selectFullDownloadOption(track, settings)

    fun fullDownloadOption(track: Track, settings: AppSettings? = null): FormatOption? =
        selectFullDownloadOption(track, settings)
}

fun com.sikoro.videomusicdownloader.logic.SearchEngine.fullDownloadOptions(track: Track): List<FormatOption> =
    DownloadSelection.fullDownloadOptions(track)

fun com.sikoro.videomusicdownloader.logic.SearchEngine.selectFullDownloadOption(
    track: Track,
    settings: AppSettings? = null
): FormatOption? = DownloadSelection.selectFullDownloadOption(track, settings)