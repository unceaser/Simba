@file:OptIn(ExperimentalMaterial3Api::class)

package com.pylypchuk.simba.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pylypchuk.simba.Graph
import com.pylypchuk.simba.L
import com.pylypchuk.simba.R
import com.pylypchuk.simba.book.BookMeta
import com.pylypchuk.simba.data.BookEntry
import com.pylypchuk.simba.manga.Extensions
import com.pylypchuk.simba.manga.MangaEntry
import com.pylypchuk.simba.manga.MangaGraph
import com.pylypchuk.simba.manga.RemoteImage
import com.pylypchuk.simba.ui.components.BookCover
import com.pylypchuk.simba.ui.manga.MangaCard
import com.pylypchuk.simba.ui.manga.MangaTopBar
import com.pylypchuk.simba.ui.manga.statusLabel

/** Як переглядати полицю: усе підряд або розкладене за авторами, жанрами… (як альбоми й виконавці в музиці). */
enum class GroupBy(@StringRes val label: Int, val books: Boolean, val manga: Boolean) {
    ALL(R.string.lib_by_all, true, true),
    AUTHORS(R.string.lib_by_authors, true, true),
    GENRES(R.string.lib_by_genres, true, true),
    SERIES(R.string.lib_by_series, true, false),
    FORMATS(R.string.lib_by_formats, true, false),
    SOURCES(R.string.lib_by_sources, false, true),
    STATUS(R.string.lib_by_status, false, true),
}

/** Група: назва й елементи (книги або манга), найсвіжіші спершу. */
class LibGroup(val key: String, val title: String, val books: List<BookEntry> = emptyList(), val mangas: List<MangaEntry> = emptyList()) {
    val size get() = books.size + mangas.size
}

private fun splitPeople(s: String?): List<String> =
    s.orEmpty().split(',', ';', '&', '/').map { it.trim() }.filter { it.isNotEmpty() }

fun bookGroups(books: List<BookEntry>, by: GroupBy): List<LibGroup> {
    val unknown = L.s(R.string.lib_unknown_author)
    val pairs: List<Pair<String, BookEntry>> = when (by) {
        GroupBy.AUTHORS -> books.flatMap { b -> splitPeople(b.author).ifEmpty { listOf(unknown) }.map { it to b } }
        GroupBy.GENRES -> books.flatMap { b -> b.genres.map { BookMeta.genreLabel(it) to b } }
        GroupBy.SERIES -> books.filter { it.series.isNotBlank() }.map { it.series to it }
        GroupBy.FORMATS -> books.map { it.format.label to it }
        else -> emptyList()
    }
    return pairs.groupBy({ it.first.lowercase() }, { it }).map { (k, list) ->
        LibGroup(k, list.first().first, books = list.map { it.second }.distinct().sortedByDescending { maxOf(it.lastOpened, it.added) })
    }.sortedWith(compareByDescending<LibGroup> { it.size }.thenBy { it.title.lowercase() })
}

fun mangaGroups(mangas: List<MangaEntry>, by: GroupBy): List<LibGroup> {
    val unknown = L.s(R.string.lib_unknown_author)
    val pairs: List<Pair<String, MangaEntry>> = when (by) {
        GroupBy.AUTHORS -> mangas.flatMap { m ->
            (splitPeople(m.author) + splitPeople(m.artist)).distinct().ifEmpty { listOf(unknown) }.map { it to m }
        }
        GroupBy.GENRES -> mangas.flatMap { m -> m.genres.map { it.trim() }.filter { it.isNotEmpty() }.map { it to m } }
        GroupBy.SOURCES -> mangas.map { m ->
            (Extensions.source(m.sourceId)?.name ?: Extensions.extensionOf(m.sourceId)?.name ?: m.sourceId.toString()) to m
        }
        GroupBy.STATUS -> mangas.map { L.s(statusLabel(it.status)) to it }
        else -> emptyList()
    }
    return pairs.groupBy({ it.first.lowercase() }, { it }).map { (k, list) ->
        LibGroup(k, list.first().first, mangas = list.map { it.second }.distinct().sortedByDescending { maxOf(it.lastRead, it.added) })
    }.sortedWith(compareByDescending<LibGroup> { it.size }.thenBy { it.title.lowercase() })
}

/** Картка групи: віяло з трьох обкладинок, назва й кількість — як альбом чи виконавець. */
@Composable
fun GroupCard(g: LibGroup, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = modifier) {
        Column(Modifier.padding(12.dp)) {
            GroupCovers(g, Modifier.fillMaxWidth().height(110.dp), 62.dp)
            Spacer(Modifier.height(10.dp))
            Text(g.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                countText(g), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun countText(g: LibGroup): String =
    if (g.mangas.isNotEmpty()) pluralStringResource(R.plurals.m_titles, g.size, g.size)
    else pluralStringResource(R.plurals.books, g.size, g.size)

@Composable
fun GroupCovers(g: LibGroup, modifier: Modifier, coverWidth: Dp) {
    if (g.books.isNotEmpty()) {
        CoverStack(g.books, modifier, coverWidth)
        return
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        val shown = g.mangas.take(3)
        if (shown.isEmpty()) {
            Box(
                Modifier.width(coverWidth).aspectRatio(0.7f).clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.AutoMirrored.Filled.MenuBook, null, tint = MaterialTheme.colorScheme.primary) }
        }
        shown.forEachIndexed { i, m ->
            val shift = i - (shown.size - 1) / 2f
            RemoteImage(
                m.thumbnail, m.sourceId,
                Modifier.offset(x = coverWidth * (shift * 0.38f)).rotate(shift * 7f).width(coverWidth).aspectRatio(0.7f)
                    .shadow(3.dp, RoundedCornerShape(6.dp)).clip(RoundedCornerShape(6.dp)),
                targetW = 200,
            )
        }
    }
}

/** Сторінка групи: велике віяло обкладинок, назва та всі книги чи тайтли цієї групи. */
@Composable
fun LibraryGroupScreen(
    manga: Boolean,
    by: GroupBy,
    key: String,
    onBack: () -> Unit,
    onOpenBook: (BookEntry) -> Unit,
    onOpenManga: (String) -> Unit,
) {
    val books by Graph.library.books.collectAsState()
    val mangaMap by MangaGraph.library.entries.collectAsState()
    val group = remember(books, mangaMap, manga, by, key) {
        if (manga) mangaGroups(mangaMap.values.filter { it.favorite }, by).firstOrNull { it.key == key }
        else bookGroups(books, by).firstOrNull { it.key == key }
    }
    Scaffold(topBar = { MangaTopBar(group?.title.orEmpty(), onBack, subtitle = stringResource(by.label)) }) { padding ->
        if (group == null) {
            Box(Modifier.fillMaxSize().padding(padding))
            return@Scaffold
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(108.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "head") {
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(
                        Brush.linearGradient(
                            listOf(MaterialTheme.colorScheme.primary.copy(alpha = 0.30f), MaterialTheme.colorScheme.primary.copy(alpha = 0.06f)),
                        ),
                    ).padding(vertical = 20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        GroupCovers(group, Modifier.fillMaxWidth().height(150.dp), 86.dp)
                        Spacer(Modifier.height(14.dp))
                        Text(group.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(countText(group), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            items(group.books, key = { "b" + it.id }) { b ->
                BookGridItem(b, Modifier, onClick = { onOpenBook(b) }, onLongClick = { onOpenBook(b) })
            }
            items(group.mangas, key = { "m" + it.id }) { m ->
                MangaCard(
                    m.title, m.thumbnail, m.sourceId,
                    badge = m.unread.takeIf { it > 0 }?.toString(), progress = m.progress,
                ) { onOpenManga(m.id) }
            }
        }
    }
}
