package com.pylypchuk.simba.manga

import eu.kanade.tachiyomi.network.revalidateChapterRequests
import eu.kanade.tachiyomi.source.model.SChapter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/** Під час відкриття не замінюємо збережений список його неповною копією. */
internal fun MangaEntry.isTruncatedUpdate(incoming: List<SChapter>): Boolean {
    if (incoming.size >= chapters.size) return false
    val known = chapters.mapTo(HashSet()) { it.url }
    return incoming.all { it.url in known }
}

/**
 * Оновлення розділів усієї манги в бібліотеці однією кнопкою. Тайтли одного джерела перевіряємо
 * по черзі (щоб не засипати сайт запитами), а різні джерела — паралельно, кілька водночас.
 */
object MangaUpdates {
    /** Хід: перевірено [done] з [total]; [total] = 0 — ще чекаємо на розширення. */
    data class Progress(val done: Int, val total: Int)

    /** Підсумок: [newChapters] нових розділів у [titles] тайтлах; [failed] з [total] тайтлів перевірити не вдалося. */
    data class Summary(val newChapters: Int, val titles: Int, val failed: Int, val total: Int)

    private val _progress = MutableStateFlow<Progress?>(null)
    /** null — оновлення зараз не йде. */
    val progress: StateFlow<Progress?> = _progress.asStateFlow()

    private val _summary = MutableStateFlow<Summary?>(null)
    /** Підсумок останнього оновлення, якого ще не показали. */
    val summary: StateFlow<Summary?> = _summary.asStateFlow()

    private var job: Job? = null

    /** Запускає оновлення, якщо воно ще не йде. Працює у [scope] застосунку — не зупиняється з екраном. */
    fun start(scope: CoroutineScope) {
        if (job?.isActive == true) return
        _summary.value = null
        _progress.value = Progress(0, 0)
        job = scope.launch(Dispatchers.IO) {
            try {
                _summary.value = run()
            } finally {
                _progress.value = null
            }
        }
    }

    fun cancel() {
        job?.cancel()
    }

    fun consumeSummary() {
        _summary.value = null
    }

    // Синхронізуємо фонову, ручну й загальну перевірки одного тайтлу.
    private val locks = Array(32) { Mutex() }

    suspend fun refresh(
        id: String,
        details: Boolean = false,
        onOpen: Boolean = false,
        eligible: (MangaEntry) -> Boolean = { true },
    ): Int =
        locks[id.hashCode() and (locks.size - 1)].withLock {
            val lib = MangaGraph.library
            val cur = lib.get(id)?.takeIf(eligible) ?: return@withLock 0
            if (onOpen && !cur.needsChapterRefresh()) return@withLock 0
            val source = Extensions.source(cur.sourceId) ?: error("Source is not installed")
            val fetchDetails = details || !cur.initialized
            val (upd, links) = MangaDexLinks.collect(source, cur) {
                revalidateChapterRequests {
                    source.getMangaUpdate(
                        cur.toSManga(), cur.chapters.map { it.toSChapter() },
                        fetchDetails = fetchDetails, fetchChapters = true,
                    )
                }
            }
            val chapters = SenkuroChapters.supplement(source, cur, upd.chapters)
            currentCoroutineContext().ensureActive()
            if (lib.get(id)?.let(eligible) != true) return@withLock 0
            // Не стираємо прогрес, коли сайт тимчасово повернув порожню відповідь.
            if (upd.chapters.isEmpty() && cur.chapters.isNotEmpty()) error("Empty chapter list")
            if (onOpen && cur.isTruncatedUpdate(chapters)) return@withLock 0
            if (fetchDetails) lib.applyDetails(id, upd.manga)
            lib.applyChapters(id, chapters, links)
            val known = cur.chapters.mapTo(HashSet()) { it.url }
            if (known.isEmpty()) 0 else chapters.count { it.url !in known }
        }

    internal suspend fun checkSubscriptions() {
        run(background = true)
        MangaGraph.library.flush()
    }

    private suspend fun run(background: Boolean = false): Summary = coroutineScope {
        Extensions.loaded.first { it }
        val lib = MangaGraph.library
        val eligible: (MangaEntry) -> Boolean = { if (background) it.alertHistory != null else it.favorite }
        val bySource = lib.entries.value.values.filter(eligible).groupBy { it.sourceId }
        val total = bySource.values.sumOf { it.size }
        if (!background) _progress.value = Progress(0, total)
        val newChapters = AtomicInteger()
        val titles = AtomicInteger()
        val failed = AtomicInteger()
        val parallel = Semaphore(4)
        val announced = AtomicBoolean()
        bySource.values.map { list ->
            launch {
                parallel.withPermit {
                    for (m in list) {
                        try {
                            if (background) {
                                withTimeoutOrNull(45_000L) {
                                    refresh(m.id, eligible = eligible)
                                    ChapterNotifications.check(m.id, announced)
                                }
                            } else {
                                val added = refresh(m.id, eligible = eligible)
                                if (added > 0) {
                                    newChapters.addAndGet(added)
                                    titles.incrementAndGet()
                                }
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            failed.incrementAndGet()
                        } catch (e: LinkageError) {
                            // Розширення може використовувати несумісну версію API.
                            failed.incrementAndGet()
                        } finally {
                            if (!background) _progress.update { p -> p?.copy(done = p.done + 1) }
                        }
                    }
                }
            }
        }.forEach { it.join() }
        Summary(newChapters.get(), titles.get(), failed.get(), total)
    }
}
