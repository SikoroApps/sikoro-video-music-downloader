package com.sikoro.videomusicdownloader

import com.sikoro.videomusicdownloader.logic.UrlEncoding
import org.junit.Assert.assertEquals
import org.junit.Test

class UrlEncodingTest {
    @Test
    fun encodesSpacesAsPercent20AndKeepsPathSlashes() {
        assertEquals(
            "disc1/01.01.%20California%20Dreamin%27.mp3",
            UrlEncoding.encodePath("disc1/01.01. California Dreamin'.mp3")
        )
    }

    @Test
    fun encodesQuerySpacesAsPercent20() {
        assertEquals("Hugh%20Masekela", UrlEncoding.encodeQuery("Hugh Masekela"))
    }
}
