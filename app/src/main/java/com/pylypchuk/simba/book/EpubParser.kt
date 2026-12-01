package com.pylypchuk.simba.book

import com.pylypchuk.simba.L
import com.pylypchuk.simba.R
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.io.ByteArrayInputStream
import java.io.File
import java.net.URLDecoder
import java.util.zip.ZipFile

internal fun xmlDoc(bytes: ByteArray): Document =
    Jsoup.parse(ByteArrayInputStream(bytes), null, "", Parser.xmlParser())

internal fun htmlDoc(bytes: ByteArray): Document =
    Jsoup.parse(ByteArrayInputStream(bytes), null, "")

/** Розв'язує відносний шлях усередині архіву (../, ./, %20 тощо). */
internal fun resolvePath(baseDir: String, href: String): String {
    var h = href.substringBefore('#')
    h = try {
        URLDecoder.decode(h.replace("+", "%2B"), "UTF-8")
    } catch (e: Exception) {
        h
    }
    val full = when {
        h.startsWith("/") -> h.substring(1)
        baseDir.isEmpty() -> h
        else -> "$baseDir/$h"
    }
    val out = ArrayList<String>()
    for (seg in full.split('/')) {
        when (seg) {
            "", "." -> Unit
            ".." -> if (out.isNotEmpty()) out.removeAt(out.size - 1)
            else -> out.add(seg)
        }
    }
    return out.joinToString("/")
}

object EpubParser {

    fun parse(file: File): BookContent {
        val zip = ZipFile(file)
        try {
            return parseZip(zip)
        } catch (t: Throwable) {
            zip.close()
            throw t
        }
    }

    private class Item(val id: String, val path: String, val type: String, val props: String)

    private fun parseZip(zip: ZipFile): BookContent {
        val lowerIndex by lazy { zip.entries().asSequence().associateBy { it.name.lowercase() } }
        fun entry(path: String) = zip.getEntry(path) ?: lowerIndex[path.lowercase()]
        fun bytes(path: String): ByteArray? = entry(path)?.let { e -> zip.getInputStream(e).use { it.readBytes() } }

        val opfPath = bytes("META-INF/container.xml")
            ?.let { xmlDoc(it).allElements.firstOrNull { e -> local(e) == "rootfile" }?.attr("full-path") }
            ?.takeIf { it.isNotEmpty() }
            ?: zip.entries().asSequence().map { it.name }.firstOrNull { it.endsWith(".opf", true) }
            ?: throw UnsupportedBookException(L.s(R.string.error_damaged_epub))

        val opf = xmlDoc(bytes(opfPath) ?: throw UnsupportedBookException(L.s(R.string.error_damaged_epub)))
        val opfDir = opfPath.substringBeforeLast('/', "")
        val all = opf.allElements

        val title = all.firstOrNull { local(it) == "title" }?.text()?.trim().orEmpty()
        val author = all.filter { local(it) == "creator" }.joinToString(", ") { it.text().trim() }
        val language = all.firstOrNull { local(it) == "language" }?.text()?.trim().orEmpty()

        val items = all.filter { local(it) == "item" }.map {
            Item(it.attr("id"), resolvePath(opfDir, it.attr("href")), it.attr("media-type"), it.attr("properties"))
        }
        val byId = items.associateBy { it.id }
        val spineEl = all.firstOrNull { local(it) == "spine" }
        val spineItems = all.filter { local(it) == "itemref" }.mapNotNull { byId[it.attr("idref")] }

        val chapters = ArrayList<Chapter>()
        val anchors = ArrayList<Map<String, Int>>()
        val pathToChapter = HashMap<String, Int>()

        for (item in spineItems) {
            val isHtml = "html" in item.type || "xml" in item.type ||
                item.path.endsWith("htm", true) || item.path.endsWith("html", true)
            if (!isHtml) continue
            val data = bytes(item.path) ?: continue
            val doc = htmlDoc(data)
            val dir = item.path.substringBeforeLast('/', "")
            val conv = HtmlConverter(resolveImage = { src ->
                if (src.startsWith("data:")) null
                else resolvePath(dir, src).takeIf { p -> entry(p) != null }
            })
            conv.convertChildren(doc.body())
            pathToChapter[item.path] = chapters.size
            if (conv.blocks.isEmpty()) continue
            val heading = conv.blocks.firstOrNull { it is TextBlock && it.kind in HEADINGS } as TextBlock?
            chapters.add(Chapter(heading?.let { cleanTitle(it.text) }.orEmpty(), conv.blocks))
            anchors.add(conv.anchors)
        }
        if (chapters.isEmpty()) throw UnsupportedBookException(L.s(R.string.error_no_text))

        // ---- Зміст ----
        val toc = ArrayList<TocEntry>()
        fun addEntry(t: String, href: String, baseDir: String, level: Int) {
            val path = resolvePath(baseDir, href)
            val ch = pathToChapter[path] ?: pathToChapter.entries.firstOrNull { it.key.equals(path, true) }?.value ?: return
            if (ch >= chapters.size) return
            val frag = href.substringAfter('#', "")
            val block = if (frag.isNotEmpty()) anchors[ch][frag] ?: 0 else 0
            toc.add(TocEntry(cleanTitle(t).ifBlank { "•" }, ch, block, level))
        }

        val navItem = items.firstOrNull { it.props.split(' ').contains("nav") }
        if (navItem != null) {
            val data = bytes(navItem.path)
            if (data != null) {
                val doc = htmlDoc(data)
                val nav = doc.select("nav").firstOrNull { it.attr("epub:type") == "toc" } ?: doc.selectFirst("nav")
                val dir = navItem.path.substringBeforeLast('/', "")
                fun walkList(list: Element, level: Int) {
                    for (li in list.children()) {
                        if (li.normalName() != "li") continue
                        val a = li.children().firstOrNull { it.normalName() == "a" }
                        if (a != null) addEntry(a.text(), a.attr("href"), dir, level)
                        li.children().firstOrNull { it.normalName() == "ol" || it.normalName() == "ul" }
                            ?.let { walkList(it, level + 1) }
                    }
                }
                nav?.selectFirst("ol, ul")?.let { walkList(it, 0) }
            }
        }

        if (toc.isEmpty()) {
            val ncxItem = spineEl?.attr("toc")?.let { byId[it] }
                ?: items.firstOrNull { it.type == "application/x-dtbncx+xml" }
            if (ncxItem != null) {
                val data = bytes(ncxItem.path)
                if (data != null) {
                    val ncx = xmlDoc(data)
                    val dir = ncxItem.path.substringBeforeLast('/', "")
                    fun walkNav(parent: Element, level: Int) {
                        for (np in parent.children()) {
                            if (local(np) != "navPoint") continue
                            val label = np.children().firstOrNull { local(it) == "navLabel" }?.text().orEmpty()
                            val src = np.children().firstOrNull { local(it) == "content" }?.attr("src").orEmpty()
                            addEntry(label, src, dir, level)
                            walkNav(np, level + 1)
                        }
                    }
                    ncx.allElements.firstOrNull { local(it) == "navMap" }?.let { walkNav(it, 0) }
                }
            }
        }

        val finalChapters = chapters.mapIndexed { i, c ->
            val fromToc = toc.firstOrNull { it.chapter == i && it.block == 0 } ?: toc.firstOrNull { it.chapter == i }
            Chapter(fromToc?.title ?: c.title.ifBlank { L.s(R.string.chapter_n, i + 1) }, c.blocks, 0)
        }

        // ---- Обкладинка ----
        val coverId = all.firstOrNull { local(it) == "meta" && it.attr("name") == "cover" }?.attr("content")
        val coverItem = items.firstOrNull { "cover-image" in it.props }
            ?: coverId?.let { byId[it] }?.takeIf { it.type.startsWith("image") }
            ?: items.firstOrNull { it.type.startsWith("image") && it.id.contains("cover", true) }
            ?: items.firstOrNull { it.type.startsWith("image") && it.path.contains("cover", true) }
        val cover = coverItem?.let { bytes(it.path) }

        return BookContent(
            title = title,
            author = author,
            chapters = finalChapters,
            toc = toc,
            coverImage = cover,
            language = language,
            imageLoader = { bytes(it) },
            onClose = { zip.close() },
        )
    }
}
