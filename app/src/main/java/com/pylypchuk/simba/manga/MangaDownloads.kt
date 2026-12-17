package com.pylypchuk.simba.manga

import eu.kanade.tachiyomi.source.model.Page
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File

/**
 * Завантаження розділів для читання без мережі. Сторінки лягають у
 * `files/manga_dl/<манга>/<розділ>/0001.jpg…`, а файл `.done` позначає, що розділ повний.
 */
class MangaDownloads(private val scope: CoroutineScope) {
    data class Task(
        val mangaId: String,
        val chapterUrl: String,
        val mangaTitle: String,
        val chapterName: String,
        val done: Int = 0,
        val total: Int = 0,
        val error: String? = null,
    ) {
        val key get() = "$mangaId/${mangaKey(chapterUrl)}"
    }

    private val root by lazy { File(MangaRuntime.app.filesDir, "manga_dl").apply { mkdirs() } }

    /** Черга на диску: якщо Android закриє Simba посеред завантаження, наступний запуск продовжить. */
    private val queueFile by lazy { File(MangaRuntime.app.filesDir, "manga_dl_queue.json") }

    private val _queue = MutableStateFlow<List<Task>>(emptyList())
    val queue: StateFlow<List<Task>> = _queue.asStateFlow()

    /** Ключі завантажених розділів: "мангаId/ключРозділу". */
    private val _downloaded = MutableStateFlow<Set<String>>(emptySet())
    val downloaded: StateFlow<Set<String>> = _downloaded.asStateFlow()

    private var worker: Job? = null

    fun init() {
        scope.launch(Dispatchers.IO) {
            val set = HashSet<String>()
            root.listFiles()?.forEach { m ->
                m.listFiles()?.forEach { c -> if (File(c, ".done").isFile) set += "${m.name}/${c.name}" }
            }
            _downloaded.value = set
            val saved = runCatching {
                val arr = org.json.JSONArray(queueFile.readText())
                (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    Task(o.getString("m"), o.getString("c"), o.getString("mt"), o.getString("cn"))
                }
            }.getOrDefault(emptyList()).filter { it.key !in set }
            if (saved.isNotEmpty()) {
                _queue.value = saved + _queue.value.filter { q -> saved.none { it.key == q.key } }
                start()
            }
        }
    }

    /** Повернулися в застосунок: якщо черга чекає (сервіс не вдалося запустити з фону) — запускаємо. */
    fun resume() {
        if (_queue.value.any { it.error == null }) {
            MangaDownloadService.start(MangaRuntime.app)
            start()
        }
    }

    private fun persist() {
        val arr = org.json.JSONArray()
        _queue.value.forEach { t ->
            arr.put(org.json.JSONObject().put("m", t.mangaId).put("c", t.chapterUrl).put("mt", t.mangaTitle).put("cn", t.chapterName))
        }
        synchronized(queueFile) {
            runCatching { if (arr.length() == 0) queueFile.delete() else queueFile.writeText(arr.toString()) }
        }
    }

    fun dir(mangaId: String, chapterUrl: String) = File(root, "$mangaId/${mangaKey(chapterUrl)}")

    /** Тека всіх завантажених розділів тайтлу. */
    fun mangaDir(mangaId: String) = File(root, mangaId)

    fun isDownloaded(mangaId: String, chapterUrl: String) = "$mangaId/${mangaKey(chapterUrl)}" in _downloaded.value

    /** Сторінки завантаженого розділу по порядку. */
    fun pages(mangaId: String, chapterUrl: String): List<File> =
        dir(mangaId, chapterUrl).listFiles { f -> !f.name.startsWith(".") }.orEmpty().sortedBy { it.name }

    fun enqueue(manga: MangaEntry, chapters: List<ChapterEntry>) {
        val queued = _queue.value.map { it.key }.toSet()
        val add = chapters
            .filter { !isDownloaded(manga.id, it.url) }
            // Завантажуємо від старіших до новіших
            .sortedBy { c -> manga.chapters.indexOfFirst { it.url == c.url }.let { -it } }
            .map { Task(manga.id, it.url, manga.title, it.name) }
            .filter { it.key !in queued }
        if (add.isEmpty()) return
        _queue.value += add
        scope.launch(Dispatchers.IO) {
            persist()
            MangaGraph.library.flush()
        }
        start()
    }

    fun cancel(mangaId: String, chapterUrl: String) {
        val key = "$mangaId/${mangaKey(chapterUrl)}"
        val first = _queue.value.firstOrNull()
        _queue.value = _queue.value.filterNot { it.key == key }
        scope.launch(Dispatchers.IO) { persist() }
        if (first?.key == key) {
            worker?.cancel()
            worker = null
            scope.launch(Dispatchers.IO) { dir(mangaId, chapterUrl).deleteRecursively() }
            start()
        }
    }

    fun cancelAll() {
        val q = _queue.value
        _queue.value = emptyList()
        scope.launch(Dispatchers.IO) { persist() }
        worker?.cancel()
        worker = null
        q.firstOrNull()?.let { t -> scope.launch(Dispatchers.IO) { dir(t.mangaId, t.chapterUrl).let { if (!File(it, ".done").isFile) it.deleteRecursively() } } }
    }

    fun retry(task: Task) {
        _queue.value = _queue.value.map { if (it.key == task.key) it.copy(error = null, done = 0) else it }
        start()
    }

    fun delete(mangaId: String, chapterUrls: Collection<String>) {
        scope.launch(Dispatchers.IO) {
            chapterUrls.forEach { dir(mangaId, it).deleteRecursively() }
            _downloaded.value -= chapterUrls.map { "$mangaId/${mangaKey(it)}" }.toSet()
        }
    }

    fun deleteManga(mangaId: String) {
        scope.launch(Dispatchers.IO) {
            File(root, mangaId).deleteRecursively()
            _downloaded.value = _downloaded.value.filterNot { it.startsWith("$mangaId/") }.toSet()
        }
    }

    private fun start() {
        if (worker?.isActive == true) return
        if (_queue.value.none { it.error == null }) return
        MangaDownloadService.start(MangaRuntime.app)
        worker = scope.launch(Dispatchers.IO) {
            // Черга з минулого запуску стартує одразу з застосунком — чекаємо, поки розширення прочитаються
            Extensions.loaded.first { it }
            while (isActive) {
                val task = _queue.value.firstOrNull { it.error == null } ?: break
                val err = runCatching { download(task) }.exceptionOrNull()
                if (!isActive) break
                if (err == null) {
                    // Спершу позначаємо завантаженим, потім прибираємо з черги: сервіс рахує готові розділи
                    _downloaded.value += task.key
                    _queue.value = _queue.value.filterNot { it.key == task.key }
                    persist()
                } else {
                    _queue.value = _queue.value.map {
                        if (it.key == task.key) it.copy(error = err.message ?: err.javaClass.simpleName) else it
                    }
                }
            }
        }
    }

    private suspend fun download(task: Task) {
        val manga = MangaGraph.library.get(task.mangaId) ?: error("Manga not found")
        val source = Extensions.source(manga.sourceId) ?: error("Source is not installed")
        val chapter = manga.chapters.firstOrNull { it.url == task.chapterUrl } ?: error("Chapter not found")
        val pages: List<Page> = source.getPageList(chapter.toSChapter())
        if (pages.isEmpty()) error("No pages")
        val out = dir(task.mangaId, task.chapterUrl).apply { mkdirs() }
        update(task.key) { it.copy(total = pages.size, done = 0) }
        val limit = Semaphore(3)
        var done = 0
        kotlinx.coroutines.coroutineScope {
            pages.mapIndexed { i, p ->
                async {
                    limit.withPermit {
                        val name = "%04d".format(i + 1)
                        if (out.listFiles { f -> f.name.startsWith(name) }.isNullOrEmpty()) {
                            val f = MangaImages.pageFile(source, p, "${manga.sourceId}|${chapter.url}|$i")
                            val ext = imageExt(f)
                            f.copyTo(File(out, "$name.$ext"), overwrite = true)
                        }
                        synchronized(this@MangaDownloads) { done++ }
                        update(task.key) { it.copy(done = done) }
                    }
                }
            }.awaitAll()
        }
        File(out, ".done").writeText(pages.size.toString())
    }

    private fun update(key: String, f: (Task) -> Task) {
        _queue.value = _queue.value.map { if (it.key == key) f(it) else it }
    }

    private fun imageExt(f: File): String {
        val head = ByteArray(12)
        f.inputStream().use { it.read(head) }
        return when {
            head[0] == 0xFF.toByte() && head[1] == 0xD8.toByte() -> "jpg"
            head[0] == 0x89.toByte() && head[1] == 'P'.code.toByte() -> "png"
            head[0] == 'G'.code.toByte() && head[1] == 'I'.code.toByte() -> "gif"
            head[8] == 'W'.code.toByte() && head[9] == 'E'.code.toByte() -> "webp"
            else -> "img"
        }
    }
}

/** Точка доступу до манги з будь-якого місця застосунку. */
object MangaGraph {
    lateinit var library: MangaLibrary
        private set
    lateinit var downloads: MangaDownloads
        private set

    fun init(app: android.app.Application, scope: CoroutineScope) {
        MangaRuntime.init(app, scope)
        library = MangaLibrary(app, scope)
        downloads = MangaDownloads(scope)
        downloads.init()
        scope.launch {
            Extensions.init()
            MangaImages.trimPageCache()
        }
    }
}
