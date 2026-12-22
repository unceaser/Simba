package com.pylypchuk.simba.manga

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChapterScheduleTest {
    private val now = 1_800_000_000_000L
    private fun ChapterCheck.result(checked: Int, total: Int = 5) = next(now, total, checked, emptySet())

    @Test fun firstCheckDoesNotWait() {
        assertEquals(now, nextCheckAt(ChapterCheck(), now))
        assertTrue(isCheckOverdue(ChapterCheck(), now))
    }

    @Test fun successfulCheckWaitsForTheInterval() {
        assertEquals(now + CHECK_AFTER, nextCheckAt(ChapterCheck().result(checked = 5), now + 1))
    }

    @Test fun clockMovedBackDoesNotPostponeChecks() {
        val last = ChapterCheck().result(checked = 5)
        assertEquals(now - 1, nextCheckAt(last, now - 1))
        assertTrue(isCheckOverdue(last, now - 1))
    }

    @Test fun failedChecksAreRetriedSoonerButOnlyTwice() {
        var last = ChapterCheck()
        val waits = List(4) {
            last = last.result(checked = 0)
            nextCheckAt(last, now) - now
        }
        assertEquals(listOf(RETRY_AFTER, RETRY_AFTER, CHECK_AFTER, CHECK_AFTER), waits)
        assertEquals(CHECK_AFTER, nextCheckAt(last.result(checked = 5), now) - now)
        assertEquals(RETRY_AFTER, nextCheckAt(last.result(checked = 5).result(checked = 0), now) - now)
    }

    @Test fun oneBrokenTitleOrNoTitlesIsNotAFailedCheck() {
        assertEquals(0, ChapterCheck().result(checked = 1).misses)
        assertEquals(0, ChapterCheck().result(checked = 0, total = 0).misses)
    }

    @Test fun backupJobStaysAsideWhileTheAlarmWorks() {
        val last = ChapterCheck().result(checked = 5)
        // Неточний будильник приходить у проміжку до 1,75 інтервалу
        assertFalse(isCheckOverdue(last, now + CHECK_AFTER * 7 / 4))
        assertTrue(isCheckOverdue(last, now + CHECK_AFTER * 2 + 1))
    }

    @Test fun longUncheckedTitlesGoFirstAndBrokenOnesLast() {
        fun title(id: String, checkedAt: Long) = MangaEntry(id, 1, "/$id", id, chaptersCheckedAt = checkedAt)
        val titles = listOf(title("fresh", 30), title("broken", 0), title("old", 10), title("middle", 20))
        assertEquals(listOf("old", "middle", "fresh", "broken"), checkOrder(titles, setOf("broken")).map { it.id })
    }

    @Test fun brokenTitlesDoNotStarveTheRestOfTheirSite() = runBlocking {
        val broken = List(5) { "broken$it" }
        val fine = List(3) { "fine$it" }
        // Зламані ніколи не перевірялися вдало, тож за часом вони завжди перші
        var titles = broken.map { MangaEntry(it, 1, "/$it", it) } +
            fine.map { MangaEntry(it, 1, "/$it", it, chaptersCheckedAt = 100) }
        var failedBefore = emptySet<String>()
        var rounds = 0
        while (titles.any { it.id in fine && it.chaptersCheckedAt == 100L }) {
            assertTrue("The working titles are never reached", ++rounds <= 4)
            val failed = mutableSetOf<String>()
            checkInTurn(checkOrder(titles, failedBefore), failedBefore, failed) { title ->
                val ok = title.id in fine
                if (ok) titles = titles.map { if (it.id == title.id) it.copy(chaptersCheckedAt = 200) else it }
                ok
            }
            failedBefore = failed
        }
    }

    @Test fun siteThatIsDownIsNotAskedForEveryTitle() = runBlocking {
        val titles = List(10) { MangaEntry("t$it", 1, "/$it", "t$it") }
        val asked = mutableListOf<String>()
        val failed = mutableSetOf<String>()
        assertEquals(0, checkInTurn(titles, setOf("t9"), failed) { asked += it.id; false })
        assertEquals(listOf("t0", "t1"), asked)
        assertEquals(setOf("t0", "t1", "t9"), failed)
    }

    @Test fun backgroundModeIsOptIn() {
        val saved = Json.decodeFromString<MangaPrefs>("""{"seamless":true}""")
        assertFalse(saved.background)
        assertFalse(saved.backgroundOffered)
    }
}
