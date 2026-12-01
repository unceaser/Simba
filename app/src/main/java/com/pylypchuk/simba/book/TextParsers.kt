package com.pylypchuk.simba.book

import com.pylypchuk.simba.L
import com.pylypchuk.simba.R
import android.util.Base64
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.TextNode
import org.jsoup.parser.Parser
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.zip.ZipFile
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.StyleSpan

/** Визначення кодування для простого тексту (UTF-8/16, Windows-1251, Windows-1252). */
internal object TextDecoder {
    fun decode(b: ByteArray): String {
        if (b.size >= 3 && b[0] == 0xEF.toByte() && b[1] == 0xBB.toByte() && b[2] == 0xBF.toByte())
            return String(b, 3, b.size - 3, Charsets.UTF_8)
        if (b.size >= 2 && b[0] == 0xFF.toByte() && b[1] == 0xFE.toByte())
            return String(b, 2, b.size - 2, Charsets.UTF_16LE)
        if (b.size >= 2 && b[0] == 0xFE.toByte() && b[1] == 0xFF.toByte())
            return String(b, 2, b.size - 2, Charsets.UTF_16BE)
        return try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(b)).toString()
        } catch (e: CharacterCodingException) {
            val cp1251 = String(b, Charset.forName("windows-1251"))
            val high = b.count { it < 0 }
            val cyr = cp1251.count { it in 'а'..'я' || it in 'А'..'Я' || it in "іїєґІЇЄҐ" }
            if (high == 0 || cyr > high * 0.6) cp1251 else String(b, Charset.forName("windows-1252"))
        }
    }
}

/** Будує книгу з набору абзаців, розпізнаючи заголовки розділів. */
internal object ParagraphBook {
    private val CHAPTER_RE = Regex(
        "^(розділ|глава|частина|часть|книга|chapter|part|book|пролог|епілог|эпилог|prologue|epilogue|kapitel|teil|cap[ií]tulo|capitolo|chapitre|partie|parte|prolog|pr[oó]logo|epilog|ep[ií]logo|[ée]pilogue|" +
            "передмова|післямова|предисловие|послесловие|вступ|введение|introduction|vorwort|nachwort|einleitung|" +
            "prefacio|introducci[oó]n|prefazione|introduzione|pr[ée]face|avant-propos)" +
            "(\\s+[\\p{L}\\p{N}IVXLC][^.!?]{0,60})?[.:]?$",
        RegexOption.IGNORE_CASE,
    )
    private val SEPARATOR_RE = Regex("^[*✻#~=\\-—_\\s]{3,}$")

    fun build(paragraphs: List<String>, title: String, author: String = ""): BookContent {
        val blocks = ArrayList<Block>(paragraphs.size)
        for (p in paragraphs) {
            val t = p.trim()
            if (t.isEmpty()) continue
            blocks += when {
                t.length < 80 && CHAPTER_RE.matches(t) -> TextBlock(t, BlockKind.H2)
                t.length < 20 && SEPARATOR_RE.matches(t) -> TextBlock("✻  ✻  ✻", BlockKind.CENTER)
                else -> TextBlock(t)
            }
        }
        val (chapters, toc) = ChapterSplitter.split(blocks, title.ifBlank { L.s(R.string.chapter_text) })
        return BookContent(title, author, chapters, toc)
    }
}

object TxtParser {
    fun parse(bytes: ByteArray, title: String): BookContent {
        val text = TextDecoder.decode(bytes).replace("\r\n", "\n").replace('\r', '\n')
        val lines = text.split('\n')
        val nonBlank = lines.filter { it.isNotBlank() }
        val blankCount = lines.size - nonBlank.size
        val avgLen = if (nonBlank.isEmpty()) 0.0 else nonBlank.sumOf { it.length }.toDouble() / nonBlank.size
        val indented = nonBlank.count { it.startsWith(" ") || it.startsWith("\t") }

        // Текст із "жорсткими" переносами рядків (~70 символів) — склеюємо рядки в абзаци
        val hardWrapped = avgLen in 20.0..90.0 && nonBlank.size > 20 &&
            (blankCount > nonBlank.size * 0.08 || indented > nonBlank.size * 0.1)

        val paragraphs = if (hardWrapped) {
            val useIndent = indented > nonBlank.size * 0.1
            val out = ArrayList<String>()
            val cur = StringBuilder()
            fun push() {
                if (cur.isNotBlank()) out.add(cur.toString()); cur.setLength(0)
            }
            for (l in lines) {
                if (l.isBlank()) {
                    push(); continue
                }
                if (useIndent && (l.startsWith(" ") || l.startsWith("\t"))) push()
                if (cur.isNotEmpty()) {
                    if (cur.endsWith("-") && !cur.endsWith(" -")) cur.setLength(cur.length - 1) else cur.append(' ')
                }
                cur.append(l.trim())
            }
            push()
            out
        } else nonBlank

        return ParagraphBook.build(paragraphs, title)
    }
}

/** Окремий HTML-файл. */
object HtmlBookParser {
    fun parse(file: File, fallbackTitle: String): BookContent {
        val doc = Jsoup.parse(file, null)
        val images = HashMap<String, ByteArray>()
        val conv = HtmlConverter(resolveImage = { src ->
            if (src.startsWith("data:image") && ";base64," in src) {
                val key = "data:${images.size}"
                images[key] = Base64.decode(src.substringAfter(";base64,"), Base64.DEFAULT)
                key
            } else null
        })
        conv.convertChildren(doc.body())
        val title = doc.title().ifBlank { fallbackTitle }
        val (chapters, toc) = ChapterSplitter.split(conv.blocks, title)
        val author = doc.select("meta[name=author]").attr("content")
        return BookContent(title, author, chapters, toc, imageLoader = { images[it] })
    }
}

/** Microsoft Word (.docx). */
object DocxParser {
    private val HEADING_RE = Regex("(?i)(heading|заголовок|berschrift|titre|t[ií]tulo|nagłówek)\\s*(\\d)")

    fun parse(file: File, fallbackTitle: String): BookContent {
        val zip = ZipFile(file)
        try {
            fun xml(path: String) = zip.getEntry(path)?.let { e ->
                zip.getInputStream(e).use { Jsoup.parse(it, "UTF-8", "", Parser.xmlParser()) }
            }

            val doc = xml("word/document.xml") ?: throw UnsupportedBookException(L.s(R.string.error_damaged_file))
            val rels = HashMap<String, String>()
            xml("word/_rels/document.xml.rels")?.allElements?.filter { local(it) == "Relationship" }?.forEach {
                rels[it.attr("Id")] = resolvePath("word", it.attr("Target"))
            }
            val core = xml("docProps/core.xml")
            val title = core?.allElements?.firstOrNull { local(it) == "title" }?.text().orEmpty().ifBlank { fallbackTitle }
            val author = core?.allElements?.firstOrNull { local(it) == "creator" }?.text().orEmpty()

            val blocks = ArrayList<Block>()
            val body = doc.allElements.firstOrNull { it.tagName() == "w:body" }
                ?: throw UnsupportedBookException(L.s(R.string.error_no_text))

            fun container(el: Element) {
                for (c in el.children()) {
                    when (c.tagName()) {
                        "w:p" -> paragraph(c, blocks, rels)
                        "w:tbl" -> c.children().filter { it.tagName() == "w:tr" }.forEach { tr ->
                            val row = tr.children().filter { it.tagName() == "w:tc" }
                                .joinToString("   │   ") { tc -> tc.getElementsByTag("w:t").joinToString("") { it.wholeText() } }
                            if (row.isNotBlank()) blocks.add(TextBlock(row))
                        }

                        "w:sdt", "w:sdtContent", "w:customXml", "w:ins" -> container(c)
                    }
                }
            }
            container(body)
            val (chapters, toc) = ChapterSplitter.split(blocks, title)
            return BookContent(title, author, chapters, toc,
                imageLoader = { p -> zip.getEntry(p)?.let { e -> zip.getInputStream(e).use { it.readBytes() } } },
                onClose = { zip.close() })
        } catch (t: Throwable) {
            zip.close()
            throw t
        }
    }

    private fun paragraph(p: Element, out: MutableList<Block>, rels: Map<String, String>) {
        val sb = SpannableStringBuilder()
        var kind = BlockKind.PARAGRAPH
        val images = ArrayList<String>()

        fun on(e: Element?, tag: String) = e?.children()?.any {
            it.tagName() == tag && it.attr("w:val") !in setOf("0", "false", "none")
        } == true

        fun run(r: Element) {
            val start = sb.length
            val rPr = r.children().firstOrNull { it.tagName() == "w:rPr" }
            for (c in r.children()) {
                when (c.tagName()) {
                    "w:t" -> sb.append(c.wholeText())
                    "w:tab" -> sb.append("    ")
                    "w:br", "w:cr" -> sb.append('\n')
                    "w:drawing", "w:pict", "w:object" -> c.allElements
                        .firstOrNull { it.tagName() == "a:blip" || it.tagName() == "v:imagedata" }
                        ?.let { b -> rels[b.attr("r:embed").ifEmpty { b.attr("r:id") }] }
                        ?.let { images.add(it) }
                }
            }
            if (sb.length > start) {
                if (on(rPr, "w:b")) sb.setSpan(StyleSpan(Typeface.BOLD), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                if (on(rPr, "w:i")) sb.setSpan(StyleSpan(Typeface.ITALIC), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }

        fun walk(el: Element) {
            for (c in el.children()) {
                when (c.tagName()) {
                    "w:pPr" -> {
                        val style = c.children().firstOrNull { it.tagName() == "w:pStyle" }?.attr("w:val").orEmpty()
                        val outline = c.children().firstOrNull { it.tagName() == "w:outlineLvl" }?.attr("w:val")?.toIntOrNull()
                        val level = HEADING_RE.find(style)?.groupValues?.get(2)?.toIntOrNull()
                            ?: if (style.equals("Title", true)) 1 else outline?.plus(1)
                        if (level != null) kind = when (level) {
                            1 -> BlockKind.H1
                            2 -> BlockKind.H2
                            else -> BlockKind.H3
                        }
                        val jc = c.children().firstOrNull { it.tagName() == "w:jc" }?.attr("w:val")
                        if (kind == BlockKind.PARAGRAPH && jc == "center") kind = BlockKind.CENTER
                    }

                    "w:r" -> run(c)
                    "w:hyperlink", "w:ins", "w:smartTag", "w:fldSimple", "w:sdt", "w:sdtContent" -> walk(c)
                }
            }
        }
        walk(p)
        var a = 0
        var b = sb.length
        while (a < b && sb[a].isWhitespace()) a++
        while (b > a && sb[b - 1].isWhitespace()) b--
        if (b > a) out.add(TextBlock(sb.subSequence(a, b), kind))
        images.forEach { out.add(ImageBlock(it)) }
    }
}

/** OpenDocument Text (.odt). */
object OdtParser {
    fun parse(file: File, fallbackTitle: String): BookContent {
        val zip = ZipFile(file)
        try {
            fun xml(path: String) = zip.getEntry(path)?.let { e ->
                zip.getInputStream(e).use { Jsoup.parse(it, "UTF-8", "", Parser.xmlParser()) }
            }

            val content = xml("content.xml") ?: throw UnsupportedBookException(L.s(R.string.error_damaged_file))
            val meta = xml("meta.xml")
            val title = meta?.allElements?.firstOrNull { it.tagName() == "dc:title" }?.text().orEmpty().ifBlank { fallbackTitle }
            val author = meta?.allElements?.firstOrNull { it.tagName() == "dc:creator" || it.tagName() == "meta:initial-creator" }?.text().orEmpty()
            val blocks = ArrayList<Block>()

            fun inline(el: Element, sb: StringBuilder, images: MutableList<String>) {
                for (n in el.childNodes()) {
                    if (n is TextNode) {
                        sb.append(n.wholeText); continue
                    }
                    val c = n as? Element ?: continue
                    when (c.tagName()) {
                        "text:s" -> repeat(c.attr("text:c").toIntOrNull() ?: 1) { sb.append(' ') }
                        "text:tab" -> sb.append("    ")
                        "text:line-break" -> sb.append('\n')
                        "text:note" -> c.children().firstOrNull { it.tagName() == "text:note-citation" }?.let { sb.append("[${it.text()}]") }
                        "draw:frame" -> c.allElements.firstOrNull { it.tagName() == "draw:image" }
                            ?.attr("xlink:href")?.takeIf { it.isNotEmpty() }?.let { images.add(resolvePath("", it)) }

                        else -> inline(c, sb, images)
                    }
                }
            }

            fun para(el: Element, kind: BlockKind) {
                val sb = StringBuilder()
                val images = ArrayList<String>()
                inline(el, sb, images)
                val t = sb.toString().trim()
                if (t.isNotEmpty()) blocks.add(TextBlock(t, kind))
                images.forEach { blocks.add(ImageBlock(it)) }
            }

            fun walk(el: Element) {
                for (c in el.children()) {
                    when (c.tagName()) {
                        "text:h" -> para(c, when (c.attr("text:outline-level").toIntOrNull() ?: 1) {
                            1 -> BlockKind.H1
                            2 -> BlockKind.H2
                            else -> BlockKind.H3
                        })

                        "text:p" -> para(c, BlockKind.PARAGRAPH)
                        "table:table-row" -> {
                            val row = c.children().joinToString("   │   ") { it.text() }
                            if (row.isNotBlank()) blocks.add(TextBlock(row))
                        }

                        else -> walk(c)
                    }
                }
            }
            content.allElements.firstOrNull { it.tagName() == "office:text" }?.let { walk(it) }
            val (chapters, toc) = ChapterSplitter.split(blocks, title)
            return BookContent(title, author, chapters, toc,
                imageLoader = { p -> zip.getEntry(p)?.let { e -> zip.getInputStream(e).use { it.readBytes() } } },
                onClose = { zip.close() })
        } catch (t: Throwable) {
            zip.close()
            throw t
        }
    }
}

/** Rich Text Format — витягуємо текст (без складного форматування). */
object RtfParser {
    private val SKIP_DESTINATIONS = setOf(
        "fonttbl", "colortbl", "stylesheet", "info", "pict", "object", "header", "footer", "headerl",
        "headerr", "footerl", "footerr", "themedata", "colorschememapping", "latentstyles", "datastore",
        "xmlnstbl", "listtable", "listoverridetable", "rsidtbl", "generator", "mmathPr", "fldinst",
        "filetbl", "revtbl", "pgdsctbl", "bkmkstart", "bkmkend", "xe", "tc", "txe",
    )

    fun parse(bytes: ByteArray, title: String): BookContent {
        val s = String(bytes, Charsets.ISO_8859_1)
        val out = StringBuilder()
        var charset = Charset.forName("windows-1252")
        val pending = java.io.ByteArrayOutputStream()

        data class State(var skip: Boolean, var uc: Int)

        val stack = ArrayList<State>()
        var st = State(false, 1)
        var toSkip = 0
        var i = 0

        fun flushBytes() {
            if (pending.size() > 0) {
                if (!st.skip) out.append(String(pending.toByteArray(), charset))
                pending.reset()
            }
        }

        while (i < s.length) {
            val c = s[i]
            when (c) {
                '{' -> {
                    flushBytes(); stack.add(st.copy()); i++
                }

                '}' -> {
                    flushBytes(); st = if (stack.isNotEmpty()) stack.removeAt(stack.size - 1) else State(false, 1); i++
                }

                '\\' -> {
                    i++
                    if (i >= s.length) break
                    val n = s[i]
                    when {
                        n == '\'' -> {
                            val hex = s.substring(i + 1, minOf(i + 3, s.length))
                            i += 3
                            if (toSkip > 0) toSkip-- else hex.toIntOrNull(16)?.let { pending.write(it) }
                        }

                        n.isLetter() -> {
                            flushBytes()
                            val start = i
                            while (i < s.length && s[i].isLetter()) i++
                            val word = s.substring(start, i)
                            val pStart = i
                            if (i < s.length && (s[i] == '-' || s[i].isDigit())) {
                                i++
                                while (i < s.length && s[i].isDigit()) i++
                            }
                            val param = s.substring(pStart, i).toIntOrNull()
                            if (i < s.length && s[i] == ' ') i++
                            when (word) {
                                "par", "line", "sect", "page" -> if (!st.skip) out.append('\n')
                                "tab" -> if (!st.skip) out.append("    ")
                                "emdash" -> if (!st.skip) out.append('—')
                                "endash" -> if (!st.skip) out.append('–')
                                "bullet" -> if (!st.skip) out.append('•')
                                "lquote" -> if (!st.skip) out.append('‘')
                                "rquote" -> if (!st.skip) out.append('’')
                                "ldblquote" -> if (!st.skip) out.append('“')
                                "rdblquote" -> if (!st.skip) out.append('”')
                                "cell" -> if (!st.skip) out.append("   ")
                                "row" -> if (!st.skip) out.append('\n')
                                "uc" -> st.uc = param ?: 1
                                "u" -> {
                                    if (!st.skip && param != null) out.append((if (param < 0) param + 65536 else param).toChar())
                                    toSkip = st.uc
                                }

                                "ansicpg" -> param?.let { cp ->
                                    charset = runCatching { Charset.forName("windows-$cp") }.getOrDefault(charset)
                                }

                                else -> if (word in SKIP_DESTINATIONS) st.skip = true
                            }
                        }

                        n == '*' -> {
                            st.skip = true; i++
                        }

                        n == '~' -> {
                            flushBytes(); if (!st.skip) out.append(' '); i++
                        }

                        n == '-' -> i++
                        n == '_' -> {
                            flushBytes(); if (!st.skip) out.append('-'); i++
                        }

                        n == '\n' || n == '\r' -> {
                            flushBytes(); if (!st.skip) out.append('\n'); i++
                        }

                        else -> {
                            flushBytes(); if (!st.skip) out.append(n); i++
                        }
                    }
                }

                '\n', '\r' -> i++
                else -> {
                    if (toSkip > 0) toSkip-- else {
                        flushBytes(); if (!st.skip) out.append(c)
                    }
                    i++
                }
            }
        }
        flushBytes()
        return ParagraphBook.build(out.split('\n'), title)
    }
}
