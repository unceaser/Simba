package com.pylypchuk.simba.manga

import android.util.Log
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
            val chapters = upd.chapters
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

    /** Фонова перевірка підписок. Повертає, скільки їх усього і скільки перевірено; невдалі додає у [failed]. */
    internal suspend fun checkSubscriptions(failedBefore: Set<String>, failed: MutableSet<String>): Pair<Int, Int> {
        Extensions.loaded.first { it }
        val subscribed: (MangaEntry) -> Boolean = { it.alertHistory != null }
        val list = checkOrder(MangaGraph.library.entries.value.values.filter(subscribed), failedBefore)
        val checked = AtomicInteger()
        val announced = AtomicBoolean()
        eachSource(list) { titles ->
            val done = checkInTurn(titles, failedBefore, failed) { m ->
                attempt {
                    withTimeoutOrNull(45_000L) {
                        refresh(m.id, eligible = subscribed)
                        ChapterNotifications.check(m.id, announced)
                    } ?: error("Timed out")
                }
            }
            checked.addAndGet(done)
        }
        MangaGraph.library.flush()
        return list.size to checked.get()
    }

    private suspend fun run(): Summary {
        Extensions.loaded.first { it }
        val favorite: (MangaEntry) -> Boolean = { it.favorite }
        val list = MangaGraph.library.entries.value.values.filter(favorite)
        _progress.value = Progress(0, list.size)
        val newChapters = AtomicInteger()
        val titles = AtomicInteger()
        val failed = AtomicInteger()
        eachSource(list) { sameSource ->
            for (m in sameSource) {
                val ok = attempt {
                    val added = refresh(m.id, eligible = favorite)
                    if (added > 0) {
                        newChapters.addAndGet(added)
                        titles.incrementAndGet()
                    }
                }
                if (!ok) failed.incrementAndGet()
                _progress.update { p -> p?.copy(done = p.done + 1) }
            }
        }
        return Summary(newChapters.get(), titles.get(), failed.get(), list.size)
    }

    private suspend fun eachSource(titles: List<MangaEntry>, check: suspend (List<MangaEntry>) -> Unit) = coroutineScope {
        val parallel = Semaphore(4)
        for (list in titles.groupBy { it.sourceId }.values) launch { parallel.withPermit { check(list) } }
    }

    private suspend fun attempt(check: suspend () -> Unit): Boolean = try {
        check()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("MangaUpdates", "Check failed: $e")
        false
    } catch (e: LinkageError) {
        // Розширення може використовувати несумісну версію API.
        Log.w("MangaUpdates", "Incompatible extension: $e")
        false
    }
}
