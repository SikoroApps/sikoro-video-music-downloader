package com.sikoro.videomusicdownloader

import com.sikoro.videomusicdownloader.logic.DownloadQueue
import com.sikoro.videomusicdownloader.model.DownloadStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadQueueTest {

    @Test
    fun startsAtMostMaxConcurrentInFifoOrder() {
        val queue = DownloadQueue(maxConcurrent = 2)
        assertEquals(listOf("a"), queue.add("a"))
        assertEquals(listOf("b"), queue.add("b"))
        assertTrue(queue.add("c").isEmpty())
        assertTrue(queue.add("d").isEmpty())

        assertEquals(DownloadStatus.DOWNLOADING, queue.status("a"))
        assertEquals(DownloadStatus.DOWNLOADING, queue.status("b"))
        assertEquals(DownloadStatus.QUEUED, queue.status("c"))
        assertEquals(DownloadStatus.QUEUED, queue.status("d"))
        assertEquals(2, queue.activeCount)
        assertEquals(2, queue.queuedCount)
        assertEquals(4, queue.waitingCount)
    }

    @Test
    fun completingAnItemPromotesTheNextQueuedItem() {
        val queue = DownloadQueue(maxConcurrent = 1)
        assertEquals(listOf("a"), queue.add("a"))
        assertTrue(queue.add("b").isEmpty())
        assertEquals(listOf("b"), queue.complete("a"))
        assertEquals(DownloadStatus.COMPLETED, queue.status("a"))
        assertEquals(DownloadStatus.DOWNLOADING, queue.status("b"))
    }

    @Test
    fun failingAnItemFreesASlotForTheNextItem() {
        val queue = DownloadQueue(maxConcurrent = 2)
        queue.add("a")
        queue.add("b")
        queue.add("c")
        assertEquals(listOf("c"), queue.fail("a"))
        assertEquals(DownloadStatus.FAILED, queue.status("a"))
        assertEquals(DownloadStatus.DOWNLOADING, queue.status("c"))
    }

    @Test
    fun cancelAndRetryKeepTheStateMachineConsistent() {
        val queue = DownloadQueue(maxConcurrent = 1)
        queue.add("a")
        queue.add("b")
        assertEquals(DownloadStatus.QUEUED, queue.status("b"))

        val promoted = queue.cancel("a")
        assertEquals(listOf("b"), promoted)
        assertEquals(DownloadStatus.CANCELLED, queue.status("a"))

        // Retry while the only slot is busy stays queued.
        assertTrue(queue.retry("a").isEmpty())
        assertEquals(DownloadStatus.QUEUED, queue.status("a"))

        // Finishing "b" starts the retried "a".
        assertEquals(listOf("a"), queue.complete("b"))
        assertEquals(DownloadStatus.DOWNLOADING, queue.status("a"))
    }

    @Test
    fun retryingAnActiveOrUnknownItemIsSafe() {
        val queue = DownloadQueue(maxConcurrent = 1)
        assertEquals(listOf("unknown"), queue.retry("unknown"))
        assertEquals("unknown", queue.all().keys.first())
        assertTrue(queue.retry("unknown").isEmpty())
    }

    @Test
    fun duplicateAddsAndRemovalsAreIgnored() {
        val queue = DownloadQueue(maxConcurrent = 2)
        assertEquals(listOf("a"), queue.add("a"))
        assertTrue(queue.add("a").isEmpty())
        assertEquals(1, queue.all().size)

        queue.remove("a")
        assertNull(queue.status("a"))
        assertEquals(listOf("a"), queue.add("a"))
    }

    @Test
    fun pauseMarksAnItemPausedAndReleasesTheSlot() {
        val queue = DownloadQueue(maxConcurrent = 1)
        queue.add("a")
        queue.add("b")
        assertEquals(listOf("b"), queue.pause("a"))
        assertEquals(DownloadStatus.PAUSED, queue.status("a"))
        assertEquals(DownloadStatus.DOWNLOADING, queue.status("b"))
        assertEquals(listOf("a"), queue.retry("a").ifEmpty { queue.complete("b") })
    }
}
