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

    @Test fun seriesAndNextPage() {
        val id = "01J76XYCPSY3C4BNPBRY8JMCBE"
        val page = parseSeries("""
            <a href="/series/$id/Solo-Leveling"><img src="/one.jpg" alt="Solo Leveling cover"><div> Solo Leveling </div></a>
            <a href="/series/invalid">Other</a>
            <button hx-get="/search/data?offset=32"></button>
        """)
        val item = page.mangas.single()
        assertEquals("Solo Leveling", item.title)
        assertEquals("/read/weebcentral/$id", item.url)
        assertEquals("https://weebcentral.com/one.jpg", item.thumbnail_url)
        assertTrue(page.hasNextPage)
    }

    @Test fun exactTitleFirstAndHistoryDuplicatesRemoved() {
        val page = parseCatalogPage("""{"offset":0,"total":3,"data":[
            {"id":"a","attributes":{"title":{"ja":"Other"}}},
            {"id":"b","attributes":{"title":{"en":"Solo Leveling"}},
             "relationships":[{"type":"cover_art","attributes":{"fileName":"cover.jpg"}}]}
        ]}""")
        val result = combineResults(listOf(Result.success(page), Result.failure(IOException()), Result.success(page)), "solo leveling")
        assertEquals(listOf("Solo Leveling", "Other"), result.mangas.map { it.title })
        assertTrue(result.mangas.first().thumbnail_url!!.endsWith("/b/cover.jpg.256.jpg"))
        assertTrue(result.hasNextPage)
    }

    @Test fun offlineIsDifferentFromNoMatches() {
        val empty = Result.success(MangasPage(emptyList(), false))
        assertTrue(combineResults(listOf(empty), "title").mangas.isEmpty())
        val offline = IOException("offline")
        assertSame(offline, runCatching { combineResults(listOf(empty, Result.failure(offline), Result.failure(offline)), "title") }.exceptionOrNull())
    }
}
