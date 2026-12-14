package com.pylypchuk.simba.ui.manga

import eu.kanade.tachiyomi.source.model.MangasPage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class CubariSearchTest {
    @Test fun absentTitleIsAnEmptyHistoryResult() = runBlocking {
        val result = searchCubari(" solo leveling ") {
            assertEquals("solo leveling", it)
            throw IllegalArgumentException("Please enter a valid Cubari URL")
        }
        assertTrue(result.mangas.isEmpty())
        assertFalse(result.hasNextPage)
    }

    @Test fun preserveMatchesAndNormalizeDirectLinks() = runBlocking {
        val result = MangasPage(emptyList(), false)
        val url = "https://cubari.moe/read/gist/Series/2/1/"
        assertSame(result, searchCubari("Series") { result })
        assertSame(result, searchCubari(" cubari.moe/read/gist/Series/2/1/ ") {
            assertEquals(url, it)
            result
        })
        for (link in listOf(url, "cubari:gist/Series", "https://imgur.com/a/AbC")) {
            assertFalse(isCubariTitle(link))
            assertEquals(link, cubariQuery(link))
        }
    }

    @Test fun actualFailuresAreNotEmptyResults() = runBlocking {
        val invalid = IllegalArgumentException("Please enter a valid Cubari URL")
        for ((query, failure) in listOf(
            "https://cubari.moe/" to invalid,
            "cubari:invalid" to invalid,
            "solo leveling" to IOException("offline"),
            "solo leveling" to CancellationException(),
        )) {
            assertSame(failure, runCatching { searchCubari(query) { throw failure } }.exceptionOrNull())
        }
    }
}
