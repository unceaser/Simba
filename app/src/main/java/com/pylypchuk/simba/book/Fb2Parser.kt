package com.pylypchuk.simba.book

import com.pylypchuk.simba.L
import com.pylypchuk.simba.R
import android.util.Base64
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.io.InputStream

object Fb2Parser {

    private fun href(e: Element): String? =
        e.attributes().firstOrNull { it.key.endsWith("href", ignoreCase = true) }?.value

    fun parse(input: InputStream): BookContent {
        val doc = Jsoup.parse(input, null, "", Parser.xmlParser())
        val all = doc.allElements

        val binaries = HashMap<String, String>()
        all.filter { local(it) == "binary" }.forEach { binaries[it.attr("id")] = it.wholeText() }

        val info = all.firstOrNull { local(it) == "title-info" }
        val infoChildren = info?.children().orEmpty()
        val title = infoChildren.firstOrNull { local(it) == "book-title" }?.text().orEmpty()
        val author = infoChildren.filter { local(it) == "author" }.joinToString(", ") { a ->
            listOf("first-name", "middle-name", "last-name")
                .mapNotNull { n -> a.children().firstOrNull { local(it) == n }?.text()?.trim()?.takeIf { it.isNotEmpty() } }
                .joinToString(" ")
                .ifBlank { a.children().firstOrNull { local(it) == "nickname" }?.text().orEmpty() }
        }
        val lang = infoChildren.firstOrNull { local(it) == "lang" }?.text()?.trim().orEmpty()
        val coverId = infoChildren.firstOrNull { local(it) == "coverpage" }
            ?.children()?.firstOrNull()?.let { href(it) }?.removePrefix("#")

        val imageLoader: (String) -> ByteArray? = { id -> binaries[id]?.let { Base64.decode(it, Base64.DEFAULT) } }
        val resolveImage: (String) -> String? = { src -> src.removePrefix("#").takeIf { binaries.containsKey(it) } }

        val chapters = ArrayList<Chapter>()
        val toc = ArrayList<TocEntry>()
        val bodies = all.filter { local(it) == "body" }
        val main = bodies.firstOrNull { it.attr("name").isEmpty() } ?: bodies.firstOrNull()
            ?: throw UnsupportedBookException(L.s(R.string.error_no_text))

        fun headingFor(level: Int) = when {
            level <= 0 -> BlockKind.H1
            level == 1 -> BlockKind.H2
            else -> BlockKind.H3
        }

        fun section(sec: Element, level: Int, fallback: String) {
            val conv = HtmlConverter(fb2 = true, resolveImage = resolveImage)
            var secTitle = ""
            val subs = ArrayList<Element>()
            for (child in sec.children()) {
                when (local(child)) {
                    "title" -> {
                        secTitle = cleanTitle(child.children().joinToString(". ") { it.text() }.ifBlank { child.text() })
                        conv.withKind(headingFor(level)) { child.childNodes().forEach { conv.walk(it) } }
                    }

                    "section" -> subs.add(child)
                    else -> conv.walk(child)
                }
            }
            conv.flush()
            if (conv.blocks.isNotEmpty()) {
                val t = secTitle.ifBlank { fallback }
                toc.add(TocEntry(t, chapters.size, 0, level.coerceAtLeast(0)))
                chapters.add(Chapter(t, ArrayList(conv.blocks), level.coerceAtLeast(0)))
            }
            subs.forEach { s -> section(s, level + 1, L.s(R.string.chapter_n, chapters.size + 1)) }
        }
        section(main, -1, title.ifBlank { L.s(R.string.chapter_beginning) })

        // Примітки та інші додаткові "body"
        for (b in bodies) {
            if (b === main) continue
            val conv = HtmlConverter(fb2 = true, resolveImage = resolveImage)
            fun flat(el: Element) {
                for (c in el.children()) {
                    when (local(c)) {
                        "title" -> conv.withKind(BlockKind.H3) { c.childNodes().forEach { conv.walk(it) } }
                        "section" -> flat(c)
                        else -> conv.walk(c)
                    }
                }
            }
            flat(b)
            conv.flush()
            if (conv.blocks.isNotEmpty()) {
                val t = when (b.attr("name")) {
                    "notes" -> L.s(R.string.chapter_notes)
                    "comments" -> L.s(R.string.chapter_comments)
                    else -> b.attr("name").ifBlank { L.s(R.string.chapter_appendix) }
                }
                toc.add(TocEntry(t, chapters.size))
                chapters.add(Chapter(t, ArrayList(conv.blocks)))
            }
        }
        if (chapters.isEmpty()) throw UnsupportedBookException(L.s(R.string.error_no_text))

        return BookContent(
            title = title,
            author = author,
            chapters = chapters,
            toc = toc,
            coverImage = coverId?.let { imageLoader(it) },
            language = lang,
            imageLoader = imageLoader,
        )
    }
}
