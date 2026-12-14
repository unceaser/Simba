package com.pylypchuk.simba.manga

import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.model.SMangaUpdate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response
import java.time.OffsetDateTime
import java.util.concurrent.ConcurrentHashMap

/** Посилання на сайт видавця не є сторінками читалки чи завданнями для завантаження. */
data class PublisherChapter(val number: String?, val title: String?, val url: HttpUrl, val date: Long)

/**
 * Розширення пропускає розділи, які читаються лише на сайті видавця. Беремо їх з тієї ж
 * відповіді, зі збереженням фільтрів розширення. Оригінальне тіло відповіді не змінюємо.
 */
internal object MangaDexLinks : Interceptor {
    private val uuid = Regex("[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}")
    private val json = Json { ignoreUnknownKeys = true }
    private data class Key(val id: String, val language: String)
    private val active = ConcurrentHashMap<Key, ConcurrentHashMap<Int, List<PublisherChapter>>>()

    suspend fun collect(
        source: CatalogueSource,
        manga: MangaEntry,
        load: suspend () -> SMangaUpdate,
    ): Pair<SMangaUpdate, List<PublisherChapter>> {
        if (manga.chapters.isNotEmpty() || Extensions.extensionOf(source.id)?.pkg != "eu.kanade.tachiyomi.extension.all.mangadex") {
            return load() to emptyList()
        }
        val id = uuid.find(manga.url)?.value ?: return load() to emptyList()
        return capture(id, source.lang, load)
    }

    internal suspend fun capture(
        id: String,
        language: String,
        load: suspend () -> SMangaUpdate,
    ): Pair<SMangaUpdate, List<PublisherChapter>> {
        val key = Key(id, language)
        // Оновлення одного тайтлу серіалізовано в MangaUpdates, сторінки можуть надходити паралельно.
        val pages = ConcurrentHashMap<Int, List<PublisherChapter>>()
        if (active.putIfAbsent(key, pages) != null) return load() to emptyList()
        try {
            val update = load()
            val links = if (update.chapters.isEmpty()) {
                pages.toSortedMap().values.flatten().distinctBy { it.url }
            } else emptyList()
            return update to links
        } finally {
            active.remove(key, pages)
        }
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        if (active.isEmpty() || !response.isSuccessful) return response
        val url = response.request.url
        if (!url.isHttps || url.host != "api.mangadex.org") return response
        val path = url.pathSegments
        if (path.size != 3 || path[0] != "manga" || path[2] != "feed") return response
        val language = url.queryParameterValues("translatedLanguage[]").singleOrNull() ?: return response
        val pages = active[Key(path[1], language)] ?: return response
        val offset = url.queryParameter("offset")?.toIntOrNull() ?: 0
        try {
            pages[offset] = parse(response.peekBody(4L * 1024 * 1024).string(), language)
        } catch (_: Exception) {
            // Невідома схема або завелика відповідь не повинна перервати роботу розширення.
        }
        return response
    }

    private fun parse(body: String, language: String): List<PublisherChapter> =
        json.decodeFromString<Feed>(body).data.mapNotNull { row ->
            val a = row.attributes
            if (a.translatedLanguage != language || a.isUnavailable) return@mapNotNull null
            val url = a.externalUrl?.toHttpUrlOrNull() ?: return@mapNotNull null
            if (!url.isHttps || url.username.isNotEmpty() || url.password.isNotEmpty()) return@mapNotNull null
            val date = runCatching { OffsetDateTime.parse(a.publishAt).toInstant().toEpochMilli() }.getOrDefault(0L)
            PublisherChapter(a.chapter, a.title, url, date)
        }

    @Serializable private data class Feed(val data: List<Row>)
    @Serializable private data class Row(val attributes: Attributes)
    @Serializable private data class Attributes(
        val chapter: String? = null,
        val title: String? = null,
        val translatedLanguage: String,
        val externalUrl: String? = null,
        val isUnavailable: Boolean,
        val publishAt: String = "",
    )
}
