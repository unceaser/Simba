package com.pylypchuk.simba.data

import org.json.JSONArray
import org.json.JSONObject

enum class BookFormat(val label: String, val ext: String, val isPaged: Boolean = false) {
    EPUB("EPUB", "epub"),
    FB2("FB2", "fb2"),
    FB2ZIP("FB2", "fb2.zip"),
    TXT("TXT", "txt"),
    HTML("HTML", "html"),
    DOCX("DOCX", "docx"),
    ODT("ODT", "odt"),
    RTF("RTF", "rtf"),
    MOBI("MOBI", "mobi"),
    PDF("PDF", "pdf", true),
    CBZ("CBZ", "cbz", true),
}

/** Позиція в книзі: розділ, блок, символ. Для PDF/CBZ [chapter] — номер сторінки. */
data class Position(val chapter: Int = 0, val block: Int = 0, val offset: Int = 0) : Comparable<Position> {
    override fun compareTo(other: Position): Int =
        compareValuesBy(this, other, { it.chapter }, { it.block }, { it.offset })

    fun toJson(): JSONObject = JSONObject().put("c", chapter).put("b", block).put("o", offset)

    companion object {
        fun fromJson(o: JSONObject?) =
            if (o == null) Position() else Position(o.optInt("c"), o.optInt("b"), o.optInt("o"))
    }
}

data class Bookmark(val position: Position, val text: String, val chapterTitle: String, val created: Long) {
    fun toJson(): JSONObject = JSONObject()
        .put("p", position.toJson()).put("t", text).put("ch", chapterTitle).put("at", created)

    companion object {
        fun fromJson(o: JSONObject) = Bookmark(
            Position.fromJson(o.optJSONObject("p")), o.optString("t"), o.optString("ch"), o.optLong("at"),
        )
    }
}

/** Збережена цитата: діапазон тексту [start, end) і сам текст. */
data class Quote(
    val id: String,
    val start: Position,
    val end: Position,
    val text: String,
    val chapterTitle: String,
    val created: Long,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("s", start.toJson()).put("e", end.toJson())
        .put("t", text).put("ch", chapterTitle).put("at", created)

    companion object {
        fun fromJson(o: JSONObject) = Quote(
            o.optString("id"), Position.fromJson(o.optJSONObject("s")), Position.fromJson(o.optJSONObject("e")),
            o.optString("t"), o.optString("ch"), o.optLong("at"),
        )
    }
}

data class BookEntry(
    val id: String,
    val title: String,
    val author: String,
    val format: BookFormat,
    val fileName: String,
    val originalName: String,
    val size: Long,
    val hasCover: Boolean,
    val added: Long,
    val lastOpened: Long = 0,
    val progress: Float = 0f,
    val position: Position = Position(),
    val bookmarks: List<Bookmark> = emptyList(),
    val finished: Boolean = false,
    val quotes: List<Quote> = emptyList(),
    /** Місце, куди можна повернутися після переходу до цитати, розділу тощо. */
    val returnPoint: Position? = null,
    /** Режим прокрутки: на яку частку висоти сторінки прокручено першу видиму сторінку. */
    val scrollFrac: Float = 0f,
    /** PDF/CBZ: масштаб і зсув (у частках розміру екрана) поточної сторінки. */
    val zoom: Float = 1f,
    val panX: Float = 0f,
    val panY: Float = 0f,
    /** Жанри й серія з метаданих книги (EPUB dc:subject / серія Calibre, FB2 genre / sequence). */
    val genres: List<String> = emptyList(),
    val series: String = "",
    /** Версія сканування метаданих: 0 — ще не читали жанри й серію. */
    val metaV: Int = 0,
) {
    val isNew get() = lastOpened == 0L
    val isFinished get() = finished || progress >= 0.995f

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("title", title).put("author", author).put("format", format.name)
        .put("file", fileName).put("orig", originalName).put("size", size).put("cover", hasCover)
        .put("added", added).put("opened", lastOpened).put("progress", progress.toDouble())
        .put("pos", position.toJson()).put("finished", finished)
        .put("bookmarks", JSONArray().apply { bookmarks.forEach { put(it.toJson()) } })
        .put("quotes", JSONArray().apply { quotes.forEach { put(it.toJson()) } })
        .put("ret", returnPoint?.toJson())
        .put("scroll", scrollFrac.toDouble()).put("zoom", zoom.toDouble())
        .put("panX", panX.toDouble()).put("panY", panY.toDouble())
        .put("genres", JSONArray().apply { genres.forEach { put(it) } }).put("series", series).put("metaV", metaV)

    companion object {
        fun fromJson(o: JSONObject): BookEntry? = try {
            val marks = o.optJSONArray("bookmarks")
            val quotes = o.optJSONArray("quotes")
            BookEntry(
                id = o.getString("id"),
                title = o.optString("title"),
                author = o.optString("author"),
                format = BookFormat.valueOf(o.getString("format")),
                fileName = o.getString("file"),
                originalName = o.optString("orig"),
                size = o.optLong("size"),
                hasCover = o.optBoolean("cover"),
                added = o.optLong("added"),
                lastOpened = o.optLong("opened"),
                progress = o.optDouble("progress", 0.0).toFloat(),
                position = Position.fromJson(o.optJSONObject("pos")),
                bookmarks = if (marks == null) emptyList() else List(marks.length()) { Bookmark.fromJson(marks.getJSONObject(it)) },
                finished = o.optBoolean("finished"),
                quotes = if (quotes == null) emptyList() else List(quotes.length()) { Quote.fromJson(quotes.getJSONObject(it)) },
                returnPoint = o.optJSONObject("ret")?.let { Position.fromJson(it) },
                scrollFrac = o.optDouble("scroll", 0.0).toFloat(),
                zoom = o.optDouble("zoom", 1.0).toFloat(),
                panX = o.optDouble("panX", 0.0).toFloat(),
                panY = o.optDouble("panY", 0.0).toFloat(),
                genres = o.optJSONArray("genres")?.let { a -> List(a.length()) { a.optString(it) } }.orEmpty(),
                series = o.optString("series"),
                metaV = o.optInt("metaV"),
            )
        } catch (e: Exception) {
            null
        }
    }
}
