package com.pylypchuk.simba.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.util.UUID
import kotlin.math.min

/** Одна сесія читання. [activeMs] — чистий час читання без довгих пауз. */
data class ReadingSession(
    val id: String,
    val bookId: String,
    val bookTitle: String,
    val format: String,
    val start: Long,
    val end: Long,
    val activeMs: Long,
    val pages: Int,
    val fromProgress: Float,
    val toProgress: Float,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("book", bookId).put("title", bookTitle).put("fmt", format)
        .put("start", start).put("end", end).put("active", activeMs).put("pages", pages)
        .put("from", fromProgress.toDouble()).put("to", toProgress.toDouble())

    companion object {
        fun fromJson(o: JSONObject) = ReadingSession(
            o.optString("id"), o.optString("book"), o.optString("title"), o.optString("fmt"),
            o.optLong("start"), o.optLong("end"), o.optLong("active"), o.optInt("pages"),
            o.optDouble("from", 0.0).toFloat(), o.optDouble("to", 0.0).toFloat(),
        )
    }
}

/** Журнал сесій: один JSON-рядок на сесію (sessions.jsonl), лише дописування — швидко й надійно. */
class SessionRepository(ctx: Context, private val io: CoroutineScope, fileName: String = "sessions.jsonl") {
    private val file = File(ctx.filesDir, fileName)
    private val lock = Any()
    @Volatile
    private var loaded = false
    private val _sessions = MutableStateFlow<List<ReadingSession>>(emptyList())
    val sessions: StateFlow<List<ReadingSession>> = _sessions.asStateFlow()

    /** Завантажує журнал (викликати не з головного потоку). */
    fun ensureLoaded() {
        if (loaded) return
        synchronized(lock) {
            if (loaded) return
            val list = if (!file.exists()) emptyList() else file.readLines().mapNotNull { line ->
                if (line.isBlank()) null else runCatching { ReadingSession.fromJson(JSONObject(line)) }.getOrNull()
            }
            _sessions.value = list.sortedBy { it.start }
            loaded = true
        }
    }

    fun add(s: ReadingSession) {
        io.launch {
            ensureLoaded()
            synchronized(lock) { file.appendText(s.toJson().toString() + "\n") }
            _sessions.update { it + s }
        }
    }

    fun delete(id: String) {
        io.launch {
            ensureLoaded()
            _sessions.update { list -> list.filterNot { it.id == id } }
            synchronized(lock) {
                val tmp = File(file.path + ".tmp")
                tmp.writeText(_sessions.value.joinToString("") { it.toJson().toString() + "\n" })
                if (!tmp.renameTo(file)) {
                    file.delete(); tmp.renameTo(file)
                }
            }
        }
    }
}

/**
 * Рахує одну сесію читання. Довгі паузи між діями (понад [IDLE_CAP]) не зараховуються —
 * якщо людина відклала телефон, ці хвилини не потраплять у статистику.
 */
class SessionTracker(
    private val bookId: String,
    private val title: String,
    private val format: String,
    private val sink: (ReadingSession) -> Unit,
) {
    private var start = 0L
    private var last = 0L
    private var active = 0L
    private var pages = 0
    private var from = 0f
    var running = false
        private set

    fun begin(progress: Float) {
        if (running) return
        val now = System.currentTimeMillis()
        start = now; last = now; active = 0; pages = 0; from = progress
        running = true
    }

    fun activity() {
        if (!running) return
        val now = System.currentTimeMillis()
        active += min(now - last, IDLE_CAP)
        last = now
    }

    fun pageTurn() {
        activity()
        pages++
    }

    /** @param tailCap скільки максимум зарахувати від останньої дії до кінця сесії. */
    fun end(progress: Float, tailCap: Long = IDLE_CAP) {
        if (!running) return
        running = false
        val now = System.currentTimeMillis()
        val tail = min(now - last, tailCap)
        active += tail
        if (active >= MIN_SESSION) {
            sink(
                ReadingSession(
                    UUID.randomUUID().toString(), bookId, title, format,
                    start, last + tail, active, pages, from, progress,
                )
            )
        }
    }

    companion object {
        const val IDLE_CAP = 5 * 60_000L
        const val MIN_SESSION = 30_000L
    }
}
