package com.pylypchuk.simba.manga

import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.online.HttpSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import okhttp3.CacheControl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.time.LocalDateTime
import java.time.ZoneOffset

/** Senkuro іноді публікує розділ на сайті раніше, ніж у списку mangaTachiyomiChapters. */
internal object SenkuroChapters {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun supplement(source: CatalogueSource, manga: MangaEntry, api: List<SChapter>): List<SChapter> {
        if (source !is HttpSource || api.isEmpty() || !manga.url.contains(",,")) return api
        if (Extensions.extensionOf(source.id)?.pkg != "eu.kanade.tachiyomi.extension.ru.senkuro") return api
        return merge(manga, api, {
            val url = source.getMangaUrl(manga.toSManga()).toHttpUrlOrNull() ?: return@merge ""
            if (!url.isHttps || url.host !in setOf("senkuro.com", "senkuro.me")) return@merge ""
            val request = GET(url.newBuilder().addPathSegment("chapters").build(), source.headers, CacheControl.FORCE_NETWORK)
            source.client.newCall(request).awaitSuccess().use { it.body.string() }
        }) { chapter ->
            source.getPageList(chapter).any { !it.imageUrl.isNullOrBlank() }
        }
    }

    internal suspend fun merge(
        manga: MangaEntry,
        api: List<SChapter>,
        fetch: suspend () -> String,
        readable: suspend (SChapter) -> Boolean,
    ): List<SChapter> {
        val first = api.firstOrNull() ?: return api
        val known = api.mapTo(HashSet()) { it.url }
        // Якщо сайт тимчасово недоступний, не втрачаємо вже перевірені нові розділи й прогрес.
        val anchor = manga.chapters.indexOfFirst { it.url == first.url }
        val saved = if (anchor > 0) manga.chapters.take(anchor).filter { it.url !in known } else emptyList()
        val extra = try {
            withTimeoutOrNull(10_000L) {
                val web = parse(fetch())
                val index = web.indexOfFirst { it.url(manga.url) == first.url }
                if (index < 0) return@withTimeoutOrNull null
                val previous = saved.associateBy { it.url }
                web.take(index).distinctBy { it.id }.mapNotNull { node ->
                    val url = node.url(manga.url)
                    if (url in known) return@mapNotNull null
                    previous[url]?.let { return@mapNotNull it.toSChapter() }
                    val chapter = node.chapter(url)
                    if (node.teamIds.isNotEmpty() && node.teamIds == web[index].teamIds) {
                        chapter.scanlator = first.scanlator
                    }
                    try {
                        chapter.takeIf { readable(it) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // Один недоступний розділ не повинен приховати решту.
                        null
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null // Зміна розмітки або помилка сайту не блокує відповідь розширення.
        }
        return (extra ?: saved.map { it.toSChapter() }) + api
    }

    // Публічна сторінка /chapters містить JSON у рядку JS. Декодуємо дані без виконання скриптів.
    private fun parse(html: String): List<Node> {
        val marker = """data:"{\"mangaChapters\":"""
        val pos = html.indexOf(marker)
        if (pos < 0) return emptyList()
        val start = pos + "data:".length
        val end = html.indexOf("}\"", start)
        if (end < 0) return emptyList()
        val payload = json.decodeFromString<String>(html.substring(start, end + 2))
        val edges = json.parseToJsonElement(payload).jsonObject
            .getValue("mangaChapters").jsonObject.getValue("edges")
        return edges.jsonArray.map { json.decodeFromJsonElement(Node.serializer(), it.jsonObject.getValue("node")) }
    }

    @Serializable
    private data class Node(
        val id: String,
        val slug: String,
        val number: String,
        val volume: String,
        val name: String? = null,
        val createdAt: String,
        val teamIds: List<String> = emptyList(),
    ) {
        fun url(mangaUrl: String) = "$mangaUrl,,$id,,$slug"

        fun chapter(link: String) = SChapter.create().also {
            it.url = link
            it.name = "$volume. Глава $number ${name.orEmpty()}".trimEnd()
            it.chapter_number = number.toFloatOrNull() ?: -2f
            it.date_upload = LocalDateTime.parse(createdAt.removeSuffix("Z")).toInstant(ZoneOffset.UTC).toEpochMilli()
        }
    }
}
