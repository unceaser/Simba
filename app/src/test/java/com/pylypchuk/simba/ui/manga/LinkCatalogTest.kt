package com.pylypchuk.simba.ui.manga

import eu.kanade.tachiyomi.source.model.MangasPage
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class LinkCatalogTest {
    @Test fun preserveLinksAndTitlesWithPunctuation() {
        val host = "example.org"
        val path = "example.org/read/gist/Series/2/1/"
        assertEquals("https://$path", normalizeLink(path, host))
        assertEquals("https://$path", normalizeLink("https://$path", host))
        assertFalse(isTitleQuery("https://$path"))
        assertFalse(isTitleQuery(path))
        assertTrue(isTitleQuery("Solo Leveling: Ragnarok"))
        assertFalse(isTitleQuery(""))
    }

    @Test fun exactTitleFirstAndHistoryDuplicatesRemoved() {
        val page = parseCatalogPage("""{"offset":0,"total":3,"data":[
            {"id":"a","attributes":{"title":{"ja":"Other"}}},
            {"id":"b","attributes":{"title":{"en":"Solo Leveling"}},
             "relationships":[{"type":"cover_art","attributes":{"fileName":"cover.jpg"}}]}
        ]}""")
        val result = combineResults(listOf(Result.success(page), Result.success(page)), "solo leveling")
        assertEquals(listOf("Solo Leveling", "Other"), result.mangas.map { it.title })
        assertEquals("/read/mangadex/b", result.mangas.first().url)
        assertTrue(result.mangas.first().thumbnail_url!!.endsWith("/b/cover.jpg.256.jpg"))
        assertTrue(result.hasNextPage)
    }

    @Test fun historyStillShowsWhenTheCatalogFails() {
        val page = parseCatalogPage("""{"offset":0,"total":1,"data":[{"id":"a","attributes":{"title":{"en":"Saved"}}}]}""")
        val result = combineResults(listOf(Result.success(page), Result.failure(IOException("offline"))), "saved")
        assertEquals(listOf("Saved"), result.mangas.map { it.title })
        assertFalse(result.hasNextPage)
    }

    @Test fun offlineIsDifferentFromNoMatches() {
        val empty = Result.success(MangasPage(emptyList(), false))
        assertTrue(combineResults(listOf(empty), "title").mangas.isEmpty())
        val offline = IOException("offline")
        assertSame(offline, runCatching { combineResults(listOf(empty, Result.failure(offline)), "title") }.exceptionOrNull())
    }
}
