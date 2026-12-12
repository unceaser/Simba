package com.pylypchuk.simba.book

import androidx.annotation.StringRes
import com.pylypchuk.simba.Graph
import com.pylypchuk.simba.L
import com.pylypchuk.simba.R
import com.pylypchuk.simba.data.BookEntry
import com.pylypchuk.simba.data.ReadingSession
import com.pylypchuk.simba.ui.GroupBy
import com.pylypchuk.simba.ui.LibGroup
import com.pylypchuk.simba.ui.bookGroups

/** Автоматичні збірки на полиці книг. Працює з метаданими й журналом, самі файли не відкриває. */
object BookSmartCatalog {
    private const val DAY = 86_400_000L
    private const val LIMIT = 14

    data class Group(val name: String, val note: String, val ids: Set<String>)

    fun build(books: List<BookEntry>, sessions: List<ReadingSession>, now: Long = System.currentTimeMillis()): List<Group> {
        if (books.size < 3) return emptyList()
        val chosen = mutableListOf<Group>()

        // Як на полиці манги: відкидаємо збірки на всю бібліотеку й майже однакові набори.
        fun offer(name: String, note: String, items: List<BookEntry>, min: Int = 2): Boolean {
            if (chosen.size >= LIMIT || items.size < min || items.size > books.size * 0.9) return false
            val ids = items.mapTo(linkedSetOf()) { it.id }
            if (ids.size < min || chosen.any { other ->
                    val shared = ids.count { it in other.ids }
                    shared * 4 >= 3 * (ids.size + other.ids.size - shared)
                }) return false
            chosen += Group(name, note, ids)
            return true
        }

        val recent = books.sortedByDescending { maxOf(it.lastOpened, it.added) }
        val reading = recent.filter { !it.isFinished && !it.isNew }
        offer(L.s(R.string.sc_reading_now), L.s(R.string.sc_books_reading_note),
            reading.filter { now - it.lastOpened < 30 * DAY }.sortedByDescending { it.lastOpened })
        offer(L.s(R.string.sc_almost_done), L.s(R.string.sc_almost_done_note),
            reading.filter { it.progress > 0.8f }.sortedByDescending { it.progress })
        val time = sessions.groupingBy { it.bookId }.fold(0L) { sum, session -> sum + session.activeMs }
        offer(L.s(R.string.sc_favorites), L.s(R.string.sc_favorites_note),
            recent.filter { (time[it.id] ?: 0L) > 10 * 60_000L }.sortedByDescending { time[it.id] }.take(8), min = 3)

        // Використовуємо ті самі назви, авторів і формати, що й у фільтрах бібліотеки.
        fun select(groups: List<LibGroup>, limit: Int, @StringRes note: Int) {
            var count = 0
            for (group in groups) {
                if (group.size < 2 || chosen.size >= LIMIT) break
                if (offer(group.title, L.s(note, group.title), group.books)) count++
                if (count == limit) break
            }
        }
        select(bookGroups(books, GroupBy.SERIES), 3, R.string.sc_books_series_note)
        val genres = bookGroups(books, GroupBy.GENRES).filter { it.title.isNotBlank() && it.size >= 2 }
        select(genres, 4, R.string.sc_genre_note)
        val unknown = L.s(R.string.lib_unknown_author)
        select(bookGroups(books, GroupBy.AUTHORS).filterNot { it.title == unknown }, 3, R.string.sc_author_note)

        // Для багатожанрових книжок шукаємо спільні поєднання, не перебираючи всі жанри бібліотеки.
        val genresByBook = mutableMapOf<String, MutableList<String>>()
        for (genre in genres) {
            if (genre.size < 3) break
            for (book in genre.books) genresByBook.getOrPut(book.id) { mutableListOf() } += genre.title
        }
        val pairs = mutableMapOf<Pair<String, String>, MutableList<BookEntry>>()
        for (book in recent) {
            val labels = genresByBook[book.id]?.take(6) ?: continue
            for (i in labels.indices) for (j in i + 1 until labels.size) {
                pairs.getOrPut(labels[i] to labels[j]) { mutableListOf() } += book
            }
        }
        var pairCount = 0
        for ((pair, items) in pairs.entries.sortedByDescending { it.value.size }) {
            if (items.size < 3 || pairCount == 2 || chosen.size >= LIMIT) break
            val (a, b) = pair
            if (offer(L.s(R.string.sc_genre_pair, a, b), L.s(R.string.sc_genre_pair_note, a, b), items)) pairCount++
        }

        offer(L.s(R.string.sc_books_quotes), L.s(R.string.sc_books_quotes_note),
            recent.filter { it.quotes.isNotEmpty() }.sortedByDescending { it.quotes.size })
        offer(L.s(R.string.sc_books_bookmarks), L.s(R.string.sc_books_bookmarks_note),
            recent.filter { it.bookmarks.isNotEmpty() }.sortedByDescending { it.bookmarks.size })
        offer(L.s(R.string.sc_not_started), L.s(R.string.sc_not_started_note), recent.filter { it.isNew && !it.isFinished })
        offer(L.s(R.string.sc_paused), L.s(R.string.sc_paused_note), reading.filter { now - it.lastOpened > 60 * DAY })
        offer(L.s(R.string.sc_finished), L.s(R.string.sc_books_finished_note), recent.filter { it.isFinished })
        select(bookGroups(books, GroupBy.FORMATS), 2, R.string.sc_format_note)
        return chosen
    }

    fun rebuild(): Int {
        Graph.sessions.ensureLoaded()
        val groups = build(Graph.library.books.value, Graph.sessions.sessions.value)
        if (groups.isNotEmpty()) {
            Graph.readlists.replaceAuto(groups.map { it.name to (it.note to it.ids.toList()) })
        }
        return groups.size
    }
}
