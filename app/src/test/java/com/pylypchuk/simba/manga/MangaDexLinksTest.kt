package com.pylypchuk.simba.manga

import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.model.SMangaUpdate
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MangaDexLinksTest {
    private val empty = SMangaUpdate(SManga.create(), emptyList())

    private fun row(number: String, lang: String = "en", link: String = "https://publisher.example/$number", hidden: Boolean = false) =
        """{"attributes":{"chapter":"$number","translatedLanguage":"$lang","externalUrl":"$link","isUnavailable":$hidden,"pages":0}}"""

    // Відтворюємо відповідь без виходу в мережу. Розширення має прочитати її без змін.
    private fun feed(vararg rows: String, id: String = "title", lang: String = "en", offset: Int = 0) {
        val data = """{"data":[${rows.joinToString(",")}]}"""
        val client = OkHttpClient.Builder().addInterceptor(MangaDexLinks).addInterceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").body(data.toResponseBody()).build()
        }.build()
        val url = "https://api.mangadex.org/manga/$id/feed?translatedLanguage%5B%5D=$lang&offset=$offset"
        client.newCall(Request.Builder().url(url).build()).execute().use { assertEquals(data, it.body.string()) }
    }

    @Test fun filtersLinksAndCombinesPagesInFeedOrder() = runBlocking {
        val (_, links) = MangaDexLinks.capture("title", "en") {
            feed(row("283"), row("282"), offset = 500)
            feed(row("284"), row("283"), row("284", "fr"), row("281", hidden = true),
                row("280", link = "javascript:alert(1)"), row("279", link = "https://user@publisher.example/279"))
            empty
        }
        assertEquals(listOf("284", "283", "282"), links.map { it.number })
        assertEquals("https://publisher.example/284", links.first().url.toString())
    }

    @Test fun ignoresOtherTitlesAndLanguages() = runBlocking {
        val (_, links) = MangaDexLinks.capture("title", "en") {
            feed(row("5"), id = "another")
            feed(row("7"), lang = "fr", offset = 10)
            empty
        }
        assertTrue(links.isEmpty())
    }

    @Test fun nativeChaptersKeepTheBuiltInReader() = runBlocking {
        val chapter = SChapter.create().apply { url = "/chapter/1" }
        val (result, links) = MangaDexLinks.capture("title", "en") {
            feed(row("284"))
            SMangaUpdate(SManga.create(), listOf(chapter))
        }
        assertEquals(listOf(chapter), result.chapters)
        assertTrue(links.isEmpty())
    }

    @Test fun failedLoadDoesNotLeakIntoNextRefresh() = runBlocking {
        val failure = runCatching {
            MangaDexLinks.capture("title", "en") { feed(row("284")); error("offline") }
        }
        assertTrue(failure.isFailure)
        val (_, links) = MangaDexLinks.capture("title", "en") {
            feed(row("120"), offset = 500)
            empty
        }
        assertEquals(listOf("120"), links.map { it.number })
    }
}
