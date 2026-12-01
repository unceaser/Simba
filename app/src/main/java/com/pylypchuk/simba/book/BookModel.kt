package com.pylypchuk.simba.book

import com.pylypchuk.simba.L
import com.pylypchuk.simba.R
import org.jsoup.nodes.Element

/** Тип текстового блоку — визначає стиль відображення. */
enum class BlockKind { PARAGRAPH, H1, H2, H3, QUOTE, POEM, CENTER, PRE, EPIGRAPH, AUTHOR }

val HEADINGS = setOf(BlockKind.H1, BlockKind.H2, BlockKind.H3)

sealed interface Block

/** Абзац тексту. [text] може містити Android-спани (жирний, курсив тощо). */
class TextBlock(val text: CharSequence, val kind: BlockKind = BlockKind.PARAGRAPH) : Block

/** Зображення; [src] — ключ для [BookContent.loadImage]. */
class ImageBlock(val src: String) : Block

class Chapter(val title: String, val blocks: List<Block>, val level: Int = 0)

data class TocEntry(val title: String, val chapter: Int, val block: Int = 0, val level: Int = 0)

class UnsupportedBookException(message: String) : Exception(message)

/** Розібрана книга, готова до розбиття на сторінки. */
class BookContent(
    val title: String,
    val author: String,
    val chapters: List<Chapter>,
    toc: List<TocEntry>,
    val coverImage: ByteArray? = null,
    val language: String = "",
    private val imageLoader: (String) -> ByteArray? = { null },
    private val onClose: () -> Unit = {},
) {
    val toc: List<TocEntry> = toc.ifEmpty { chapters.mapIndexed { i, c -> TocEntry(c.title, i, 0, c.level) } }

    /**
     * Мова для правил переносу. Якщо книга її не вказує (TXT, MOBI, DOCX…), визначаємо за текстом —
     * інакше українська книга на телефоні з англійською мовою інтерфейсу лишилася б без переносів.
     */
    val languageTag: String by lazy {
        val l = language.trim().lowercase().replace('_', '-')
        val norm = when (l.substringBefore('-')) {
            "ua", "ukr" -> "uk" // часта помилка у FB2: "ua" замість "uk"
            "rus" -> "ru"
            "eng" -> "en"
            "bel" -> "be"
            "ger", "deu" -> "de"
            "spa" -> "es"
            "ita" -> "it"
            "fre", "fra" -> "fr"
            else -> l
        }
        norm.ifBlank { guessLanguage() }
    }

    private fun guessLanguage(): String {
        var cyr = 0
        var latin = 0
        var uk = 0
        var ru = 0
        var be = 0
        var seen = 0
        loop@ for (ch in chapters) {
            for (b in ch.blocks) {
                if (b !is TextBlock) continue
                val t = b.text
                for (i in 0 until t.length) {
                    val c = t[i]
                    when {
                        c in 'Ѐ'..'ӿ' -> {
                            cyr++
                            when (c) {
                                'і', 'ї', 'є', 'ґ', 'І', 'Ї', 'Є', 'Ґ' -> uk++
                                'ы', 'э', 'ъ', 'ё', 'Ы', 'Э', 'Ъ', 'Ё' -> ru++
                                'ў', 'Ў' -> be++
                            }
                        }

                        c in 'a'..'z' || c in 'A'..'Z' -> latin++
                    }
                }
                seen += t.length
                if (seen > 30_000) break@loop
            }
        }
        if (cyr > latin) {
            return when {
                be > 0 && be * 3 > uk -> "be"
                ru > uk -> "ru"
                else -> "uk"
            }
        }
        val sys = java.util.Locale.getDefault().language
        return if (sys in setOf("uk", "ru", "be", "bg", "sr", "mk", "kk")) "en" else sys
    }

    fun loadImage(src: String): ByteArray? = try {
        imageLoader(src)
    } catch (t: Throwable) {
        null
    }

    fun close() {
        try {
            onClose()
        } catch (_: Throwable) {
        }
    }
}

internal fun cleanTitle(cs: CharSequence): String =
    cs.toString().replace(Regex("\\s+"), " ").trim().take(140)

internal fun local(e: Element): String = e.tagName().substringAfter(':')

/** Розбиває суцільний потік блоків на розділи за заголовками H1/H2. */
internal object ChapterSplitter {
    fun split(blocks: List<Block>, defaultTitle: String): Pair<List<Chapter>, List<TocEntry>> {
        val chapters = ArrayList<Chapter>()
        val toc = ArrayList<TocEntry>()
        var cur = ArrayList<Block>()
        var title: String? = null
        var level = 0

        fun close() {
            if (cur.isNotEmpty()) {
                val t = title ?: if (chapters.isEmpty()) defaultTitle else L.s(R.string.chapter_n, chapters.size + 1)
                toc.add(TocEntry(t, chapters.size, 0, level))
                chapters.add(Chapter(t, cur, level))
            }
            cur = ArrayList()
        }

        for (b in blocks) {
            if (b is TextBlock && (b.kind == BlockKind.H1 || b.kind == BlockKind.H2)) {
                val onlyHeadings = cur.isNotEmpty() && cur.all { it is TextBlock && it.kind in HEADINGS }
                if (onlyHeadings) {
                    title = listOfNotNull(title, cleanTitle(b.text)).joinToString(". ")
                } else {
                    close()
                    title = cleanTitle(b.text)
                    level = if (b.kind == BlockKind.H1) 0 else 1
                }
            }
            cur.add(b)
        }
        close()
        if (chapters.isEmpty()) chapters.add(Chapter(defaultTitle, emptyList()))
        // Якщо всі розділи другого рівня — показуємо їх як перший рівень
        val minLevel = toc.minOfOrNull { it.level } ?: 0
        return chapters to toc.map { it.copy(level = it.level - minLevel) }
    }
}
