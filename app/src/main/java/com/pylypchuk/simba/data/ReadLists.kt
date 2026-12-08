package com.pylypchuk.simba.data

import android.content.Context
import androidx.annotation.StringRes
import com.pylypchuk.simba.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Збірка книг (як плейлист у музиці): назва + книги в порядку, який обрав користувач. */
data class ReadList(
    val id: String,
    val name: String,
    val bookIds: List<String>,
    val created: Long,
    /** Збірку склав "розумний каталог" (перестворюється при наступному запуску). */
    val auto: Boolean = false,
    /** Чому тайтли разом — показується під назвою. */
    val note: String = "",
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("created", created)
        .put("books", JSONArray().apply { bookIds.forEach { put(it) } })
        .put("auto", auto).put("note", note)

    companion object {
        fun fromJson(o: JSONObject): ReadList? = runCatching {
            val arr = o.optJSONArray("books") ?: JSONArray()
            ReadList(
                o.getString("id"), o.optString("name"), List(arr.length()) { arr.getString(it) }, o.optLong("created"),
                auto = o.optBoolean("auto"), note = o.optString("note"),
            )
        }.getOrNull()
    }
}

/** Швидке впорядкування книг у збірці (одноразове — далі порядок можна міняти вручну). */
enum class ListSort(@StringRes val label: Int) {
    TITLE(R.string.list_sort_title),
    AUTHOR(R.string.list_sort_author),
    PROGRESS(R.string.list_sort_progress),
    RECENT(R.string.list_sort_recent),
    ADDED(R.string.list_sort_added),
}

/** Збірки зберігаються у readlists.json; порядок у файлі = порядок, який задав користувач. */
class ReadListRepository(ctx: Context, fileName: String = "readlists.json") {
    private val file = File(ctx.filesDir, fileName)
    private val _lists = MutableStateFlow(load())
    val lists: StateFlow<List<ReadList>> = _lists.asStateFlow()

    private fun load(): List<ReadList> = try {
        if (!file.exists()) emptyList() else {
            val arr = JSONArray(file.readText())
            List(arr.length()) { arr.getJSONObject(it) }.mapNotNull { ReadList.fromJson(it) }
        }
    } catch (e: Exception) {
        emptyList()
    }

    private fun persist() = synchronized(this) {
        val arr = JSONArray()
        _lists.value.forEach { arr.put(it.toJson()) }
        val tmp = File(file.path + ".tmp")
        tmp.writeText(arr.toString())
        if (!tmp.renameTo(file)) {
            file.delete(); tmp.renameTo(file)
        }
    }

    private fun change(transform: (List<ReadList>) -> List<ReadList>) {
        _lists.update(transform)
        persist()
    }

    private fun changeList(id: String, transform: (ReadList) -> ReadList) =
        change { all -> all.map { if (it.id == id) transform(it) else it } }

    fun get(id: String): ReadList? = _lists.value.firstOrNull { it.id == id }

    fun create(name: String, bookIds: List<String> = emptyList()): ReadList {
        val l = ReadList(UUID.randomUUID().toString(), name.trim(), bookIds.distinct(), System.currentTimeMillis())
        change { it + l }
        return l
    }

    /** Перейменована вручну збірка стає звичайною — розумний каталог її більше не чіпає. */
    fun rename(id: String, name: String) = changeList(id) { it.copy(name = name.trim(), auto = false) }

    /** Замінює всі автоматичні збірки новими (власні збірки користувача лишаються). */
    fun replaceAuto(lists: List<Pair<String, Pair<String, List<String>>>>) = change { all ->
        val now = System.currentTimeMillis()
        lists.mapIndexed { i, (name, p) ->
            ReadList(UUID.randomUUID().toString(), name, p.second, now - i, auto = true, note = p.first)
        } + all.filterNot { it.auto }
    }

    fun delete(id: String) = change { all -> all.filterNot { it.id == id } }

    /** Видаляє кілька збірок разом. Повертає видалені з їхніми місцями — щоб їх можна було повернути. */
    fun deleteMany(ids: Set<String>): List<IndexedValue<ReadList>> {
        val removed = _lists.value.withIndex().filter { it.value.id in ids }
        if (removed.isNotEmpty()) change { all -> all.filterNot { it.id in ids } }
        return removed
    }

    /** Повертає збірки, видалені через [deleteMany], на ті самі місця. */
    fun restore(removed: List<IndexedValue<ReadList>>) = change { all ->
        val back = removed.map { it.value.id }.toSet()
        val out = all.filterNot { it.id in back }.toMutableList()
        removed.sortedBy { it.index }.forEach { (i, l) -> out.add(minOf(i, out.size), l) }
        out
    }

    fun addBooks(id: String, bookIds: List<String>) =
        changeList(id) { l -> l.copy(bookIds = (l.bookIds + bookIds).distinct()) }

    fun removeBook(id: String, bookId: String) = changeList(id) { l -> l.copy(bookIds = l.bookIds - bookId) }

    fun toggleBook(id: String, bookId: String) = changeList(id) { l ->
        l.copy(bookIds = if (bookId in l.bookIds) l.bookIds - bookId else l.bookIds + bookId)
    }

    fun setBookOrder(id: String, bookIds: List<String>) = changeList(id) { it.copy(bookIds = bookIds) }

    fun setListOrder(ids: List<String>) = change { all ->
        val byId = all.associateBy { it.id }
        ids.mapNotNull { byId[it] } + all.filter { it.id !in ids }
    }

    /** Одноразово впорядкувати книги в збірці. */
    fun sortBooks(id: String, sort: ListSort, books: List<BookEntry>) {
        val byId = books.associateBy { it.id }
        changeList(id) { l ->
            val known = l.bookIds.mapNotNull { byId[it] }
            val sorted = when (sort) {
                ListSort.TITLE -> known.sortedBy { it.title.lowercase() }
                ListSort.AUTHOR -> known.sortedBy { it.author.lowercase().ifBlank { "￿" } }
                ListSort.PROGRESS -> known.sortedByDescending { it.progress }
                ListSort.RECENT -> known.sortedByDescending { maxOf(it.lastOpened, it.added) }
                ListSort.ADDED -> known.sortedByDescending { it.added }
            }
            l.copy(bookIds = sorted.map { it.id })
        }
    }

    /** Книгу видалили з бібліотеки — прибираємо її з усіх збірок. */
    fun removeBookEverywhere(bookId: String) {
        if (_lists.value.none { bookId in it.bookIds }) return
        change { all -> all.map { it.copy(bookIds = it.bookIds - bookId) } }
    }
}
