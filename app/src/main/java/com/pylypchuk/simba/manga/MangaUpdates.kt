package com.pylypchuk.simba.manga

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
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.atomic.AtomicInteger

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

    private suspend fun run(): Summary = coroutineScope {
        // Одразу після запуску застосунку розширення ще читаються з диска
        Extensions.loaded.first { it }
        val lib = MangaGraph.library
        val bySource = lib.favorites.groupBy { it.sourceId }
        val total = bySource.values.sumOf { it.size }
        _progress.value = Progress(0, total)
        val newChapters = AtomicInteger()
        val titles = AtomicInteger()
        val failed = AtomicInteger()
        val parallel = Semaphore(4)
        bySource.map { (sourceId, list) ->
            launch {
                parallel.withPermit {
                    val source = Extensions.source(sourceId)
                    for (m in list) {
                        try {
                            if (source == null) error("Source is not installed")
                            // Свіжий запис: поки чекали черги, тайтл могли прибрати з бібліотеки чи почитати
                            val cur = lib.get(m.id)?.takeIf { it.favorite } ?: continue
                            val upd = source.getMangaUpdate(
                                cur.toSManga(), cur.chapters.map { it.toSChapter() },
                                fetchDetails = !cur.initialized, fetchChapters = true,
                            )
                            // Порожній список при наявних розділах — збій сайту, а не "розділів більше немає":
                            // не стираємо через нього позначки прочитаного
                            if (upd.chapters.isEmpty() && cur.chapters.isNotEmpty()) error("Empty chapter list")
                            if (!cur.initialized) lib.applyDetails(cur.id, upd.manga)
                            val known = cur.chapters.mapTo(HashSet()) { it.url }
                            val added = upd.chapters.count { it.url !in known }
                            lib.applyChapters(cur.id, upd.chapters)
                            // Перше завантаження списку розділів — це ще не "нові розділи"
                            if (known.isNotEmpty() && added > 0) {
                                newChapters.addAndGet(added)
                                titles.incrementAndGet()
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Throwable) {
                            failed.incrementAndGet()
                        } finally {
                            _progress.update { p -> p?.copy(done = p.done + 1) }
                        }
                    }
                }
            }
        }.forEach { it.join() }
        Summary(newChapters.get(), titles.get(), failed.get(), total)
    }
}
