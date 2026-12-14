package com.pylypchuk.simba.ui.manga

import com.pylypchuk.simba.Graph
import com.pylypchuk.simba.manga.MangaRuntime
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.online.HttpSource
import kotlinx.coroutines.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.jsoup.Jsoup
import java.io.IOException

// Стабільний ідентифікатор англомовного розширення. Домен читаємо з його налаштувань.
internal fun CatalogueSource.isLinkCatalog() = id == 6338219619148105941L && this is HttpSource

internal fun isTitleQuery(text: String) = text.isNotBlank() && !text.contains("://") &&
    !Regex("""^[\w.-]+\.[a-zA-Z]{2,}/""").containsMatchIn(text)

internal fun normalizeLink(text: String, host: String): String =
    if (text.startsWith("$host/", ignoreCase = true)) "https://$text" else text

internal suspend fun CatalogueSource.searchTitles(page: Int, query: String, filters: FilterList): MangasPage {
    if (!isLinkCatalog() || this !is HttpSource) return getSearchManga(page, query, filters)
    val text = normalizeLink(query.trim(), baseUrl.toHttpUrl().host)
    if (!isTitleQuery(text) || text.startsWith("$name:", ignoreCase = true)) return getSearchManga(page, text, filters)
    return searchCatalogs(text, page) {
        try {
            getSearchManga(1, text, filters)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (e.message?.contains("valid $name URL", ignoreCase = true) != true) throw e
            MangasPage(emptyList(), false)
        }
    }
}

// Відкриття через штатний пошук за посиланням додає саме обраний тайтл в історію розширення.
internal fun CatalogueSource.recordSelection(manga: SManga) {
    if (!isLinkCatalog() || this !is HttpSource || manga !is CatalogResult) return
    Graph.io.launch {
        try {
            getSearchManga(1, baseUrl + manga.url + "/", getFilterList())
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Помилка запису історії не блокує читання.
        }
    }
}

private class CatalogResult(path: String, name: String, cover: String?) : SManga by SManga.create() {
    init {
        url = path
        title = name
        thumbnail_url = cover
    }
}

private suspend fun requestText(request: Request) =
    MangaRuntime.network.client.newCall(request).awaitSuccess().use { it.body.string() }

internal suspend fun searchCatalogs(text: String, page: Int, history: suspend () -> MangasPage): MangasPage =
    coroutineScope {
        val searches = buildList<suspend () -> MangasPage> {
            if (page == 1) add(history)
            add { catalogPage(page, title = text) }
            add { searchIndex(page, text) }
        }
        combineResults(searches.map { search ->
            async {
                try {
                    Result.success(withTimeoutOrNull(12_000) { search() } ?: throw IOException("Search timeout"))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Result.failure(e)
                }
            }
        }.awaitAll(), text)
    }

internal fun combineResults(results: List<Result<MangasPage>>, text: String): MangasPage {
    val pages = results.mapNotNull { it.getOrNull() }
    val items = pages.flatMap { it.mangas }.distinctBy { it.url.trimEnd('/') }
        .sortedByDescending { it.title.equals(text, ignoreCase = true) }
    // Порожня історія не означає, що мережевий пошук вдався.
    val remote = results.takeLast(2)
    if (items.isEmpty() && remote.isNotEmpty() && remote.all { it.isFailure }) {
        throw checkNotNull(remote.first().exceptionOrNull())
    }
    return MangasPage(items, pages.any { it.hasNextPage })
}

internal suspend fun catalogPage(page: Int, title: String? = null, latest: Boolean = false): MangasPage {
    val sort = when {
        title != null -> "Best Match"
        latest -> "Latest Updates"
        else -> "Popularity"
    }
    val url = "https://weebcentral.com/search/data".toHttpUrl().newBuilder()
        .addQueryParameter("sort", sort)
        .addQueryParameter("order", "Descending")
        .addQueryParameter("display_mode", "Full Display")
        .addQueryParameter("offset", ((page - 1) * 32).toString())
        .apply { if (title != null) addQueryParameter("text", title) }
        .build()
    return parseSeries(requestText(GET(url)))
}

internal fun parseSeries(html: String): MangasPage {
    val doc = Jsoup.parse(html, "https://weebcentral.com/")
    val matches = doc.select("a[href*=/series/]").mapNotNull { link ->
        val id = link.attr("href").substringAfter("/series/").substringBefore("/")
        val image = link.selectFirst("img[alt]") ?: return@mapNotNull null
        val title = image.attr("alt").removeSuffix(" cover").trim()
        if (!id.matches(Regex("[A-Z0-9]{26}")) || title.isBlank()) return@mapNotNull null
        val cover = image.absUrl("src").takeIf { it.startsWith("https://") }
        CatalogResult("/read/weebcentral/$id", title, cover)
    }
    return MangasPage(matches.distinctBy { it.url }, doc.selectFirst("button[hx-get*=/search/data]") != null)
}

private const val PAGE_SIZE = 24
private val json = Json { ignoreUnknownKeys = true }

private suspend fun searchIndex(page: Int, title: String): MangasPage {
    val url = "https://api.mangadex.org/manga".toHttpUrl().newBuilder()
        .addQueryParameter("limit", PAGE_SIZE.toString())
        .addQueryParameter("offset", ((page - 1) * PAGE_SIZE).toString())
        .addQueryParameter("includes[]", "cover_art")
        .addQueryParameter("availableTranslatedLanguage[]", "en")
        .addQueryParameter("title", title)
        .build()
    val request = GET(url).newBuilder()
        .header("Accept", "application/json")
        .header("User-Agent", "Simba/" + com.pylypchuk.simba.BuildConfig.VERSION_NAME)
        .build()
    val body = requestText(request)
    if (!body.trimStart().startsWith("{")) throw IOException("Catalog unavailable")
    return parseCatalogPage(body)
}

internal fun parseCatalogPage(body: String): MangasPage {
    val page = json.decodeFromString<CatalogPage>(body)
    val matches = page.data.mapNotNull { entry ->
        val titles = entry.attributes.title
        val name = titles["en"] ?: titles.values.firstOrNull() ?: return@mapNotNull null
        val file = entry.relationships.firstOrNull { it.type == "cover_art" }?.attributes?.fileName
        val cover = file?.let { "https://uploads.mangadex.org/covers/${entry.id}/$it.256.jpg" }
        CatalogResult("/read/mangadex/${entry.id}", name, cover)
    }
    return MangasPage(matches, page.offset + page.data.size < minOf(page.total, 10000))
}

@Serializable private data class CatalogPage(val data: List<Entry>, val offset: Int, val total: Int)
@Serializable private data class Entry(val id: String, val attributes: Titles, val relationships: List<Relation> = emptyList())
@Serializable private data class Titles(val title: Map<String, String>)
@Serializable private data class Relation(val type: String, val attributes: Cover? = null)
@Serializable private data class Cover(val fileName: String? = null)
