package com.pylypchuk.simba.book

import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.SubscriptSpan
import android.text.style.SuperscriptSpan
import android.text.style.TypefaceSpan
import android.text.style.UnderlineSpan
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

/**
 * Перетворює дерево HTML/XHTML (або FB2 при [fb2] = true) у список блоків.
 * Інлайнове форматування зберігається як Android-спани.
 */
class HtmlConverter(
    private val fb2: Boolean = false,
    private val resolveImage: (String) -> String? = { null },
) {
    val blocks = ArrayList<Block>()
    val anchors = HashMap<String, Int>()

    private var sb = SpannableStringBuilder()
    private val kinds = ArrayList<BlockKind>()
    private val currentKind: BlockKind get() = kinds.lastOrNull() ?: BlockKind.PARAGRAPH

    fun convertChildren(e: Element?) {
        if (e == null) return
        for (n in e.childNodes()) walk(n)
        flush()
    }

    fun withKind(kind: BlockKind, body: () -> Unit) {
        flush()
        kinds.add(kind)
        body()
        flush()
        kinds.removeAt(kinds.size - 1)
    }

    fun flush() {
        val text = trim(sb)
        if (text.isNotEmpty() && !(text.length <= 2 && text.toString().trim() == "•")) {
            blocks.add(TextBlock(text, currentKind))
        }
        sb = SpannableStringBuilder()
    }

    fun walk(node: Node) {
        when (node) {
            is TextNode -> appendText(node.wholeText)
            is Element -> element(node)
        }
    }

    private fun addImage(key: String) {
        flush()
        blocks.add(ImageBlock(key))
    }

    private fun appendText(raw: String) {
        if (currentKind == BlockKind.PRE) {
            sb.append(raw)
            return
        }
        var s = WS.replace(raw, " ")
        if (s.isEmpty()) return
        if (s.startsWith(' ') && (sb.isEmpty() || sb[sb.length - 1].isWhitespace())) s = s.substring(1)
        if (s.isNotEmpty()) sb.append(s)
    }

    private fun imageSrc(e: Element): String? {
        e.attr("recindex").takeIf { it.isNotEmpty() }?.let { return "recindex:$it" }
        e.attr("src").takeIf { it.isNotEmpty() }?.let { return it }
        return e.attributes().firstOrNull { it.key.endsWith("href", ignoreCase = true) }?.value
    }

    private fun element(e: Element) {
        val tag = e.normalName().substringAfter(':')
        val id = e.id()
        if (id.isNotEmpty()) anchors.putIfAbsent(id, blocks.size)

        when (tag) {
            "script", "style", "head", "noscript", "binary", "description" -> return
            "br" -> {
                sb.append('\n'); return
            }

            "img", "image" -> {
                imageSrc(e)?.let(resolveImage)?.let { addImage(it) }
                return
            }

            "svg" -> {
                e.allElements.firstOrNull { it.normalName().substringAfter(':') == "image" }
                    ?.let { imageSrc(it) }?.let(resolveImage)?.let { addImage(it) }
                return
            }

            "hr" -> {
                flush(); blocks.add(TextBlock("✻  ✻  ✻", BlockKind.CENTER)); return
            }

            "empty-line", "pagebreak" -> {
                flush(); return
            }

            "td", "th" -> if (sb.isNotEmpty()) sb.append("   ")
        }
        if (tag == "title" && !fb2) return

        val kind = blockKind(tag, e)
        if (kind != null) {
            flush()
            kinds.add(kind)
            if (tag == "li") sb.append("•  ")
            for (c in e.childNodes()) walk(c)
            flush()
            kinds.removeAt(kinds.size - 1)
        } else {
            val start = sb.length
            for (c in e.childNodes()) walk(c)
            applySpans(tag, e, start, sb.length)
        }
    }

    private fun blockKind(tag: String, e: Element): BlockKind? = when (tag) {
        "h1" -> BlockKind.H1
        "h2" -> BlockKind.H2
        "h3", "h4", "h5", "h6" -> BlockKind.H3
        "blockquote" -> BlockKind.QUOTE
        "pre" -> BlockKind.PRE
        "center" -> BlockKind.CENTER
        "p", "div", "section", "article", "li", "dt", "dd", "tr", "figure", "figcaption",
        "table", "tbody", "thead", "ul", "ol", "dl", "body", "header", "footer", "aside",
        "nav", "main", "caption", "address" -> inherit(e)

        else -> if (fb2) fb2Kind(tag) else null
    }

    private fun fb2Kind(tag: String): BlockKind? = when (tag) {
        "subtitle" -> BlockKind.CENTER
        "epigraph" -> BlockKind.EPIGRAPH
        "poem", "stanza", "v" -> BlockKind.POEM
        "cite", "annotation" -> BlockKind.QUOTE
        "text-author" -> BlockKind.AUTHOR
        "title" -> BlockKind.H2
        else -> null
    }

    private fun inherit(e: Element): BlockKind {
        val k = currentKind
        if (k == BlockKind.PARAGRAPH) {
            val cls = e.className().lowercase()
            val st = e.attr("style").lowercase().replace(" ", "")
            if ("center" in cls || "text-align:center" in st) return BlockKind.CENTER
        }
        return k
    }

    private fun applySpans(tag: String, e: Element, start: Int, end: Int) {
        if (end <= start) return
        fun span(o: Any) = sb.setSpan(o, start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        when (tag) {
            "b", "strong" -> span(StyleSpan(Typeface.BOLD))
            "i", "em", "emphasis", "cite", "dfn", "var" -> span(StyleSpan(Typeface.ITALIC))
            "u", "ins" -> span(UnderlineSpan())
            "s", "strike", "del", "strikethrough" -> span(StrikethroughSpan())
            "sup" -> {
                span(SuperscriptSpan()); span(RelativeSizeSpan(0.7f))
            }

            "sub" -> {
                span(SubscriptSpan()); span(RelativeSizeSpan(0.7f))
            }

            "code", "tt", "kbd", "samp" -> span(TypefaceSpan("monospace"))
            "small" -> span(RelativeSizeSpan(0.85f))
            "big" -> span(RelativeSizeSpan(1.15f))
            "a" -> if (e.attr("type") == "note" || e.attr("epub:type") == "noteref" || e.hasClass("noteref")) {
                span(SuperscriptSpan()); span(RelativeSizeSpan(0.7f))
            }

            "span" -> {
                val st = e.attr("style").lowercase()
                if ("bold" in st) span(StyleSpan(Typeface.BOLD))
                if ("italic" in st) span(StyleSpan(Typeface.ITALIC))
            }
        }
    }

    private fun trim(s: SpannableStringBuilder): CharSequence {
        var a = 0
        var b = s.length
        while (a < b && s[a].isWhitespace()) a++
        while (b > a && s[b - 1].isWhitespace()) b--
        return if (a == 0 && b == s.length) s else s.subSequence(a, b)
    }

    companion object {
        private val WS = Regex("[ \\t\\n\\r\\f]+")
    }
}
