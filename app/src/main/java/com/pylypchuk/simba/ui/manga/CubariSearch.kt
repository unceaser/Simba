package com.pylypchuk.simba.ui.manga

import com.pylypchuk.simba.manga.Extensions
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import kotlinx.coroutines.CancellationException

internal fun CatalogueSource.isCubari() =
    Extensions.extensionOf(id)?.pkg == "eu.kanade.tachiyomi.extension.all.cubari"

internal fun cubariQuery(input: String): String {
    val text = input.trim()
    return if (text.startsWith("cubari.moe/", ignoreCase = true)) "https://$text" else text
}

internal fun isCubariTitle(input: String): Boolean {
    val query = cubariQuery(input)
    return query.isNotBlank() && !query.contains("://") && !query.startsWith("cubari:", ignoreCase = true)
}

/** Cubari шукає назви в історії. Порожній результат розширення повертає як помилку URL. */
internal suspend fun CatalogueSource.searchTitles(page: Int, query: String, filters: FilterList): MangasPage {
    if (!isCubari()) return getSearchManga(page, query, filters)
    return searchCubari(query) { getSearchManga(page, it, filters) }
}

internal suspend fun searchCubari(input: String, search: suspend (String) -> MangasPage): MangasPage {
    val query = cubariQuery(input)
    try {
        return search(query)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (isCubariTitle(query) && e.message == "Please enter a valid Cubari URL") {
            return MangasPage(emptyList(), false)
        }
        throw e
    }
}
