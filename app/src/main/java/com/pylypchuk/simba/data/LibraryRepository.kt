package com.pylypchuk.simba.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.pylypchuk.simba.L
import com.pylypchuk.simba.R
import com.pylypchuk.simba.book.BookLoader
import com.pylypchuk.simba.book.BookFormats
import com.pylypchuk.simba.book.UnsupportedBookException
import com.pylypchuk.simba.book.decodeSampled
import com.pylypchuk.simba.book.naturalCompare
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.io.IOException
import java.util.UUID

/** Бібліотека: файли книг копіюються у внутрішнє сховище, опис зберігається у library.json. */
class LibraryRepository(private val ctx: Context) {
    private val indexFile = File(ctx.filesDir, "library.json")
    private val booksDir = File(ctx.filesDir, "books").apply { mkdirs() }
    private val coversDir = File(ctx.filesDir, "covers").apply { mkdirs() }

    private val _books = MutableStateFlow(load())
    val books: StateFlow<List<BookEntry>> = _books.asStateFlow()

    fun get(id: String): BookEntry? = _books.value.firstOrNull { it.id == id }
    fun fileOf(e: BookEntry) = File(booksDir, e.fileName)
    fun coverFile(id: String) = File(coversDir, "$id.jpg")

    private fun load(): List<BookEntry> = try {
        if (!indexFile.exists()) emptyList() else {
            val arr = JSONArray(indexFile.readText())
            List(arr.length()) { arr.getJSONObject(it) }.mapNotNull { BookEntry.fromJson(it) }
        }
    } catch (e: Exception) {
        emptyList()
    }

    private val writeLock = Any()
    private fun persist(list: List<BookEntry>) = synchronized(writeLock) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        val tmp = File(indexFile.path + ".tmp")
        tmp.writeText(arr.toString())
        if (!tmp.renameTo(indexFile)) {
            indexFile.delete(); tmp.renameTo(indexFile)
        }
    }

    fun update(id: String, transform: (BookEntry) -> BookEntry) {
        _books.update { list -> list.map { if (it.id == id) transform(it) else it } }
        persist(_books.value)
    }

    /** Дочитує жанри й серію для книг, у яких їх ще не шукали (одним записом у кінці). */
    fun scanMetadata() {
        val todo = _books.value.filter { it.metaV < com.pylypchuk.simba.book.BookMeta.VERSION }
        if (todo.isEmpty()) return
        val found = todo.associate { e ->
            e.id to (runCatching { com.pylypchuk.simba.book.BookMeta.read(fileOf(e), e.format) }.getOrNull()
                ?: com.pylypchuk.simba.book.BookMeta.Meta())
        }
        _books.update { list ->
            list.map { e ->
                found[e.id]?.let { m -> e.copy(genres = m.genres, series = m.series, metaV = com.pylypchuk.simba.book.BookMeta.VERSION) } ?: e
            }
        }
        persist(_books.value)
    }

    /** Жанри й серія, вписані вручну. */
    fun setMeta(id: String, genres: List<String>, series: String) =
        update(id) { it.copy(genres = genres, series = series.trim(), metaV = com.pylypchuk.simba.book.BookMeta.VERSION) }

    fun markOpened(id: String) = update(id) { it.copy(lastOpened = System.currentTimeMillis()) }

    fun saveProgress(id: String, position: Position, progress: Float, scrollFrac: Float = 0f) =
        update(id) { it.copy(position = position, progress = progress.coerceIn(0f, 1f), scrollFrac = scrollFrac) }

    /** PDF/CBZ: сторінка + масштаб і зсув, щоб відкрити документ рівно так, як його закрили. */
    fun savePagedState(id: String, page: Int, progress: Float, zoom: Float, panX: Float, panY: Float, scrollFrac: Float = 0f) =
        update(id) {
            it.copy(
                position = Position(page), progress = progress.coerceIn(0f, 1f),
                zoom = zoom, panX = panX, panY = panY, scrollFrac = scrollFrac,
            )
        }

    fun setBookmarks(id: String, marks: List<Bookmark>) = update(id) { it.copy(bookmarks = marks) }

    fun setQuotes(id: String, quotes: List<Quote>) = update(id) { it.copy(quotes = quotes) }

    fun setReturnPoint(id: String, point: Position?) = update(id) { it.copy(returnPoint = point) }

    fun setFinished(id: String, finished: Boolean) =
        update(id) { it.copy(finished = finished, progress = if (finished) 1f else it.progress.coerceAtMost(0.99f)) }

    fun delete(id: String) {
        val e = get(id) ?: return
        fileOf(e).delete()
        coverFile(id).delete()
        _books.update { list -> list.filterNot { it.id == id } }
        persist(_books.value)
    }

    /** Імпорт файла з Uri. Повертає існуючий запис, якщо ця книга вже є в бібліотеці. */
    suspend fun import(uri: Uri): BookEntry = withContext(Dispatchers.IO) {
        val cr = ctx.contentResolver
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "book"
        var size = -1L
        if (uri.scheme == "content") {
            runCatching {
                cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        if (!c.isNull(0)) name = c.getString(0)
                        if (!c.isNull(1)) size = c.getLong(1)
                    }
                }
            }
        }

        val id = UUID.randomUUID().toString()
        val tmp = File(booksDir, "$id.tmp")
        try {
            (cr.openInputStream(uri) ?: throw IOException(L.s(R.string.error_open_file))).use { input ->
                tmp.outputStream().use { input.copyTo(it, 64 * 1024) }
            }
        } catch (t: Throwable) {
            tmp.delete(); throw t
        }
        val realSize = tmp.length()
        _books.value.firstOrNull { it.originalName == name && it.size == realSize }?.let {
            tmp.delete(); return@withContext it
        }

        val format = BookFormats.detect(tmp, name) ?: run {
            tmp.delete(); throw UnsupportedBookException(L.s(R.string.error_format_unsupported, name))
        }
        val file = File(booksDir, "$id.${format.ext}")
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, true); tmp.delete()
        }

        try {
            val baseTitle = name.substringBeforeLast('.').removeSuffix(".fb2").replace('_', ' ').trim()
            var title = baseTitle
            var author = ""
            var cover: Bitmap? = null
            if (format.isPaged) {
                BookLoader.openPaged(file, format).use { doc -> cover = doc.render(0, 360) }
            } else {
                val book = BookLoader.load(file, format, baseTitle)
                try {
                    title = book.title.ifBlank { baseTitle }
                    author = book.author
                    cover = book.coverImage?.let { decodeSampled(it, 480) }
                } finally {
                    book.close()
                }
            }
            val hasCover = cover?.let { bmp ->
                runCatching {
                    coverFile(id).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                }.isSuccess
            } ?: false
            val meta = runCatching { com.pylypchuk.simba.book.BookMeta.read(file, format) }.getOrNull()
            val entry = BookEntry(
                id = id, title = title, author = author, format = format, fileName = file.name,
                originalName = name, size = realSize, hasCover = hasCover, added = System.currentTimeMillis(),
                genres = meta?.genres.orEmpty(), series = meta?.series.orEmpty(), metaV = com.pylypchuk.simba.book.BookMeta.VERSION,
            )
            _books.update { it + entry }
            persist(_books.value)
            entry
        } catch (t: Throwable) {
            file.delete()
            coverFile(id).delete()
            throw if (t is OutOfMemoryError) UnsupportedBookException(L.s(R.string.error_too_big)) else t
        }
    }

    /**
     * Імпорт цілої папки (разом із підпапками). Додаються лише файли підтримуваних форматів;
     * книги, які вже є в бібліотеці, не дублюються.
     */
    suspend fun importFolder(treeUri: Uri, progress: (done: Int, total: Int) -> Unit): FolderImportResult =
        withContext(Dispatchers.IO) {
            val cr = ctx.contentResolver
            val rootId = DocumentsContract.getTreeDocumentId(treeUri)
            var folderName = ""
            runCatching {
                cr.query(
                    DocumentsContract.buildDocumentUriUsingTree(treeUri, rootId),
                    arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null,
                )?.use { c -> if (c.moveToFirst() && !c.isNull(0)) folderName = c.getString(0) }
            }

            val files = ArrayList<Pair<String, String>>() // documentId → ім'я
            val queue = ArrayDeque<String>().apply { add(rootId) }
            var visited = 0
            while (queue.isNotEmpty() && visited++ < 5000) {
                val parent = queue.removeFirst()
                val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parent)
                runCatching {
                    cr.query(
                        children,
                        arrayOf(
                            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                            DocumentsContract.Document.COLUMN_MIME_TYPE,
                        ),
                        null, null, null,
                    )?.use { c ->
                        while (c.moveToNext()) {
                            val docId = c.getString(0)
                            val name = c.getString(1).orEmpty()
                            val mime = c.getString(2).orEmpty()
                            if (mime == DocumentsContract.Document.MIME_TYPE_DIR) queue.add(docId)
                            else if (isSupportedName(name)) files.add(docId to name)
                        }
                    }
                }
            }
            files.sortWith { a, b -> naturalCompare(a.second, b.second) }

            val known = _books.value.mapTo(HashSet()) { it.id }
            val imported = ArrayList<BookEntry>()
            var failed = 0
            files.forEachIndexed { i, (docId, _) ->
                progress(i, files.size)
                try {
                    imported.add(import(DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)))
                } catch (t: Throwable) {
                    failed++
                }
            }
            progress(files.size, files.size)
            val books = imported.distinctBy { it.id }
            FolderImportResult(folderName, books, failed, files.size, added = books.count { it.id !in known })
        }

    companion object {
        private val SUPPORTED = listOf(
            ".epub", ".fb2", ".fb2.zip", ".mobi", ".azw", ".azw3", ".prc", ".pdb", ".pdf",
            ".docx", ".odt", ".rtf", ".txt", ".html", ".htm", ".xhtml", ".cbz",
        )

        fun isSupportedName(name: String) = SUPPORTED.any { name.endsWith(it, ignoreCase = true) }
    }
}

/** [books] — усі книги папки (і нові, і ті, що вже були в бібліотеці); [added] — скільки з них нових. */
class FolderImportResult(val folderName: String, val books: List<BookEntry>, val failed: Int, val total: Int, val added: Int)
