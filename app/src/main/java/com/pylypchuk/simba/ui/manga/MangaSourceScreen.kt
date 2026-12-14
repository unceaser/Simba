@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.pylypchuk.simba.ui.manga

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.IndeterminateCheckBox
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.takeOrElse
import com.pylypchuk.simba.R
import com.pylypchuk.simba.ui.components.twoLineBarHeight
import com.pylypchuk.simba.manga.Extensions
import com.pylypchuk.simba.manga.MangaGraph
import com.pylypchuk.simba.manga.mangaId
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.online.HttpSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Listing { POPULAR, LATEST, SEARCH }

@Composable
private fun CubariSearchCard(value: String, onChange: (String) -> Unit, onSubmit: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        shape = RoundedCornerShape(22.dp), color = colors.surfaceContainerLow,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.m_cubari_hint), style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = value, onValueChange = onChange, singleLine = true,
                    modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp),
                    label = { Text(stringResource(R.string.m_cubari_input)) },
                    leadingIcon = { Icon(Icons.Filled.Link, null) },
                    trailingIcon = if (value.isEmpty()) null else ({
                        IconButton(onClick = { onChange("") }) { Icon(Icons.Filled.Close, stringResource(R.string.clear)) }
                    }),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { if (value.isNotBlank()) onSubmit() }),
                )
                FilledIconButton(onClick = onSubmit, enabled = value.isNotBlank(), modifier = Modifier.size(48.dp)) {
                    if (isCubariTitle(value)) Icon(Icons.Filled.Search, stringResource(R.string.m_search))
                    else Icon(Icons.AutoMirrored.Filled.ArrowForward, stringResource(R.string.m_open))
                }
            }
        }
    }
}

/**
 * Назва джерела в шапці — завжди один рядок: поруч до чотирьох кнопок, і довга назва ("HoneyManga")
 * інакше переноситься, а мова під нею обрізається. Спершу шрифт трохи зменшується (до 16 sp), і лише тоді — "…".
 */
@Composable
private fun SourceTitle(name: String) {
    val style = LocalTextStyle.current
    val color = style.color.takeOrElse { LocalContentColor.current }
    val max = style.fontSize.takeOrElse { 22.sp }
    val autoSize = remember(max) { TextAutoSize.StepBased(minFontSize = 16.sp, maxFontSize = max, stepSize = 0.5.sp) }
    BasicText(name, style = style.copy(color = color), maxLines = 1, overflow = TextOverflow.Ellipsis, autoSize = autoSize)
}

/** Каталог одного джерела: популярне, нове, пошук із фільтрами, нескінченна прокрутка. */
@Composable
fun MangaSourceScreen(
    sourceId: Long,
    startLatest: Boolean,
    initialQuery: String?,
    onBack: () -> Unit,
    onOpenManga: (String) -> Unit,
    onWebView: (String, Long) -> Unit,
    onSettings: (Long) -> Unit,
    onGlobalSearch: (String) -> Unit,
) {
    val installed by Extensions.installed.collectAsState()
    val source = remember(installed, sourceId) { Extensions.source(sourceId) }
    if (source == null) {
        Scaffold(topBar = { MangaTopBar("", onBack) }) { p ->
            Box(Modifier.fillMaxSize().padding(p), contentAlignment = Alignment.Center) {
                if (!Extensions.loaded.collectAsState().value) CircularProgressIndicator()
                else Text(stringResource(R.string.m_source_missing, sourceId.toString()))
            }
        }
        return
    }

    val cubari = source.isCubari()
    var listing by rememberSaveable {
        mutableStateOf(
            when {
                initialQuery != null -> Listing.SEARCH
                startLatest && source.supportsLatest -> Listing.LATEST
                else -> Listing.POPULAR
            },
        )
    }
    var query by rememberSaveable { mutableStateOf(initialQuery.orEmpty()) }
    var draft by rememberSaveable { mutableStateOf(initialQuery.orEmpty()) }
    var searchOpen by rememberSaveable { mutableStateOf(!cubari && initialQuery != null) }
    var filters by remember { mutableStateOf(source.getFilterList()) }
    var filtersOpen by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }

    val items = remember { mutableStateListOf<SManga>() }
    var page by remember { mutableIntStateOf(0) }
    var hasNext by remember { mutableStateOf(true) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    var job by remember { mutableStateOf<Job?>(null) }
    val entries by MangaGraph.library.entries.collectAsState()
    val keyboard = LocalSoftwareKeyboardController.current

    fun loadNext() {
        if (loading || !hasNext) return
        loading = true
        error = null
        val next = page + 1
        job = scope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    when (listing) {
                        Listing.POPULAR -> source.getPopularManga(next)
                        Listing.LATEST -> source.getLatestUpdates(next)
                        Listing.SEARCH -> source.searchTitles(next, query.trim(), filters)
                    }
                }
                val known = items.map { it.url }.toHashSet()
                items.addAll(res.mangas.filter { known.add(it.url) })
                page = next
                hasNext = res.hasNextPage && res.mangas.isNotEmpty()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                error = errorText(e)
            } finally {
                loading = false
            }
        }
    }

    // Новий запит — з чистого аркуша
    LaunchedEffect(listing, reloadKey) {
        job?.cancel()
        loading = false
        items.clear()
        page = 0
        hasNext = true
        loadNext()
    }

    val grid = rememberLazyGridState()
    val nearEnd by remember {
        derivedStateOf {
            val last = grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= grid.layoutInfo.totalItemsCount - 8
        }
    }
    LaunchedEffect(nearEnd, loading, hasNext) { if (nearEnd && !loading && hasNext && error == null && page > 0) loadNext() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    if (searchOpen) {
                        val focus = remember { FocusRequester() }
                        LaunchedEffect(Unit) { if (query.isEmpty()) runCatching { focus.requestFocus() } }
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            placeholder = { Text(stringResource(R.string.m_search_hint)) },
                            shape = RoundedCornerShape(24.dp),
                            trailingIcon = {
                                if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, null) }
                            },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = {
                                keyboard?.hide()
                                listing = Listing.SEARCH
                                reloadKey++
                            }),
                            modifier = Modifier.fillMaxWidth().padding(end = 4.dp).focusRequester(focus),
                        )
                    } else {
                        Column {
                            SourceTitle(source.name)
                            Text(
                                langName(source.lang), style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (searchOpen && initialQuery == null) {
                            searchOpen = false
                            if (listing == Listing.SEARCH) {
                                query = ""
                                listing = Listing.POPULAR
                            }
                        } else {
                            onBack()
                        }
                    }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                },
                actions = {
                    if (!cubari && !searchOpen) IconButton(onClick = { searchOpen = true }) { Icon(Icons.Filled.Search, stringResource(R.string.m_search)) }
                    if (filters.isNotEmpty()) IconButton(onClick = { filtersOpen = true }) { Icon(Icons.Filled.FilterList, stringResource(R.string.m_filters)) }
                    if (source is eu.kanade.tachiyomi.source.ConfigurableSource) {
                        IconButton(onClick = { onSettings(source.id) }) {
                            Icon(Icons.Filled.Settings, stringResource(R.string.m_source_settings))
                        }
                    }
                    if (source is HttpSource) {
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, null) }
                            DropdownMenu(menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.m_webview)) },
                                    leadingIcon = { Icon(Icons.Filled.Language, null) },
                                    onClick = {
                                        menu = false
                                        onWebView(runCatching { source.getHomeUrl() }.getOrDefault(source.baseUrl), source.id)
                                    },
                                )
                            }
                        }
                    }
                },
                // Та сама висота й для поля пошуку: зі збільшеним шрифтом воно теж вище за звичайну шапку
                expandedHeight = twoLineBarHeight(),
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        LazyVerticalGrid(
            state = grid,
            columns = GridCells.Adaptive(108.dp),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = padding.calculateTopPadding() + 4.dp, bottom = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (cubari) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "cubari") {
                    CubariSearchCard(draft, onChange = {
                        draft = it
                        if (it.isEmpty() && listing == Listing.SEARCH) {
                            query = ""
                            listing = Listing.POPULAR
                        }
                    }, onSubmit = {
                        keyboard?.hide()
                        query = draft.trim()
                        listing = Listing.SEARCH
                        reloadKey++
                    })
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }, key = "modes") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = listing == Listing.POPULAR,
                        onClick = { listing = Listing.POPULAR; searchOpen = false },
                        label = { Text(stringResource(if (cubari) R.string.m_cubari_pinned else R.string.m_popular)) },
                        leadingIcon = { Icon(if (cubari) Icons.Filled.PushPin else Icons.Filled.Whatshot, null, Modifier.size(18.dp)) },
                    )
                    if (source.supportsLatest) {
                        FilterChip(
                            selected = listing == Listing.LATEST,
                            onClick = { listing = Listing.LATEST; searchOpen = false },
                            label = { Text(stringResource(if (cubari) R.string.m_cubari_history else R.string.m_latest)) },
                            leadingIcon = { Icon(if (cubari) Icons.Filled.History else Icons.Filled.NewReleases, null, Modifier.size(18.dp)) },
                        )
                    }
                    if (filters.isNotEmpty()) {
                        FilterChip(
                            selected = listing == Listing.SEARCH,
                            onClick = { filtersOpen = true },
                            label = { Text(stringResource(R.string.m_filters)) },
                            leadingIcon = { Icon(Icons.Filled.FilterList, null, Modifier.size(18.dp)) },
                        )
                    }
                }
            }
            itemsIndexed(items, key = { i, m -> "${m.url}#$i" }) { _, m ->
                val id = mangaId(sourceId, m.url)
                val e = entries[id]
                MangaCard(
                    title = m.title,
                    thumbnail = m.thumbnail_url ?: e?.thumbnail,
                    sourceId = sourceId,
                    inLibrary = e?.favorite == true,
                    onLongClick = {
                        val entry = MangaGraph.library.remember(sourceId, m)
                        MangaGraph.library.setFavorite(entry.id, !entry.favorite)
                    },
                ) {
                    val entry = MangaGraph.library.remember(sourceId, m)
                    onOpenManga(entry.id)
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }, key = "footer") {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    when {
                        loading -> CircularProgressIndicator()
                        error != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                stringResource(R.string.m_error, error!!), textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium,
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { loadNext() }) { Text(stringResource(R.string.m_retry)) }
                                if (source is HttpSource) {
                                    OutlinedButton(onClick = {
                                        onWebView(runCatching { source.getHomeUrl() }.getOrDefault(source.baseUrl), source.id)
                                    }) { Text(stringResource(R.string.m_webview)) }
                                }
                            }
                        }
                        cubari && items.isEmpty() && !hasNext -> Column(
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            val byTitle = listing == Listing.SEARCH && isCubariTitle(query)
                            val message = when (listing) {
                                Listing.POPULAR -> R.string.m_cubari_no_pins
                                Listing.LATEST -> R.string.m_cubari_no_history
                                Listing.SEARCH -> if (byTitle) R.string.m_cubari_no_match else R.string.m_no_results
                            }
                            Text(stringResource(message), color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                            if (byTitle && draft.trim() == query) {
                                Button(onClick = { onGlobalSearch(query) }) {
                                    Icon(Icons.Filled.Search, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.m_search_all))
                                }
                            }
                        }
                        items.isEmpty() && !hasNext -> Text(stringResource(R.string.m_no_results), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        else -> Unit
                    }
                }
            }
        }
    }

    if (filtersOpen) {
        FiltersSheet(
            filters = filters,
            onReset = { filters = source.getFilterList() },
            onDismiss = { filtersOpen = false },
            onApply = {
                filtersOpen = false
                listing = Listing.SEARCH
                reloadKey++
            },
        )
    }
}

/** Фільтри джерела (жанри, сортування, статус…) — у тому вигляді, як їх описує розширення. */
@Composable
private fun FiltersSheet(filters: FilterList, onReset: () -> Unit, onDismiss: () -> Unit, onApply: () -> Unit) {
    // Об'єкти фільтрів змінюються "на місці", тож перескладаємося за лічильником
    var version by remember { mutableIntStateOf(0) }
    val bump: () -> Unit = { version++ }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.m_filters), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = { onReset(); bump() }) { Text(stringResource(R.string.m_reset)) }
                Button(onClick = onApply) { Text(stringResource(R.string.m_apply)) }
            }
            key(version) {
                LazyColumn(Modifier.fillMaxWidth().height(520.dp), contentPadding = PaddingValues(16.dp)) {
                    items(filters.list) { f -> FilterItem(f, bump) }
                }
            }
        }
    }
}

@Composable
private fun key(v: Int, content: @Composable () -> Unit) = androidx.compose.runtime.key(v) { content() }

@Suppress("UNCHECKED_CAST")
@Composable
private fun FilterItem(f: Filter<*>, bump: () -> Unit) {
    when (f) {
        is Filter.Header -> Text(
            f.name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
        )
        is Filter.Separator -> HorizontalDivider(Modifier.padding(vertical = 8.dp))
        is Filter.Text -> {
            var t by remember { mutableStateOf(f.state) }
            OutlinedTextField(
                value = t, onValueChange = { t = it; f.state = it }, singleLine = true,
                label = { Text(f.name) }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            )
        }
        is Filter.CheckBox -> CheckRow(f.name, if (f.state) 1 else 0) { f.state = !f.state; bump() }
        is Filter.TriState -> CheckRow(f.name, f.state, tri = true) {
            f.state = (f.state + 1) % 3
            bump()
        }
        is Filter.Select<*> -> {
            Text(f.name, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                f.values.forEachIndexed { i, v ->
                    FilterChip(selected = f.state == i, onClick = { f.state = i; bump() }, label = { Text(v.toString()) })
                }
            }
        }
        is Filter.Sort -> {
            Text(f.name, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
            f.values.forEachIndexed { i, v ->
                val sel = f.state?.index == i
                Row(
                    Modifier.fillMaxWidth().clickable {
                        f.state = Filter.Sort.Selection(i, if (sel) !f.state!!.ascending else false)
                        bump()
                    }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(32.dp)) {
                        if (sel) {
                            Icon(
                                if (f.state!!.ascending) Icons.Filled.ArrowUpward else Icons.Filled.ArrowDownward, null,
                                tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    Text(v, color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        is Filter.Group<*> -> {
            var open by remember { mutableStateOf(false) }
            Row(
                Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(f.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null)
            }
            AnimatedVisibility(open) {
                Column(Modifier.padding(start = 8.dp)) {
                    (f.state as List<Any?>).forEach { sub -> if (sub is Filter<*>) FilterItem(sub, bump) }
                }
            }
        }
        else -> Unit
    }
}

@Composable
private fun CheckRow(name: String, state: Int, tri: Boolean = false, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            when (state) {
                1 -> Icons.Filled.CheckBox
                2 -> Icons.Filled.IndeterminateCheckBox
                else -> Icons.Filled.CheckBoxOutlineBlank
            },
            null,
            tint = when (state) {
                1 -> MaterialTheme.colorScheme.primary
                2 -> MaterialTheme.colorScheme.error
                else -> MaterialTheme.colorScheme.outline
            },
        )
        Spacer(Modifier.width(12.dp))
        Text(name, color = if (tri && state == 2) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
    }
}

/** Пошук одразу в усіх встановлених джерелах (обраних мов). */
@Composable
fun MangaGlobalSearchScreen(query: String, onBack: () -> Unit, onOpenManga: (String) -> Unit, onOpenSource: (Long, String) -> Unit) {
    val installed by Extensions.installed.collectAsState()
    val prefs by MangaGraph.library.prefs.collectAsState()
    val sources = remember(installed, prefs) {
        val langs = MangaGraph.library.languages()
        installed.filter { (prefs.showNsfw || !it.nsfw) }
            .flatMap { e -> e.sources.filter { it.lang in langs || e.lang != "all" } }
    }
    val results = remember { mutableStateOf<Map<Long, Result<List<SManga>>?>>(emptyMap()) }
    LaunchedEffect(sources, query) {
        results.value = sources.associate { it.id to null }
        sources.forEach { s ->
            launch {
                val r = runCatching { withContext(Dispatchers.IO) { s.searchTitles(1, query, s.getFilterList()).mangas } }
                results.value = results.value + (s.id to r)
            }
        }
    }
    Scaffold(topBar = { MangaTopBar(query, onBack, subtitle = stringResource(R.string.m_search_all)) }) { padding ->
        val ordered = sources.sortedBy { s ->
            when (val r = results.value[s.id]) {
                null -> 1
                else -> if (r.getOrNull().isNullOrEmpty()) 2 else 0
            }
        }
        LazyColumn(
            contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = 32.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (sources.isEmpty()) {
                item { Text(stringResource(R.string.m_no_sources_title), Modifier.padding(24.dp)) }
            }
            items(ordered, key = { it.id }) { s -> GlobalRow(s, results.value[s.id], onOpenManga, onOpenSource = { onOpenSource(s.id, query) }) }
        }
    }
}

@Composable
private fun GlobalRow(s: CatalogueSource, r: Result<List<SManga>>?, onOpenManga: (String) -> Unit, onOpenSource: () -> Unit) {
    Column(Modifier.padding(vertical = 8.dp)) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onOpenSource).padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(s.name, style = MaterialTheme.typography.titleSmall)
                Text(langName(s.lang), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        when {
            r == null -> Box(Modifier.fillMaxWidth().height(60.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
            }
            r.isFailure -> Text(
                stringResource(R.string.m_error, r.exceptionOrNull()?.message ?: ""),
                color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp), maxLines = 2,
            )
            r.getOrNull().isNullOrEmpty() -> Text(
                stringResource(R.string.m_no_results), color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp),
            )
            else -> androidx.compose.foundation.lazy.LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(r.getOrThrow(), key = { it.url }) { m ->
                    MangaCard(m.title, m.thumbnail_url, s.id, Modifier.width(104.dp)) {
                        onOpenManga(MangaGraph.library.remember(s.id, m).id)
                    }
                }
            }
        }
    }
}
