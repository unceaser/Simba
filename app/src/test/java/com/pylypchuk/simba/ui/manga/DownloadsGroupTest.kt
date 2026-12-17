package com.pylypchuk.simba.ui.manga

import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadsGroupTest {
    @Test fun countsDownloadedChaptersPerTitle() {
        val keys = setOf("m1/a", "m1/b", "m2/a", "m3/x")
        assertEquals(mapOf("m1" to 2, "m2" to 1, "m3" to 1), groupDownloads(keys))
        assertEquals(emptyMap<String, Int>(), groupDownloads(emptySet()))
    }
}
