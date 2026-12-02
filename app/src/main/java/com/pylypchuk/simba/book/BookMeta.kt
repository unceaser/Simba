package com.pylypchuk.simba.book

import com.pylypchuk.simba.L
import com.pylypchuk.simba.data.BookFormat
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.io.File
import java.io.InputStream
import java.nio.charset.Charset
import java.util.zip.ZipFile

/**
 * Легке читання метаданих без розбору всієї книги: жанри й серія.
 * EPUB — dc:subject та серія Calibre / EPUB 3 belongs-to-collection; FB2 — genre і sequence.
 */
object BookMeta {
    const val VERSION = 1

    data class Meta(val genres: List<String> = emptyList(), val series: String = "")

    fun read(file: File, format: BookFormat): Meta = when (format) {
        BookFormat.EPUB -> epub(file)
        BookFormat.FB2 -> file.inputStream().use { fb2(it) }
        BookFormat.FB2ZIP -> ZipFile(file).use { z ->
            val e = z.entries().asSequence().firstOrNull { it.name.endsWith(".fb2", true) } ?: return Meta()
            z.getInputStream(e).use { fb2(it) }
        }
        else -> Meta()
    }

    private fun epub(file: File): Meta = ZipFile(file).use { z ->
        val container = z.getEntry("META-INF/container.xml")?.let { e -> z.getInputStream(e).use { it.readBytes().decodeToString() } }
            ?: return Meta()
        val opfPath = Regex("full-path\\s*=\\s*\"([^\"]+)\"").find(container)?.groupValues?.get(1) ?: return Meta()
        val opf = z.getEntry(opfPath)?.let { e -> z.getInputStream(e).use { it.readBytes().decodeToString() } } ?: return Meta()
        val doc = Jsoup.parse(opf, "", Parser.xmlParser())
        val genres = doc.allElements
            .filter { it.tagName().substringAfter(':').equals("subject", true) }
            .flatMap { it.text().split(';') }
            .map { it.trim().trim('.') }
            .filter { it.length in 2..40 }
            .distinctBy { it.lowercase() }
            .take(6)
        val series = doc.select("meta[name=calibre:series]").attr("content").trim().ifBlank {
            doc.allElements.firstOrNull { it.tagName() == "meta" && it.attr("property") == "belongs-to-collection" }?.text()?.trim().orEmpty()
        }
        Meta(genres, series)
    }

    private fun fb2(input: InputStream): Meta {
        // Опис книги — на самому початку файлу, тож читаємо лише перші 256 КБ
        val buf = ByteArray(256 * 1024)
        var n = 0
        while (n < buf.size) {
            val r = input.read(buf, n, buf.size - n)
            if (r <= 0) break
            n += r
        }
        val head = String(buf, 0, minOf(n, 200), Charsets.ISO_8859_1)
        val cs = Regex("encoding\\s*=\\s*[\"']([^\"']+)[\"']").find(head)?.groupValues?.get(1)
            ?.let { runCatching { Charset.forName(it) }.getOrNull() } ?: Charsets.UTF_8
        var text = String(buf, 0, n, cs)
        val end = text.indexOf("</title-info>")
        if (end > 0) text = text.substring(0, end + 13)
        val start = text.indexOf("<title-info")
        if (start < 0) return Meta()
        val doc = Jsoup.parse(text.substring(start), "", Parser.xmlParser())
        val genres = doc.allElements.filter { it.tagName().substringAfter(':') == "genre" }
            .map { it.text().trim() }.filter { it.isNotEmpty() }.distinct().take(6)
        val series = doc.allElements.firstOrNull { it.tagName().substringAfter(':') == "sequence" }?.attr("name")?.trim().orEmpty()
        return Meta(genres, series)
    }

    /** Назва жанру для показу: коди FB2 перекладаємо, решту лишаємо як є. */
    fun genreLabel(g: String): String {
        val names = FB2_GENRES[g.lowercase()] ?: return g.replaceFirstChar { it.titlecase(L.locale) }
        return if (L.locale.language == "uk") names.second else names.first
    }

    private val FB2_GENRES = mapOf(
        "sf_fantasy" to ("Fantasy" to "Фентезі"),
        "sf" to ("Science fiction" to "Наукова фантастика"),
        "sf_action" to ("Action SF" to "Бойова фантастика"),
        "sf_heroic" to ("Heroic fantasy" to "Героїчне фентезі"),
        "sf_epic" to ("Epic fantasy" to "Епічне фентезі"),
        "sf_space" to ("Space fiction" to "Космічна фантастика"),
        "sf_history" to ("Alternative history" to "Альтернативна історія"),
        "sf_social" to ("Social SF" to "Соціальна фантастика"),
        "sf_horror" to ("Horror" to "Жахи"),
        "sf_humor" to ("Humorous fantasy" to "Гумористичне фентезі"),
        "sf_detective" to ("Detective SF" to "Детективна фантастика"),
        "sf_cyberpunk" to ("Cyberpunk" to "Кіберпанк"),
        "sf_postapocalyptic" to ("Post-apocalyptic" to "Постапокаліпсис"),
        "sf_litrpg" to ("LitRPG" to "ЛітРПГ"),
        "sf_mystic" to ("Mystic" to "Містика"),
        "sf_etc" to ("Fiction" to "Фантастика"),
        "city_fantasy" to ("Urban fantasy" to "Міське фентезі"),
        "dark_fantasy" to ("Dark fantasy" to "Темне фентезі"),
        "popadanec" to ("Isekai" to "Попаданці"),
        "det_classic" to ("Classic detective" to "Класичний детектив"),
        "detective" to ("Detective" to "Детектив"),
        "det_police" to ("Police procedural" to "Поліцейський детектив"),
        "det_irony" to ("Ironic detective" to "Іронічний детектив"),
        "det_history" to ("Historical detective" to "Історичний детектив"),
        "thriller" to ("Thriller" to "Трилер"),
        "prose_classic" to ("Classic prose" to "Класична проза"),
        "prose_contemporary" to ("Contemporary prose" to "Сучасна проза"),
        "prose_history" to ("Historical prose" to "Історична проза"),
        "love_contemporary" to ("Romance" to "Любовний роман"),
        "love_history" to ("Historical romance" to "Історичний любовний роман"),
        "love_sf" to ("Romantic fantasy" to "Любовне фентезі"),
        "adv_history" to ("Historical adventure" to "Історичні пригоди"),
        "adventure" to ("Adventure" to "Пригоди"),
        "child_tale" to ("Fairy tales" to "Казки"),
        "children" to ("Children's" to "Дитяче"),
        "poetry" to ("Poetry" to "Поезія"),
        "nonf_biography" to ("Biography" to "Біографія"),
        "sci_history" to ("History" to "Історія"),
        "sci_psychology" to ("Psychology" to "Психологія"),
        "sci_philosophy" to ("Philosophy" to "Філософія"),
        "sci_popular" to ("Popular science" to "Науково-популярне"),
        "nonfiction" to ("Non-fiction" to "Документальне"),
        "humor" to ("Humor" to "Гумор"),
        "religion" to ("Religion" to "Релігія"),
    )
}
