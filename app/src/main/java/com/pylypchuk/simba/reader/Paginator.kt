package com.pylypchuk.simba.reader

import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.LeadingMarginSpan
import com.pylypchuk.simba.book.BlockKind
import com.pylypchuk.simba.book.BookContent
import com.pylypchuk.simba.book.ImageBlock
import com.pylypchuk.simba.book.TextBlock
import com.pylypchuk.simba.data.Position
import com.pylypchuk.simba.data.ReaderSettings
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.Locale
import kotlin.math.min

/** Розміри області тексту сторінки в пікселях. */
data class PageMetrics(val width: Int, val height: Int, val density: Float, val fontPx: Float)

/** Частина абзацу (рядки [first]..[last]) на сторінці; [chapter]/[block] — звідки цей текст у книзі. */
class TextSlice(
    val layout: StaticLayout,
    val first: Int,
    val last: Int,
    val x: Float,
    val y: Float,
    val chapter: Int,
    val block: Int,
) {
    val top: Int get() = layout.getLineTop(first)
    val height: Int get() = layout.getLineBottom(last) - top
    val startOffset: Int get() = layout.getLineStart(first)
    val endOffset: Int get() = layout.getLineEnd(last)
}
class ImageSlot(val src: String, val rect: RectF)

class Page(val start: Position) {
    val texts = ArrayList<TextSlice>(4)
    val images = ArrayList<ImageSlot>(0)

    /** Нижній край останнього рядка/зображення — для суцільної прокрутки без порожнечі. */
    var contentBottom = 0f

    /**
     * Відступ, який "з'їла" межа сторінки: якщо сторінка починається з нового абзацу,
     * у суцільній прокрутці перед нею треба повернути звичайний проміжок між абзацами.
     */
    var gapBefore = 0f

    /** Перша сторінка розділу. */
    var chapterStart = false

    /** Короткий фрагмент тексту сторінки (для закладок). */
    fun snippet(max: Int = 120): String {
        val sb = StringBuilder()
        for (t in texts) {
            val s = t.layout.getLineStart(t.first)
            val e = t.layout.getLineEnd(t.last)
            sb.append(t.layout.text, s, e).append(' ')
            if (sb.length > max) break
        }
        return sb.toString().replace(Regex("\\s+"), " ").trim().take(max)
    }
}

class Pagination(
    val pages: List<Page>,
    val chapterStart: IntArray,
    private val textPaints: List<TextPaint>,
    private val headingPaints: List<TextPaint>,
) {
    fun applyColors(text: Int, heading: Int) {
        for (p in textPaints) if (p.color != text) p.color = text
        for (p in headingPaints) if (p.color != heading) p.color = heading
    }

    /** Остання сторінка, що починається не пізніше [pos]. */
    fun pageFor(pos: Position): Int {
        var lo = 0
        var hi = pages.size - 1
        var ans = 0
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (pages[mid].start <= pos) {
                ans = mid; lo = mid + 1
            } else hi = mid - 1
        }
        return ans
    }

    fun chapterOf(page: Int): Int = pages.getOrNull(page)?.start?.chapter ?: 0
}

/**
 * Розбиває книгу на сторінки за допомогою StaticLayout — швидко, точно,
 * з підтримкою переносів, вирівнювання по ширині й інлайнового форматування.
 */
class Paginator(
    private val book: BookContent,
    private val s: ReaderSettings,
    private val baseTypeface: Typeface,
    private val m: PageMetrics,
    private val imageSize: (String) -> IntArray?,
) {
    private val em = m.fontPx
    private val W = m.width.toFloat()
    private val H = m.height.toFloat()
    private val locale: Locale = book.languageTag.takeIf { it.isNotBlank() }
        ?.let { runCatching { Locale.forLanguageTag(it) }.getOrNull() } ?: Locale.getDefault()

    private fun paint(scale: Float, style: Int, mono: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(if (mono) Typeface.MONOSPACE else baseTypeface, style)
        textSize = em * scale
        letterSpacing = s.letterSpacing
        textLocale = locale
    }

    private val bodyStyle = if (s.boldText) Typeface.BOLD else Typeface.NORMAL
    private val body = paint(1f, bodyStyle)
    private val italic = paint(1f, if (s.boldText) Typeface.BOLD_ITALIC else Typeface.ITALIC)
    private val small = paint(0.92f, Typeface.ITALIC)
    private val author = paint(0.92f, Typeface.BOLD_ITALIC)
    private val mono = paint(0.85f, Typeface.NORMAL, mono = true)
    private val h1 = paint(1.5f, Typeface.BOLD)
    private val h2 = paint(1.3f, Typeface.BOLD)
    private val h3 = paint(1.12f, Typeface.BOLD)

    private class Style(
        val paint: TextPaint,
        val align: Layout.Alignment,
        val justify: Boolean,
        val indent: Float,
        val left: Float,
        val right: Float,
        val before: Float,
        val after: Float,
        val keepWithNext: Boolean = false,
    )

    private val paraAfter = s.paragraphSpacing * em
    private val styles: Map<BlockKind, Style> = mapOf(
        BlockKind.PARAGRAPH to Style(body, Layout.Alignment.ALIGN_NORMAL, s.justify, s.indent * em, 0f, 0f, 0f, paraAfter),
        BlockKind.H1 to Style(h1, Layout.Alignment.ALIGN_CENTER, false, 0f, 0f, 0f, 1.4f * em, 1.0f * em, true),
        BlockKind.H2 to Style(h2, Layout.Alignment.ALIGN_CENTER, false, 0f, 0f, 0f, 1.2f * em, 0.8f * em, true),
        BlockKind.H3 to Style(h3, Layout.Alignment.ALIGN_CENTER, false, 0f, 0f, 0f, 0.9f * em, 0.5f * em, true),
        BlockKind.QUOTE to Style(italic, Layout.Alignment.ALIGN_NORMAL, s.justify, 0f, 1.5f * em, 1f * em, 0.2f * em, 0.3f * em + paraAfter),
        BlockKind.EPIGRAPH to Style(small, Layout.Alignment.ALIGN_NORMAL, false, 0f, W * 0.32f, 0f, 0f, 0.2f * em),
        BlockKind.AUTHOR to Style(author, Layout.Alignment.ALIGN_OPPOSITE, false, 0f, W * 0.32f, 0f, 0f, 0.9f * em),
        BlockKind.POEM to Style(italic, Layout.Alignment.ALIGN_NORMAL, false, 0f, 2f * em, 0f, 0f, 0.15f * em),
        BlockKind.CENTER to Style(body, Layout.Alignment.ALIGN_CENTER, false, 0f, 0f, 0f, 0.3f * em, 0.3f * em + paraAfter),
        BlockKind.PRE to Style(mono, Layout.Alignment.ALIGN_NORMAL, false, 0f, 0f, 0f, 0f, paraAfter),
    )

    private val pages = ArrayList<Page>()
    private var cur: Page? = null
    private var y = 0f
    private var newChapter = false
    /** Проміжок після останнього розміщеного елемента (абзацу чи зображення). */
    private var lastAfter = 0f

    private fun startPage(ch: Int, b: Int, off: Int): Page {
        val p = Page(Position(ch, b, off))
        p.chapterStart = newChapter
        newChapter = false
        pages.add(p)
        cur = p
        y = 0f
        return p
    }

    private fun page(ch: Int, b: Int, off: Int): Page = cur ?: startPage(ch, b, off)

    suspend fun paginate(progress: (Float) -> Unit): Pagination {
        val chapterStart = IntArray(book.chapters.size)
        val total = book.chapters.sumOf { it.blocks.size }.coerceAtLeast(1)
        var done = 0
        for ((ci, chapter) in book.chapters.withIndex()) {
            cur = null // кожен розділ — з нової сторінки
            newChapter = true
            lastAfter = 0f
            chapterStart[ci] = pages.size
            for ((bi, block) in chapter.blocks.withIndex()) {
                if (++done % 48 == 0) {
                    currentCoroutineContext().ensureActive()
                    progress(done.toFloat() / total)
                }
                when (block) {
                    is TextBlock -> placeText(ci, bi, block)
                    is ImageBlock -> placeImage(ci, bi, block)
                }
            }
        }
        if (pages.isEmpty()) startPage(0, 0, 0)
        for (i in chapterStart.indices) chapterStart[i] = chapterStart[i].coerceAtMost(pages.size - 1)
        progress(1f)
        return Pagination(pages, chapterStart, listOf(body, italic, small, author, mono), listOf(h1, h2, h3))
    }

    private fun layout(text: CharSequence, st: Style, width: Int): StaticLayout {
        val t: CharSequence = if (st.indent > 0f) {
            SpannableStringBuilder(text).apply {
                setSpan(LeadingMarginSpan.Standard(st.indent.toInt(), 0), 0, length, Spanned.SPAN_INCLUSIVE_EXCLUSIVE)
            }
        } else text
        val b = StaticLayout.Builder.obtain(t, 0, t.length, st.paint, width.coerceAtLeast(16))
            .setAlignment(st.align)
            .setLineSpacing(0f, s.lineSpacing)
            .setIncludePad(false)
            .setBreakStrategy(if (s.hyphenation) Layout.BREAK_STRATEGY_HIGH_QUALITY else Layout.BREAK_STRATEGY_SIMPLE)
            .setHyphenationFrequency(
                when {
                    !s.hyphenation -> Layout.HYPHENATION_FREQUENCY_NONE
                    // При вирівнюванні по ширині частіші переноси прибирають широкі "дірки" між словами
                    st.justify -> Layout.HYPHENATION_FREQUENCY_FULL
                    else -> Layout.HYPHENATION_FREQUENCY_NORMAL
                }
            )
        if (st.justify) b.setJustificationMode(Layout.JUSTIFICATION_MODE_INTER_WORD)
        return b.build()
    }

    private fun lineHeight(l: StaticLayout, i: Int) = (l.getLineBottom(i) - l.getLineTop(i)).toFloat()

    private fun placeText(ci: Int, bi: Int, block: TextBlock) {
        val st = styles[block.kind] ?: styles.getValue(BlockKind.PARAGRAPH)
        val width = (W - st.left - st.right).toInt()
        val layout = layout(block.text, st, width)
        val n = layout.lineCount
        if (n == 0) return

        var p = page(ci, bi, 0)
        val isHeading = block.kind == BlockKind.H1 || block.kind == BlockKind.H2 || block.kind == BlockKind.H3
        if (y == 0f && isHeading && bi <= 1) {
            y = H * 0.06f // повітря над назвою розділу
        } else if (y > 0f) {
            if (y + st.before >= H) p = startPage(ci, bi, 0) else y += st.before
        }
        if (st.keepWithNext && y > 0f) {
            val need = layout.height + 2.5f * body.fontSpacing * s.lineSpacing
            if (y + need > H && need < H) p = startPage(ci, bi, 0)
        }

        var line = 0
        while (line < n) {
            val avail = H - y
            var end = line
            var h = 0f
            while (end < n) {
                val lh = lineHeight(layout, end)
                if (h + lh > avail && !(end == line && y == 0f)) break
                h += lh
                end++
            }
            if (end == line) {
                p = startPage(ci, bi, layout.getLineStart(line))
                continue
            }
            if (p.texts.isEmpty() && p.images.isEmpty() && !p.chapterStart) {
                // Перше на сторінці: продовження абзацу — без проміжку, новий абзац — звичайний проміжок
                p.gapBefore = if (line == 0) lastAfter + st.before else 0f
            }
            p.texts.add(TextSlice(layout, line, end - 1, st.left, y, ci, bi))
            y += h
            p.contentBottom = maxOf(p.contentBottom, y)
            line = end
            if (line < n) p = startPage(ci, bi, layout.getLineStart(line))
        }
        y += st.after
        lastAfter = st.after
    }

    private fun placeImage(ci: Int, bi: Int, block: ImageBlock) {
        val size = imageSize(block.src) ?: return
        val iw = size[0].toFloat()
        val ih = size[1].toFloat()
        if (iw <= 0f || ih <= 0f) return
        var w = min(W, iw * m.density)
        var h = w * ih / iw
        if (h > H) {
            h = H; w = h * iw / ih
        }
        if (w < 4f || h < 4f) return
        var p = page(ci, bi, 0)
        if (y > 0f && y + h > H) p = startPage(ci, bi, 0)
        if (p.texts.isEmpty() && p.images.isEmpty() && !p.chapterStart) p.gapBefore = lastAfter
        val x = (W - w) / 2f
        p.images.add(ImageSlot(block.src, RectF(x, y, x + w, y + h)))
        p.contentBottom = maxOf(p.contentBottom, y + h)
        y += h + 0.6f * em
        lastAfter = 0.6f * em
    }
}
