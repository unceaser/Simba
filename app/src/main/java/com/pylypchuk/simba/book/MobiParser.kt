package com.pylypchuk.simba.book

import com.pylypchuk.simba.L
import com.pylypchuk.simba.R
import org.jsoup.Jsoup
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.Charset

/**
 * Kindle MOBI / AZW / PRC (PalmDOC і без стиснення).
 * Книги з DRM або стисненням HUFF/CDIC не підтримуються.
 */
object MobiParser {

    fun parse(file: File, fallbackTitle: String): BookContent {
        val data = file.readBytes()
        fun u8(o: Int) = data[o].toInt() and 0xFF
        fun u16(o: Int) = (u8(o) shl 8) or u8(o + 1)
        fun u32(o: Int) = (u16(o) shl 16) or u16(o + 2)

        if (data.size < 78 + 8) throw UnsupportedBookException(L.s(R.string.error_damaged_file))
        val numRecords = u16(76)
        val offsets = IntArray(numRecords) { u32(78 + it * 8) }
        fun record(i: Int): ByteArray {
            if (i < 0 || i >= numRecords) return ByteArray(0)
            val start = offsets[i]
            val end = if (i + 1 < numRecords) offsets[i + 1] else data.size
            return if (start in 0..end && end <= data.size) data.copyOfRange(start, end) else ByteArray(0)
        }

        val r0 = offsets[0]
        val compression = u16(r0)
        val textRecords = u16(r0 + 8)
        val encryption = u16(r0 + 12)
        if (encryption != 0) throw UnsupportedBookException(L.s(R.string.error_drm))
        if (compression == 17480) throw UnsupportedBookException(L.s(R.string.error_huff))

        var encoding = 1252
        var firstImage = -1
        var extraFlags = 0
        var title = ""
        var author = ""
        var coverIndex = -1
        val isMobi = String(data, r0 + 16, 4, Charsets.ISO_8859_1) == "MOBI"
        if (isMobi) {
            val headerLen = u32(r0 + 20)
            encoding = u32(r0 + 28)
            val nameOff = u32(r0 + 84)
            val nameLen = u32(r0 + 88)
            firstImage = u32(r0 + 108)
            if (headerLen >= 0xE4) extraFlags = u16(r0 + 0xF2)
            val cs = if (encoding == 65001) Charsets.UTF_8 else Charset.forName("windows-1252")
            if (nameOff > 0 && r0 + nameOff + nameLen <= data.size) title = String(data, r0 + nameOff, nameLen, cs)

            // EXTH: автор, назва, обкладинка
            if ((u32(r0 + 0x80) and 0x40) != 0) {
                var p = r0 + 16 + headerLen
                if (p + 12 < data.size && String(data, p, 4, Charsets.ISO_8859_1) == "EXTH") {
                    val count = u32(p + 8)
                    p += 12
                    repeat(count) {
                        if (p + 8 > data.size) return@repeat
                        val type = u32(p)
                        val len = u32(p + 4)
                        if (len < 8 || p + len > data.size) return@repeat
                        val value = data.copyOfRange(p + 8, p + len)
                        when (type) {
                            100 -> author = if (author.isEmpty()) String(value, cs) else "$author, ${String(value, cs)}"
                            503 -> title = String(value, cs)
                            201 -> if (value.size >= 4) coverIndex = ((value[0].toInt() and 0xFF) shl 24) or
                                ((value[1].toInt() and 0xFF) shl 16) or ((value[2].toInt() and 0xFF) shl 8) or
                                (value[3].toInt() and 0xFF)
                        }
                        p += len
                    }
                }
            }
        }

        val raw = ByteArrayOutputStream()
        for (i in 1..textRecords) {
            var rec = record(i)
            val trail = trailingSize(rec, extraFlags)
            if (trail in 1..rec.size) rec = rec.copyOf(rec.size - trail)
            raw.write(if (compression == 2) palmDocDecompress(rec) else rec)
        }
        val charset = if (encoding == 65001) Charsets.UTF_8 else Charset.forName("windows-1252")
        val html = String(raw.toByteArray(), charset)

        val doc = Jsoup.parse(html)
        val conv = HtmlConverter(resolveImage = { src ->
            when {
                src.startsWith("recindex:") -> src.removePrefix("recindex:").toIntOrNull()?.let { "rec:${firstImage + it - 1}" }
                src.startsWith("kindle:embed:") -> src.removePrefix("kindle:embed:").substringBefore('?')
                    .toIntOrNull(32)?.let { "rec:${firstImage + it - 1}" }

                else -> null
            }
        })
        conv.convertChildren(doc.body())
        val name = title.ifBlank { fallbackTitle }
        val (chapters, toc) = ChapterSplitter.split(conv.blocks, name)
        val loader: (String) -> ByteArray? = { key ->
            key.removePrefix("rec:").toIntOrNull()?.let { record(it) }?.takeIf { it.isNotEmpty() }
        }
        val cover = if (firstImage > 0 && coverIndex >= 0) loader("rec:${firstImage + coverIndex}") else null
        return BookContent(name, author, chapters, toc, cover, imageLoader = loader)
    }

    private fun trailingSize(rec: ByteArray, flags: Int): Int {
        var size = rec.size
        var num = 0
        fun entry(sz: Int): Int {
            var bitpos = 0
            var result = 0
            var s = sz
            while (s > 0) {
                val v = rec[s - 1].toInt() and 0xFF
                result = result or ((v and 0x7F) shl bitpos)
                bitpos += 7
                s--
                if ((v and 0x80) != 0 || bitpos >= 28) break
            }
            return result
        }

        var test = flags shr 1
        while (test != 0) {
            if ((test and 1) != 0) num += entry(size - num)
            test = test shr 1
        }
        if ((flags and 1) != 0 && size - num - 1 >= 0) num += (rec[size - num - 1].toInt() and 0x3) + 1
        size = num
        return size
    }

    private fun palmDocDecompress(src: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(src.size * 2)
        val buf = ByteArray(8192 * 2)
        var len = 0
        fun put(b: Int) {
            if (len < buf.size) buf[len] = b.toByte()
            len++
        }

        var i = 0
        while (i < src.size) {
            val c = src[i++].toInt() and 0xFF
            when {
                c in 1..8 -> repeat(c) { if (i < src.size) put(src[i++].toInt() and 0xFF) }
                c < 0x80 -> put(c)
                c >= 0xC0 -> {
                    put(' '.code); put(c xor 0x80)
                }

                else -> {
                    if (i >= src.size) break
                    val c2 = src[i++].toInt() and 0xFF
                    val pair = (c shl 8) or c2
                    val dist = (pair shr 3) and 0x7FF
                    val n = (pair and 7) + 3
                    repeat(n) {
                        val from = len - dist
                        put(if (from in 0 until minOf(len, buf.size)) buf[from].toInt() and 0xFF else ' '.code)
                    }
                }
            }
        }
        out.write(buf, 0, minOf(len, buf.size))
        return out.toByteArray()
    }
}
