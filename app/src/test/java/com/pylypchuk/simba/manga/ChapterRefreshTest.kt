package com.pylypchuk.simba.manga

import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.revalidateChapterRequests
import eu.kanade.tachiyomi.source.model.SManga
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

    @Test fun openRefreshIsOptInPerTitleExceptForEmptyTitles() {
        val now = 1_000_000L
        val stale = manga.copy(chaptersCheckedAt = now - 600_000)
        assertFalse(stale.needsOpenRefresh(now))
        assertTrue(stale.copy(refreshOnOpen = true).needsOpenRefresh(now))
        assertFalse(stale.copy(refreshOnOpen = true, chaptersCheckedAt = now).needsOpenRefresh(now + 1_000))
        assertTrue(stale.copy(chapters = emptyList()).needsOpenRefresh(now))
        assertTrue(stale.copy(initialized = false).needsOpenRefresh(now))
        // Старі записи без поля — вимкнено
        assertFalse(Json.decodeFromString<MangaEntry>(Json.encodeToString(stale)).refreshOnOpen)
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
}
