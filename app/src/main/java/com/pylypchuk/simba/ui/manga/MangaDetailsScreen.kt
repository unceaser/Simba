@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)

package com.pylypchuk.simba.ui.manga

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.takeOrElse
import androidx.core.graphics.BitmapCompat
import com.pylypchuk.simba.L
import com.pylypchuk.simba.R
import com.pylypchuk.simba.manga.ChapterEntry
import com.pylypchuk.simba.manga.Extensions
import com.pylypchuk.simba.manga.MangaEntry
import com.pylypchuk.simba.manga.MangaGraph
import com.pylypchuk.simba.manga.MangaImages
import com.pylypchuk.simba.manga.mangaKey
import com.pylypchuk.simba.manga.MangaUpdates
import com.pylypchuk.simba.manga.PublisherChapter
import eu.kanade.tachiyomi.source.online.HttpSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

/** Сторінка манги: опис, жанри, розділи, завантаження, "Продовжити". */
@Composable
fun MangaDetailsScreen(
    mangaId: String,
    onBack: () -> Unit,
    onRead: (String, String) -> Unit,
    onWebView: (String, Long) -> Unit,
    onMigrate: (String) -> Unit = {},
) {
    val entries by MangaGraph.library.entries.collectAsState()
    val manga = entries[mangaId]
    if (manga == null) {
        Scaffold(topBar = { MangaTopBar("", onBack) }) { p -> Box(Modifier.padding(p)) }
        return
    }
    val installed by Extensions.installed.collectAsState()
    val loadedExt by Extensions.loaded.collectAsState()
    val source = remember(installed, manga.sourceId) { Extensions.source(manga.sourceId) }
    val downloaded by MangaGraph.downloads.downloaded.collectAsState()
    val queue by MangaGraph.downloads.queue.collectAsState()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    var refreshing by remember { mutableStateOf(false) }
    var loadedChapters by remember(mangaId) { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var ascending by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var chapterMenu by remember { mutableStateOf<ChapterEntry?>(null) }
    var addToList by remember { mutableStateOf(false) }

    suspend fun refresh(force: Boolean) {
        if (source == null) return
        if (!force && !manga.needsOpenRefresh()) return
        val cached = manga.chapters.isNotEmpty() || manga.publisherChapters.isNotEmpty()
        refreshing = true
        error = null
        try {
            withContext(Dispatchers.IO) {
                MangaUpdates.refresh(mangaId, details = force || !cached, onOpen = !force)
            }
            loadedChapters = true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            if (force || !cached) error = errorText(e)
        } finally {
            refreshing = false
        }
    }
    // Перевіряємо раз на відкриття сторінки: стан переживає читалку поверх неї,
    // тож повернення з читання нічого не оновлює
    var openChecked by rememberSaveable(mangaId) { mutableStateOf(false) }
    LaunchedEffect(mangaId, source) {
        if (source == null || openChecked) return@LaunchedEffect
        openChecked = true
        refresh(force = false)
    }

    val chapters = remember(manga.chapters, ascending) { if (ascending) manga.chapters.reversed() else manga.chapters }
    val links = remember(manga.publisherChapters, ascending) {
        if (ascending) manga.publisherChapters.asReversed() else manga.publisherChapters
    }
    val chapterCount = chapters.size + links.size
    val queuedKeys = remember(queue) { queue.associateBy { it.key } }
    val next = remember(manga) { manga.nextChapter }
    val started = remember(manga) { manga.started }
    // "Почати читати" можна, якщо є джерело або розділ уже завантажено
    val canRead = next != null && (source != null || "${manga.id}/${mangaKey(next.url)}" in downloaded)
    val readText = when {
        next == null -> ""
        started -> stringResource(R.string.m_continue, next.name)
        else -> stringResource(R.string.m_start_reading)
    }
    val readNext: () -> Unit = { next?.let { onRead(manga.id, it.url) } }
    // Телефон в альбомній орієнтації: висоти мало, і смуга внизу сховала б кнопки під шапкою. Тоді кнопка
    // читання стає в один ряд із "До бібліотеки" й "Завантажити", а коли шапка відʼїде — ▶ у верхній панелі
    val compact = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 520
    val list = rememberLazyListState()
    // Над шапкою панель прозора; коли шапка відʼїхала — панель набуває кольору й показує назву
    val density = LocalDensity.current
    val solid by remember(list, density) {
        derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > with(density) { 150.dp.toPx() } }
    }
    val barColor by androidx.compose.animation.animateColorAsState(
        if (solid) MaterialTheme.colorScheme.surfaceContainer else androidx.compose.ui.graphics.Color.Transparent,
        androidx.compose.animation.core.tween(260), label = "detailsBar",
    )
    val titleAlpha = androidx.compose.animation.core.animateFloatAsState(if (solid) 1f else 0f, androidx.compose.animation.core.tween(220), label = "detailsTitle")
    // Край прокрутки цього списку: читаємо, наскільки його натягнули вниз, щоб розтягнути тло шапки
    val rubber = remember { com.pylypchuk.simba.ui.components.RubberOverscroll() }
    val rubberFactory = remember(rubber) { com.pylypchuk.simba.ui.components.SingleOverscrollFactory(rubber) }
    var headerH by remember { mutableIntStateOf(0) }
    // Шапка й тло використовують один запит та одну декодовану обкладинку.
    val thumbnail = manga.thumbnail
    val cover by produceState(thumbnail?.let(MangaImages::cached), thumbnail, manga.sourceId, source) {
        value = thumbnail?.let { MangaImages.cover(it, manga.sourceId, targetW = 400) }
    }
    // Перегляд обкладинки на весь екран
    var coverFrom by remember { mutableStateOf<Rect?>(null) }
    var coverOpen by remember { mutableStateOf(false) }
    val blur by androidx.compose.animation.core.animateDpAsState(
        if (coverOpen) 18.dp else 0.dp, androidx.compose.animation.core.tween(320), label = "coverBlur",
    )
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val copiedText = stringResource(R.string.m_title_copied)
    val copyTitle: () -> Unit = {
        clipboard.setText(androidx.compose.ui.text.AnnotatedString(manga.title))
        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
        scope.launch { snackbar.currentSnackbarData?.dismiss(); snackbar.showSnackbar(copiedText) }
    }
    androidx.activity.compose.BackHandler(coverOpen) { coverOpen = false }

    var confirmDelete by remember { mutableStateOf(false) }
    val downloadUnread = { MangaGraph.downloads.enqueue(manga, manga.chapters.filterNot { it.read }) }
    // Три постійні елементи перед розділами — шапка, опис та заголовок списку.
    var topBarHeight by remember { mutableIntStateOf(0) }
    val jumpToChapter: (() -> Unit)? = if (next != null && started) ({
        val index = chapters.indexOfFirst { it.url == next.url }
        if (index >= 0) scope.launch {
            val target = index + 3
            // Не створюємо сотню проміжних рядків заради переходу на інший кінець списку.
            if (kotlin.math.abs(target - list.firstVisibleItemIndex) <= list.layoutInfo.visibleItemsInfo.size) {
                list.animateScrollToItem(target, -topBarHeight)
            } else {
                list.scrollToItem(target, -topBarHeight)
            }
        }
    }) else null
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize()) {
        Scaffold(
            modifier = if (blur > 0.dp) Modifier.blur(blur) else Modifier,
            topBar = {
                Row(
                    Modifier.fillMaxWidth().onSizeChanged { topBarHeight = it.height }.background(barColor)
                        .windowInsetsPadding(TopAppBarDefaults.windowInsets).heightIn(min = 56.dp)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val icon = colors.detailIcon()
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), icon)
                    }
                    val toTop = stringResource(R.string.m_back_to_top)
                    Row(
                        Modifier.weight(1f).graphicsLayer { alpha = titleAlpha.value }
                            .then(if (solid) Modifier.combinedClickable(
                                onClickLabel = toTop, onClick = { scope.launch { list.scrollToItem(0) } },
                                onLongClickLabel = stringResource(R.string.copy), onLongClick = copyTitle,
                            ) else Modifier.clearAndSetSemantics {})
                            .heightIn(min = 48.dp).padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(manga.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            source?.let {
                                Text(it.name, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Icon(Icons.Filled.KeyboardArrowUp, null, Modifier.padding(start = 4.dp).size(20.dp))
                    }
                    if (compact && canRead && solid) {
                        IconButton(onClick = readNext) { Icon(Icons.Filled.PlayArrow, readText, icon, colors.primary) }
                    }
                    ChapterBell(
                        manga, canSubscribe = source != null && links.isEmpty() && (loadedChapters || manga.chapters.isNotEmpty()),
                        snackbar = snackbar,
                    )
                    IconButton(onClick = { scope.launch { refresh(force = true) } }, enabled = source != null && !refreshing) {
                        if (refreshing) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Filled.Refresh, stringResource(R.string.m_refresh), icon)
                    }
                    IconButton(onClick = { menu = true }) {
                        Icon(Icons.Filled.MoreVert, stringResource(R.string.actions), icon)
                    }
                }
            },
            bottomBar = {
                if (canRead && !compact) ReadBar(started, next.name, readNext, jumpToChapter)
            },
            snackbarHost = {
                SnackbarHost(snackbar) { data ->
                    val notice = data.visuals as? ChapterNotice
                    if (notice != null) ChapterNoticeCard(notice, data::dismiss) else Snackbar(data)
                }
            },
        ) { padding ->
            // Шапка рухається зі списком і розтягується при пружному прокручуванні.
            HeaderBackdrop(
                cover,
                Modifier.fillMaxWidth().layout { m, c ->
                    val first = list.firstVisibleItemIndex == 0 && headerH > 0
                    val h = (headerH + rubber.pullDown.toInt()).coerceAtLeast(1)
                    val p = m.measure(Constraints.fixed(c.maxWidth, h))
                    layout(c.maxWidth, h) { if (first) p.place(0, -list.firstVisibleItemScrollOffset) }
                },
            )
            CompositionLocalProvider(LocalOverscrollFactory provides rubberFactory) {
                Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                    contentAlignment = Alignment.TopCenter) {
                    LazyColumn(
                        state = list,
                        contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 8.dp),
                        modifier = Modifier.widthIn(max = 760.dp).fillMaxSize(),
                    ) {
                        item(key = "header") {
                            Header(
                                manga, cover, source?.name, topInset = padding.calculateTopPadding(),
                                modifier = Modifier.onSizeChanged { headerH = it.height },
                                onCover = { coverFrom = it; coverOpen = true },
                                onCopyTitle = copyTitle,
                            )
                        }
                        item(key = "details") {
                            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                                TitleActions(
                                    manga, source != null, if (compact && canRead) readText else null,
                                    onRead = readNext, onDownload = downloadUnread,
                                )
                                About(manga)
                                if (source == null && loadedExt) {
                                    Text(stringResource(R.string.m_source_missing, manga.sourceId.toString()),
                                        color = colors.error, modifier = Modifier.padding(top = 12.dp))
                                }
                            }
                        }
                        item(key = "chapters_head") {
                            Column(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 6.dp, start = 18.dp, end = 8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        if (chapterCount == 0) stringResource(R.string.m_chapters_title) else chaptersText(chapterCount),
                                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f).semantics { heading() },
                                    )
                                    if (jumpToChapter != null && (compact || !canRead)) {
                                        IconButton(onClick = jumpToChapter) {
                                            Icon(Icons.Filled.MyLocation, stringResource(R.string.m_locate_chapter))
                                        }
                                    }
                                    if (chapterCount > 1) {
                                        TextButton(onClick = { ascending = !ascending }, contentPadding = PaddingValues(horizontal = 10.dp)) {
                                            Icon(if (ascending) Icons.Filled.ArrowUpward else Icons.Filled.ArrowDownward,
                                                stringResource(R.string.sorting), Modifier.size(17.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(stringResource(if (ascending) R.string.m_oldest_first else R.string.m_newest_first),
                                                style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                                if (links.isNotEmpty()) {
                                    Text(
                                        stringResource(R.string.m_publisher_hint), color = colors.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(end = 10.dp, bottom = 6.dp),
                                    )
                                } else if (chapterCount == 0 && loadedChapters && !refreshing && error == null && source is HttpSource) {
                                    Text(stringResource(R.string.m_chapters_empty), style = MaterialTheme.typography.bodyMedium,
                                        color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                                    TextButton(onClick = {
                                        runCatching { onWebView(source.getMangaUrl(manga.toSManga()), source.id) }
                                            .onFailure { error = errorText(it) }
                                    }) { Text(stringResource(R.string.m_webview)) }
                                }
                                error?.let {
                                    Text(stringResource(R.string.m_error, it), color = colors.error,
                                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 4.dp))
                                }
                            }
                        }
                        itemsIndexed(links, key = { _, link -> link.url.toString() }) { index, link ->
                            PublisherRow(link, first = index == 0, last = index == links.lastIndex) {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(link.url.toString()))
                                    .addCategory(Intent.CATEGORY_BROWSABLE)
                                runCatching { context.startActivity(intent) }.onFailure {
                                    scope.launch { snackbar.showSnackbar(context.getString(R.string.m_link_failed)) }
                                }
                            }
                        }
                        itemsIndexed(chapters, key = { _, c -> c.url }) { index, c ->
                            val key = remember(manga.id, c.url) { "${manga.id}/${c.key}" }
                            ChapterRow(
                                c, first = index == 0, last = index == chapters.lastIndex,
                                current = started && c.url == next?.url && !c.read,
                                hasSource = source != null,
                                downloaded = key in downloaded,
                                task = queuedKeys[key],
                                onClick = { onRead(manga.id, c.url) },
                                onLongClick = { chapterMenu = c },
                                onDownload = {
                                    when {
                                        key in downloaded -> MangaGraph.downloads.delete(manga.id, listOf(c.url))
                                        queuedKeys[key] != null -> MangaGraph.downloads.cancel(manga.id, c.url)
                                        else -> MangaGraph.downloads.enqueue(manga, listOf(c))
                                    }
                                },
                                menuOpen = chapterMenu == c,
                                onMenuDismiss = { chapterMenu = null },
                                onMarkRead = { read ->
                                    chapterMenu = null
                                    MangaGraph.library.setRead(manga.id, setOf(c.url), read)
                                },
                                onMarkPrevious = {
                                    chapterMenu = null
                                    // Попередні визначаємо за порядком джерела незалежно від сортування.
                                    val idx = manga.chapters.indexOfFirst { it.url == c.url }
                                    MangaGraph.library.setRead(manga.id, manga.chapters.drop(idx + 1).map { it.url }.toSet(), true)
                                },
                            )
                        }
                    }
                }
            }
        }
        if (menu) {
            MangaActionsSheet(
                manga, hasSource = source != null,
                downloadedCount = remember(downloaded, manga.id) { downloaded.count { it.startsWith("${manga.id}/") } },
                onCollection = { menu = false; addToList = true },
                onMarkRead = {
                    menu = false
                    MangaGraph.library.setRead(manga.id, manga.chapters.map { it.url }.toSet(), true)
                },
                onDownloadUnread = { menu = false; downloadUnread() },
                onDownloadAll = { menu = false; MangaGraph.downloads.enqueue(manga, manga.chapters) },
                onDelete = { menu = false; confirmDelete = true },
                onMigrate = { menu = false; onMigrate(manga.id) },
                onWebView = if (source is HttpSource) ({
                    menu = false
                    runCatching { onWebView(source.getMangaUrl(manga.toSManga()), source.id) }
                }) else null,
                onBrowser = if (source is HttpSource) ({
                    menu = false
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(source.getMangaUrl(manga.toSManga()))))
                    }
                }) else null,
                onDismiss = { menu = false },
            )
        }
        if (confirmDelete) {
            AlertDialog(
                onDismissRequest = { confirmDelete = false },
                title = { Text(stringResource(R.string.m_delete_downloads)) },
                text = { Text(stringResource(R.string.m_delete_downloads_confirm, manga.title)) },
                dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
                confirmButton = {
                    TextButton(onClick = { confirmDelete = false; MangaGraph.downloads.deleteManga(manga.id) }) {
                        Text(stringResource(R.string.delete), color = colors.error)
                    }
                },
            )
        }
        if (addToList) AddToMangaListSheet(manga.id) { addToList = false }
        coverFrom?.let { from ->
            CoverViewer(
                url = manga.thumbnail, sourceId = manga.sourceId, from = from, open = coverOpen,
                onClose = { coverOpen = false }, onClosed = { coverFrom = null },
            )
        }
    }
}

/**
 * Ряд кнопок під шапкою ("До бібліотеки", "Завантажити непрочитані", в альбомній орієнтації ще й "Продовжити").
 * Коли всі підписи вміщаються в рівні частки, кнопки однакові. Інакше кожна бере ширину за своїм вмістом,
 * а вільне місце ділимо порівну: довгий переклад ("Завантажити непрочитані", "Dans la bibliothèque") не обрізається
 * й не переноситься. Забракне місця й так (вузький екран, великий шрифт у системі) — ширини пропорційні вмісту,
 * а підписи трохи зменшуються ([FitLabel]). Кнопка з layoutId [Truncatable] не просить більше за рівну частку.
 */
@Composable
private fun ActionRow(modifier: Modifier = Modifier, gap: Dp = 10.dp, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val n = measurables.size
        val gapPx = gap.roundToPx()
        val total = (constraints.maxWidth - gapPx * (n - 1)).coerceAtLeast(0)
        val share = if (n == 0) 0 else total / n
        // Після зменшення шрифту BasicText(autoSize) повідомляє вже меншу природну ширину (Compose 1.8). Це не шкодить:
        // тоді сума потреб не більша за ширину ряду, а шрифт при наступному вимірюванні може лише зрости назад
        val needs = measurables.map {
            val need = it.maxIntrinsicWidth(Constraints.Infinity)
            if (it.layoutId == Truncatable) minOf(need, share) else need
        }
        val sum = needs.sum()
        // За великого системного шрифту даємо кожній дії цілий рядок.
        val stacked = sum > total * 1.14f
        val equal = needs.all { it <= share }
        val widths = IntArray(n) { i ->
            when {
                stacked -> constraints.maxWidth
                equal -> share
                sum <= total -> needs[i] + (total - sum) / n
                else -> (needs[i].toLong() * total / sum).toInt()
            }
        }
        // Залишок від округлення — останній кнопці, щоб ряд доходив рівно до краю
        if (!stacked && n > 0) widths[n - 1] += total - widths.sum()
        val placeables = measurables.mapIndexed { i, m ->
            m.measure(Constraints(minWidth = widths[i], maxWidth = widths[i], maxHeight = constraints.maxHeight))
        }
        val height = if (stacked) placeables.sumOf { it.height } + (n - 1) * gapPx
            else placeables.maxOfOrNull { it.height } ?: 0
        layout(constraints.maxWidth, height.coerceIn(constraints.minHeight, constraints.maxHeight)) {
            var offset = 0
            placeables.forEach { p ->
                if (stacked) p.placeRelative(0, offset) else p.placeRelative(offset, (height - p.height) / 2)
                offset += (if (stacked) p.height else p.width) + gapPx
            }
        }
    }
}

/** layoutId кнопки в [ActionRow], чий підпис можна обрізати: назва розділу в "Продовжити" буває будь-якої довжини. */
private object Truncatable

/**
 * Підпис кнопки в один рядок, за великого системного шрифту — у два. Коли місця забракне, шрифт трохи зменшується (до 11 sp),
 * і лише тоді підпис обрізається "…". Колір і стиль — як у звичайного Text у кнопці.
 */
@Composable
private fun FitLabel(text: String) {
    val style = LocalTextStyle.current
    val color = style.color.takeOrElse { LocalContentColor.current }
    val max = style.fontSize.takeOrElse { 14.sp }
    val autoSize = remember(max) { TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = max, stepSize = 0.5.sp) }
    BasicText(text, style = style.copy(color = color), maxLines = if (LocalDensity.current.fontScale > 1.45f) 2 else 1, overflow = TextOverflow.Ellipsis, autoSize = autoSize)
}

internal fun ColorScheme.detailIcon() =
    Modifier.size(38.dp).background(surface.copy(alpha = .80f), CircleShape).padding(8.dp)

@Composable
private fun TitleActions(
    manga: MangaEntry,
    hasSource: Boolean,
    readText: String?,
    onRead: () -> Unit,
    onDownload: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    val pad = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
    ActionRow(Modifier.fillMaxWidth()) {
        FilledTonalButton(
            onClick = { MangaGraph.library.setFavorite(manga.id, !manga.favorite) },
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = if (manga.favorite) colors.primaryContainer else colors.surfaceContainerHigh,
                contentColor = if (manga.favorite) colors.onPrimaryContainer else colors.onSurface,
            ),
            shape = shape, contentPadding = pad, modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Icon(if (manga.favorite) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder, null, Modifier.size(19.dp))
            Spacer(Modifier.width(6.dp))
            FitLabel(stringResource(if (manga.favorite) R.string.m_in_library else R.string.m_add_library))
        }
        FilledTonalButton(
            onClick = onDownload, enabled = hasSource && manga.unread > 0,
            colors = ButtonDefaults.filledTonalButtonColors(containerColor = colors.surfaceContainerHigh, contentColor = colors.onSurface),
            shape = shape, contentPadding = pad, modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Icon(Icons.Filled.Download, null, Modifier.size(19.dp))
            Spacer(Modifier.width(6.dp))
            FitLabel(stringResource(R.string.m_download_unread))
        }
        if (readText != null) {
            Button(
                onClick = onRead, shape = shape, contentPadding = pad,
                modifier = Modifier.layoutId(Truncatable).heightIn(min = 48.dp),
            ) {
                Icon(Icons.Filled.PlayArrow, null, Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text(readText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ReadBar(started: Boolean, chapter: String, onClick: () -> Unit, onLocate: (() -> Unit)?) {
    val colors = MaterialTheme.colorScheme
    val bg = colors.background
    val shape = RoundedCornerShape(20.dp)
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(16.dp).background(Brush.verticalGradient(listOf(bg.copy(alpha = 0f), bg))))
        // Непрозора частина панелі перехоплює дотики, щоб не відкрити розділ під нею.
        Surface(color = bg, modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.navigationBarsPadding(), contentAlignment = Alignment.Center) {
                Row(
                    Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        onClick = onClick, shape = shape, color = colors.primary, contentColor = colors.onPrimary,
                        modifier = Modifier.weight(1f).heightIn(min = 64.dp),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(Icons.Filled.PlayArrow, null, Modifier.size(36.dp)
                                .background(colors.onPrimary.copy(alpha = .12f), CircleShape).padding(5.dp))
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(if (started) R.string.continue_reading else R.string.m_start_reading),
                                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(chapter, style = MaterialTheme.typography.bodySmall, color = colors.onPrimary.copy(alpha = .85f),
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    if (onLocate != null) {
                        Surface(
                            onClick = onLocate, shape = shape, color = colors.surfaceContainerHigh,
                            modifier = Modifier.width(60.dp).fillMaxHeight(),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.MyLocation, stringResource(R.string.m_locate_chapter), tint = colors.primary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeaderBackdrop(cover: ImageBitmap?, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val bg = colors.background
    // Збільшена мініатюра дає м’яке тло без розмиття великого шару під час прокручування.
    val tint by produceState<ImageBitmap?>(null, cover) {
        value = cover?.let {
            withContext(Dispatchers.Default) {
                val h = (10f * it.height / it.width).toInt().coerceIn(1, 32)
                BitmapCompat.createScaledBitmap(it.asAndroidBitmap(), 10, h, null, false).asImageBitmap()
            }
        }
    }
    Box(modifier.background(colors.primary.copy(alpha = .20f))) {
        tint?.let { Image(it, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop, alpha = .42f) }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            0f to bg.copy(alpha = .38f),
            .34f to bg.copy(alpha = .56f),
            .75f to bg.copy(alpha = .90f),
            1f to bg,
        )))
    }
}

// Деякі джерела додають окремий рядок з оцінкою перед описом.
private val ratingLine = Regex("""^★{1,5}[☆★]*[ \t]+(\d{1,2}(?:[.,]\d+)?(?:[ \t]+\([\d ,.]+\))?)[ \t]*(?:\r?\n|$)""")

@Composable
private fun Header(
    manga: MangaEntry,
    cover: ImageBitmap?,
    sourceName: String?,
    topInset: Dp,
    modifier: Modifier,
    onCover: (Rect) -> Unit,
    onCopyTitle: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    var coverBounds by remember { mutableStateOf(Rect.Zero) }
    var titleExpanded by rememberSaveable { mutableStateOf(false) }
    val rating = remember(manga.description) { ratingLine.find(manga.description.orEmpty().trim())?.groupValues?.get(1) }
    val people = listOfNotNull(manga.author, manga.artist).filter { it.isNotBlank() }.distinct()
    BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = topInset + 12.dp, bottom = 22.dp)) {
        val coverWidth = (maxWidth * .335f).coerceIn(82.dp, 148.dp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically) {
            val poster = Modifier.width(coverWidth).aspectRatio(.70f).shadow(12.dp, shape).clip(shape)
                .border(1.dp, colors.onSurface.copy(alpha = .14f), shape)
            val coverAction = if (manga.thumbnail.isNullOrBlank()) Modifier else {
                val coverLabel = stringResource(R.string.m_view_cover)
                Modifier.onGloballyPositioned { coverBounds = it.boundsInRoot() }
                    .semantics { contentDescription = coverLabel }
                    .clickable(role = Role.Button) { onCover(coverBounds) }
            }
            Box(poster.then(coverAction).background(colors.surfaceContainerHigh), contentAlignment = Alignment.Center) {
                if (cover != null) Image(cover, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                else Icon(Icons.AutoMirrored.Filled.MenuBook, null, Modifier.size(44.dp), colors.primary)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        Modifier.background(colors.primaryContainer, CircleShape).padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(Modifier.size(6.dp).background(colors.onPrimaryContainer, CircleShape))
                        Text(stringResource(statusLabel(manga.status)), color = colors.onPrimaryContainer,
                            style = MaterialTheme.typography.labelMedium)
                    }
                    if (rating != null) {
                        Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Star, null, Modifier.size(16.dp), colors.primary)
                            Spacer(Modifier.width(4.dp))
                            Text(rating, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Text(
                    manga.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                    lineHeight = 26.sp, maxLines = if (titleExpanded) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() }.combinedClickable(
                        onClick = { titleExpanded = !titleExpanded }, onLongClickLabel = stringResource(R.string.copy),
                        onLongClick = onCopyTitle,
                    ),
                )
                if (people.isNotEmpty()) {
                    Text(people.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
                if (sourceName != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Language, null, Modifier.size(15.dp), colors.onSurfaceVariant)
                        Text(sourceName, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                    }
                }
                if (manga.chapters.isNotEmpty()) {
                    val total = manga.chapters.size
                    val read = total - manga.unread
                    val progress = read.toFloat() / total
                    val summary = stringResource(R.string.m_chapters_read, read, total)
                    Column(Modifier.padding(top = 4.dp).clearAndSetSemantics { contentDescription = summary }) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("$read / $total", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                            Text("${(progress * 100).toInt()}%", style = MaterialTheme.typography.labelMedium,
                                color = colors.primary, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(6.dp))
                        Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(colors.primary.copy(alpha = .16f))) {
                            Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(colors.primary, CircleShape))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun About(manga: MangaEntry) {
    val colors = MaterialTheme.colorScheme
    val description = remember(manga.description) {
        manga.description.orEmpty().trim().replaceFirst(ratingLine, "").trimStart()
    }
    if (description.isEmpty() && manga.genres.isEmpty()) return
    var expanded by rememberSaveable { mutableStateOf(false) }
    var clipped by remember(description) { mutableStateOf(false) }
    val extra = (manga.genres.size - 4).coerceAtLeast(0)
    val toggle = expanded || clipped || extra > 0
    val toggleLabel = stringResource(if (expanded) R.string.m_show_less else R.string.m_show_more)
    Column(
        Modifier.fillMaxWidth().padding(top = 16.dp).animateContentSize()
            .then(if (toggle) Modifier.clickable(onClickLabel = toggleLabel) { expanded = !expanded } else Modifier),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (description.isNotEmpty()) {
            Row {
                Text(
                    description, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                    maxLines = if (expanded) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis,
                    onTextLayout = { if (!expanded) clipped = it.hasVisualOverflow },
                )
                if (toggle) {
                    Icon(if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null,
                        Modifier.padding(start = 8.dp).size(24.dp), colors.primary)
                }
            }
        }
        if (manga.genres.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (genre in if (expanded) manga.genres else manga.genres.take(4)) {
                    Text(genre, Modifier.background(colors.surfaceContainerHigh, CircleShape)
                        .padding(horizontal = 10.dp, vertical = 5.dp), color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium)
                }
                if (!expanded && extra > 0) {
                    Text("+$extra", Modifier.background(colors.primary.copy(alpha = .12f), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 5.dp), color = colors.primary,
                        style = MaterialTheme.typography.labelMedium)
                } else if (expanded && description.isEmpty()) {
                    Icon(Icons.Filled.ExpandLess, null, tint = colors.primary)
                }
            }
        }
    }
}

@Composable
private fun PublisherRow(link: PublisherChapter, first: Boolean, last: Boolean, open: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val top = if (first) 20.dp else 0.dp
    val bottom = if (last) 20.dp else 0.dp
    val host = link.url.host
    val publisher = if (host == "mangaplus.shueisha.co.jp") "MANGA Plus" else host
    val number = link.number?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.m_publisher_chapter, it) }
    val title = listOfNotNull(number, link.title?.takeIf { it.isNotBlank() }).joinToString(" · ")
    Column(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth()
            .clip(RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom))
            .background(colors.surfaceContainerLow)
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.m_open_site), onClick = open),
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 70.dp).padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(title.ifEmpty { publisher }, style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val date = if (link.date > 0) DateFormat.getDateInstance(DateFormat.MEDIUM, L.locale).format(Date(link.date)) else null
                Text(listOfNotNull(publisher, date).joinToString(" · "), Modifier.padding(top = 2.dp),
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(20.dp), tint = colors.primary)
        }
        if (!last) HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = colors.outlineVariant.copy(alpha = .45f))
    }
}

@Composable
private fun ChapterRow(
    c: ChapterEntry,
    first: Boolean,
    last: Boolean,
    current: Boolean,
    hasSource: Boolean,
    downloaded: Boolean,
    task: com.pylypchuk.simba.manga.MangaDownloads.Task?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDownload: () -> Unit,
    menuOpen: Boolean,
    onMenuDismiss: () -> Unit,
    onMarkRead: (Boolean) -> Unit,
    onMarkPrevious: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val top = if (first) 20.dp else 0.dp
    val bottom = if (last) 20.dp else 0.dp
    val shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
    val ink = when {
        current -> colors.primary
        c.read -> colors.onSurfaceVariant
        else -> colors.onSurface
    }
    Box(Modifier.padding(horizontal = 16.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(shape)
                .background(if (current) colors.primary.copy(alpha = .12f) else colors.surfaceContainerLow)
                .combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = stringResource(R.string.actions))
                .heightIn(min = 70.dp).padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (current || c.read) {
                Icon(if (current) Icons.Filled.PlayArrow else Icons.Filled.Check,
                    if (current) stringResource(R.string.continue_reading) else null, Modifier.size(18.dp), ink)
                Spacer(Modifier.width(8.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    c.name, style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (c.read) FontWeight.Normal else FontWeight.SemiBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, color = ink,
                )
                val meta = buildList {
                    if (!c.read && c.lastPage > 0 && c.pages > 0) add(stringResource(R.string.m_page_of, c.lastPage + 1, c.pages))
                    if (c.date > 0) add(DateFormat.getDateInstance(DateFormat.MEDIUM, L.locale).format(Date(c.date)))
                    c.scanlator?.takeIf { it.isNotBlank() }?.let { add(it) }
                }.joinToString(" · ")
                if (meta.isNotEmpty()) {
                    Text(meta, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodySmall, maxLines = 2,
                        overflow = TextOverflow.Ellipsis, color = colors.onSurfaceVariant)
                }
            }
            val cancel = stringResource(R.string.cancel)
            IconButton(onClick = onDownload, enabled = hasSource || downloaded || task != null) {
                when {
                    downloaded -> Icon(Icons.Filled.DownloadDone,
                        stringResource(R.string.m_downloaded) + " · " + stringResource(R.string.delete),
                        Modifier.size(34.dp).background(colors.primary.copy(alpha = .12f), CircleShape).padding(7.dp), colors.primary)
                    task != null && task.error == null -> Box(
                        Modifier.semantics { contentDescription = cancel }, contentAlignment = Alignment.Center,
                    ) {
                        if (task.total > 0) {
                            CircularProgressIndicator(progress = { task.done.toFloat() / task.total }, Modifier.size(24.dp), strokeWidth = 2.dp)
                        } else {
                            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                        }
                        Icon(Icons.Filled.Close, null, Modifier.size(14.dp), colors.primary)
                    }
                    task?.error != null -> Icon(Icons.Filled.ErrorOutline, "${task.error} · $cancel", tint = colors.error)
                    else -> Icon(Icons.Filled.Download, stringResource(R.string.m_download), Modifier.size(22.dp),
                        tint = if (hasSource) colors.onSurfaceVariant else LocalContentColor.current)
                }
            }
        }
        if (!last) {
            HorizontalDivider(Modifier.align(Alignment.BottomCenter).padding(horizontal = 14.dp),
                color = colors.outlineVariant.copy(alpha = .50f))
        }
        DropdownMenu(menuOpen, onDismissRequest = onMenuDismiss) {
            DropdownMenuItem(
                text = { Text(stringResource(if (c.read) R.string.m_mark_unread else R.string.m_mark_read)) },
                leadingIcon = { Icon(Icons.Filled.CheckCircle, null) },
                onClick = { onMarkRead(!c.read) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.m_mark_prev_read)) },
                leadingIcon = { Icon(Icons.AutoMirrored.Filled.MenuBook, null) },
                onClick = onMarkPrevious,
            )
        }
    }
}
