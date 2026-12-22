package com.pylypchuk.simba.manga

import android.content.Context
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import java.io.File
import java.security.MessageDigest
import java.util.Locale

/** Режими читалки манги (як у Mihon). */
enum class MangaMode { LTR, RTL, VERTICAL, WEBTOON }

@Serializable
data class ChapterEntry(
    val url: String,
    val name: String,
    val number: Float = -1f,
    val date: Long = 0,
    val scanlator: String? = null,
    val read: Boolean = false,
    val lastPage: Int = 0,
    val pages: Int = 0,
) {
    val key: String get() = mangaKey(url)
}

@Serializable
data class MangaEntry(
    val id: String,
    val sourceId: Long,
    val url: String,
    val title: String,
    val thumbnail: String? = null,
    val author: String? = null,
    val artist: String? = null,
    val description: String? = null,
    val genres: List<String> = emptyList(),
    val status: Int = SManga.UNKNOWN,
    val initialized: Boolean = false,
    val favorite: Boolean = false,
    val added: Long = 0,
    val lastRead: Long = 0,
    /** Порядок як у джерела: зазвичай найновіші першими. */
    val chapters: List<ChapterEntry> = emptyList(),
    val lastChapterUrl: String? = null,
    /** null — як у налаштуваннях за замовчуванням. */
    val mode: MangaMode? = null,
    /** null — підписку вимкнено. Інакше зберігаємо початок списку останньої перевірки. */
    val alertHistory: List<String>? = null,
    /** Час останнього успішного оновлення списку розділів. */
    val chaptersCheckedAt: Long = 0L,
    /** Оновлювати список розділів щоразу, як відкриваєш сторінку тайтлу (вмикається для кожного тайтлу окремо). */
    val refreshOnOpen: Boolean = false,
    @kotlinx.serialization.Transient val publisherChapters: List<PublisherChapter> = emptyList(),
) {
    fun needsChapterRefresh(now: Long = System.currentTimeMillis()): Boolean =
        !initialized || (chapters.isEmpty() && publisherChapters.isEmpty()) ||
            chaptersCheckedAt <= 0L || now - chaptersCheckedAt !in 0L until 300_000L

    /**
     * Чи оновлювати розділи при відкритті сторінки тайтлу: завжди, якщо їх ще немає;
     * інакше лише для тайтлів з увімкненим «Оновлювати при відкритті».
     */
    fun needsOpenRefresh(now: Long = System.currentTimeMillis()): Boolean =
        !initialized || (chapters.isEmpty() && publisherChapters.isEmpty()) ||
            (refreshOnOpen && needsChapterRefresh(now))

    val unread: Int get() = chapters.count { !it.read }
    val lastChapter: ChapterEntry? get() = chapters.firstOrNull { it.url == lastChapterUrl }

    /** Чи вже щось читали (місце читання або хоч один прочитаний розділ, наприклад з копії Mihon без історії). */
    val started: Boolean get() = lastRead > 0 || chapters.any { it.read }

    /**
     * Розділ, з якого продовжувати: розпочатий і недочитаний; інакше наступний після найновішого прочитаного
     * (пропущені "екстри" й післямови позаду не тягнуть назад); інакше найстаріший непрочитаний.
     * У списку джерела новіші розділи вище, тож "наступний" має менший індекс.
     */
    val nextChapter: ChapterEntry?
        get() {
            lastChapter?.takeIf { !it.read }?.let { return it }
            val newestRead = chapters.indexOfFirst { it.read }
            if (newestRead > 0) {
                chapters.subList(0, newestRead).lastOrNull { !it.read }?.let { return it }
            }
            return chapters.lastOrNull { !it.read } ?: chapters.lastOrNull()
        }

    val progress: Float get() = if (chapters.isEmpty()) 0f else (chapters.size - unread).toFloat() / chapters.size

    fun toSManga(): SManga = SManga.create().also {
        it.url = url
        it.title = title
        it.thumbnail_url = thumbnail
        it.author = author
        it.artist = artist
        it.description = description
        it.genre = genres.joinToString(", ").ifBlank { null }
        it.status = status
        it.initialized = initialized
    }
}

fun ChapterEntry.toSChapter(): SChapter = SChapter.create().also {
    it.url = url
    it.name = name
    it.chapter_number = number
    it.date_upload = date
    it.scanlator = scanlator
}

fun mangaKey(s: String): String =
    MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }.take(20)

fun mangaId(sourceId: Long, url: String) = mangaKey("$sourceId|$url")

/** Налаштування розділу манги. */
@Serializable
data class MangaPrefs(
    val showNsfw: Boolean = false,
    /** Мови джерел; порожньо — мова інтерфейсу, англійська та багатомовні. */
    val languages: Set<String> = emptySet(),
    val defaultMode: MangaMode = MangaMode.WEBTOON,
    val keepScreenOn: Boolean = true,
    /** Вебтун: розділи йдуть суцільною стрічкою, з позначкою між ними. */
    val seamless: Boolean = false,
    /** Гортати клавішами гучності (окремо від книжкової читалки). */
    val volumeKeys: Boolean = true,
    /** Дотик до країв екрана гортає (вебтун — прокручує на крок); вимкнено — будь-який дотик лише відкриває меню. */
    val tapTurn: Boolean = true,
    /** Не закриватися повністю, щоб сповіщення про нові розділи приходили вчасно. */
    val background: Boolean = false,
    /** Цей режим уже пропонували: вдруге самі не питаємо. */
    val backgroundOffered: Boolean = false,
)

/**
 * Манга в бібліотеці Simba та історія читання. Зберігаємо все, що користувач додав або почав читати.
 */
@OptIn(FlowPreview::class)
class MangaLibrary(private val context: Context, scope: CoroutineScope) {
    private val file = File(context.filesDir, "manga/library.json")
    private val prefsFile = File(context.filesDir, "manga/prefs.json")

    private val _entries = MutableStateFlow<Map<String, MangaEntry>>(emptyMap())
    val entries: StateFlow<Map<String, MangaEntry>> = _entries.asStateFlow()

    private val _prefs = MutableStateFlow(MangaPrefs())
    val prefs: StateFlow<MangaPrefs> = _prefs.asStateFlow()

    init {
        file.parentFile?.mkdirs()
        runCatching {
            if (file.isFile) {
                _entries.value = MangaRuntime.json.decodeFromString<List<MangaEntry>>(file.readText()).associateBy { it.id }
            }
        }
        runCatching { if (prefsFile.isFile) _prefs.value = MangaRuntime.json.decodeFromString(prefsFile.readText()) }
        // Записи групуємо: під час читання прогрес змінюється часто
        scope.launch(Dispatchers.IO) {
            _entries.drop(1).debounce(600).collect { flush() }
        }
    }

    @Synchronized
    fun flush() {
        val map = _entries.value
        // Також манга з завантаженими розділами чи в черзі завантажень: без запису після перезапуску
        // їх не прочитати й не докачати
        val dl = File(context.filesDir, "manga_dl")
        val queued = runCatching { MangaGraph.downloads.queue.value.map { it.mangaId }.toSet() }.getOrDefault(emptySet())
        val keep = map.values.filter {
            it.favorite || it.alertHistory != null || it.lastRead > 0 || it.id in queued || File(dl, it.id).isDirectory
        }
        val tmp = File(file.parentFile, "library.json.tmp")
        tmp.writeText(MangaRuntime.json.encodeToString(keep))
        tmp.renameTo(file)
    }

    fun get(id: String): MangaEntry? = _entries.value[id]

    val favorites: List<MangaEntry> get() = _entries.value.values.filter { it.favorite }

    fun updatePrefs(f: (MangaPrefs) -> MangaPrefs) {
        _prefs.value = f(_prefs.value)
        runCatching { prefsFile.writeText(MangaRuntime.json.encodeToString(_prefs.value)) }
    }

    /** Мови джерел, які показуємо. */
    fun languages(): Set<String> = _prefs.value.languages.ifEmpty {
        setOf(Locale.getDefault().language, com.pylypchuk.simba.L.locale.language, "en", "all")
    }

    /** Запис для манги з каталогу (створює, якщо ще немає). */
    fun remember(sourceId: Long, m: SManga): MangaEntry {
        val id = mangaId(sourceId, m.url)
        val old = _entries.value[id]
        if (old != null) return old
        val e = MangaEntry(
            id = id, sourceId = sourceId, url = m.url, title = m.title, thumbnail = m.thumbnail_url,
            author = m.author, artist = m.artist, description = m.description,
            genres = m.getGenres().orEmpty(), status = m.status, initialized = m.initialized,
        )
        _entries.update { if (id in it) it else it + (id to e) }
        return _entries.value[id] ?: e
    }

    /** Атомарно: оновлення розділів іде у фоні паралельно з читанням, і жодна зміна не має загубитися. */
    fun update(id: String, f: (MangaEntry) -> MangaEntry) {
        _entries.update { map ->
            val cur = map[id] ?: return@update map
            map + (id to f(cur))
        }
    }

    fun applyDetails(id: String, m: SManga) = update(id) { e ->
        e.copy(
            title = m.title.ifBlank { e.title },
            thumbnail = m.thumbnail_url ?: e.thumbnail,
            author = m.author ?: e.author,
            artist = m.artist ?: e.artist,
            description = m.description ?: e.description,
            genres = m.getGenres() ?: e.genres,
            status = m.status,
            initialized = true,
        )
    }

    /** Новий список розділів від джерела; позначки "прочитано" та місце зберігаємо. */
    fun applyChapters(id: String, list: List<SChapter>, links: List<PublisherChapter> = emptyList()) = update(id) { e ->
        val old = e.chapters.associateBy { it.url }
        e.copy(
            chaptersCheckedAt = System.currentTimeMillis(),
            publisherChapters = links,
            chapters = list.map { c ->
                val o = old[c.url]
                ChapterEntry(
                    url = c.url, name = c.name, number = c.chapter_number, date = c.date_upload, scanlator = c.scanlator,
                    read = o?.read ?: false, lastPage = o?.lastPage ?: 0, pages = o?.pages ?: 0,
                )
            },
        )
    }

    fun setFavorite(id: String, fav: Boolean) {
        val unsubscribe = !fav && get(id)?.alertHistory != null
        update(id) {
            it.copy(favorite = fav, added = if (fav && it.added == 0L) System.currentTimeMillis() else it.added,
                alertHistory = if (fav) it.alertHistory else null)
        }
        if (unsubscribe) ChapterNotifications.onUnsubscribed(id)
    }

    fun setProgress(id: String, chapterUrl: String, page: Int, pages: Int, read: Boolean) = update(id) { e ->
        // Розділи нижче поточного (старіші), дочитані до передостанньої сторінки, — прочитані: у вебтуні
        // остання сторінка часто коротша за екран і не стає "поточною"
        val at = e.chapters.indexOfFirst { it.url == chapterUrl }
        e.copy(
            lastRead = System.currentTimeMillis(),
            lastChapterUrl = chapterUrl,
            chapters = e.chapters.mapIndexed { i, c ->
                when {
                    c.url == chapterUrl -> c.copy(lastPage = page, pages = pages, read = c.read || read)
                    at >= 0 && i > at && !c.read && c.pages > 1 && c.lastPage >= c.pages - 2 -> c.copy(read = true)
                    else -> c
                }
            },
        )
    }

    /** Позначити розділ дочитаним, не змінюючи "де я зараз" (lastChapterUrl). */
    fun markDone(id: String, chapterUrl: String, pages: Int) = update(id) { e ->
        e.copy(chapters = e.chapters.map { c ->
            if (c.url == chapterUrl) c.copy(lastPage = maxOf(0, pages - 1), pages = pages, read = true) else c
        })
    }

    fun setRead(id: String, urls: Set<String>, read: Boolean) = update(id) { e ->
        e.copy(chapters = e.chapters.map { if (it.url in urls) it.copy(read = read, lastPage = if (read) it.lastPage else 0) else it })
    }

    fun setMode(id: String, mode: MangaMode) = update(id) { it.copy(mode = mode) }

    /**
     * Додає записи з резервної копії. Якщо тайтл уже є — зливаємо: прочитане з обох, найдальша сторінка,
     * найсвіжіше читання, "у бібліотеці", якщо хоч де-небудь так позначено.
     */
    fun importEntries(list: List<MangaEntry>) {
        _entries.update { cur -> merge(cur, list) }
        flush()
    }

    private fun merge(cur: Map<String, MangaEntry>, list: List<MangaEntry>): Map<String, MangaEntry> {
        val map = cur.toMutableMap()
        list.forEach { n ->
            val o = map[n.id]
            map[n.id] = if (o == null) n else {
                val oldCh = o.chapters.associateBy { it.url }
                val newCh = n.chapters.associateBy { it.url }
                val newer = n.lastRead >= o.lastRead
                o.copy(
                    title = o.title.ifBlank { n.title },
                    thumbnail = o.thumbnail ?: n.thumbnail,
                    author = o.author ?: n.author,
                    artist = o.artist ?: n.artist,
                    description = o.description ?: n.description,
                    genres = o.genres.ifEmpty { n.genres },
                    favorite = o.favorite || n.favorite,
                    added = listOf(o.added, n.added).filter { it > 0 }.minOrNull() ?: 0,
                    lastRead = maxOf(o.lastRead, n.lastRead),
                    lastChapterUrl = if (newer) n.lastChapterUrl ?: o.lastChapterUrl else o.lastChapterUrl,
                    mode = o.mode ?: n.mode,
                    chapters = (if (n.chapters.size >= o.chapters.size) n.chapters else o.chapters).map { c ->
                        val a = oldCh[c.url]
                        val b = newCh[c.url]
                        c.copy(
                            read = (a?.read ?: false) || (b?.read ?: false),
                            lastPage = maxOf(a?.lastPage ?: 0, b?.lastPage ?: 0),
                            pages = maxOf(a?.pages ?: 0, b?.pages ?: 0),
                        )
                    },
                )
            }
        }
        return map
    }

    /**
     * Міграція на інше джерело: новий тайтл отримує прочитані розділи (за номером розділу, а без номера —
     * за назвою), місце зупинки, режим читалки й дату додавання. [keepOld] = false прибирає старий з бібліотеки.
     * Повертає id нового запису.
     */
    fun migrate(old: MangaEntry, sourceId: Long, m: SManga, list: List<SChapter>, keepOld: Boolean): String {
        val target = remember(sourceId, m)
        applyDetails(target.id, m)
        applyChapters(target.id, list)
        fun numKey(n: Float) = if (n >= 0f) "#" + Math.round(n * 100) else null
        fun nameKey(s: String) = s.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
        val readNums = old.chapters.filter { it.read }.mapNotNull { numKey(it.number) }.toSet()
        val readNames = old.chapters.filter { it.read }.map { nameKey(it.name) }.toSet()
        // Усе до найдальшого прочитаного номера вважаємо прочитаним (у джерел бувають різні проміжні розділи)
        val maxRead = old.chapters.filter { it.read && it.number >= 0f }.maxOfOrNull { it.number }
        val last = old.lastChapter
        update(target.id) { e ->
            var lastUrl: String? = null
            val chapters = e.chapters.map { c ->
                val read = (numKey(c.number)?.let { it in readNums } ?: false) || nameKey(c.name) in readNames ||
                    (maxRead != null && c.number >= 0f && c.number <= maxRead)
                val isLast = last != null && (
                    (last.number >= 0f && numKey(c.number) == numKey(last.number)) ||
                        (last.number < 0f && nameKey(c.name) == nameKey(last.name))
                    )
                if (isLast && lastUrl == null) lastUrl = c.url
                c.copy(
                    read = read,
                    lastPage = if (isLast && !last!!.read) last.lastPage else c.lastPage,
                    pages = if (isLast) last!!.pages else c.pages,
                )
            }
            e.copy(
                chapters = chapters,
                favorite = old.favorite || e.favorite,
                added = if (old.added > 0) old.added else e.added,
                lastRead = maxOf(old.lastRead, e.lastRead),
                lastChapterUrl = lastUrl ?: e.lastChapterUrl,
                mode = old.mode ?: e.mode,
                alertHistory = if (!keepOld && old.alertHistory != null) chapterBaseline(chapters) else e.alertHistory,
            )
        }
        if (!keepOld && old.id != target.id) setFavorite(old.id, false)
        flush()
        return target.id
    }

    fun remove(id: String) {
        val subscribed = get(id)?.alertHistory != null
        _entries.update { it - id }
        if (subscribed) ChapterNotifications.onUnsubscribed(id)
    }
}
