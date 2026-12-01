package com.pylypchuk.simba.book

import com.pylypchuk.simba.L
import com.pylypchuk.simba.R
import com.pylypchuk.simba.data.BookFormat
import java.io.File
import java.util.zip.ZipFile

object BookLoader {

    fun load(file: File, format: BookFormat, title: String): BookContent = when (format) {
        BookFormat.EPUB -> EpubParser.parse(file)
        BookFormat.FB2 -> file.inputStream().buffered().use { Fb2Parser.parse(it) }
        BookFormat.FB2ZIP -> ZipFile(file).use { z ->
            val e = z.entries().asSequence().firstOrNull { it.name.endsWith(".fb2", true) }
                ?: throw UnsupportedBookException(L.s(R.string.error_no_fb2_in_zip))
            z.getInputStream(e).buffered().use { Fb2Parser.parse(it) }
        }

        BookFormat.TXT -> TxtParser.parse(file.readBytes(), title)
        BookFormat.HTML -> HtmlBookParser.parse(file, title)
        BookFormat.DOCX -> DocxParser.parse(file, title)
        BookFormat.ODT -> OdtParser.parse(file, title)
        BookFormat.RTF -> RtfParser.parse(file.readBytes(), title)
        BookFormat.MOBI -> MobiParser.parse(file, title)
        BookFormat.PDF, BookFormat.CBZ -> throw IllegalArgumentException("Paged format")
    }

    fun openPaged(file: File, format: BookFormat): PagedDocument = when (format) {
        BookFormat.PDF -> PdfPagedDocument(file)
        BookFormat.CBZ -> CbzPagedDocument(file)
        else -> throw IllegalArgumentException("Not a paged format")
    }
}

object BookFormats {

    fun detect(file: File, name: String): BookFormat? {
        val lower = name.lowercase()
        val head = ByteArray(2048).let { buf ->
            val n = file.inputStream().use { it.read(buf) }
            buf.copyOf(n.coerceAtLeast(0))
        }
        val headStr = String(head, Charsets.ISO_8859_1)

        if (headStr.startsWith("%PDF")) return BookFormat.PDF
        if (head.size >= 68) {
            val magic = headStr.substring(60, 68)
            if (magic == "BOOKMOBI" || magic == "TEXtREAd") return BookFormat.MOBI
        }
        if (headStr.startsWith("PK")) return detectZip(file, lower)
        if (headStr.startsWith("{\\rtf")) return BookFormat.RTF

        when {
            lower.endsWith(".fb2") -> return BookFormat.FB2
            lower.endsWith(".html") || lower.endsWith(".htm") || lower.endsWith(".xhtml") -> return BookFormat.HTML
            lower.endsWith(".rtf") -> return BookFormat.RTF
            lower.endsWith(".txt") -> return BookFormat.TXT
        }
        val sniff = headStr.lowercase()
        if ("<fictionbook" in sniff) return BookFormat.FB2
        if ("<html" in sniff || "<!doctype html" in sniff) return BookFormat.HTML

        val utf16 = head.size >= 2 && ((head[0] == 0xFF.toByte() && head[1] == 0xFE.toByte()) ||
            (head[0] == 0xFE.toByte() && head[1] == 0xFF.toByte()))
        if (!utf16 && head.count { it == 0.toByte() } > 0) return null // бінарний файл невідомого типу
        return BookFormat.TXT
    }

    private fun detectZip(file: File, lower: String): BookFormat? = try {
        ZipFile(file).use { z ->
            val names = z.entries().asSequence().map { it.name }.toList()
            val mime = z.getEntry("mimetype")?.let { e -> z.getInputStream(e).use { String(it.readBytes()) } }.orEmpty()
            when {
                "epub" in mime || names.any { it.endsWith(".opf", true) } -> BookFormat.EPUB
                "word/document.xml" in names -> BookFormat.DOCX
                "content.xml" in names && "opendocument" in mime -> BookFormat.ODT
                names.any { it.endsWith(".fb2", true) } -> BookFormat.FB2ZIP
                names.any { n -> CbzPagedDocument.IMAGE_EXT.any { n.endsWith(it, true) } } -> BookFormat.CBZ
                lower.endsWith(".epub") -> BookFormat.EPUB
                else -> null
            }
        }
    } catch (e: Exception) {
        null
    }
}
