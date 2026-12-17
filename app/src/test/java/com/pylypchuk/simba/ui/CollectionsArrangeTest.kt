package com.pylypchuk.simba.ui

import com.pylypchuk.simba.data.ReadList
import org.junit.Assert.assertEquals
import org.junit.Test

class CollectionsArrangeTest {
    private fun c(id: String, name: String, size: Int, done: Int, last: Long, created: Long, auto: Boolean = false, titles: List<String> = emptyList()) =
        CollectionInfo(ReadList(id, name, List(size) { "$id$it" }, created, auto), size, done, last, titles)

    private val all = listOf(
        c("a", "Summer", 4, 4, last = 10, created = 1),
        c("b", "classics", 10, 2, last = 30, created = 3, titles = listOf("Dune", "Solaris")),
        c("c", "Action", 3, 0, last = 0, created = 2, auto = true),
        c("d", "Empty", 0, 0, last = 0, created = 4),
    )

    private fun ids(q: String = "", f: CollectionFilter = CollectionFilter.ALL, s: CollectionSort = CollectionSort.CUSTOM) =
        arrangeCollections(all, q, f, s).map { it.list.id }

    @Test fun customKeepsOrder() = assertEquals(listOf("a", "b", "c", "d"), ids())

    @Test fun sorts() {
        assertEquals(listOf("b", "a", "c", "d"), ids(s = CollectionSort.RECENT))
        assertEquals(listOf("c", "b", "d", "a"), ids(s = CollectionSort.NAME))
        assertEquals(listOf("b", "a", "c", "d"), ids(s = CollectionSort.LARGEST))
        assertEquals(listOf("d", "b", "c", "a"), ids(s = CollectionSort.NEWEST))
        assertEquals(listOf("a", "b", "c", "d"), ids(s = CollectionSort.PROGRESS))
    }

    @Test fun filters() {
        assertEquals(listOf("a", "b", "d"), ids(f = CollectionFilter.MINE))
        assertEquals(listOf("c"), ids(f = CollectionFilter.SMART))
        assertEquals(listOf("a"), ids(f = CollectionFilter.FINISHED))
        assertEquals(listOf("b", "c", "d"), ids(f = CollectionFilter.UNFINISHED))
    }

    @Test fun searchesNamesAndTitlesInside() {
        assertEquals(listOf("a"), ids(q = " summ "))
        assertEquals(listOf("b"), ids(q = "solar"))
        assertEquals(emptyList<String>(), ids(q = "zzz"))
    }
}
