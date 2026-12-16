package com.pylypchuk.simba.ui

import com.pylypchuk.simba.data.ReadingSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class SessionFilterTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 12, 16) // середа

    private fun at(d: LocalDate, hour: Int) = d.atTime(hour, 0).toInstant(zone).toEpochMilli()

    private fun s(id: String, day: LocalDate, min: Long, pages: Int = 0, book: String = "b1", title: String = "Dune") =
        ReadingSession(id, book, title, "EPUB", at(day, 10), at(day, 10) + min * 60_000 + 5 * 60_000, min * 60_000, pages, 0.1f, 0.2f)

    private val all = listOf(
        s("a", today, 10, pages = 5),
        s("b", today.minusDays(2), 90, pages = 40, book = "b2", title = "Solaris"), // понеділок цього тижня
        s("c", today.minusDays(10), 30, pages = 60),
        s("d", today.minusMonths(2), 20, book = "b2", title = "Solaris"),
    )

    private fun ids(q: SessionQuery) = filterSessions(all, q, today, zone).map { it.id }

    @Test fun newestByDefault() = assertEquals(listOf("a", "b", "c", "d"), ids(SessionQuery()))

    @Test fun sorts() {
        assertEquals(listOf("d", "c", "b", "a"), ids(SessionQuery(sort = SessionSort.OLDEST)))
        assertEquals(listOf("b", "c", "d", "a"), ids(SessionQuery(sort = SessionSort.LONGEST)))
        assertEquals(listOf("c", "b", "a", "d"), ids(SessionQuery(sort = SessionSort.PAGES)))
    }

    @Test fun spans() {
        assertEquals(listOf("a", "b"), ids(SessionQuery(span = SessionSpan.WEEK)))
        assertEquals(listOf("a", "b", "c"), ids(SessionQuery(span = SessionSpan.MONTH)))
        assertEquals(listOf("a", "b", "c", "d"), ids(SessionQuery(span = SessionSpan.YEAR)))
    }

    @Test fun titleTextAndLength() {
        assertEquals(listOf("b", "d"), ids(SessionQuery(titleId = "b2")))
        assertEquals(listOf("b", "d"), ids(SessionQuery(text = "  sola ")))
        assertEquals(listOf("a"), ids(SessionQuery(length = SessionLength.SHORT)))
        assertEquals(listOf("c", "d"), ids(SessionQuery(length = SessionLength.MEDIUM)))
        assertEquals(listOf("b"), ids(SessionQuery(length = SessionLength.LONG)))
    }

    @Test fun filteredFlagIgnoresSort() {
        assertFalse(SessionQuery(sort = SessionSort.PAGES).filtered)
        assertTrue(SessionQuery(length = SessionLength.LONG).filtered)
    }

    @Test fun dayRowsCollapseSameTitle() {
        val day = listOf(s("1", today, 5), s("2", today, 5, book = "b2"), s("3", today, 5))
        val collapsed = dayRows("d", day, emptySet())
        assertEquals(listOf("rund|b1", "2"), collapsed.map { it.key })
        val open = dayRows("d", day, setOf("d|b1"))
        assertEquals(listOf("rund|b1", "1", "3", "2"), open.map { it.key })
        assertTrue(open[1] is DayRow.Child)
    }

    @Test fun paceAndPause() {
        assertEquals(27, pagesPerHour(all[1])) // 40 с. за 90 хв
        assertNull(pagesPerHour(s("x", today, 0, pages = 3)))
        assertEquals(5 * 60_000L, pausedMs(all[0]))
    }
}
