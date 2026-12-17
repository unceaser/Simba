@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.pylypchuk.simba.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.ui.res.pluralStringResource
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
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntOffset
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
import com.pylypchuk.simba.book.BookSmartCatalog
import com.pylypchuk.simba.data.ReadList
import com.pylypchuk.simba.data.SortMode
import com.pylypchuk.simba.data.StatsCalc
import com.pylypchuk.simba.ui.theme.LocalDarkTheme
import com.pylypchuk.simba.manga.MangaEntry
import com.pylypchuk.simba.manga.MangaGraph
import com.pylypchuk.simba.manga.Extensions
import com.pylypchuk.simba.ui.manga.MangaCard
import com.pylypchuk.simba.ui.manga.MangaListItem
import com.pylypchuk.simba.ui.manga.visibleSources
import com.pylypchuk.simba.ui.manga.AddToMangaListSheet
import com.pylypchuk.simba.manga.MangaUpdates
import com.pylypchuk.simba.manga.SmartCatalog
import com.pylypchuk.simba.L
import kotlinx.coroutines.launch
import androidx.compose.runtime.State
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

/** Хід імпорту: [total] = 0 — невідомо скільки (окремі файли). */
data class ImportProgress(val done: Int, val total: Int)

@Composable
fun LibraryScreen(
    importProgress: ImportProgress?,
    snackbar: SnackbarHostState,
    /** Бібліотека зараз на екрані (а не прихована під читалкою чи налаштуваннями). */
    active: Boolean,
    onImportFiles: (List<Uri>) -> Unit,
    onImportFolder: (Uri) -> Unit,
    onOpen: (BookEntry) -> Unit,
    onSettings: () -> Unit,
    onStats: () -> Unit,
    onQuotes: () -> Unit,
    onReadLists: (manga: Boolean) -> Unit,
    onOpenList: (String) -> Unit,
    onManga: () -> Unit,
    onOpenManga: (String) -> Unit,
    onMangaStats: () -> Unit,
    onOpenGroup: (manga: Boolean, by: GroupBy, key: String) -> Unit,
    onOpenMangaList: (String) -> Unit,
) {
    // Поки бібліотека схована (читаєте книгу), не стежимо за змінами — інакше кожне збереження
    // місця читання перескладало б її у фоні просто під час гортання
    val books by Graph.library.books.collectWhile(active)
    val lists by Graph.readlists.lists.collectWhile(active)
    val sessions by Graph.sessions.sessions.collectWhile(active)
    val mangaSessions by Graph.mangaSessions.sessions.collectWhile(active)
    val mangaMap by MangaGraph.library.entries.collectWhile(active)
    val installed by Extensions.installed.collectWhile(active)
    val mangas = remember(mangaMap) { mangaMap.values.filter { it.favorite } }
    var removeManga by remember { mutableStateOf<MangaEntry?>(null) }
    val mangaLists by Graph.mangaLists.lists.collectWhile(active)
    var creatingMangaList by remember { mutableStateOf(false) }
    var addToMangaList by remember { mutableStateOf<String?>(null) }
    val updProgress by MangaUpdates.progress.collectWhile(active)
    val updSummary by MangaUpdates.summary.collectWhile(active)
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // Підсумок оновлення розділів показуємо, коли бібліотека на екрані (могли піти читати, поки воно йшло)
    LaunchedEffect(updSummary, active) {
        val s = updSummary ?: return@LaunchedEffect
        if (!active) return@LaunchedEffect
        MangaUpdates.consumeSummary()
        scope.launch { snackbar.showSnackbar(updateSummaryText(s)) }
    }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            Graph.sessions.ensureLoaded()
            Graph.mangaSessions.ensureLoaded()
        }
    }
    val app by Graph.settings.app.collectAsState()
    // Дві окремі полиці: книги (читалка Simba) і манга/манхва (читалка зображень)
    val mangaShelf = app.shelf == 1
    val shelfLists = if (mangaShelf) mangaLists else lists
    var deletingLists by remember(mangaShelf) { mutableStateOf<Set<String>?>(null) }
    var smartBusy by remember { mutableStateOf(false) }
    fun rebuildCatalog() {
        if (smartBusy) return
        smartBusy = true
        scope.launch {
            val message = try {
                val n = withContext(Dispatchers.IO) {
                    if (mangaShelf) SmartCatalog.rebuild() else BookSmartCatalog.rebuild()
                }
                if (n > 0) L.p(R.plurals.sc_done, n)
                else L.s(if (mangaShelf) R.string.sc_none else R.string.sc_books_none)
            } catch (_: java.io.IOException) {
                L.s(R.string.sc_save_error)
            } finally {
                smartBusy = false
            }
            snackbar.showSnackbar(message)
        }
    }
    val shelfSessions = if (mangaShelf) mangaSessions else sessions
    val weekMs = remember(shelfSessions) { StatsCalc.thisWeekMs(shelfSessions) }
    val last7 = remember(shelfSessions) { StatsCalc.last7Days(shelfSessions) }
    val quotesCount = remember(books) { books.sumOf { it.quotes.size } }
    val lastQuote = remember(books) { books.flatMap { it.quotes }.maxByOrNull { it.created } }
    val mangaPrefs by MangaGraph.library.prefs.collectWhile(active)
    // Те саме число, що й список джерел у каталозі: без мов, які людина не обрала
    val sourcesCount = remember(installed, mangaPrefs) {
        visibleSources(installed, mangaPrefs.showNsfw, MangaGraph.library.languages()).size
    }
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf(LibFilter.ALL) }
    var groupBy by rememberSaveable { mutableStateOf(GroupBy.ALL) }
    var addOpen by rememberSaveable { mutableStateOf(false) }
    var actionsFor by remember { mutableStateOf<BookEntry?>(null) }
    var addToListFor by remember { mutableStateOf<BookEntry?>(null) }
    var confirmDelete by remember { mutableStateOf<BookEntry?>(null) }
    var editMetaFor by remember { mutableStateOf<BookEntry?>(null) }
    var creatingList by remember { mutableStateOf(false) }
    // Інша полиця — свої способи перегляду
    LaunchedEffect(mangaShelf) {
        if (if (mangaShelf) !groupBy.manga else !groupBy.books) groupBy = GroupBy.ALL
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) onImportFiles(uris)
    }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) onImportFolder(uri)
    }
    val pickFiles = { filePicker.launch(arrayOf("*/*")) }
    val pickFolder = { folderPicker.launch(null) }

    BackHandler(active && addOpen) { addOpen = false }
    BackHandler(active && searching && !addOpen) { searching = false; query = "" }

    val matchingBooks = remember(books, query) {
        val q = query.trim()
        if (q.isEmpty()) books else books.filter {
            it.title.contains(q, true) || it.author.contains(q, true) || it.series.contains(q, true)
        }
    }
    val shownBooks = remember(matchingBooks, filter, app.sort) {
        matchingBooks.asSequence()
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
    val matchingManga = remember(mangas, query) {
        val q = query.trim()
        if (q.isEmpty()) mangas else mangas.filter { it.title.contains(q, true) || it.author.orEmpty().contains(q, true) }
    }
    val shownManga = remember(matchingManga, filter, app.sort) {
        matchingManga.asSequence()
            .filter { filter.matches(it) }
            .let { seq ->
                when (app.sort) {
                    SortMode.RECENT -> seq.sortedByDescending { maxOf(it.lastRead, it.added) }
                    SortMode.ADDED -> seq.sortedByDescending { it.added }
                    SortMode.TITLE -> seq.sortedBy { it.title.lowercase() }
                    SortMode.AUTHOR -> seq.sortedBy { it.author.orEmpty().lowercase().ifBlank { "￿" } }
                }
            }.toList()
    }
    val groups = remember(shownBooks, shownManga, groupBy, mangaShelf) {
        when {
            groupBy == GroupBy.ALL -> emptyList()
            mangaShelf -> mangaGroups(shownManga, groupBy)
            else -> bookGroups(shownBooks, groupBy)
        }
    }
    val found = when {
        groupBy != GroupBy.ALL -> groups.size
        mangaShelf -> shownManga.size
        else -> shownBooks.size
    }
    val continueBook = remember(books) {
        books.filter { it.lastOpened > 0 && !it.isFinished }.maxByOrNull { it.lastOpened }
    }
    val continueManga = remember(mangaMap) {
        mangaMap.values.filter { it.favorite && it.started && it.chapters.isNotEmpty() && it.unread > 0 }
            .maxWithOrNull(compareBy({ it.lastRead }, { it.added }))
    }
    val gridState = rememberLazyGridState()
    val scrolled by remember { derivedStateOf { gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0 } }
    // Сітка "тримається" за перший видимий елемент за ключем, тому нова картка
    // "Продовжити читання" опинялася над екраном. Якщо ми нагорі — прокручуємо до неї.
    LaunchedEffect(continueBook?.id, continueManga?.id, mangaShelf) {
        if (gridState.firstVisibleItemIndex <= 3) gridState.scrollToItem(0)
    }
    // Огляд (продовження, статистика, цитати, збірки) — у будь-якому фільтрі, але не під час пошуку
    val dash = query.isBlank()
    // Огляд знову показали — плавно піднімаємося до нього, щоб його було видно
    LaunchedEffect(app.homeContinue, app.homeShortcuts, app.homeReadLists) {
        if (app.homeAnything && gridState.firstVisibleItemIndex <= 4) gridState.animateScrollToItem(0)
    }
    Box(Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                LibraryTopBar(
                    count = if (mangaShelf) mangas.size else books.size,
                    mangaShelf = mangaShelf,
                    found = found,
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
                    active = active,
                    onUpdate = if (mangaShelf && mangas.isNotEmpty()) ({ MangaUpdates.start(Graph.io) }) else null,
                    updating = updProgress != null,
                )
            },
        ) { padding ->
            Box(Modifier.fillMaxSize()) {
                if (books.isEmpty() && mangas.isEmpty()) {
                    EmptyLibrary(Modifier.padding(padding), onFiles = pickFiles, onFolder = pickFolder, onManga = onManga)
                } else {
                    val grouped = groupBy != GroupBy.ALL
                    LazyVerticalGrid(
                        state = gridState,
                        columns = when {
                            grouped -> GridCells.Adaptive(150.dp)
                            app.grid -> GridCells.Adaptive(108.dp)
                            else -> GridCells.Fixed(1)
                        },
                        contentPadding = PaddingValues(
                            start = 16.dp, end = 16.dp,
                            top = padding.calculateTopPadding() + 4.dp,
                            bottom = padding.calculateBottomPadding() + 96.dp,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(if (app.grid || grouped) 18.dp else 8.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "shelf") {
                            ShelfSwitch(
                                manga = mangaShelf, books = books.size, mangas = mangas.size,
                                onChange = { m ->
                                    filter = LibFilter.ALL
                                    Graph.settings.updateApp { it.copy(shelf = if (m) 1 else 0) }
                                },
                            )
                        }
                        if (dash && app.homeContinue) {
                            if (!mangaShelf && continueBook != null) {
                                item(span = { GridItemSpan(maxLineSpan) }, key = "continue") {
                                    Box(Modifier.animateItem()) { ContinueCard(continueBook) { onOpen(continueBook) } }
                                }
                            }
                            if (mangaShelf && continueManga != null) {
                                item(span = { GridItemSpan(maxLineSpan) }, key = "continue_m") {
                                    Box(Modifier.animateItem()) {
                                        MangaContinueCard(continueManga, onClick = { onOpenManga(continueManga.id) })
                                    }
                                }
                            }
                        }
                        if (dash && app.homeShortcuts) {
                            item(span = { GridItemSpan(maxLineSpan) }, key = if (mangaShelf) "shortcuts_m" else "shortcuts") {
                                Row(Modifier.animateItem(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    ShortcutCard(
                                        icon = Icons.Filled.Insights,
                                        title = stringResource(R.string.shortcut_stats),
                                        value = if (weekMs > 0) Fmt.duration(weekMs) else Fmt.axis(0f),
                                        caption = stringResource(R.string.per_week),
                                        onClick = if (mangaShelf) onMangaStats else onStats,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        SparkBars(
                                            last7,
                                            accent = MaterialTheme.colorScheme.primary,
                                            muted = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                                            modifier = Modifier.fillMaxWidth().height(26.dp),
                                        )
                                    }
                                    if (mangaShelf) {
                                        ShortcutCard(
                                            icon = Icons.Filled.TravelExplore,
                                            title = stringResource(R.string.m_catalog),
                                            value = sourcesCount.toString(),
                                            caption = pluralStringResource(R.plurals.m_sources_word, sourcesCount),
                                            onClick = onManga,
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Text(
                                                stringResource(R.string.m_browse),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 2, overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.height(26.dp),
                                            )
                                        }
                                    } else {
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
                        }
                        if (dash && app.homeReadLists) {
                            item(span = { GridItemSpan(maxLineSpan) }, key = if (mangaShelf) "manga_lists" else "readlists") {
                                val byId = if (mangaShelf) emptyMap() else remember(books) { books.associateBy { it.id } }
                                Box(Modifier.animateItem()) {
                                    CollectionShelf(
                                        lists = shelfLists,
                                        manga = mangaShelf,
                                        groupFor = { list ->
                                            if (mangaShelf) LibGroup(list.id, list.name, mangas = list.bookIds.mapNotNull { mangaMap[it] })
                                            else LibGroup(list.id, list.name, books = list.bookIds.mapNotNull { byId[it] })
                                        },
                                        onAll = { onReadLists(mangaShelf) },
                                        smartBusy = smartBusy,
                                        onSmart = ::rebuildCatalog,
                                        onCreate = { if (mangaShelf) creatingMangaList = true else creatingList = true },
                                        onOpen = { if (mangaShelf) onOpenMangaList(it.id) else onOpenList(it.id) },
                                        onManage = { l -> deletingLists = setOfNotNull(l?.id) },
                                    )
                                }
                            }
                        }
                        item(span = { GridItemSpan(maxLineSpan) }, key = "filters") {
                            val counts = remember(mangaShelf, matchingBooks, matchingManga) {
                                LibFilter.entries.associateWith { f ->
                                    if (mangaShelf) matchingManga.count { f.matches(it) }
                                    else matchingBooks.count { f.matches(it) }
                                }
                            }
                            ShelfControls(
                                manga = mangaShelf, group = groupBy, filter = filter, counts = counts,
                                onGroup = { groupBy = it }, onFilter = { filter = it },
                                modifier = Modifier.animateItem(),
                            )
                        }
                        val empty = if (grouped) groups.isEmpty() else if (mangaShelf) shownManga.isEmpty() else shownBooks.isEmpty()
                        if (empty) {
                            item(span = { GridItemSpan(maxLineSpan) }, key = "nothing") {
                                ShelfEmpty(
                                    text = stringResource(
                                        when {
                                            query.isNotBlank() || filter != LibFilter.ALL -> R.string.nothing_found
                                            grouped && !mangaShelf -> R.string.lib_group_nodata_books
                                            grouped -> R.string.lib_group_nodata
                                            mangaShelf -> R.string.m_library_empty_manga
                                            else -> R.string.welcome_text
                                        },
                                    ),
                                    action = if (mangaShelf) stringResource(R.string.m_browse) else stringResource(R.string.add_files),
                                    onAction = if (mangaShelf) onManga else pickFiles,
                                    showAction = query.isBlank() && filter == LibFilter.ALL && !grouped,
                                )
                            }
                        }
                        if (grouped) {
                            items(groups, key = { "g_" + it.key }) { g ->
                                GroupCard(g, Modifier.animateItem()) { onOpenGroup(mangaShelf, groupBy, g.key) }
                            }
                        } else if (mangaShelf) {
                            items(shownManga, key = { "m_" + it.id }) { x ->
                                val mod = Modifier.animateItem()
                                if (app.grid) {
                                    MangaCard(
                                        title = x.title, thumbnail = x.thumbnail, sourceId = x.sourceId, modifier = mod,
                                        badge = x.unread.takeIf { it > 0 }?.toString(),
                                        progress = x.progress,
                                        onLongClick = { removeManga = x },
                                    ) { onOpenManga(x.id) }
                                } else {
                                    MangaListItem(x, mod, onClick = { onOpenManga(x.id) }, onMore = { removeManga = x })
                                }
                            }
                        } else {
                            items(shownBooks, key = { it.id }) { b ->
                                val mod = Modifier.animateItem()
                                if (app.grid) {
                                    BookGridItem(b, mod, onClick = { onOpen(b) }, onLongClick = { actionsFor = b })
                                } else {
                                    BookListItem(b, mod, onClick = { onOpen(b) }, onMore = { actionsFor = b })
                                }
                            }
                        }
                    }
                }
                val upd = updProgress?.takeIf { mangaShelf }
                if (importProgress != null || upd != null) {
                    Column(Modifier.padding(top = padding.calculateTopPadding())) {
                        if (importProgress != null) {
                            ProgressBanner(
                                if (importProgress.total > 0) stringResource(R.string.importing_n, importProgress.done, importProgress.total)
                                else stringResource(R.string.importing),
                                progress = if (importProgress.total > 0) importProgress.done.toFloat() / importProgress.total else null,
                            )
                        }
                        if (upd != null) {
                            ProgressBanner(
                                if (upd.total > 0) stringResource(R.string.m_updating_n, upd.done, upd.total)
                                else stringResource(R.string.m_updating),
                                progress = if (upd.total > 0) upd.done.toFloat() / upd.total else null,
                                onCancel = { MangaUpdates.cancel() },
                            )
                        }
                    }
                }
            }
        }

        // Затемнення під розгорнутим меню "Додати книги". Колись тут було ще й розмиття фону,
        // але на слабших GPU воно щокадру не встигало — лишили легке затемнення.
        val addMenu = updateTransition(addOpen, label = "addBooks")
        addMenu.AnimatedVisibility(visible = { it }, enter = fadeIn(tween(220)), exit = fadeOut(tween(180))) {
            Box(
                Modifier.fillMaxSize()
                    .background(Color.Black.copy(alpha = if (LocalDarkTheme.current) 0.62f else 0.42f))
                    .pointerInput(Unit) { detectTapGestures { addOpen = false } },
            )
        }
        val snackShown = snackbar.currentSnackbarData != null
        // Значення анімації читається лише на етапі розміщення — екран не перескладається щокадру
        val fabLift = animateDpAsState(if (snackShown) 72.dp else 0.dp, label = "fabLift")
        val fabModifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding()
            .padding(end = 16.dp, bottom = 16.dp)
            .offset { IntOffset(0, -fabLift.value.roundToPx()) }
        if (mangaShelf) {
            ExtendedFloatingActionButton(
                onClick = onManga,
                icon = { Icon(Icons.Filled.TravelExplore, null) },
                text = { Text(stringResource(R.string.m_catalog)) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = fabModifier,
            )
        } else if (books.isNotEmpty() || mangas.isNotEmpty()) {
            AddBooksSpeedDial(
                transition = addMenu,
                onToggle = { addOpen = !addOpen },
                onFiles = { addOpen = false; pickFiles() },
                onFolder = { addOpen = false; pickFolder() },
                onManga = { addOpen = false; onManga() },
                modifier = fabModifier,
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
            onEditMeta = { actionsFor = null; editMetaFor = b },
        )
    }
    editMetaFor?.let { b ->
        BookMetaDialog(b, books, onDismiss = { editMetaFor = null }) { genres, series ->
            Graph.library.setMeta(b.id, genres, series)
            editMetaFor = null
        }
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
    removeManga?.let { m ->
        AlertDialog(
            onDismissRequest = { removeManga = null },
            title = { Text(m.title) },
            text = { Text(stringResource(R.string.m_remove_library_q)) },
            confirmButton = {
                Button(onClick = {
                    MangaGraph.library.setFavorite(m.id, false)
                    removeManga = null
                }) { Text(stringResource(R.string.m_remove_library)) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { removeManga = null; addToMangaList = m.id }) { Text(stringResource(R.string.m_add_to_list)) }
                    TextButton(onClick = { removeManga = null; onOpenManga(m.id) }) { Text(stringResource(R.string.m_open)) }
                }
            },
        )
    }
    addToMangaList?.let { id -> AddToMangaListSheet(id) { addToMangaList = null } }
    deletingLists?.let { initial ->
        val repository = if (mangaShelf) Graph.mangaLists else Graph.readlists
        DeleteListsSheet(mangaShelf, shelfLists, initial, onDismiss = { deletingLists = null }) { ids ->
            deletingLists = null
            val removed = repository.deleteMany(ids)
            if (removed.isNotEmpty()) {
                scope.launch {
                    snackbar.currentSnackbarData?.dismiss()
                    val r = snackbar.showSnackbar(
                        L.p(R.plurals.m_lists_deleted, removed.size),
                        actionLabel = L.s(R.string.m_undo),
                        duration = SnackbarDuration.Long,
                    )
                    if (r == SnackbarResult.ActionPerformed) repository.restore(removed)
                }
            }
        }
    }
    if (creatingMangaList) {
        ReadListNameDialog(
            title = stringResource(R.string.readlist_new),
            initial = "",
            onDismiss = { creatingMangaList = false },
        ) { name ->
            creatingMangaList = false
            onOpenMangaList(Graph.mangaLists.create(name).id)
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

/** Як collectAsState, але оновлюється лише поки [active]; після повернення одразу бере свіже значення. */
@Composable
private fun <T> StateFlow<T>.collectWhile(active: Boolean): State<T> {
    val state = remember(this) { mutableStateOf(value) }
    LaunchedEffect(this, active) {
        if (active) collect { state.value = it }
    }
    return state
}

/** Смужка ходу (імпорт, оновлення розділів) під верхньою панеллю; [progress] = null — невідомо скільки ще. */
@Composable
private fun ProgressBanner(text: String, progress: Float?, onCancel: (() -> Unit)? = null) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(
                Modifier.weight(1f).padding(start = 16.dp, end = if (onCancel == null) 16.dp else 0.dp, top = 8.dp, bottom = 8.dp),
            ) {
                Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (progress != null) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(4.dp),
                    )
                } else {
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp).height(4.dp))
                }
            }
            if (onCancel != null) {
                IconButton(onClick = onCancel) {
                    Icon(Icons.Filled.Close, stringResource(R.string.cancel), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** "5 нових розділів у 2 тайтлах · не вдалося перевірити: 1" або "Нових розділів немає". */
private fun updateSummaryText(s: MangaUpdates.Summary): String {
    if (s.total > 0 && s.failed >= s.total) return L.s(R.string.m_upd_all_failed)
    val main = if (s.newChapters > 0) {
        L.p(R.plurals.m_upd_new, s.newChapters) + " " + L.p(R.plurals.m_upd_in_titles, s.titles)
    } else {
        L.s(R.string.m_upd_none)
    }
    return if (s.failed > 0) main + " · " + L.s(R.string.m_upd_failed, s.failed) else main
}
