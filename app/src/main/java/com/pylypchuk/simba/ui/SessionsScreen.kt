@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.pylypchuk.simba.ui

import androidx.annotation.StringRes
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FilterAltOff
import androidx.compose.material.icons.filled.PauseCircleOutline
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pylypchuk.simba.Graph
import com.pylypchuk.simba.R
import com.pylypchuk.simba.data.Fmt
import com.pylypchuk.simba.data.ReadingSession
import com.pylypchuk.simba.data.StatsCalc
import com.pylypchuk.simba.data.StatsPeriod
import com.pylypchuk.simba.manga.MangaGraph
import com.pylypchuk.simba.manga.RemoteImage
import com.pylypchuk.simba.ui.components.BookCover
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt

// ---- Фільтри й сортування: чисті функції, щоб їх можна було перевірити тестами ----

enum class SessionSpan(@StringRes val label: Int) {
    ALL(R.string.ses_period_all), WEEK(R.string.period_week), MONTH(R.string.period_month), YEAR(R.string.period_year);

    companion object {
        fun of(p: StatsPeriod) = when (p) {
            StatsPeriod.WEEK -> WEEK
            StatsPeriod.MONTH -> MONTH
            StatsPeriod.YEAR -> YEAR
        }
    }
}

enum class SessionLength(@StringRes val label: Int, val minMs: Long, val maxMs: Long) {
    ANY(R.string.ses_len_any, 0, Long.MAX_VALUE),
    SHORT(R.string.ses_len_short, 0, 15 * 60_000L),
    MEDIUM(R.string.ses_len_medium, 15 * 60_000L, 60 * 60_000L),
    LONG(R.string.ses_len_long, 60 * 60_000L, Long.MAX_VALUE),
}

enum class SessionSort(@StringRes val label: Int) {
    NEWEST(R.string.ses_sort_newest), OLDEST(R.string.ses_sort_oldest),
    LONGEST(R.string.ses_sort_longest), PAGES(R.string.ses_sort_pages),
}

internal data class SessionQuery(
    val text: String = "",
    val span: SessionSpan = SessionSpan.ALL,
    val titleId: String? = null,
    val length: SessionLength = SessionLength.ANY,
    val sort: SessionSort = SessionSort.NEWEST,
) {
    /** Чи звужено список чимось, крім сортування (для кнопки «Скинути фільтри»). */
    val filtered get() = text.isNotBlank() || span != SessionSpan.ALL || titleId != null || length != SessionLength.ANY
}

internal fun filterSessions(
    all: List<ReadingSession>,
    q: SessionQuery,
    today: LocalDate = LocalDate.now(),
    zone: ZoneId = ZoneId.systemDefault(),
): List<ReadingSession> {
    val from = when (q.span) {
        SessionSpan.ALL -> null
        SessionSpan.WEEK -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        SessionSpan.MONTH -> today.withDayOfMonth(1)
        SessionSpan.YEAR -> today.withDayOfYear(1)
    }?.atStartOfDay(zone)?.toInstant()?.toEpochMilli()
    val text = q.text.trim()
    val list = all.filter { s ->
        (from == null || s.start >= from) &&
            (q.titleId == null || s.bookId == q.titleId) &&
            s.activeMs >= q.length.minMs && s.activeMs < q.length.maxMs &&
            (text.isEmpty() || s.bookTitle.contains(text, ignoreCase = true))
    }
    return when (q.sort) {
        SessionSort.NEWEST -> list.sortedByDescending { it.start }
        SessionSort.OLDEST -> list.sortedBy { it.start }
        SessionSort.LONGEST -> list.sortedWith(compareByDescending<ReadingSession> { it.activeMs }.thenByDescending { it.start })
        SessionSort.PAGES -> list.sortedWith(compareByDescending<ReadingSession> { it.pages }.thenByDescending { it.start })
    }
}

/** Темп у сторінках за годину; null, якщо сесія надто коротка, щоб число щось означало. */
internal fun pagesPerHour(s: ReadingSession): Int? =
    if (s.pages <= 0 || s.activeMs < 60_000) null else (s.pages * 3_600_000.0 / s.activeMs).roundToInt()

/** Скільки сесія стояла на паузі (телефон відкладено); менше хвилини не показуємо. */
internal fun pausedMs(s: ReadingSession): Long = (s.end - s.start - s.activeMs).takeIf { it >= 60_000 } ?: 0L

// ---- Екран усіх сесій ----

/**
 * Усі сесії читання однієї полиці: пошук, період, тайтл, тривалість, сортування.
 * Дотик до сесії відкриває панель з подробицями, звідти можна відкрити книгу чи тайтл або видалити сесію.
 */
@Composable
fun SessionsScreen(
    manga: Boolean,
    startSpan: SessionSpan,
    onBack: () -> Unit,
    onOpen: (ReadingSession) -> Unit,
) {
    val repo = if (manga) Graph.mangaSessions else Graph.sessions
    val all by repo.sessions.collectAsState()
    LaunchedEffect(repo) { withContext(Dispatchers.IO) { repo.ensureLoaded() } }

    var text by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var span by rememberSaveable { mutableStateOf(startSpan) }
    var titleId by rememberSaveable { mutableStateOf<String?>(null) }
    var length by rememberSaveable { mutableStateOf(SessionLength.ANY) }
    var sort by rememberSaveable { mutableStateOf(SessionSort.NEWEST) }
    val query = SessionQuery(text, span, titleId, length, sort)
    val today = remember { LocalDate.now() }
    val shown = remember(all, query) { filterSessions(all, query, today) }
    // Назви тайтлів для фільтра беремо з усього журналу полиці, а не лише з відфільтрованого
    val titles = remember(all) {
        all.groupBy { it.bookId }.map { (id, list) -> TitleOption(id, list.maxBy { it.start }.bookTitle, list.size) }
            .sortedByDescending { it.count }
    }

    var details by remember { mutableStateOf<ReadingSession?>(null) }
    // Розгорнуті групи «той самий тайтл за день»
    val expanded = remember { mutableStateListOf<String>() }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val deletedText = stringResource(R.string.ses_deleted)
    val undoText = stringResource(R.string.ses_undo)
    fun delete(s: ReadingSession) {
        repo.delete(s.id)
        scope.launch {
            if (snackbar.showSnackbar(deletedText, undoText, withDismissAction = true) == SnackbarResult.ActionPerformed) repo.add(s)
        }
    }

    Scaffold(
        topBar = {
            SessionsTopBar(
                searching = searching, text = text, onText = { text = it },
                onSearch = { searching = true },
                onCloseSearch = { searching = false; text = "" },
                sort = sort, onSort = { sort = it },
                onBack = onBack,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
        ) {
            item(key = "filters") {
                FilterRow(
                    span = span, onSpan = { span = it },
                    titles = titles, titleId = titleId, onTitle = { titleId = it },
                    length = length, onLength = { length = it },
                    manga = manga,
                )
            }
            item(key = "summary") { SummaryStrip(shown, Modifier.padding(top = 4.dp, bottom = 12.dp)) }
            if (shown.isEmpty()) {
                item(key = "none") {
                    NoMatches(
                        filtered = query.filtered,
                        onClear = { text = ""; searching = false; span = SessionSpan.ALL; titleId = null; length = SessionLength.ANY },
                    )
                }
                return@LazyColumn
            }
            // За датою — групи по днях із закріпленим заголовком; за тривалістю чи сторінками — один суцільний список
            val byDate = sort == SessionSort.NEWEST || sort == SessionSort.OLDEST
            if (byDate) {
                val days = shown.groupBy { StatsCalc.date(it.start) }
                days.forEach { (day, list) ->
                    stickyHeader(key = "h$day") { DayHeader(Fmt.dayTitle(day, today), list.sumOf { it.activeMs }, list.size) }
                    val rows = dayRows(day.toString(), list, expanded.toSet())
                    itemsIndexed(rows, key = { _, r -> r.key }) { i, r ->
                        val shape = groupShape(i, rows.size)
                        val mod = Modifier.animateItem()
                        when (r) {
                            is DayRow.Single -> SessionListItem(r.s, manga, shape, showDate = false, onClick = { details = r.s }, modifier = mod)
                            is DayRow.Child -> SessionListItem(r.s, manga, shape, showDate = false, onClick = { details = r.s }, modifier = mod, nested = true)
                            is DayRow.Run -> TitleRunItem(
                                r.list, manga, shape, expanded = r.id in expanded,
                                onToggle = { if (!expanded.remove(r.id)) expanded.add(r.id) },
                                modifier = mod,
                            )
                        }
                    }
                    item(key = "gap$day") { Spacer(Modifier.height(12.dp)) }
                }
            } else {
                itemsIndexed(shown, key = { _, s -> s.id }) { i, s ->
                    SessionListItem(s, manga, groupShape(i, shown.size), showDate = true, onClick = { details = s }, modifier = Modifier.animateItem())
                }
            }
        }
    }

    details?.let { s ->
        SessionSheet(
            s = s, manga = manga,
            onDismiss = { details = null },
            onOpen = { details = null; onOpen(s) },
            onDelete = { details = null; delete(s) },
        )
    }
}

@Composable
private fun SessionsTopBar(
    searching: Boolean,
    text: String,
    onText: (String) -> Unit,
    onSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    sort: SessionSort,
    onSort: (SessionSort) -> Unit,
    onBack: () -> Unit,
) {
    var sortOpen by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    TopAppBar(
        title = {
            if (searching) {
                TextField(
                    value = text, onValueChange = onText, singleLine = true,
                    placeholder = { Text(stringResource(R.string.ses_search)) },
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
                LaunchedEffect(Unit) { focus.requestFocus() }
            } else {
                Text(stringResource(R.string.ses_title))
            }
        },
        navigationIcon = {
            IconButton(onClick = if (searching) onCloseSearch else onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
            }
        },
        actions = {
            if (searching) {
                if (text.isNotEmpty()) IconButton(onClick = { onText("") }) { Icon(Icons.Filled.Close, stringResource(R.string.clear)) }
            } else {
                IconButton(onClick = onSearch) { Icon(Icons.Filled.Search, stringResource(R.string.search)) }
            }
            Box {
                IconButton(onClick = { sortOpen = true }) { Icon(Icons.AutoMirrored.Filled.Sort, stringResource(R.string.sorting)) }
                DropdownMenu(expanded = sortOpen, onDismissRequest = { sortOpen = false }) {
                    SessionSort.entries.forEach { s ->
                        DropdownMenuItem(
                            text = { Text(stringResource(s.label)) },
                            onClick = { onSort(s); sortOpen = false },
                            leadingIcon = { if (s == sort) Icon(Icons.Filled.Check, null) else Spacer(Modifier.size(24.dp)) },
                        )
                    }
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
    )
}

private data class TitleOption(val id: String, val title: String, val count: Int)

@Composable
private fun FilterRow(
    span: SessionSpan,
    onSpan: (SessionSpan) -> Unit,
    titles: List<TitleOption>,
    titleId: String?,
    onTitle: (String?) -> Unit,
    length: SessionLength,
    onLength: (SessionLength) -> Unit,
    manga: Boolean,
) {
    var titlesOpen by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MenuChip(
            label = stringResource(span.label),
            selected = span != SessionSpan.ALL,
            options = SessionSpan.entries, current = span, optionLabel = { stringResource(it.label) }, onPick = onSpan,
        )
        val title = titles.firstOrNull { it.id == titleId }?.title
        FilterChip(
            selected = titleId != null,
            onClick = { titlesOpen = true },
            label = {
                Text(
                    title ?: stringResource(if (manga) R.string.ses_all_titles else R.string.ses_all_books),
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 160.dp),
                )
            },
            trailingIcon = { Icon(Icons.Filled.ArrowDropDown, null, Modifier.size(FilterChipDefaults.IconSize)) },
        )
        MenuChip(
            label = stringResource(length.label),
            selected = length != SessionLength.ANY,
            options = SessionLength.entries, current = length, optionLabel = { stringResource(it.label) }, onPick = onLength,
        )
    }
    if (titlesOpen) TitlePicker(titles, titleId, manga, onPick = { onTitle(it); titlesOpen = false }, onDismiss = { titlesOpen = false })
}

@Composable
private fun <T> MenuChip(
    label: String,
    selected: Boolean,
    options: List<T>,
    current: T,
    optionLabel: @Composable (T) -> String,
    onPick: (T) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = selected,
            onClick = { open = true },
            label = { Text(label) },
            trailingIcon = { Icon(Icons.Filled.ArrowDropDown, null, Modifier.size(FilterChipDefaults.IconSize)) },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { o ->
                DropdownMenuItem(
                    text = { Text(optionLabel(o)) },
                    onClick = { onPick(o); open = false },
                    leadingIcon = { if (o == current) Icon(Icons.Filled.Check, null) else Spacer(Modifier.size(24.dp)) },
                )
            }
        }
    }
}

@Composable
private fun TitlePicker(titles: List<TitleOption>, selected: String?, manga: Boolean, onPick: (String?) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)) {
        Text(
            stringResource(if (manga) R.string.ses_pick_title else R.string.ses_pick_book),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )
        LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item(key = "all") {
                PickerRow(stringResource(if (manga) R.string.ses_all_titles else R.string.ses_all_books), null, selected == null) { onPick(null) }
            }
            items(titles, key = { it.id }) { t ->
                PickerRow(t.title.ifBlank { stringResource(R.string.untitled) }, Fmt.sessionsWord(t.count), t.id == selected) { onPick(t.id) }
            }
        }
    }
}

@Composable
private fun PickerRow(title: String, sub: String?, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.RadioButton, onClick = onClick).padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (selected) Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.primary)
    }
}

/** Три числа про те, що зараз у списку: скільки сесій, скільки часу, скільки в середньому. */
@Composable
private fun SummaryStrip(list: List<ReadingSession>, modifier: Modifier = Modifier) {
    val total = list.sumOf { it.activeMs }
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(vertical = 14.dp).animateContentSize()) {
            SummaryCell(stringResource(R.string.stats_sessions), list.size.toString(), Modifier.weight(1f))
            SummaryCell(stringResource(R.string.ses_total), if (total > 0) Fmt.duration(total) else "—", Modifier.weight(1f))
            SummaryCell(stringResource(R.string.ses_average), if (list.isNotEmpty()) Fmt.duration(total / list.size) else "—", Modifier.weight(1f))
        }
    }
}

@Composable
private fun SummaryCell(label: String, value: String, modifier: Modifier) {
    Column(modifier.padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
private fun DayHeader(title: String, totalMs: Long, count: Int) {
    // Непрозоре тло: закріплений заголовок не має просвічувати крізь список під ним
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
        Text(
            Fmt.sessionsWord(count) + " · " + Fmt.duration(totalMs),
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun NoMatches(filtered: Boolean, onClear: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 48.dp, horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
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
            stringResource(R.string.ses_none_text), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        if (filtered) {
            Spacer(Modifier.height(16.dp))
            FilledTonalButton(onClick = onClear) { Text(stringResource(R.string.ses_clear_filters)) }
        }
    }
}

// ---- Рядок сесії (спільний для екрана сесій і картки в статистиці) ----

/** Форма елемента в згрупованому списку: великі заокруглення лише на краях групи. */
internal fun groupShape(index: Int, size: Int): Shape {
    val big = 20.dp
    val small = 6.dp
    return RoundedCornerShape(
        topStart = if (index == 0) big else small, topEnd = if (index == 0) big else small,
        bottomStart = if (index == size - 1) big else small, bottomEnd = if (index == size - 1) big else small,
    )
}

private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")
private fun clock(ms: Long): String = timeFmt.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

@Composable
internal fun SessionListItem(
    s: ReadingSession,
    manga: Boolean,
    shape: Shape,
    showDate: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    nested: Boolean = false,
) {
    val today = remember { LocalDate.now() }
    val title = s.bookTitle.ifBlank { stringResource(R.string.untitled) }
    val time = clock(s.start) + "–" + clock(s.end)
    val when_ = if (showDate) Fmt.compactDay(StatsCalc.date(s.start), today) + ", " + time else time
    val pages = if (s.pages > 0) " · " + stringResource(R.string.pages_short, s.pages) else ""
    val duration = Fmt.duration(s.activeMs)
    Surface(
        onClick = onClick,
        shape = shape,
        color = if (nested) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth().padding(bottom = 2.dp)
            .semantics(mergeDescendants = true) { contentDescription = "$title, $when_, $duration" },
    ) {
        Row(
            Modifier.padding(start = if (nested) 24.dp else 12.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Усередині розгорнутої групи тайтл уже видно в заголовку — лишаємо час і прогрес
            if (!nested) SessionCover(s, manga, Modifier.size(width = 40.dp, height = 56.dp))
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                if (!nested) Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    when_ + pages,
                    style = if (nested) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
                    color = if (nested) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (hasProgress(s)) ProgressGain(s, Modifier.padding(top = 6.dp).fillMaxWidth())
            }
            Text(duration, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Сесії, імпортовані з резервних копій, часто без прогресу — тоді смужку не малюємо. */
private fun hasProgress(s: ReadingSession) = s.fromProgress > 0f || s.toProgress > 0f

/** Кілька сесій одного тайтлу за день, згорнуті в один рядок. */
@Composable
private fun TitleRunItem(
    run: List<ReadingSession>,
    manga: Boolean,
    shape: Shape,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Список може йти і від нових до старих, і навпаки — межі групи беремо за часом
    val earliest = run.minBy { it.start }
    val latest = run.maxBy { it.end }
    val title = latest.bookTitle.ifBlank { stringResource(R.string.untitled) }
    val pages = run.sumOf { it.pages }
    val total = run.sumOf { it.activeMs }
    val sub = Fmt.sessionsWord(run.size) + " · " + clock(earliest.start) + "–" + clock(latest.end) +
        (if (pages > 0) " · " + stringResource(R.string.pages_short, pages) else "")
    val rotation by androidx.compose.animation.core.animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
    Surface(
        onClick = onToggle,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth().padding(bottom = 2.dp)
            .semantics(mergeDescendants = true) { contentDescription = "$title, $sub, ${Fmt.duration(total)}" },
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box {
                // Стос обкладинок підказує, що всередині кілька сесій
                Box(
                    Modifier.padding(start = 5.dp, top = 0.dp).size(width = 40.dp, height = 56.dp)
                        .clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest),
                )
                SessionCover(earliest, manga, Modifier.padding(top = 4.dp).size(width = 40.dp, height = 56.dp))
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                val span = ReadingSession("", "", "", "", 0, 0, 0, 0, earliest.fromProgress, latest.toProgress)
                if (hasProgress(span)) ProgressGain(span, Modifier.padding(top = 6.dp).fillMaxWidth())
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(Fmt.duration(total), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Icon(
                    Icons.Filled.ExpandMore, null, tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = rotation },
                )
            }
        }
    }
}

/** Рядок дня у списку: одна сесія, згорнута група сесій одного тайтлу або сесія всередині розгорнутої групи. */
internal sealed interface DayRow {
    val key: String
    data class Single(val s: ReadingSession) : DayRow { override val key get() = s.id }
    data class Run(val id: String, val list: List<ReadingSession>) : DayRow { override val key get() = "run$id" }
    data class Child(val s: ReadingSession) : DayRow { override val key get() = s.id }
}

/**
 * Сесії одного дня, згруповані за тайтлом (у порядку першої появи). Група з однієї сесії — звичайний рядок,
 * з кількох — згорнутий рядок, під яким, якщо його розгорнуто, ідуть усі сесії.
 */
internal fun dayRows(day: String, list: List<ReadingSession>, expanded: Set<String>): List<DayRow> =
    list.groupBy { it.bookId }.flatMap { (book, run) ->
        if (run.size == 1) listOf(DayRow.Single(run[0]))
        else {
            val id = "$day|$book"
            listOf(DayRow.Run(id, run)) + if (id in expanded) run.map { DayRow.Child(it) } else emptyList()
        }
    }

/** Тонка смужка прогресу: прочитане раніше — приглушене, прочитане за сесію — кольором теми. */
@Composable
private fun ProgressGain(s: ReadingSession, modifier: Modifier, height: Int = 4) {
    val from = s.fromProgress.coerceIn(0f, 1f)
    val to = s.toProgress.coerceIn(from, 1f)
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val before = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    val gained = MaterialTheme.colorScheme.primary
    Row(modifier.height(height.dp).clip(RoundedCornerShape(50)).background(track)) {
        if (from > 0f) Box(Modifier.weight(from).fillMaxSize().background(before))
        if (to > from) Box(Modifier.weight(to - from).fillMaxSize().background(gained))
        if (to < 1f) Spacer(Modifier.weight(1f - to))
    }
}

@Composable
private fun SessionCover(s: ReadingSession, manga: Boolean, modifier: Modifier) {
    val shape = RoundedCornerShape(8.dp)
    if (manga) {
        val m = remember(s.bookId) { MangaGraph.library.get(s.bookId) }
        if (m?.thumbnail != null) {
            RemoteImage(m.thumbnail, m.sourceId, modifier.clip(shape), targetW = 120)
            return
        }
    } else {
        val b = remember(s.bookId) { Graph.library.get(s.bookId) }
        if (b != null) {
            BookCover(b, modifier.clip(shape), compact = true)
            return
        }
    }
    // Книгу чи тайтл уже видалено з бібліотеки — лишається значок полиці
    Box(modifier.clip(shape).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
        Icon(
            if (manga) Icons.Filled.AutoStories else Icons.AutoMirrored.Filled.MenuBook, null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(20.dp),
        )
    }
}

// ---- Подробиці сесії ----

@Composable
internal fun SessionSheet(
    s: ReadingSession,
    manga: Boolean,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    var confirm by remember { mutableStateOf(false) }
    val exists = remember(s.bookId) {
        if (manga) MangaGraph.library.get(s.bookId) != null else Graph.library.get(s.bookId) != null
    }
    val today = remember { LocalDate.now() }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).navigationBarsPadding().padding(bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SessionCover(s, manga, Modifier.size(width = 56.dp, height = 80.dp))
                Column(Modifier.weight(1f).padding(start = 16.dp)) {
                    Text(
                        s.bookTitle.ifBlank { stringResource(R.string.untitled) },
                        style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        Fmt.dayTitle(StatsCalc.date(s.start), today) + (if (!manga && s.format.isNotBlank()) " · ${s.format}" else ""),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            Text(Fmt.duration(s.activeMs), fontSize = 40.sp, lineHeight = 44.sp, fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.ses_active_reading), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

            if (hasProgress(s)) {
                Spacer(Modifier.height(16.dp))
                val from = (s.fromProgress * 100).roundToInt()
                val to = (s.toProgress * 100).roundToInt()
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(stringResource(R.string.ses_progress), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                    Text(
                        stringResource(R.string.ses_progress_value, from, to),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                    )
                }
                ProgressGain(s, Modifier.padding(top = 8.dp).fillMaxWidth(), height = 8)
            }

            Spacer(Modifier.height(16.dp))
            val tiles = buildList {
                add(Triple(Icons.Filled.PlayCircleOutline, stringResource(R.string.ses_started), clock(s.start)))
                add(Triple(Icons.Filled.StopCircle, stringResource(R.string.ses_finished), clock(s.end)))
                add(Triple(Icons.AutoMirrored.Filled.MenuBook, stringResource(R.string.stats_pages), if (s.pages > 0) s.pages.toString() else "—"))
                add(Triple(Icons.Filled.Speed, stringResource(R.string.ses_pace), pagesPerHour(s)?.let { stringResource(R.string.ses_pace_value, it) } ?: "—"))
                val paused = pausedMs(s)
                if (paused > 0) add(Triple(Icons.Filled.PauseCircleOutline, stringResource(R.string.ses_paused), Fmt.duration(paused)))
            }
            tiles.chunked(2).forEach { row ->
                Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (icon, label, value) -> DetailTile(icon, label, value, Modifier.weight(1f)) }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }

            Spacer(Modifier.height(12.dp))
            if (exists) {
                Button(onClick = onOpen, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(if (manga) R.string.ses_open_title else R.string.ses_open_book))
                }
                Spacer(Modifier.height(8.dp))
            }
            OutlinedButton(
                onClick = { confirm = true },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Icon(Icons.Filled.DeleteOutline, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.ses_delete))
            }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            icon = { Icon(Icons.Filled.DeleteOutline, null) },
            title = { Text(stringResource(R.string.ses_delete_title)) },
            text = { Text(stringResource(R.string.ses_delete_text)) },
            confirmButton = {
                TextButton(onClick = { confirm = false; onDelete() }) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun DetailTile(icon: ImageVector, label: String, value: String, modifier: Modifier) {
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = modifier) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Column(Modifier.padding(start = 10.dp)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}
