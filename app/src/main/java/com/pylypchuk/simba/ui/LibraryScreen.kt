@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.pylypchuk.simba.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pylypchuk.simba.Graph
import com.pylypchuk.simba.R
import com.pylypchuk.simba.data.BookEntry
import com.pylypchuk.simba.data.Fmt
import com.pylypchuk.simba.data.ReadList
import com.pylypchuk.simba.data.SortMode
import com.pylypchuk.simba.data.StatsCalc
import com.pylypchuk.simba.ui.theme.LocalDarkTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Хід імпорту: [total] = 0 — невідомо скільки (окремі файли). */
data class ImportProgress(val done: Int, val total: Int)

@Composable
fun LibraryScreen(
    importProgress: ImportProgress?,
    snackbar: SnackbarHostState,
    onImportFiles: (List<Uri>) -> Unit,
    onImportFolder: (Uri) -> Unit,
    onOpen: (BookEntry) -> Unit,
    onSettings: () -> Unit,
    onStats: () -> Unit,
    onQuotes: () -> Unit,
    onReadLists: () -> Unit,
    onOpenList: (String) -> Unit,
) {
    val books by Graph.library.books.collectAsState()
    val lists by Graph.readlists.lists.collectAsState()
    val sessions by Graph.sessions.sessions.collectAsState()
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { Graph.sessions.ensureLoaded() } }
    val weekMs = remember(sessions) { StatsCalc.thisWeekMs(sessions) }
    val last7 = remember(sessions) { StatsCalc.last7Days(sessions) }
    val quotesCount = remember(books) { books.sumOf { it.quotes.size } }
    val lastQuote = remember(books) { books.flatMap { it.quotes }.maxByOrNull { it.created } }
    val app by Graph.settings.app.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf(LibFilter.ALL) }
    var addOpen by rememberSaveable { mutableStateOf(false) }
    var actionsFor by remember { mutableStateOf<BookEntry?>(null) }
    var addToListFor by remember { mutableStateOf<BookEntry?>(null) }
    var confirmDelete by remember { mutableStateOf<BookEntry?>(null) }
    var creatingList by remember { mutableStateOf(false) }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) onImportFiles(uris)
    }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) onImportFolder(uri)
    }
    val pickFiles = { filePicker.launch(arrayOf("*/*")) }
    val pickFolder = { folderPicker.launch(null) }

    BackHandler(addOpen) { addOpen = false }
    BackHandler(searching && !addOpen) { searching = false; query = "" }

    val shown = remember(books, query, filter, app.sort) {
        val q = query.trim()
        books.asSequence()
            .filter { q.isEmpty() || it.title.contains(q, true) || it.author.contains(q, true) }
            .filter { filter.matches(it) }
            .let { seq ->
                when (app.sort) {
                    SortMode.RECENT -> seq.sortedByDescending { maxOf(it.lastOpened, it.added) }
                    SortMode.ADDED -> seq.sortedByDescending { it.added }
                    SortMode.TITLE -> seq.sortedBy { it.title.lowercase() }
                    SortMode.AUTHOR -> seq.sortedBy { it.author.lowercase().ifBlank { "￿" } }
                }
            }.toList()
    }
    val continueBook = remember(books) {
        books.filter { it.lastOpened > 0 && !it.isFinished }.maxByOrNull { it.lastOpened }
    }
    val gridState = rememberLazyGridState()
    val scrolled by remember { derivedStateOf { gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0 } }
    // Сітка "тримається" за перший видимий елемент за ключем, тому нова картка
    // "Продовжити читання" опинялася над екраном. Якщо ми нагорі — прокручуємо до неї.
    LaunchedEffect(continueBook?.id) {
        if (continueBook != null && gridState.firstVisibleItemIndex <= 3) gridState.scrollToItem(0)
    }
    // Огляд (продовження, статистика, цитати, збірки) — у будь-якому фільтрі, але не під час пошуку
    val dash = query.isBlank()
    // Огляд знову показали — плавно піднімаємося до нього, щоб його було видно
    LaunchedEffect(app.homeContinue, app.homeShortcuts, app.homeReadLists) {
        if (app.homeAnything && gridState.firstVisibleItemIndex <= 4) gridState.animateScrollToItem(0)
    }
    val blur by animateDpAsState(if (addOpen) 8.dp else 0.dp, tween(260), label = "blur")

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.blur(blur),
            topBar = {
                LibraryTopBar(
                    count = books.size,
                    found = shown.size,
                    searching = searching,
                    query = query,
                    scrolled = scrolled,
                    grid = app.grid,
                    sort = app.sort,
                    overviewShown = app.homeAnything,
                    onQuery = { query = it },
                    onSearch = { searching = it; if (!it) query = "" },
                    onSort = { s -> Graph.settings.updateApp { it.copy(sort = s) } },
                    onToggleGrid = { Graph.settings.updateApp { it.copy(grid = !it.grid) } },
                    onToggleOverview = {
                        Graph.settings.updateApp {
                            val show = !it.homeAnything
                            it.copy(homeContinue = show, homeShortcuts = show, homeReadLists = show)
                        }
                    },
                    onSettings = onSettings,
                )
            },
        ) { padding ->
            Box(Modifier.fillMaxSize()) {
                if (books.isEmpty()) {
                    EmptyLibrary(Modifier.padding(padding), onFiles = pickFiles, onFolder = pickFolder)
                } else {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = if (app.grid) GridCells.Adaptive(108.dp) else GridCells.Fixed(1),
                        contentPadding = PaddingValues(
                            start = 16.dp, end = 16.dp,
                            top = padding.calculateTopPadding() + 4.dp,
                            bottom = padding.calculateBottomPadding() + 96.dp,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(if (app.grid) 18.dp else 8.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        if (dash && app.homeContinue && continueBook != null) {
                            item(span = { GridItemSpan(maxLineSpan) }, key = "continue") {
                                Box(Modifier.animateItem()) { ContinueCard(continueBook) { onOpen(continueBook) } }
                            }
                        }
                        if (dash && app.homeShortcuts) {
                            item(span = { GridItemSpan(maxLineSpan) }, key = "shortcuts") {
                                Row(Modifier.animateItem(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    ShortcutCard(
                                        icon = Icons.Filled.Insights,
                                        title = stringResource(R.string.shortcut_stats),
                                        value = if (weekMs > 0) Fmt.duration(weekMs) else Fmt.axis(0f),
                                        caption = stringResource(R.string.per_week),
                                        onClick = onStats,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        SparkBars(
                                            last7,
                                            accent = MaterialTheme.colorScheme.primary,
                                            muted = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                                            modifier = Modifier.fillMaxWidth().height(26.dp),
                                        )
                                    }
                                    ShortcutCard(
                                        icon = Icons.Filled.FormatQuote,
                                        title = stringResource(R.string.shortcut_quotes),
                                        value = quotesCount.toString(),
                                        caption = stringResource(if (quotesCount == 0) R.string.quotes_none_yet else R.string.quotes_saved),
                                        onClick = onQuotes,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(
                                            lastQuote?.let { "«${it.text}»" } ?: stringResource(R.string.quotes_select_hint),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontStyle = FontStyle.Italic,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.height(26.dp),
                                        )
                                    }
                                }
                            }
                        }
                        if (dash && app.homeReadLists) {
                            item(span = { GridItemSpan(maxLineSpan) }, key = "readlists") {
                                Box(Modifier.animateItem()) {
                                    ReadListsRow(
                                        lists = lists,
                                        books = books,
                                        onOpen = { onOpenList(it.id) },
                                        onCreate = { creatingList = true },
                                        onAll = onReadLists,
                                    )
                                }
                            }
                        }
                        item(span = { GridItemSpan(maxLineSpan) }, key = "filters") {
                            Box(Modifier.animateItem()) { FilterRow(filter, books) { filter = it } }
                        }
                        if (shown.isEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }, key = "nothing") {
                                Text(
                                    stringResource(R.string.nothing_found), textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                                )
                            }
                        }
                        items(shown, key = { it.id }) { b ->
                            val mod = Modifier.animateItem()
                            if (app.grid) {
                                BookGridItem(b, mod, onClick = { onOpen(b) }, onLongClick = { actionsFor = b })
                            } else {
                                BookListItem(b, mod, onClick = { onOpen(b) }, onMore = { actionsFor = b })
                            }
                        }
                    }
                }
                if (importProgress != null) {
                    ImportBanner(importProgress, Modifier.padding(top = padding.calculateTopPadding()))
                }
            }
        }

        // Затемнення під розгорнутим меню "Додати книги"
        AnimatedVisibility(visible = addOpen, enter = fadeIn(tween(220)), exit = fadeOut(tween(200))) {
            Box(
                Modifier.fillMaxSize()
                    .background(Color.Black.copy(alpha = if (LocalDarkTheme.current) 0.55f else 0.32f))
                    .pointerInput(Unit) { detectTapGestures { addOpen = false } },
            )
        }
        val snackShown = snackbar.currentSnackbarData != null
        val fabLift by animateDpAsState(if (snackShown) 72.dp else 0.dp, label = "fabLift")
        if (books.isNotEmpty()) {
            AddBooksSpeedDial(
                open = addOpen,
                onToggle = { addOpen = !addOpen },
                onFiles = { addOpen = false; pickFiles() },
                onFolder = { addOpen = false; pickFolder() },
                modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding()
                    .padding(end = 16.dp, bottom = 16.dp + fabLift),
            )
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(8.dp))
    }

    actionsFor?.let { b ->
        val bookSessions = sessions.filter { it.bookId == b.id }
        BookActionsSheet(
            b,
            readMs = bookSessions.sumOf { it.activeMs },
            sessionsCount = bookSessions.size,
            onDismiss = { actionsFor = null },
            onOpen = { actionsFor = null; onOpen(b) },
            onAddToList = { actionsFor = null; addToListFor = b },
            onToggleFinished = { Graph.library.setFinished(b.id, !b.isFinished); actionsFor = null },
            onDelete = { actionsFor = null; confirmDelete = b },
        )
    }
    addToListFor?.let { b ->
        AddToReadListSheet(book = b, lists = lists, onDismiss = { addToListFor = null })
    }
    if (creatingList) {
        ReadListNameDialog(
            title = stringResource(R.string.readlist_new),
            initial = "",
            onDismiss = { creatingList = false },
        ) { name ->
            creatingList = false
            val l: ReadList = Graph.readlists.create(name)
            onOpenList(l.id)
        }
    }
    confirmDelete?.let { b ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(stringResource(R.string.delete_book_title)) },
            text = { Text(stringResource(R.string.delete_book_text, b.title)) },
            confirmButton = {
                Button(
                    onClick = {
                        Graph.library.delete(b.id)
                        Graph.readlists.removeBookEverywhere(b.id)
                        confirmDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** Смужка ходу імпорту під верхньою панеллю. */
@Composable
private fun ImportBanner(p: ImportProgress, modifier: Modifier) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(
                if (p.total > 0) stringResource(R.string.importing_n, p.done, p.total) else stringResource(R.string.importing),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (p.total > 0) {
                LinearProgressIndicator(
                    progress = { p.done.toFloat() / p.total },
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(4.dp),
                )
            } else {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp).height(4.dp))
            }
        }
    }
}
