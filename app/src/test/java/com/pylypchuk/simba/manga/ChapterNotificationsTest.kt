package com.pylypchuk.simba.manga

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChapterNotificationsTest {
    private fun chapters(vararg numbers: Int) = numbers.map { ChapterEntry("/$it", "Chapter $it") }
    private val baseline = chapterBaseline(chapters(3, 2, 1))

    @Test fun subscriptionDoesNotAnnounceExistingChapters() {
        assertEquals(emptyList<ChapterEntry>(), publishedChapters(baseline, chapters(3, 2, 1)))
    }

    @Test fun firstChapterOfEmptyTitleIsNew() {
        assertEquals(chapters(1), publishedChapters(emptyList(), chapters(1)))
    }

    @Test fun releasesAreDeduplicatedAndKeptInSourceOrder() {
        val response = chapters(5, 5, 4, 3, 2, 1)
        assertEquals(chapters(5, 4), publishedChapters(baseline, response))
        val after = chapterBaseline(response, baseline)
        assertEquals(emptyList<ChapterEntry>(), publishedChapters(after, response))
    }

    @Test fun missingChaptersDoNotTriggerAgainWhenTheyReturn() {
        val shorter = chapterBaseline(chapters(2, 1), baseline)
        assertEquals(chapters(4), publishedChapters(shorter, chapters(4, 3, 2, 1)))
    }

    @Test fun backfillsReorderingAndChangedLinksAreNotReleases() {
        for (list in listOf(chapters(3, 2, 1, 0), chapters(2, 3, 1), chapters(13, 12, 11))) {
            assertEquals(emptyList<ChapterEntry>(), publishedChapters(baseline, list))
        }
    }

    @Test fun chaptersAlreadyReadAreSkipped() {
        val read = ChapterEntry("/4", "Chapter 4", read = true)
        assertEquals(chapters(5), publishedChapters(baseline, chapters(5) + read + chapters(3)))
    }

    @Test fun olderLibraryIsOptInAndSubscriptionSurvivesReload() {
        val old = Json.decodeFromString<MangaEntry>("""{"id":"a","sourceId":7,"url":"/a","title":"Title"}""")
        assertNull(old.alertHistory)
        val saved = Json.encodeToString(old.copy(alertHistory = baseline))
        assertEquals(baseline, Json.decodeFromString<MangaEntry>(saved).alertHistory)
    }
}
