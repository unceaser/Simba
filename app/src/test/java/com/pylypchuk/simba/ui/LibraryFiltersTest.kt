package com.pylypchuk.simba.ui

import com.pylypchuk.simba.data.BookEntry
import com.pylypchuk.simba.data.BookFormat
import com.pylypchuk.simba.manga.ChapterEntry
import com.pylypchuk.simba.manga.MangaEntry
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryFiltersTest {
    private val book = BookEntry("id", "Title", "Author", BookFormat.EPUB, "b.epub", "b.epub", 1, false, 1)
    private val title = MangaEntry("id", 1, "/title", "Title")

    @Test fun markingAnUnopenedBookFinishedRemovesItFromNew() {
        val finished = book.copy(finished = true)
        assertEquals(listOf(LibFilter.ALL, LibFilter.DONE), LibFilter.entries.filter { it.matches(finished) })
    }

    @Test fun eachBookHasExactlyOneReadingState() {
        val books = listOf(book, book.copy(lastOpened = 1), book.copy(lastOpened = 1, progress = 1f))
        assertEquals(listOf(3, 1, 1, 1), LibFilter.entries.map { f -> books.count { f.matches(it) } })
    }

    @Test fun aStartedTitleWithoutChapterDataStaysInReading() {
        val started = title.copy(lastRead = 1)
        assertEquals(listOf(LibFilter.ALL, LibFilter.READING), LibFilter.entries.filter { it.matches(started) })
    }

    @Test fun aNewChapterMovesAFinishedTitleBackToReading() {
        val read = ChapterEntry("/1", "1", read = true)
        val finished = title.copy(chapters = listOf(read))
        val updated = finished.copy(chapters = listOf(ChapterEntry("/2", "2"), read))
        val titles = listOf(title, finished, updated)
        assertEquals(listOf(3, 1, 1, 1), LibFilter.entries.map { f -> titles.count { f.matches(it) } })
    }
}
