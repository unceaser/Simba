@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)

package com.pylypchuk.simba.ui.manga

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pylypchuk.simba.L
import com.pylypchuk.simba.R
import com.pylypchuk.simba.manga.AvailableExt
import com.pylypchuk.simba.manga.Extensions
import com.pylypchuk.simba.manga.InstalledExt
import com.pylypchuk.simba.manga.MangaGraph
import com.pylypchuk.simba.manga.MangaImages
import com.pylypchuk.simba.manga.MangaMode
import com.pylypchuk.simba.manga.RemoteImage
import com.pylypchuk.simba.ui.components.CatBadge
import eu.kanade.tachiyomi.source.CatalogueSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Каталог манги: джерела, розширення (репозиторії) і завантаження. */
@Composable
fun MangaBrowseScreen(
    onBack: () -> Unit,
    onOpenSource: (Long, Boolean) -> Unit,
    onGlobalSearch: (String) -> Unit,
    onSourceSettings: (Long) -> Unit,
    startTab: Int = 0,
) {
    val pager = rememberPagerState(initialPage = startTab) { 3 }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var settingsOpen by remember { mutableStateOf(false) }
    val queue by MangaGraph.downloads.queue.collectAsState()

    Scaffold(
        topBar = {
            Column(Modifier.background(MaterialTheme.colorScheme.background)) {
                MangaTopBar(stringResource(R.string.m_title), onBack) {
                    IconButton(onClick = { settingsOpen = true }) { Icon(Icons.Filled.Tune, stringResource(R.string.m_settings)) }
                }
                PrimaryTabRow(selectedTabIndex = pager.currentPage, containerColor = MaterialTheme.colorScheme.background) {
                    listOf(R.string.m_tab_sources, R.string.m_tab_extensions, R.string.m_tab_downloads).forEachIndexed { i, t ->
                        Tab(
                            selected = pager.currentPage == i,
                            onClick = { scope.launch { pager.animateScrollToPage(i) } },
                            text = {
                                Text(if (i == 2 && queue.isNotEmpty()) "${stringResource(t)} · ${queue.size}" else stringResource(t), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp))
                            },
                        )
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        HorizontalPager(pager, Modifier.fillMaxSize().padding(padding), beyondViewportPageCount = 1) { page ->
            when (page) {
                0 -> SourcesTab(onOpenSource, onGlobalSearch, onSourceSettings, onExtensions = { scope.launch { pager.animateScrollToPage(1) } })
                1 -> ExtensionsTab(snackbar)
                else -> DownloadsTab()
            }
        }
    }
    // Імпорт живе на екрані, а не в панелі: панель закривається, а імпорт має дійти до кінця
    val importMihon = rememberMihonImport()
    if (settingsOpen) MangaSettingsSheet(onImport = { settingsOpen = false; importMihon() }) { settingsOpen = false }
}

// ---------------------------------------------------------------------------------------------
// Джерела
// ---------------------------------------------------------------------------------------------

@Composable
private fun SourcesTab(
    onOpenSource: (Long, Boolean) -> Unit,
    onGlobalSearch: (String) -> Unit,
    onSourceSettings: (Long) -> Unit,
    onExtensions: () -> Unit,
) {
    val installed by Extensions.installed.collectAsState()
    val loaded by Extensions.loaded.collectAsState()
    val prefs by MangaGraph.library.prefs.collectAsState()
    val langs = remember(prefs) { MangaGraph.library.languages() }
    val groups = remember(installed, prefs) {
        installed.filter { it.status == InstalledExt.Status.Loaded && (prefs.showNsfw || !it.nsfw) }
            .flatMap { e -> e.sources.map { it to e } }
            // Багатомовні розширення створюють джерело на кожну мову — показуємо лише обрані мови
            .filter { (s, e) -> s.lang in langs || e.lang != "all" }
            .sortedWith(compareBy({ langOrder(it.first.lang, langs) }, { it.first.name.lowercase() }))
            .groupBy { it.first.lang }
    }
    var query by rememberSaveable { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "search") {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                placeholder = { Text(stringResource(R.string.m_search_all)) },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, stringResource(R.string.clear)) }
                },
                shape = RoundedCornerShape(26.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    if (query.isNotBlank()) {
                        keyboard?.hide()
                        onGlobalSearch(query.trim())
                    }
                }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (groups.isEmpty()) {
            item(key = "empty") {
                if (!loaded) {
                    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                } else {
                    EmptyState(
                        title = stringResource(R.string.m_no_sources_title),
                        text = stringResource(R.string.m_no_sources_text),
                        action = stringResource(R.string.m_go_extensions),
                        onAction = onExtensions,
                    )
                }
            }
        }
        groups.forEach { (lang, list) ->
            item(key = "h_$lang") {
                Text(
                    langName(lang), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 10.dp, bottom = 2.dp, start = 4.dp),
                )
            }
            items(list, key = { "s_${it.first.id}" }) { (s, ext) ->
                SourceRow(s, ext, onOpen = { latest -> onOpenSource(s.id, latest) }, onSettings = { onSourceSettings(s.id) })
            }
        }
    }
}

private fun langOrder(lang: String, preferred: Set<String>): Int = when {
    lang == L.locale.language -> 0
    lang in preferred && lang != "all" && lang != "en" -> 1
    lang == "en" -> 2
    lang == "all" -> 3
    else -> 4
}

@Composable
private fun SourceRow(s: CatalogueSource, ext: InstalledExt, onOpen: (Boolean) -> Unit, onSettings: () -> Unit) {
    Surface(
        onClick = { onOpen(false) },
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(start = 12.dp, top = 10.dp, bottom = 4.dp, end = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ExtIcon(ext)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            s.name, style = MaterialTheme.typography.titleSmall, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                        )
                        if (ext.nsfw) {
                            Spacer(Modifier.width(6.dp))
                            NsfwBadge()
                        }
                    }
                    Text(
                        langName(s.lang), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                    )
                }
                if (s is eu.kanade.tachiyomi.source.ConfigurableSource) {
                    IconButton(onClick = onSettings) {
                        Icon(Icons.Filled.Settings, stringResource(R.string.m_source_settings), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Row(Modifier.padding(start = 40.dp)) {
                TextButton(onClick = { onOpen(false) }) {
                    Icon(Icons.Filled.Whatshot, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.m_popular))
                }
                if (s.supportsLatest) {
                    TextButton(onClick = { onOpen(true) }) {
                        Icon(Icons.Filled.NewReleases, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.m_latest))
                    }
                }
            }
        }
    }
}
@Composable
private fun ExtIcon(ext: InstalledExt) {
    val icon = ext.icon
    if (icon != null) {
        val img = remember(icon) { icon.asImageBitmap() }
        Image(img, null, Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)))
    } else {
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.Extension, null, tint = MaterialTheme.colorScheme.onPrimaryContainer) }
    }
}

@Composable
private fun EmptyState(title: String, text: String, action: String? = null, onAction: () -> Unit = {}) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CatBadge(96.dp)
        Spacer(Modifier.height(20.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            text, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (action != null) {
            Spacer(Modifier.height(20.dp))
            Button(onClick = onAction) { Text(action) }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Розширення
// ---------------------------------------------------------------------------------------------

@Composable
private fun ExtensionsTab(snackbar: SnackbarHostState) {
    val stores by Extensions.stores.collectAsState()
    val available by Extensions.available.collectAsState()
    val installed by Extensions.installed.collectAsState()
    val busy by Extensions.busy.collectAsState()
    val updating by Extensions.updating.collectAsState()
    LaunchedEffect(snackbar) {
        Extensions.updateResults.collect { result ->
            val count = result.total - result.failed
            val message = if (result.failed == 0) L.s(R.string.m_ext_updated, count)
                else L.s(R.string.m_ext_partial, count, result.failed)
            snackbar.showSnackbar(message)
        }
    }
    val refreshing by Extensions.refreshing.collectAsState()
    val prefs by MangaGraph.library.prefs.collectAsState()
    val scope = rememberCoroutineScope()
    var reposOpen by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var langFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var trustAsk by remember { mutableStateOf<InstalledExt?>(null) }
    val langs = remember(prefs) { MangaGraph.library.languages() }

    // Свіжий каталог при першому відкритті вкладки
    LaunchedEffect(stores.size) {
        if (stores.isNotEmpty()) {
            val errors = Extensions.refresh()
            errors.keys.firstOrNull()?.let { snackbar.showSnackbar(L.s(R.string.m_refresh_failed, it)) }
        }
    }

    val installedPkgs = remember(installed) { installed.associateBy { it.pkg } }
    val updates = remember(installed, available) { Extensions.updatesFor(installed, available) }
    val q = query.trim()
    fun AvailableExt.visible() = (prefs.showNsfw || !nsfw) &&
        (langFilter?.let { lang == it } ?: (lang in langs)) &&
        (q.isEmpty() || name.contains(q, true) || sources.any { it.name.contains(q, true) })

    val shownAvailable = remember(available, installed, prefs, langFilter, q) {
        available.filter { it.pkg !in installedPkgs && it.visible() }.sortedBy { it.name.lowercase() }
    }
    val allLangs = remember(available) {
        available.map { it.lang }.distinct().sortedWith(compareBy({ langOrder(it, langs) }, { langName(it) }))
    }

    fun install(e: AvailableExt) = scope.launch {
        val r = Extensions.install(e)
        r.exceptionOrNull()?.let { snackbar.showSnackbar(L.s(R.string.m_install_failed, errorText(it))) }
            ?: snackbar.showSnackbar(L.s(R.string.m_installed_ok, e.name))
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "repos") {
            Surface(
                onClick = { reposOpen = true },
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Storage, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                        Text(
                            stringResource(R.string.m_repos), style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            if (stores.isEmpty()) stringResource(R.string.m_repo_none) else stores.joinToString { it.name },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (refreshing) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    } else if (stores.isNotEmpty()) {
                        IconButton(onClick = {
                            scope.launch {
                                val errors = Extensions.refresh()
                                errors.keys.firstOrNull()?.let { snackbar.showSnackbar(L.s(R.string.m_refresh_failed, it)) }
                            }
                        }) { Icon(Icons.Filled.Refresh, stringResource(R.string.m_refresh), tint = MaterialTheme.colorScheme.onPrimaryContainer) }
                    } else {
                        Icon(Icons.Filled.Add, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }
        }
        if (available.isNotEmpty()) {
            item(key = "filter") {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    placeholder = { Text(stringResource(R.string.m_filter_ext)) },
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, stringResource(R.string.clear)) }
                    },
                    shape = RoundedCornerShape(26.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item(key = "langs") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = langFilter == null, onClick = { langFilter = null },
                            label = { Text(stringResource(R.string.m_my_langs)) },
                            leadingIcon = if (langFilter == null) ({ Icon(Icons.Filled.Check, null, Modifier.size(18.dp)) }) else null,
                        )
                    }
                    items(allLangs) { l ->
                        FilterChip(selected = langFilter == l, onClick = { langFilter = if (langFilter == l) null else l }, label = { Text(langName(l)) })
                    }
                }
            }
        }
        val progress = updating
        if (progress != null || updates.isNotEmpty()) {
            item(key = "h_upd") {
                if (progress != null) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            stringResource(R.string.m_ext_updating, progress.index, progress.total, progress.current.name),
                            style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                        )
                        LinearProgressIndicator(
                            progress = { (progress.index - 1f) / progress.total },
                            modifier = Modifier.fillMaxWidth().clip(CircleShape),
                        )
                    }
                } else {
                    FlowRow(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        SectionTitle(stringResource(R.string.m_updates))
                        if (updates.size > 1) {
                            Button(onClick = Extensions::updateAll, enabled = busy.isEmpty() && !refreshing) {
                                Text(stringResource(R.string.m_ext_update_all, updates.size))
                            }
                        }
                    }
                }
            }
            items(installed.filter { it.pkg in updates }, key = { "u_${it.pkg}" }) { e ->
                val next = updates.getValue(e.pkg)
                InstalledRow(e, busy = e.pkg in busy && (progress == null || progress.current.pkg == e.pkg),
                    update = next, onUpdate = { install(next) }, onTrust = { trustAsk = e },
                    updateEnabled = progress == null)
            }
        }
        val others = installed.filter { e -> e.pkg !in updates && (q.isEmpty() || e.name.contains(q, true) || e.sources.any { it.name.contains(q, true) }) }
        if (others.isNotEmpty()) {
            item(key = "h_inst") { SectionTitle(stringResource(R.string.m_installed)) }
            items(others, key = { "i_${it.pkg}" }) { e ->
                InstalledRow(e, busy = e.pkg in busy, update = null, onUpdate = {}, onTrust = { trustAsk = e })
            }
        }
        if (shownAvailable.isNotEmpty()) {
            item(key = "h_av") { SectionTitle("${stringResource(R.string.m_available)} · ${shownAvailable.size}") }
            items(shownAvailable, key = { "a_${it.pkg}" }) { e ->
                AvailableRow(e, busy = e.pkg in busy) { install(e) }
            }
        } else if (stores.isEmpty()) {
            item(key = "norepo") {
                EmptyState(
                    title = stringResource(R.string.m_repo_add),
                    text = stringResource(R.string.m_repo_explain),
                    action = stringResource(R.string.m_repo_add),
                    onAction = { reposOpen = true },
                )
            }
        }
    }

    if (reposOpen) ReposSheet(snackbar) { reposOpen = false }
    trustAsk?.let { e ->
        AlertDialog(
            onDismissRequest = { trustAsk = null },
            title = { Text(stringResource(R.string.m_trust_title)) },
            text = { Text(stringResource(R.string.m_trust_text, e.name)) },
            confirmButton = {
                Button(onClick = {
                    trustAsk = null
                    scope.launch { Extensions.trust(e) }
                }) { Text(stringResource(R.string.m_trust)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    trustAsk = null
                    scope.launch { Extensions.uninstall(e.pkg) }
                }) { Text(stringResource(R.string.m_uninstall)) }
            },
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp, start = 4.dp),
    )
}

@Composable
private fun InstalledRow(e: InstalledExt, busy: Boolean, update: AvailableExt?, onUpdate: () -> Unit, onTrust: () -> Unit, updateEnabled: Boolean = true) {
    val scope = rememberCoroutineScope()
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            ExtIcon(e)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Довга назва скорочується трикрапкою, а мітка 18+ завжди лишається цілою
                    Text(
                        e.name, style = MaterialTheme.typography.titleSmall, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                    )
                    if (e.nsfw) {
                        Spacer(Modifier.width(6.dp))
                        NsfwBadge()
                    }
                }
                val line = buildString {
                    append(langName(e.lang.ifBlank { "all" }))
                    append(" · ")
                    append(e.versionName)
                    if (update != null) append(" → ").append(update.versionName)
                }
                Text(line, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                when (val st = e.status) {
                    InstalledExt.Status.Untrusted -> StatusText(stringResource(R.string.m_untrusted))
                    is InstalledExt.Status.Unsupported -> StatusText(stringResource(R.string.m_unsupported))
                    is InstalledExt.Status.Failed -> StatusText(stringResource(R.string.m_failed, st.message))
                    InstalledExt.Status.Loaded -> Unit
                }
            }
            when {
                busy -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                update != null -> FilledTonalButton(onClick = onUpdate, enabled = updateEnabled) { Text(stringResource(R.string.m_update)) }
                e.status == InstalledExt.Status.Untrusted -> FilledTonalButton(onClick = onTrust) { Text(stringResource(R.string.m_trust)) }
                else -> IconButton(onClick = { scope.launch { Extensions.uninstall(e.pkg) } }) {
                    Icon(Icons.Filled.Delete, stringResource(R.string.m_uninstall), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun StatusText(text: String) {
    Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error, maxLines = 3)
}

@Composable
private fun AvailableRow(e: AvailableExt, busy: Boolean, onInstall: () -> Unit) {
    val supported = e.lib in Extensions.SUPPORTED_LIBS
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            RemoteImage(e.iconUrl, null, Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)), targetW = 96)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        e.name, style = MaterialTheme.typography.titleSmall, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                    )
                    if (e.nsfw) {
                        Spacer(Modifier.width(6.dp))
                        NsfwBadge()
                    }
                }
                Text(
                    "${langName(e.lang)} · ${e.versionName}",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!supported) StatusText(stringResource(R.string.m_unsupported))
            }
            if (busy) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
            } else {
                OutlinedButton(onClick = onInstall, enabled = supported) { Text(stringResource(R.string.m_install)) }
            }
        }
    }
}

@Composable
private fun ReposSheet(snackbar: SnackbarHostState, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        ReposContent(snackbar, Modifier.padding(bottom = 24.dp).navigationBarsPadding().imePadding())
    }
}

/**
 * Список репозиторіїв і поле "додати". Список прокручується окремо, а поле вводу завжди лишається
 * видимим — і коли репозиторіїв багато, і коли відкрита клавіатура.
 */
@Composable
fun ReposContent(snackbar: SnackbarHostState, modifier: Modifier = Modifier) {
    val stores by Extensions.stores.collectAsState()
    val scope = rememberCoroutineScope()
    var url by rememberSaveable { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun add(u: String) {
        if (u.isBlank() || adding) return
        adding = true
        error = null
        scope.launch {
            val r = Extensions.addStore(u)
            adding = false
            r.onSuccess {
                url = ""
                snackbar.showSnackbar(L.s(R.string.m_repo_added, it.name))
            }.onFailure { error = L.s(R.string.m_repo_failed, errorText(it)) }
        }
    }
    run {
        Column(modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            Text(stringResource(R.string.m_repos), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.m_repo_trust_note), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            stores.forEach { s ->
                ListItem(
                    headlineContent = { Text(s.name) },
                    supportingContent = { Text(s.indexUrl, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingContent = {
                        Box(
                            Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                s.badge.take(2).uppercase(L.locale), color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    },
                    trailingContent = {
                        IconButton(onClick = { scope.launch { Extensions.removeStore(s) } }) {
                            Icon(Icons.Filled.Delete, stringResource(R.string.m_repo_remove))
                        }
                    },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.clip(RoundedCornerShape(16.dp)),
                )
                Spacer(Modifier.height(8.dp))
            }
            }
            Spacer(Modifier.height(4.dp))
            OutlinedTextField(
                value = url,
                onValueChange = { url = it; error = null },
                singleLine = true,
                label = { Text(stringResource(R.string.m_repo_hint)) },
                placeholder = { Text("github.com/…/extensions") },
                isError = error != null,
                supportingText = { Text(error ?: stringResource(R.string.m_repo_example)) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { add(url) }),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                Button(onClick = { add(url) }, enabled = url.isNotBlank() && !adding) {
                    if (adding) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    } else {
                        Text(stringResource(R.string.m_add))
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Завантаження
// ---------------------------------------------------------------------------------------------

@Composable
private fun DownloadsTab() {
    val queue by MangaGraph.downloads.queue.collectAsState()
    if (queue.isEmpty()) {
        EmptyState(stringResource(R.string.m_tab_downloads), stringResource(R.string.m_downloads_empty))
        return
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "all") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { MangaGraph.downloads.cancelAll() }) { Text(stringResource(R.string.m_cancel_all)) }
            }
        }
        items(queue, key = { it.key }) { t ->
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.animateItem()) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(t.mangaTitle, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            t.chapterName, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(8.dp))
                        if (t.error != null) {
                            StatusText(t.error)
                        } else if (t.total > 0) {
                            LinearProgressIndicator(
                                progress = { t.done.toFloat() / t.total },
                                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                            )
                            Text("${t.done} / ${t.total}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            LinearProgressIndicator(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)))
                        }
                    }
                    if (t.error != null) {
                        IconButton(onClick = { MangaGraph.downloads.retry(t) }) { Icon(Icons.Filled.Refresh, stringResource(R.string.m_retry)) }
                    }
                    IconButton(onClick = { MangaGraph.downloads.cancel(t.mangaId, t.chapterUrl) }) {
                        Icon(Icons.Filled.Close, stringResource(R.string.cancel))
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Налаштування
// ---------------------------------------------------------------------------------------------

@Composable
fun MangaSettingsSheet(onImport: () -> Unit = {}, onDismiss: () -> Unit) {
    val prefs by MangaGraph.library.prefs.collectAsState()
    val available by Extensions.available.collectAsState()
    val installed by Extensions.installed.collectAsState()
    var cache by remember { mutableStateOf(0L) }
    var langsOpen by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { cache = withContext(Dispatchers.IO) { MangaImages.cacheSize() } }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding(),
        ) {
            Text(stringResource(R.string.m_settings), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))
            SwitchRow(stringResource(R.string.m_show_nsfw), stringResource(R.string.m_show_nsfw_sub), prefs.showNsfw) { v ->
                MangaGraph.library.updatePrefs { it.copy(showNsfw = v) }
            }
            SwitchRow(stringResource(R.string.m_keep_screen), null, prefs.keepScreenOn) { v ->
                MangaGraph.library.updatePrefs { it.copy(keepScreenOn = v) }
            }
            SwitchRow(stringResource(R.string.m_seamless), stringResource(R.string.m_seamless_sub), prefs.seamless) { v ->
                MangaGraph.library.updatePrefs { it.copy(seamless = v) }
            }
            SwitchRow(stringResource(R.string.opt_volume_keys), stringResource(R.string.opt_volume_keys_sub), prefs.volumeKeys) { v ->
                MangaGraph.library.updatePrefs { it.copy(volumeKeys = v) }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text(stringResource(R.string.m_default_mode), style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp))
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MangaMode.entries.forEach { m ->
                    FilterChip(
                        selected = prefs.defaultMode == m,
                        onClick = { MangaGraph.library.updatePrefs { it.copy(defaultMode = m) } },
                        label = { Text(stringResource(m.label())) },
                    )
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Surface(onClick = { langsOpen = true }, color = androidx.compose.ui.graphics.Color.Transparent, shape = RoundedCornerShape(12.dp)) {
                Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                    Text(stringResource(R.string.m_languages), style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp))
                    Text(
                        MangaGraph.library.languages().filter { it.isNotBlank() }.joinToString { langName(it) },
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Surface(onClick = onImport, color = androidx.compose.ui.graphics.Color.Transparent, shape = RoundedCornerShape(12.dp)) {
                Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                    Text(stringResource(R.string.bk_title), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.bk_sub), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            TextButton(onClick = {
                scope.launch {
                    withContext(Dispatchers.IO) { MangaImages.clearCaches() }
                    cache = 0
                }
            }) { Text(stringResource(R.string.m_clear_cache, formatBytes(cache))) }
        }
    }

    if (langsOpen) {
        val all = remember(available, installed) {
            (available.map { it.lang } + installed.flatMap { e -> e.sources.map { it.lang } } + listOf(L.locale.language, "en", "all"))
                .filter { it.isNotBlank() }.distinct().sortedBy { langName(it) }
        }
        var chosen by remember { mutableStateOf(MangaGraph.library.languages()) }
        AlertDialog(
            onDismissRequest = { langsOpen = false },
            title = { Text(stringResource(R.string.m_languages)) },
            text = {
                LazyColumn(Modifier.height(380.dp)) {
                    items(all) { l ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(langName(l), Modifier.weight(1f))
                            Switch(checked = l in chosen, onCheckedChange = { chosen = if (it) chosen + l else chosen - l })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    MangaGraph.library.updatePrefs { it.copy(languages = chosen) }
                    langsOpen = false
                }) { Text(stringResource(R.string.m_apply)) }
            },
            dismissButton = { TextButton(onClick = { langsOpen = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun chaptersText(n: Int) = pluralStringResource(R.plurals.m_chapters, n, n)
