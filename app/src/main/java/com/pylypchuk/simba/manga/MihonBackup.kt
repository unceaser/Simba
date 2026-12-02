@file:OptIn(ExperimentalSerializationApi::class)

package com.pylypchuk.simba.manga

import android.net.Uri
import com.pylypchuk.simba.Graph
import com.pylypchuk.simba.data.ReadingSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.protobuf.ProtoNumber
import java.io.IOException
import java.util.zip.GZIPInputStream

/**
 * Імпорт резервної копії Mihon / Tachiyomi (.tachibk, .proto.gz): бібліотека, розділи з позначками
 * "прочитано" й сторінкою, історія (час читання → статистика), режим читалки, репозиторії розширень.
 * Моделі — підмножина моделей Mihon (Apache-2.0); невідомі поля пропускаються.
 */
object MihonBackup {

    @Serializable
    class BkBackup(
        @ProtoNumber(1) val manga: List<BkManga> = emptyList(),
        @ProtoNumber(101) val sources: List<BkSource> = emptyList(),
        @ProtoNumber(106) val stores: List<BkStore> = emptyList(),
    )

    @Serializable
    class BkManga(
        @ProtoNumber(1) val source: Long = 0,
        @ProtoNumber(2) val url: String = "",
        @ProtoNumber(3) val title: String = "",
        @ProtoNumber(4) val artist: String? = null,
        @ProtoNumber(5) val author: String? = null,
        @ProtoNumber(6) val description: String? = null,
        @ProtoNumber(7) val genre: List<String> = emptyList(),
        @ProtoNumber(8) val status: Int = 0,
        @ProtoNumber(9) val thumbnailUrl: String? = null,
        @ProtoNumber(13) val dateAdded: Long = 0,
        @ProtoNumber(14) val viewer: Int = 0,
        @ProtoNumber(16) val chapters: List<BkChapter> = emptyList(),
        @ProtoNumber(100) val favorite: Boolean = true,
        @ProtoNumber(103) val viewerFlags: Int? = null,
        @ProtoNumber(104) val history: List<BkHistory> = emptyList(),
        @ProtoNumber(111) val initialized: Boolean = false,
    )

    @Serializable
    class BkChapter(
        @ProtoNumber(1) val url: String = "",
        @ProtoNumber(2) val name: String = "",
        @ProtoNumber(3) val scanlator: String? = null,
        @ProtoNumber(4) val read: Boolean = false,
        @ProtoNumber(6) val lastPageRead: Long = 0,
        @ProtoNumber(8) val dateUpload: Long = 0,
        @ProtoNumber(9) val chapterNumber: Float = 0f,
        @ProtoNumber(10) val sourceOrder: Long = 0,
    )

    @Serializable
    class BkHistory(
        @ProtoNumber(1) val url: String = "",
        @ProtoNumber(2) val lastRead: Long = 0,
        @ProtoNumber(3) val readDuration: Long = 0,
    )

    @Serializable
    class BkSource(@ProtoNumber(1) val name: String = "", @ProtoNumber(2) val sourceId: Long = 0)

    @Serializable
    class BkStore(
        @ProtoNumber(1) val indexUrl: String = "",
        @ProtoNumber(2) val name: String = "",
        @ProtoNumber(5) val signingKey: String = "",
    )

    /** Підсумок імпорту. [missingSources] — джерела, розширень яких ще немає (назва з копії). */
    data class Result(
        val total: Int,
        val library: Int,
        val chapters: Int,
        val readChapters: Int,
        val sessions: Int,
        val stores: Int,
        val missingSources: Map<Long, String>,
    )

    suspend fun import(uri: Uri): Result = withContext(Dispatchers.IO) {
        val raw = MangaRuntime.app.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IOException("Can't open the file")
        val bytes = if (raw.size > 2 && raw[0] == 0x1f.toByte() && raw[1] == 0x8b.toByte()) {
            GZIPInputStream(raw.inputStream()).use { it.readBytes() }
        } else {
            raw
        }
        if (bytes.firstOrNull() == '{'.code.toByte()) throw IOException("JSON backups aren't supported, use .tachibk")
        val backup = MangaRuntime.protoBuf.decodeFromByteArray<BkBackup>(bytes)
        if (backup.manga.isEmpty() && backup.stores.isEmpty()) throw IOException("The backup is empty or not a Mihon backup")

        // Репозиторії — спершу, щоб розширення можна було одразу встановити
        var storesAdded = 0
        val haveKeys = Extensions.stores.value.map { it.signingKey }.toSet()
        backup.stores.filter { it.indexUrl.isNotBlank() && it.signingKey !in haveKeys }.forEach { s ->
            if (Extensions.addStore(s.indexUrl).isSuccess) storesAdded++
        }

        Graph.mangaSessions.ensureLoaded()
        val knownSessions = Graph.mangaSessions.sessions.value.map { it.id }.toHashSet()
        var chapters = 0
        var read = 0
        var sessions = 0
        var library = 0
        val entries = backup.manga.filter { it.url.isNotBlank() }.map { m ->
            val id = mangaId(m.source, m.url)
            val history = m.history.associateBy { it.url }
            val list = m.chapters.sortedBy { it.sourceOrder }.map { c ->
                ChapterEntry(
                    url = c.url, name = c.name, number = c.chapterNumber, date = c.dateUpload, scanlator = c.scanlator,
                    read = c.read, lastPage = c.lastPageRead.toInt().coerceAtLeast(0),
                )
            }
            chapters += list.size
            read += list.count { it.read }
            if (m.favorite) library++
            val last = m.history.maxByOrNull { it.lastRead }
            val mode = when ((m.viewerFlags ?: m.viewer) and 7) {
                1 -> MangaMode.LTR
                2 -> MangaMode.RTL
                3 -> MangaMode.VERTICAL
                4, 5 -> MangaMode.WEBTOON
                else -> null
            }
            // Час читання з історії Mihon — у статистику манги (одна сесія на розділ, у день останнього читання)
            m.history.filter { it.readDuration >= 30_000 && it.lastRead > 0 }.forEach { h ->
                val sid = "mihon-$id-${mangaKey(h.url)}"
                if (sid !in knownSessions) {
                    knownSessions += sid
                    sessions++
                    Graph.mangaSessions.add(
                        ReadingSession(
                            id = sid, bookId = id, bookTitle = m.title, format = "MANGA",
                            start = h.lastRead - h.readDuration, end = h.lastRead, activeMs = h.readDuration,
                            pages = 0, fromProgress = 0f, toProgress = 0f,
                        ),
                    )
                }
            }
            MangaEntry(
                id = id, sourceId = m.source, url = m.url, title = m.title, thumbnail = m.thumbnailUrl,
                author = m.author, artist = m.artist, description = m.description,
                genres = m.genre.flatMap { it.split(',') }.map { it.trim() }.filter { it.isNotEmpty() },
                status = m.status, initialized = m.initialized || list.isNotEmpty(),
                favorite = m.favorite, added = if (m.dateAdded > 0) m.dateAdded else System.currentTimeMillis(),
                lastRead = last?.lastRead ?: 0, chapters = list,
                lastChapterUrl = last?.url?.takeIf { u -> history.containsKey(u) },
                mode = mode,
            )
        }
        MangaGraph.library.importEntries(entries)

        val names = backup.sources.associate { it.sourceId to it.name }
        val missing = entries.map { it.sourceId }.distinct()
            .filter { Extensions.source(it) == null }
            .associateWith { names[it] ?: it.toString() }
        Result(backup.manga.size, library, chapters, read, sessions, storesAdded, missing)
    }

    /** Доступні розширення, що містять джерела з [ids]. */
    fun extensionsFor(ids: Collection<Long>): List<AvailableExt> {
        val set = ids.toSet()
        return Extensions.available.value.filter { e -> e.sources.any { it.id in set } }
    }
}
