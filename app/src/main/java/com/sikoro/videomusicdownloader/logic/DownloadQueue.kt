package com.sikoro.videomusicdownloader.logic

import com.sikoro.videomusicdownloader.model.DownloadStatus

/**
 * Pure download queue state machine. It keeps at most [maxConcurrent] items
 * downloading and promotes queued items in FIFO order whenever a slot frees up.
 * The caller starts the returned ids and reports completion, failure or cancel.
 */
class DownloadQueue(private val maxConcurrent: Int = 2) {
    private val entries = LinkedHashMap<String, DownloadStatus>()

    val activeCount: Int get() = entries.values.count { it == DownloadStatus.DOWNLOADING }
    val queuedCount: Int get() = entries.values.count { it == DownloadStatus.QUEUED }
    val waitingCount: Int get() = queuedCount + activeCount

    fun status(id: String): DownloadStatus? = entries[id]

    fun all(): Map<String, DownloadStatus> = entries.toMap()

    /** Adds an item as queued and returns the ids that may start now. */
    fun add(id: String): List<String> {
        if (entries.containsKey(id)) return emptyList()
        entries[id] = DownloadStatus.QUEUED
        return promote()
    }

    /** Marks a cancelled, failed or paused item as queued again and returns ids to start. */
    fun retry(id: String): List<String> {
        if (!entries.containsKey(id)) {
            entries[id] = DownloadStatus.QUEUED
            return promote()
        }
        val current = entries[id]
        if (current == DownloadStatus.DOWNLOADING) return emptyList()
        entries[id] = DownloadStatus.QUEUED
        return promote()
    }

    fun complete(id: String): List<String> {
        if (!entries.containsKey(id)) return emptyList()
        entries[id] = DownloadStatus.COMPLETED
        return promote()
    }

    fun fail(id: String): List<String> {
        if (!entries.containsKey(id)) return emptyList()
        entries[id] = DownloadStatus.FAILED
        return promote()
    }

    fun cancel(id: String): List<String> {
        if (!entries.containsKey(id)) return emptyList()
        entries[id] = DownloadStatus.CANCELLED
        return promote()
    }

    fun pause(id: String): List<String> {
        if (!entries.containsKey(id)) return emptyList()
        entries[id] = DownloadStatus.PAUSED
        return promote()
    }

    fun remove(id: String) {
        entries.remove(id)
        promote()
    }

    private fun promote(): List<String> {
        if (maxConcurrent <= 0) return emptyList()
        val started = mutableListOf<String>()
        if (activeCount >= maxConcurrent) return started
        for ((id, status) in entries) {
            if (activeCount + started.size >= maxConcurrent) break
            if (status == DownloadStatus.QUEUED) {
                entries[id] = DownloadStatus.DOWNLOADING
                started.add(id)
            }
        }
        return started
    }
}
