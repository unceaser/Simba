@file:OptIn(ExperimentalMaterial3Api::class)

package com.pylypchuk.simba.ui.manga

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.pylypchuk.simba.R
import com.pylypchuk.simba.manga.Extensions
import com.pylypchuk.simba.manga.MangaGraph
import com.pylypchuk.simba.manga.mangaId
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private class Candidate(val source: CatalogueSource, val manga: SManga)

private sealed interface Prep {
    data class Loading(val c: Candidate) : Prep
    data class Ready(val c: Candidate, val full: SManga, val chapters: List<SChapter>, val readMatched: Int) : Prep
    data class Failed(val c: Candidate, val message: String) : Prep
}

/**
 * Міграція тайтлу на інше джерело (як у Mihon): шукаємо його в інших джерелах, обираємо знайдене —
 * і переносимо прочитані розділи та місце зупинки.
 */
@Composable
fun MangaMigrateScreen(mangaId: String, onBack: () -> Unit, onMigrated: (String) -> Unit) {
    val entries by MangaGraph.library.entries.collectAsState()
    val old = entries[mangaId]
    if (old == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val installed by Extensions.installed.collectAsState()
    val prefs by MangaGraph.library.prefs.collectAsState()
    val oldLang = remember(installed) { Extensions.source(old.sourceId)?.lang }
    val sources = remember(installed, prefs, oldLang) {
        val langs = MangaGraph.library.languages() + listOfNotNull(oldLang)
        installed.filter { prefs.showNsfw || !it.nsfw }
            .flatMap { e -> e.sources.filter { it.lang in langs || e.lang != "all" } }
            .filter { it.id != old.sourceId }
    }
    var query by rememberSaveable { mutableStateOf(old.title) }
    var searchKey by remember { mutableStateOf(old.title) }
    val results = remember { mutableStateOf<Map<Long, Result<List<SManga>>?>>(emptyMap()) }
    var prep by remember { mutableStateOf<Prep?>(null) }
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(sources, searchKey) {
        results.value = sources.associate { it.id to null }
        sources.forEach { s ->
            launch {
                val r = runCatching { withContext(Dispatchers.IO) { s.getSearchManga(1, searchKey, s.getFilterList()).mangas } }
                results.value = results.value + (s.id to r)
            }
        }
    }

    fun choose(c: Candidate) {
        prep = Prep.Loading(c)
        scope.launch {
            prep = try {
                val upd = withContext(Dispatchers.IO) { c.source.getMangaUpdate(c.manga, emptyList(), fetchDetails = true, fetchChapters = true) }
                val readNums = old.chapters.filter { it.read && it.number >= 0f }.map { Math.round(it.number * 100) }.toSet()
                val maxRead = old.chapters.filter { it.read && it.number >= 0f }.maxOfOrNull { it.number }
                val matched = upd.chapters.count { ch ->
                    ch.chapter_number >= 0f && (Math.round(ch.chapter_number * 100) in readNums || (maxRead != null && ch.chapter_number <= maxRead))
                }
                Prep.Ready(c, upd.manga.also { if (it.url.isBlank()) it.url = c.manga.url }, upd.chapters, matched)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Prep.Failed(c, errorText(e))
            }
        }
    }

    Scaffold(topBar = { MangaTopBar(stringResource(R.string.m_migrate), onBack, subtitle = old.title) }) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = 32.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "hint") {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(
                        stringResource(R.string.m_migrate_hint), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = query, onValueChange = { query = it }, singleLine = true,
                        leadingIcon = { Icon(Icons.Filled.Search, null) },
                        shape = RoundedCornerShape(26.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = {
                            keyboard?.hide()
                            if (query.isNotBlank()) searchKey = query.trim()
                        }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            if (sources.isEmpty()) {
                item { Text(stringResource(R.string.m_no_sources_title), Modifier.padding(24.dp)) }
            }
            val ordered = sources.sortedBy { s ->
                when (val r = results.value[s.id]) {
                    null -> 1
                    else -> if (r.getOrNull().isNullOrEmpty()) 2 else 0
                }
            }
            items(ordered, key = { it.id }) { s ->
                val r = results.value[s.id]
                Column(Modifier.padding(vertical = 8.dp)) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                        Text(s.name, style = MaterialTheme.typography.titleSmall)
                        Text(langName(s.lang), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    when {
                        r == null -> Box(Modifier.fillMaxWidth().height(60.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                        }
                        r.isFailure -> Text(
                            stringResource(R.string.m_error, errorText(r.exceptionOrNull()!!)),
                            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 16.dp), maxLines = 2,
                        )
                        r.getOrNull().isNullOrEmpty() -> Text(
                            stringResource(R.string.m_no_results), color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp),
                        )
                        else -> LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(r.getOrThrow(), key = { it.url }) { m ->
                                MangaCard(
                                    m.title, m.thumbnail_url, s.id, Modifier.width(104.dp),
                                    inLibrary = entries[mangaId(s.id, m.url)]?.favorite == true,
                                ) { choose(Candidate(s, m)) }
                            }
                        }
                    }
                }
            }
        }
    }

    when (val p = prep) {
        is Prep.Loading -> AlertDialog(
            onDismissRequest = { prep = null },
            title = { Text(p.c.manga.title) },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(14.dp))
                    Text(stringResource(R.string.m_migrate_loading))
                }
            },
            confirmButton = { TextButton(onClick = { prep = null }) { Text(stringResource(R.string.cancel)) } },
        )
        is Prep.Failed -> AlertDialog(
            onDismissRequest = { prep = null },
            title = { Text(p.c.manga.title) },
            text = { Text(stringResource(R.string.m_error, p.message)) },
            confirmButton = { TextButton(onClick = { prep = null }) { Text("OK") } },
        )
        is Prep.Ready -> {
            val oldRead = old.chapters.count { it.read }
            AlertDialog(
                onDismissRequest = { prep = null },
                title = { Text(stringResource(R.string.m_migrate_to, p.c.source.name)) },
                text = {
                    Text(
                        stringResource(R.string.m_migrate_summary, p.full.title.ifBlank { p.c.manga.title }, p.chapters.size, oldRead, p.readMatched),
                    )
                },
                confirmButton = {
                    Button(onClick = {
                        val id = MangaGraph.library.migrate(old, p.c.source.id, p.full, p.chapters, keepOld = false)
                        prep = null
                        onMigrated(id)
                    }) { Text(stringResource(R.string.m_migrate_move)) }
                },
                dismissButton = {
                    OutlinedButton(onClick = {
                        val id = MangaGraph.library.migrate(old, p.c.source.id, p.full, p.chapters, keepOld = true)
                        prep = null
                        onMigrated(id)
                    }) { Text(stringResource(R.string.m_migrate_copy)) }
                },
            )
        }
        null -> Unit
    }
}
