@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)

package com.pylypchuk.simba.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterAltOff
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pylypchuk.simba.Graph
import com.pylypchuk.simba.L
import com.pylypchuk.simba.R
import com.pylypchuk.simba.data.ReadList
import com.pylypchuk.simba.manga.MangaGraph
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// ---- Пошук, фільтр і сортування збірок: чисті функції, щоб перевіряти тестами ----

enum class CollectionSort(@StringRes val label: Int) {
    CUSTOM(R.string.col_sort_custom), RECENT(R.string.col_sort_recent), NAME(R.string.lists_sort_name),
    LARGEST(R.string.col_sort_largest), NEWEST(R.string.lists_sort_newest), PROGRESS(R.string.col_sort_progress),
}

enum class CollectionFilter(@StringRes val label: Int) {
    ALL(R.string.filter_all), MINE(R.string.col_filter_mine), SMART(R.string.col_filter_smart),
    UNFINISHED(R.string.col_filter_unfinished), FINISHED(R.string.filter_done),
}

/** Збірка з підрахунками, потрібними для сортування й карток. */
internal data class CollectionInfo(
    val list: ReadList,
    val size: Int,
    val done: Int,
    /** Коли востаннє читали щось із збірки (0 — ще ні). */
    val lastRead: Long,
    val titles: List<String>,
) {
    val finished get() = size > 0 && done >= size
    val fraction get() = if (size == 0) 0f else done.toFloat() / size
}

internal fun CollectionInfo.matches(f: CollectionFilter) = when (f) {
    CollectionFilter.ALL -> true
    CollectionFilter.MINE -> !list.auto
    CollectionFilter.SMART -> list.auto
    CollectionFilter.UNFINISHED -> !finished
    CollectionFilter.FINISHED -> finished
}

/** Пошук іде і за назвою збірки, і за назвами тайтлів усередині. */
internal fun arrangeCollections(all: List<CollectionInfo>, query: String, filter: CollectionFilter, sort: CollectionSort): List<CollectionInfo> {
    val q = query.trim()
    val list = all.filter { c ->
        c.matches(filter) && (q.isEmpty() || c.list.name.contains(q, true) || c.titles.any { it.contains(q, true) })
    }
    return when (sort) {
        CollectionSort.CUSTOM -> list
        CollectionSort.RECENT -> list.sortedByDescending { it.lastRead }
        CollectionSort.NAME -> list.sortedBy { it.list.name.lowercase() }
        CollectionSort.LARGEST -> list.sortedByDescending { it.size }
        CollectionSort.NEWEST -> list.sortedByDescending { it.list.created }
        CollectionSort.PROGRESS -> list.sortedWith(compareByDescending<CollectionInfo> { it.fraction }.thenByDescending { it.size })
    }
}

// ---- Екран ----

/**
 * Усі збірки книг або манги: пошук (і за тайтлами всередині), фільтри, сортування, сітка або список.
 * У списку з «Моїм порядком» збірки можна перетягувати за ручку.
 */
@Composable
fun CollectionsScreen(
    startManga: Boolean,
    onBack: () -> Unit,
    onOpenList: (manga: Boolean, id: String) -> Unit,
) {
    var manga by rememberSaveable { mutableStateOf(startManga) }
    val bookLists by Graph.readlists.lists.collectAsState()
    val mangaLists by Graph.mangaLists.lists.collectAsState()
    val books by Graph.library.books.collectAsState()
    val mangaMap by MangaGraph.library.entries.collectAsState()
    val repo = if (manga) Graph.mangaLists else Graph.readlists
    val lists = if (manga) mangaLists else bookLists

    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(CollectionFilter.ALL) }
    var sort by rememberSaveable { mutableStateOf(CollectionSort.CUSTOM) }
    var grid by rememberSaveable { mutableStateOf(true) }
    var creating by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<ReadList?>(null) }
    var deleting by remember { mutableStateOf<ReadList?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val byBook = remember(books) { books.associateBy { it.id } }
    val groups = remember(lists, byBook, mangaMap, manga) {
        lists.associate { l ->
            l.id to if (manga) LibGroup(l.id, l.name, mangas = l.bookIds.mapNotNull { mangaMap[it] })
            else LibGroup(l.id, l.name, books = l.bookIds.mapNotNull { byBook[it] })
        }
    }
    val infos = remember(groups) {
        lists.map { l ->
            val g = groups.getValue(l.id)
            if (manga) CollectionInfo(
                l, g.size, g.mangas.count { it.chapters.isNotEmpty() && it.unread == 0 },
                g.mangas.maxOfOrNull { it.lastRead } ?: 0L, g.mangas.map { it.title },
            ) else CollectionInfo(
                l, g.size, g.books.count { it.isFinished },
                g.books.maxOfOrNull { it.lastOpened } ?: 0L, g.books.map { it.title },
            )
        }
    }
    val shown = remember(infos, query, filter, sort) { arrangeCollections(infos, query, filter, sort) }
    val filtered = query.isNotBlank() || filter != CollectionFilter.ALL
    val canReorder = !grid && sort == CollectionSort.CUSTOM && !filtered && shown.size > 1

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.readlists_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                actions = {
                    IconButton(onClick = { grid = !grid }) {
                        if (grid) Icon(Icons.AutoMirrored.Filled.ViewList, stringResource(R.string.settings_list))
                        else Icon(Icons.Filled.GridView, stringResource(R.string.settings_grid))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { creating = true },
                icon = { Icon(Icons.Filled.Add, null) },
                text = { Text(stringResource(R.string.readlist_new)) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val pad = PaddingValues(
            start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 4.dp,
            bottom = padding.calculateBottomPadding() + 96.dp,
        )
        val header: @Composable () -> Unit = {
            CollectionsHeader(
                manga = manga, onManga = { manga = it; query = ""; filter = CollectionFilter.ALL },
                bookCount = bookLists.size, mangaCount = mangaLists.size,
                query = query, onQuery = { query = it },
                filter = filter, onFilter = { filter = it }, counts = { f -> infos.count { it.matches(f) } },
                sort = sort, onSort = { sort = it },
                total = shown.size, titles = shown.sumOf { it.size },
                hint = canReorder,
            )
        }
        val empty: @Composable () -> Unit = {
            if (lists.isEmpty()) {
                EmptyHint(Modifier.padding(vertical = 24.dp), stringResource(R.string.readlists_empty_title), stringResource(R.string.readlists_empty_text))
            } else {
                NoCollections(onClear = { query = ""; filter = CollectionFilter.ALL })
            }
        }
        val menu: @Composable (ReadList, () -> Unit, Boolean) -> Unit = { l, close, open ->
            DropdownMenu(expanded = open, onDismissRequest = close) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.rename)) }, leadingIcon = { Icon(Icons.Filled.Edit, null) },
                    onClick = { close(); renaming = l },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) },
                    leadingIcon = { Icon(Icons.Filled.DeleteOutline, null, tint = MaterialTheme.colorScheme.error) },
                    onClick = { close(); deleting = l },
                )
            }
        }

        if (grid) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(160.dp),
                contentPadding = pad,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                fullItem("header") { header() }
                if (shown.isEmpty()) fullItem("empty") { empty() }
                items(shown, key = { it.list.id }) { c ->
                    CollectionCard(c, groups.getValue(c.list.id), manga, onOpen = { onOpenList(manga, c.list.id) }, menu = menu, modifier = Modifier.animateItem())
                }
            }
        } else {
            val listState = rememberLazyListState()
            val reorder = rememberReorderState(
                listState,
                canMove = { key -> key is String && lists.any { it.id == key } },
                onMove = { from, to ->
                    val ids = lists.map { it.id }.toMutableList()
                    val a = ids.indexOf(from)
                    val b = ids.indexOf(to)
                    if (a >= 0 && b >= 0) {
                        ids.add(b, ids.removeAt(a))
                        repo.setListOrder(ids)
                    }
                },
            )
            LazyColumn(state = listState, contentPadding = pad, verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
                item(key = "header") { header() }
                if (shown.isEmpty()) item(key = "empty") { empty() }
                items(shown, key = { it.list.id }) { c ->
                    CollectionRow(
                        c, groups.getValue(c.list.id), manga, canReorder,
                        onOpen = { onOpenList(manga, c.list.id) }, menu = menu,
                        modifier = Modifier.then(if (reorder.dragging == c.list.id) Modifier else Modifier.animateItem())
                            .reorderItem(reorder, c.list.id),
                        handle = Modifier.dragHandle(reorder, c.list.id),
                    )
                }
            }
        }
    }

    if (creating) {
        ReadListNameDialog(stringResource(R.string.readlist_new), "", onDismiss = { creating = false }) { name ->
            creating = false
            onOpenList(manga, repo.create(name).id)
        }
    }
    renaming?.let { l ->
        ReadListNameDialog(stringResource(R.string.rename), l.name, onDismiss = { renaming = null }) { name ->
            renaming = null
            repo.rename(l.id, name)
        }
    }
    deleting?.let { l ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            icon = { Icon(Icons.Filled.DeleteOutline, null) },
            title = { Text(stringResource(R.string.readlist_delete_title)) },
            text = { Text(stringResource(R.string.readlist_delete_text, l.name)) },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    val removed = repo.deleteMany(setOf(l.id))
                    if (removed.isNotEmpty()) scope.launch {
                        snackbar.currentSnackbarData?.dismiss()
                        val r = snackbar.showSnackbar(L.p(R.plurals.m_lists_deleted, removed.size), L.s(R.string.m_undo), duration = SnackbarDuration.Long)
                        if (r == SnackbarResult.ActionPerformed) repo.restore(removed)
                    }
                }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

private fun LazyGridScope.fullItem(key: String, content: @Composable () -> Unit) =
    item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }

@Composable
private fun CollectionsHeader(
    manga: Boolean,
    onManga: (Boolean) -> Unit,
    bookCount: Int,
    mangaCount: Int,
    query: String,
    onQuery: (String) -> Unit,
    filter: CollectionFilter,
    onFilter: (CollectionFilter) -> Unit,
    counts: (CollectionFilter) -> Int,
    sort: CollectionSort,
    onSort: (CollectionSort) -> Unit,
    total: Int,
    titles: Int,
    hint: Boolean,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ShelfSwitch(manga, bookCount, mangaCount, onManga)
        OutlinedTextField(
            value = query, onValueChange = onQuery, singleLine = true,
            placeholder = { Text(stringResource(R.string.col_search)) },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }) { Icon(Icons.Filled.Close, stringResource(R.string.clear)) }
            },
            shape = RoundedCornerShape(28.dp),
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                unfocusedBorderColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
            modifier = Modifier.fillMaxWidth(),
        )
        // Фільтри переносяться на новий рядок, а не ховаються за прокруткою
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
            CollectionFilter.entries.forEach { f ->
                val n = counts(f)
                if (f == CollectionFilter.ALL || n > 0 || f == filter) {
                    FilterChip(
                        selected = f == filter,
                        onClick = { onFilter(f) },
                        label = { Text(stringResource(f.label) + " · " + n) },
                        leadingIcon = if (f == filter) ({ Icon(Icons.Filled.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }) else null,
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                pluralStringResource(R.plurals.col_count, total, total) + " · " +
                    if (manga) pluralStringResource(R.plurals.m_titles, titles, titles) else pluralStringResource(R.plurals.books, titles, titles),
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).padding(start = 4.dp),
            )
            var open by remember { mutableStateOf(false) }
            Box {
                TextButton(onClick = { open = true }) {
                    Icon(Icons.AutoMirrored.Filled.Sort, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(sort.label))
                }
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    CollectionSort.entries.forEach { s ->
                        DropdownMenuItem(
                            text = { Text(stringResource(s.label)) },
                            onClick = { onSort(s); open = false },
                            leadingIcon = { if (s == sort) Icon(Icons.Filled.Check, null) else Spacer(Modifier.size(24.dp)) },
                        )
                    }
                }
            }
        }
        if (hint) {
            Text(
                stringResource(R.string.reorder_hint), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp),
            )
        }
    }
}

@Composable
private fun CollectionCard(
    c: CollectionInfo,
    g: LibGroup,
    manga: Boolean,
    onOpen: () -> Unit,
    menu: @Composable (ReadList, () -> Unit, Boolean) -> Unit,
    modifier: Modifier,
) {
    var open by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(24.dp)
    val colors = MaterialTheme.colorScheme
    Column(
        modifier.clip(shape).background(colors.surfaceContainerLow)
            .combinedClickable(role = Role.Button, onClick = onOpen, onLongClick = { open = true }),
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1.3f)
                .background(Brush.verticalGradient(listOf(colors.primary.copy(alpha = 0.10f), colors.primary.copy(alpha = 0.02f)))),
        ) {
            GroupCovers(g, Modifier.fillMaxSize().padding(top = 14.dp, bottom = 10.dp), coverWidth = 64.dp)
            if (c.list.auto) AutoBadge(Modifier.align(Alignment.TopStart).padding(10.dp))
            Box(Modifier.align(Alignment.TopEnd)) {
                IconButton(onClick = { open = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.actions), tint = colors.onSurfaceVariant) }
                menu(c.list, { open = false }, open)
            }
        }
        Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 14.dp)) {
            Text(c.list.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                sizeText(c, manga), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (c.size > 0) {
                LinearProgressIndicator(
                    progress = { c.fraction },
                    modifier = Modifier.padding(top = 8.dp).fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                    drawStopIndicator = {},
                )
            }
        }
    }
}

@Composable
private fun CollectionRow(
    c: CollectionInfo,
    g: LibGroup,
    manga: Boolean,
    canReorder: Boolean,
    onOpen: () -> Unit,
    menu: @Composable (ReadList, () -> Unit, Boolean) -> Unit,
    modifier: Modifier,
    handle: Modifier,
) {
    var open by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surfaceContainerLow)
            .combinedClickable(role = Role.Button, onClick = onOpen, onLongClick = { open = true })
            .padding(start = if (canReorder) 4.dp else 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (canReorder) {
            Box(Modifier.size(44.dp).then(handle), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.DragHandle, stringResource(R.string.drag_to_reorder), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Box {
            GroupCovers(g, Modifier.width(96.dp).height(84.dp), coverWidth = 48.dp)
            if (c.list.auto) AutoBadge(Modifier.align(Alignment.TopEnd))
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(c.list.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sizeText(c, manga), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (c.size > 0) {
                LinearProgressIndicator(
                    progress = { c.fraction },
                    modifier = Modifier.padding(top = 6.dp).fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                    drawStopIndicator = {},
                )
            }
        }
        Box {
            IconButton(onClick = { open = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.actions), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            menu(c.list, { open = false }, open)
        }
    }
}

@Composable
private fun sizeText(c: CollectionInfo, manga: Boolean): String {
    val count = if (manga) pluralStringResource(R.plurals.m_titles, c.size, c.size) else pluralStringResource(R.plurals.books, c.size, c.size)
    return if (c.size == 0) count else count + " · " + stringResource(R.string.col_done_pct, (c.fraction * 100).roundToInt())
}

@Composable
private fun NoCollections(onClear: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 40.dp, horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(72.dp).clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.FilterAltOff, null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(32.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.ses_none_title), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.col_none_text), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        FilledTonalButton(onClick = onClear) { Text(stringResource(R.string.ses_clear_filters)) }
    }
}
