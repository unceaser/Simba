package com.pylypchuk.simba.reader

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pylypchuk.simba.Graph
import com.pylypchuk.simba.L
import com.pylypchuk.simba.R
import com.pylypchuk.simba.book.BookContent
import com.pylypchuk.simba.book.BookLoader
import com.pylypchuk.simba.book.TextBlock
import com.pylypchuk.simba.book.decodeSampled
import com.pylypchuk.simba.data.Bookmark
import com.pylypchuk.simba.data.Position
import com.pylypchuk.simba.data.Quote
import com.pylypchuk.simba.data.ReaderSettings
import com.pylypchuk.simba.data.SessionTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

class SearchHit(val position: Position, val text: String, val matchStart: Int, val matchLength: Int, val chapter: String)

/**
 * Стан відкритої книги: завантаження, розбиття на сторінки, точна позиція читання,
 * закладки, цитати, пошук, точка повернення та облік сесій читання.
 *
 * @param jumpTo відкрити книгу одразу в цьому місці (наприклад, на цитаті);
 *               місце, де людина зупинилась, стає точкою повернення.
 */
class ReaderController(val bookId: String, jumpTo: Position? = null) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val entry = Graph.library.get(bookId)

    var book by mutableStateOf<BookContent?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var pagination by mutableStateOf<Pagination?>(null)
        private set
    var paginating by mutableStateOf(false)
        private set
    var progress by mutableFloatStateOf(0f)
        private set
    var currentPage by mutableIntStateOf(0)
        private set
    var bookmarks by mutableStateOf(entry?.bookmarks ?: emptyList())
        private set
    var quotes by mutableStateOf(entry?.quotes ?: emptyList())
        private set
    var returnPoint by mutableStateOf(entry?.returnPoint)
        private set

    /** Режим прокрутки: частка висоти першої видимої сторінки, що прокручена вгору. */
    var scrollFrac: Float = entry?.scrollFrac ?: 0f
        private set

    /**
     * Точне місце читання. Змінюється лише тоді, коли людина сама перейшла на іншу сторінку,
     * тому після перерозбиття (інший шрифт, поворот) і при повторному відкритті книга
     * повертається рівно туди ж — без поступового "сповзання" назад.
     */
    private var anchor: Position = jumpTo ?: entry?.position ?: Position()
    private var lastJumpTarget = -1
    private var job: Job? = null
    private var key: Any? = null
    private var saveJob: Job? = null
    private var disposed = false

    private val tracker = SessionTracker(bookId, entry?.title.orEmpty(), entry?.format?.label.orEmpty()) {
        Graph.sessions.add(it)
    }

    private val bitmaps = object : LruCache<String, Bitmap>(24 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount / 1024
    }
    private val sizes = ConcurrentHashMap<String, IntArray>()

    init {
        if (jumpTo != null && entry != null) {
            val back = entry.returnPoint ?: entry.position
            if (back != jumpTo) setReturn(back)
            scrollFrac = 0f
        }
        scope.launch {
            try {
                val e = entry ?: throw IllegalStateException(L.s(R.string.book_not_found))
                val loaded = withContext(Dispatchers.IO) { BookLoader.load(Graph.library.fileOf(e), e.format, e.title) }
                if (disposed) loaded.close() else book = loaded
                Graph.library.markOpened(bookId)
            } catch (t: Throwable) {
                if (!disposed) error = t.message ?: t.javaClass.simpleName
            }
        }
    }

    // ---------- Розбиття на сторінки ----------

    fun paginate(settings: ReaderSettings, typeface: Typeface, metrics: PageMetrics) {
        val b = book ?: return
        if (metrics.width < 50 || metrics.height < 50) return
        val k = Triple(settings.layoutKey(), metrics, typeface)
        if (k == key) return
        key = k
        job?.cancel()
        paginating = true
        progress = 0f
        job = scope.launch(Dispatchers.Default) {
            val result = Paginator(b, settings, typeface, metrics) { imageSize(it) }.paginate { progress = it }
            withContext(Dispatchers.Main) {
                currentPage = result.pageFor(anchor).coerceIn(0, result.pages.size - 1)
                pagination = result
                paginating = false
                returnPoint?.let { rp -> if (result.pageFor(rp) == currentPage) clearReturn() }
            }
        }
    }

    /** Сторінку змінив пейджер (гортання, перехід). */
    fun onPageChanged(page: Int, keepScroll: Boolean = false) {
        val p = pagination ?: return
        if (page !in p.pages.indices) return
        val prev = currentPage
        currentPage = page
        val start = p.pages[page].start
        val next = p.pages.getOrNull(page + 1)?.start
        // Якщо точне місце читання вже на цій сторінці — не "округлюємо" його до початку сторінки
        if (!(anchor >= start && (next == null || anchor < next))) anchor = start
        if (!keepScroll) scrollFrac = 0f
        when {
            page == prev + 1 -> tracker.pageTurn()
            page != prev -> tracker.activity()
        }
        returnPoint?.let { rp -> if (page != lastJumpTarget && p.pageFor(rp) == page) clearReturn() }
        scheduleSave()
    }

    /** Режим прокрутки: перша видима сторінка та наскільки її прокручено. */
    fun onScrolled(page: Int, offsetPx: Int, pageHeightPx: Int) {
        if (page != currentPage) onPageChanged(page, keepScroll = true)
        val frac = if (pageHeightPx > 0) (offsetPx.toFloat() / pageHeightPx).coerceIn(0f, 1f) else 0f
        if (frac != scrollFrac) {
            scrollFrac = frac
            scheduleSave()
        }
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(500)
            saveNow()
        }
    }

    fun saveNow() {
        val p = pagination ?: return
        if (p.pages.isEmpty()) return
        Graph.library.saveProgress(bookId, anchor, currentFraction(), scrollFrac)
    }

    private fun currentFraction(): Float {
        val p = pagination ?: return entry?.progress ?: 0f
        return if (p.pages.size <= 1) 1f else currentPage.toFloat() / (p.pages.size - 1)
    }

    fun pageOf(pos: Position): Int = pagination?.pageFor(pos) ?: 0

    // ---------- Точка повернення ----------

    /** Викликати перед переходом на далеку сторінку (зміст, пошук, цитата, повзунок…). */
    fun beginJump(target: Int) {
        if (pagination == null || abs(target - currentPage) <= 1) return
        // Нову точку ставимо, лише якщо людина відтоді вже почитала в іншому місці
        if (returnPoint == null || abs(currentPage - lastJumpTarget) > 2) setReturn(anchor)
        lastJumpTarget = target
    }

    private var slideAnchor: Position? = null
    private var slidePage = 0

    /** Повзунок: запам'ятовуємо місце до початку перетягування… */
    fun beginSlide() {
        slideAnchor = anchor
        slidePage = currentPage
    }

    /**
     * …і якщо перейшли далеко — пропонуємо повернутися туди.
     * [target] — сторінка, на якій відпустили повзунок (пейджер може ще не встигнути на неї перегорнути).
     */
    fun endSlide(target: Int?) {
        val from = slideAnchor ?: return
        slideAnchor = null
        val end = target ?: currentPage
        if (abs(end - slidePage) <= 1) return
        if (returnPoint == null || abs(slidePage - lastJumpTarget) > 2) setReturn(from)
        lastJumpTarget = end
    }

    /** Повертає номер сторінки, де людина зупинилась, і забуває точку повернення. */
    fun takeReturn(): Int? {
        val rp = returnPoint ?: return null
        clearReturn()
        anchor = rp
        return pageOf(rp)
    }

    fun clearReturn() {
        returnPoint = null
        Graph.library.setReturnPoint(bookId, null)
    }

    private fun setReturn(p: Position) {
        returnPoint = p
        Graph.library.setReturnPoint(bookId, p)
    }

    // ---------- Сесії читання ----------

    fun onResume() = tracker.begin(currentFraction())

    fun onPause() {
        saveNow()
        tracker.end(currentFraction())
    }

    /** Спрацював таймер сну: людина, найімовірніше, заснула — довгу паузу не зараховуємо. */
    fun onFellAsleep() {
        saveNow()
        tracker.end(currentFraction(), tailCap = 60_000)
    }

    fun onUserActivity() = tracker.activity()

    // ---------- Закладки ----------

    private fun bookmarksOnPage(page: Int): List<Bookmark> {
        val p = pagination ?: return emptyList()
        val start = p.pages.getOrNull(page)?.start ?: return emptyList()
        val next = p.pages.getOrNull(page + 1)?.start
        return bookmarks.filter { it.position >= start && (next == null || it.position < next) }
    }

    fun isBookmarked(page: Int) = bookmarksOnPage(page).isNotEmpty()

    fun toggleBookmark() {
        val p = pagination ?: return
        val page = p.pages.getOrNull(currentPage) ?: return
        val existing = bookmarksOnPage(currentPage)
        bookmarks = if (existing.isNotEmpty()) bookmarks - existing.toSet() else {
            val chapter = book?.chapters?.getOrNull(page.start.chapter)?.title.orEmpty()
            (bookmarks + Bookmark(page.start, page.snippet(), chapter, System.currentTimeMillis())).sortedBy { it.position }
        }
        Graph.library.setBookmarks(bookId, bookmarks)
    }

    fun removeBookmark(b: Bookmark) {
        bookmarks = bookmarks - b
        Graph.library.setBookmarks(bookId, bookmarks)
    }

    // ---------- Виділення та цитати ----------

    private fun textBlock(chapter: Int, block: Int): TextBlock? =
        book?.chapters?.getOrNull(chapter)?.blocks?.getOrNull(block) as? TextBlock

    /** Слово під позицією (для довгого натискання). */
    fun wordAt(pos: Position): SelRange? {
        val t = textBlock(pos.chapter, pos.block)?.text ?: return null
        if (t.isEmpty()) return null
        fun isWord(c: Char) = c.isLetterOrDigit() || c == '\'' || c == '’' || c == 'ʼ' || c == '-' || c == '­'
        var o = pos.offset.coerceIn(0, t.length - 1)
        if (!isWord(t[o]) && o > 0 && isWord(t[o - 1])) o--
        if (!isWord(t[o])) {
            if (t[o].isWhitespace()) return null
            return SelRange(Position(pos.chapter, pos.block, o), Position(pos.chapter, pos.block, o + 1))
        }
        var s = o
        while (s > 0 && isWord(t[s - 1])) s--
        var e = o + 1
        while (e < t.length && isWord(t[e])) e++
        while (s < e && !t[s].isLetterOrDigit()) s++
        while (e > s && !t[e - 1].isLetterOrDigit()) e--
        if (e <= s) return null
        return SelRange(Position(pos.chapter, pos.block, s), Position(pos.chapter, pos.block, e))
    }

    /** Текст виділення (абзаци розділені переносом рядка). */
    fun textOf(r: SelRange): String {
        val b = book ?: return ""
        val sb = StringBuilder()
        var ch = r.start.chapter
        var bl = r.start.block
        while (ch < b.chapters.size && ch <= r.end.chapter) {
            val blocks = b.chapters[ch].blocks
            while (bl < blocks.size) {
                if (ch == r.end.chapter && bl > r.end.block) break
                val blk = blocks[bl]
                if (blk is TextBlock) {
                    val text = blk.text
                    val from = (if (ch == r.start.chapter && bl == r.start.block) r.start.offset else 0).coerceIn(0, text.length)
                    val to = (if (ch == r.end.chapter && bl == r.end.block) r.end.offset else text.length).coerceIn(0, text.length)
                    if (to > from) {
                        if (sb.isNotEmpty()) sb.append('\n')
                        sb.append(text, from, to)
                    }
                }
                bl++
            }
            ch++
            bl = 0
        }
        return sb.toString().replace('­', ' ').replace(Regex("[ \\t]+"), " ").trim()
    }

    fun addQuote(r: SelRange): Quote? {
        val text = textOf(r)
        if (text.isBlank()) return null
        val chapter = book?.chapters?.getOrNull(r.start.chapter)?.title.orEmpty()
        val q = Quote(UUID.randomUUID().toString(), r.start, r.end, text, chapter, System.currentTimeMillis())
        quotes = (quotes + q).sortedBy { it.start }
        Graph.library.setQuotes(bookId, quotes)
        return q
    }

    fun removeQuote(id: String) {
        quotes = quotes.filterNot { it.id == id }
        Graph.library.setQuotes(bookId, quotes)
    }

    fun quoteAt(pos: Position): Quote? = quotes.firstOrNull { pos >= it.start && pos < it.end }

    // ---------- Пошук ----------

    suspend fun search(query: String): List<SearchHit> = withContext(Dispatchers.Default) {
        val b = book ?: return@withContext emptyList()
        val q = query.trim()
        if (q.length < 2) return@withContext emptyList()
        val res = ArrayList<SearchHit>()
        outer@ for ((ci, ch) in b.chapters.withIndex()) {
            for ((bi, bl) in ch.blocks.withIndex()) {
                if (bl !is TextBlock) continue
                val s = bl.text.toString()
                var idx = s.indexOf(q, ignoreCase = true)
                while (idx >= 0) {
                    val from = (idx - 50).coerceAtLeast(0)
                    val to = (idx + q.length + 70).coerceAtMost(s.length)
                    val prefix = if (from > 0) "…" else ""
                    val snippet = prefix + s.substring(from, to).replace('\n', ' ') + if (to < s.length) "…" else ""
                    res.add(SearchHit(Position(ci, bi, idx), snippet, idx - from + prefix.length, q.length, ch.title))
                    if (res.size >= 300) break@outer
                    idx = s.indexOf(q, idx + q.length, ignoreCase = true)
                }
            }
        }
        res
    }

    // ---------- Зображення ----------

    private fun imageSize(src: String): IntArray? {
        sizes[src]?.let { return it }
        val bytes = book?.loadImage(src) ?: return null
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        if (o.outWidth <= 0) return null
        return intArrayOf(o.outWidth, o.outHeight).also { sizes[src] = it }
    }

    fun cachedBitmap(src: String): Bitmap? = bitmaps.get(src)

    suspend fun loadBitmap(src: String, maxWidth: Int): Bitmap? {
        bitmaps.get(src)?.let { return it }
        return withContext(Dispatchers.IO) {
            val bytes = book?.loadImage(src) ?: return@withContext null
            runCatching { decodeSampled(bytes, maxWidth.coerceAtLeast(64)) }.getOrNull()
        }?.also { bitmaps.put(src, it) }
    }

    fun dispose() {
        if (disposed) return
        disposed = true
        saveJob?.cancel()
        saveNow()
        tracker.end(currentFraction())
        scope.cancel()
        book?.close()
        bitmaps.evictAll()
    }
}
