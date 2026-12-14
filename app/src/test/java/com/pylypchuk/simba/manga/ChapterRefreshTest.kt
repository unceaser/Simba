package com.pylypchuk.simba.manga

import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.revalidateChapterRequests
import eu.kanade.tachiyomi.source.model.SManga
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.CacheControl
import org.junit.Assert.*
import org.junit.Test

class ChapterRefreshTest {
    private fun chapter(n: Int) = ChapterEntry("id,,title,,ch$n,,$n", "Ch $n", n.toFloat(), scanlator = "Team")
    private val manga = MangaEntry(
        id = "test", sourceId = 1, url = "id,,title", title = "Test",
        initialized = true, status = SManga.COMPLETED, chapters = listOf(chapter(103), chapter(102)),
    )
    private val api = manga.chapters.map { it.toSChapter() }

    @Test fun oldLibraryAndCompletedTitlesRefreshButReturningFromReaderIsThrottled() {
        val now = 1_000_000L
        val old = Json.decodeFromString<MangaEntry>(Json.encodeToString(manga))
        assertTrue(old.needsChapterRefresh(now))
        val fresh = old.copy(chaptersCheckedAt = now)
        assertFalse(fresh.needsChapterRefresh(now + 299_999))
        assertTrue(fresh.needsChapterRefresh(now + 300_000))
        assertTrue(fresh.needsChapterRefresh(now - 1))
        assertTrue(fresh.copy(chapters = emptyList()).needsChapterRefresh(now))
        assertTrue(fresh.copy(initialized = false).needsChapterRefresh(now))
    }

    @Test fun automaticRefreshRecognizesPartialCopiesButAcceptsNewChapters() {
        assertTrue(manga.isTruncatedUpdate(api.drop(1)))
        assertTrue(manga.isTruncatedUpdate(api.take(1)))
        assertFalse(manga.isTruncatedUpdate(api))
        assertFalse(manga.isTruncatedUpdate(listOf(chapter(104).toSChapter())))
    }

    @Test fun revalidationFollowsCoroutineAndPreservesExplicitCachePolicy() = runBlocking {
        val url = "https://example.org/chapters"
        assertFalse(GET(url).cacheControl.noCache)
        revalidateChapterRequests {
            withContext(Dispatchers.IO) {
                assertTrue(GET(url).cacheControl.noCache)
                assertTrue(GET(url, cache = CacheControl.FORCE_CACHE).cacheControl.onlyIfCached)
            }
        }
        assertFalse(GET(url).cacheControl.noCache)
    }

    private fun page(vararg numbers: Int): String {
        val edges = numbers.joinToString(",") {
            """{"node":{"id":"ch$it","slug":"$it","teamIds":["team"],"number":"$it","volume":"3","createdAt":"2026-12-14T02:02:30.387544"}}"""
        }
        val payload = """{"mangaChapters":{"edges":[$edges],"pageInfo":{"hasNextPage":true}}}"""
        return "<script>({hasNext:false,data:" + Json.encodeToString(payload) + "})</script>"
    }

    @Test fun supplementOnlyReadableNewChaptersAndKeepStableUrls() = runBlocking {
        val requested = mutableListOf<String>()
        val result = SenkuroChapters.merge(manga, api, { page(106, 105, 104, 104, 103, 102) }) {
            requested += it.url
            if (it.chapter_number == 106f) error("unavailable")
            it.chapter_number == 104f
        }
        assertEquals(listOf(chapter(106).url, chapter(105).url, chapter(104).url), requested)
        assertEquals(listOf(104f, 103f, 102f), result.map { it.chapter_number })
        assertEquals(chapter(104).url, result.first().url)
        assertEquals("Team", result.first().scanlator)
        assertEquals(1797213750387L, result.first().date_upload)
        val caughtUp = SenkuroChapters.merge(manga, result, { page(104, 103) }) { error("unexpected probe") }
        assertEquals(result, caughtUp)
    }

    @Test fun keepCachedChapterWhenWebsiteFailsAndDoNotGuessFromUnrelatedLists() = runBlocking {
        val saved = manga.copy(chapters = listOf(chapter(104)) + manga.chapters)
        for (html in listOf("", "invalid", page(999, 998))) {
            val actual = SenkuroChapters.merge(saved, api, { html }) { error("unexpected probe") }
            assertEquals(saved.chapters.map { it.url }, actual.map { it.url })
            val noCache = SenkuroChapters.merge(manga, api, { html }) { error("unexpected probe") }
            assertEquals(api, noCache)
        }
        assertEquals(api, SenkuroChapters.merge(manga, api, { error("offline") }) { false })
    }

    @Test(expected = CancellationException::class)
    fun cancellationStopsTheCheck() {
        runBlocking { SenkuroChapters.merge(manga, api, { throw CancellationException() }) { true } }
    }
}
