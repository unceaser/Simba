@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)

package com.pylypchuk.simba.ui.manga

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.takeOrElse
import com.pylypchuk.simba.L
import com.pylypchuk.simba.R
import com.pylypchuk.simba.manga.ChapterEntry
import com.pylypchuk.simba.manga.Extensions
import com.pylypchuk.simba.manga.MangaEntry
import com.pylypchuk.simba.manga.MangaGraph
import com.pylypchuk.simba.manga.RemoteImage
import com.pylypchuk.simba.manga.mangaKey
import com.pylypchuk.simba.manga.toSChapter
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
    var error by remember { mutableStateOf<String?>(null) }
    var ascending by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var chapterMenu by remember { mutableStateOf<ChapterEntry?>(null) }
    var addToList by remember { mutableStateOf(false) }

    suspend fun refresh(force: Boolean) {
        val src = source ?: return
        if (!force && manga.initialized && manga.chapters.isNotEmpty()) return
        refreshing = true
        error = null
        try {
            val cur = MangaGraph.library.get(mangaId) ?: return
            val upd = withContext(Dispatchers.IO) {
                src.getMangaUpdate(cur.toSManga(), cur.chapters.map { it.toSChapter() }, fetchDetails = true, fetchChapters = true)
            }
            MangaGraph.library.applyDetails(mangaId, upd.manga)
            MangaGraph.library.applyChapters(mangaId, upd.chapters)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            error = errorText(e)
        } finally {
            refreshing = false
        }
    }
    LaunchedEffect(source) { refresh(force = false) }

    val chapters = remember(manga.chapters, ascending) { if (ascending) manga.chapters.reversed() else manga.chapters }
    val queuedKeys = remember(queue) { queue.associateBy { it.key } }
    val next = manga.nextChapter
    // "Почати читати" можна, якщо є джерело або розділ уже завантажено
    val canRead = next != null && (source != null || "${manga.id}/${mangaKey(next.url)}" in downloaded)
    val readText = when {
        next == null -> ""
        manga.started -> stringResource(R.string.m_continue, next.name)
        else -> stringResource(R.string.m_start_reading)
    }
    val readNext: () -> Unit = { next?.let { onRead(manga.id, it.url) } }
    // Телефон в альбомній орієнтації: висоти мало, і смуга внизу сховала б кнопки під шапкою. Тоді кнопка
    // читання стає в один ряд із "До бібліотеки" й "Завантажити", а коли шапка відʼїде — ▶ у верхній панелі
    val compact = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 520
    val list = rememberLazyListState()
    // Над шапкою панель прозора; коли шапка відʼїхала — панель набуває кольору й показує назву
    val density = androidx.compose.ui.platform.LocalDensity.current
    val solid by remember {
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
    var headerH by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    // Перегляд обкладинки на весь екран
    var coverFrom by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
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

    Box(Modifier.fillMaxSize()) {
    Box(Modifier.fillMaxSize().then(if (blur > 0.dp) Modifier.blur(blur) else Modifier)) {

    Scaffold(
        topBar = {
            MangaTopBar(manga.title, onBack, subtitle = source?.name, container = barColor, titleAlpha = { titleAlpha.value }) {
                if (compact && canRead && solid) {
                    IconButton(onClick = readNext) { Icon(Icons.Filled.PlayArrow, readText, tint = MaterialTheme.colorScheme.primary) }
                }
                IconButton(onClick = { scope.launch { refresh(force = true) } }, enabled = source != null && !refreshing) {
                    Icon(Icons.Filled.Refresh, stringResource(R.string.m_refresh))
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, null) }
                    DropdownMenu(menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.m_download_unread)) }, onClick = {
                            menu = false
                            MangaGraph.downloads.enqueue(manga, manga.chapters.filter { !it.read })
                        })
                        DropdownMenuItem(text = { Text(stringResource(R.string.m_download_all)) }, onClick = {
                            menu = false
                            MangaGraph.downloads.enqueue(manga, manga.chapters)
                        })
                        DropdownMenuItem(text = { Text(stringResource(R.string.m_delete_downloads)) }, onClick = {
                            menu = false
                            MangaGraph.downloads.deleteManga(manga.id)
                        })
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.m_add_to_list)) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, null) },
                            onClick = {
                                menu = false
                                addToList = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.m_migrate)) },
                            leadingIcon = { Icon(Icons.Filled.SwapHoriz, null) },
                            onClick = {
                                menu = false
                                onMigrate(manga.id)
                            },
                        )
                        DropdownMenuItem(text = { Text(stringResource(R.string.m_mark_all_read)) }, onClick = {
                            menu = false
                            MangaGraph.library.setRead(manga.id, manga.chapters.map { it.url }.toSet(), true)
                        })
                        if (source is HttpSource) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.m_webview)) },
                                leadingIcon = { Icon(Icons.Filled.Language, null) },
                                onClick = {
                                    menu = false
                                    runCatching { onWebView(source.getMangaUrl(manga.toSManga()), source.id) }
                                },
                            )
                            DropdownMenuItem(text = { Text(stringResource(R.string.m_open_site)) }, onClick = {
                                menu = false
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(source.getMangaUrl(manga.toSManga()))))
                                }
                            })
                        }
                    }
                }
            }
        },
        bottomBar = { if (canRead && !compact) ReadBar(readText, readNext) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        // Тло шапки — окремий шар позаду списку: їде разом зі шапкою, а коли список тягнуть униз,
        // розтягується на всю висоту (обкладинка трохи збільшується), тож згори не лишається порожнечі
        HeaderBackdrop(
            manga,
            Modifier.fillMaxWidth().layout { m, c ->
                val first = list.firstVisibleItemIndex == 0 && headerH > 0
                val pull = rubber.pullDown.toInt()
                val h = (headerH + pull).coerceAtLeast(1)
                val p = m.measure(androidx.compose.ui.unit.Constraints.fixed(c.maxWidth, h))
                layout(c.maxWidth, h) { if (first) p.place(0, -list.firstVisibleItemScrollOffset) }
            },
        )
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.LocalOverscrollFactory provides rubberFactory) {
        LazyColumn(
            state = list,
            // Знизу — панель "Почати читати" (або системна панель навігації): останній розділ стає над нею
            contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 8.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "header") {
                Header(
                    manga, source?.name, topInset = padding.calculateTopPadding(),
                    modifier = Modifier.onSizeChanged { headerH = it.height },
                    onCover = { coverFrom = it; coverOpen = true },
                    onCopyTitle = copyTitle,
                )
            }
            item(key = "actions") {
                // Стандартні 24 dp з боків забирали місце в підписів; вміст кнопки однаково стоїть посередині
                val pad = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ActionRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    if (manga.favorite) {
                        FilledTonalButton(onClick = { MangaGraph.library.setFavorite(manga.id, false) }, contentPadding = pad) {
                            Icon(Icons.Filled.Bookmark, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            FitLabel(stringResource(R.string.m_in_library))
                        }
                    } else {
                        OutlinedButton(onClick = { MangaGraph.library.setFavorite(manga.id, true) }, contentPadding = pad) {
                            Icon(Icons.Filled.BookmarkBorder, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            FitLabel(stringResource(R.string.m_add_library))
                        }
                    }
                    OutlinedButton(
                        onClick = { MangaGraph.downloads.enqueue(manga, manga.chapters.filter { !it.read }) },
                        enabled = manga.chapters.isNotEmpty() && source != null,
                        contentPadding = pad,
                    ) {
                        Icon(Icons.Filled.Download, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        FitLabel(stringResource(R.string.m_download_unread))
                    }
                    if (compact && canRead) {
                        Button(
                            onClick = readNext,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            contentPadding = pad,
                            modifier = Modifier.layoutId(Truncatable),
                        ) {
                            Icon(Icons.Filled.PlayArrow, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(readText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            item(key = "about") { About(manga) }
            if (source == null && loadedExt) {
                item(key = "nosource") {
                    Text(
                        stringResource(R.string.m_source_missing, manga.sourceId.toString()),
                        color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp),
                    )
                }
            }
            item(key = "chapters_head") {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (manga.chapters.isEmpty()) stringResource(R.string.m_chapters_title) else chaptersText(manga.chapters.size),
                        style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f),
                    )
                    if (refreshing) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    IconButton(onClick = { ascending = !ascending }) { Icon(Icons.Filled.SwapVert, null) }
                }
            }
            if (error != null) {
                item(key = "error") {
                    Text(
                        stringResource(R.string.m_error, error!!), color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
            }
            items(chapters, key = { it.url }) { c ->
                val key = "${manga.id}/${mangaKey(c.url)}"
                ChapterRow(
                    c,
                    current = c.url == manga.lastChapterUrl,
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
                        // "Попередні" — ті, що вийшли раніше (у списку джерела вони нижче)
                        val idx = manga.chapters.indexOfFirst { it.url == c.url }
                        MangaGraph.library.setRead(manga.id, manga.chapters.drop(idx + 1).map { it.url }.toSet(), true)
                    },
                )
            }
        }
        }
    }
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
        val equal = needs.all { it <= share }
        val widths = IntArray(n) { i ->
            when {
                equal -> share
                sum <= total -> needs[i] + (total - sum) / n
                else -> (needs[i].toLong() * total / sum).toInt()
            }
        }
        // Залишок від округлення — останній кнопці, щоб ряд доходив рівно до краю
        if (n > 0) widths[n - 1] += total - widths.sum()
        val placeables = measurables.mapIndexed { i, m ->
            m.measure(Constraints(minWidth = widths[i], maxWidth = widths[i], maxHeight = constraints.maxHeight))
        }
        val height = (placeables.maxOfOrNull { it.height } ?: 0).coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(constraints.maxWidth, height) {
            var x = 0
            placeables.forEachIndexed { i, p ->
                p.placeRelative(x, (height - p.height) / 2)
                x += widths[i] + gapPx
            }
        }
    }
}

/** layoutId кнопки в [ActionRow], чий підпис можна обрізати: назва розділу в "Продовжити" буває будь-якої довжини. */
private object Truncatable

/**
 * Підпис кнопки в один рядок. Коли місця забракне, шрифт трохи зменшується (до 11 sp),
 * і лише тоді підпис обрізається "…". Колір і стиль — як у звичайного Text у кнопці.
 */
@Composable
private fun FitLabel(text: String) {
    val style = LocalTextStyle.current
    val color = style.color.takeOrElse { LocalContentColor.current }
    val max = style.fontSize.takeOrElse { 14.sp }
    val autoSize = remember(max) { TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = max, stepSize = 0.5.sp) }
    BasicText(text, style = style.copy(color = color), maxLines = 1, overflow = TextOverflow.Ellipsis, autoSize = autoSize)
}

/**
 * "Почати читати" / "Продовжити": закріплена внизу смуга, а не кнопка поверх списку — так вона не закриває
 * значки завантаження розділів. Лише коли висоти досить; в альбомній орієнтації кнопка стоїть у ряду під шапкою.
 */
@Composable
private fun ReadBar(text: String, onClick: () -> Unit) {
    val bg = MaterialTheme.colorScheme.background
    Column(Modifier.fillMaxWidth()) {
        // Список м'яко зникає під смугою, а не обривається рівною лінією. Дотики тут проходять до списку
        Box(Modifier.fillMaxWidth().height(14.dp).background(Brush.verticalGradient(listOf(bg.copy(alpha = 0f), bg))))
        // Surface не пропускає дотики: натискання поруч із кнопкою не відкриє розділ, схований під смугою
        Surface(color = bg, modifier = Modifier.fillMaxWidth()) {
            Box(
                Modifier.navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Button(
                    onClick = onClick,
                    shape = RoundedCornerShape(26.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth().height(52.dp),
                ) {
                    Icon(Icons.Filled.PlayArrow, null)
                    Spacer(Modifier.width(8.dp))
                    Text(text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Тло шапки: приглушена обкладинка, що плавно розчиняється в кольорі сторінки. */
@Composable
private fun HeaderBackdrop(manga: MangaEntry, modifier: Modifier) {
    val bg = MaterialTheme.colorScheme.background
    Box(modifier) {
        Box(Modifier.matchParentSize().background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)))
        RemoteImage(manga.thumbnail, manga.sourceId, Modifier.matchParentSize(), targetW = 400, alpha = 0.28f, placeholder = false)
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(
                    0f to bg.copy(alpha = 0.55f),
                    0.35f to bg.copy(alpha = 0.45f),
                    0.75f to bg.copy(alpha = 0.85f),
                    1f to bg,
                ),
            ),
        )
    }
}

@Composable
private fun Header(
    manga: MangaEntry,
    sourceName: String?,
    topInset: androidx.compose.ui.unit.Dp,
    modifier: Modifier,
    onCover: (androidx.compose.ui.geometry.Rect) -> Unit,
    onCopyTitle: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    var coverBounds by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    Box(modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 16.dp, end = 16.dp, top = topInset + 8.dp, bottom = 16.dp), verticalAlignment = Alignment.Top) {
            RemoteImage(
                manga.thumbnail, manga.sourceId,
                Modifier.width(118.dp).aspectRatio(0.7f)
                    .onGloballyPositioned { coverBounds = it.boundsInRoot() }
                    .shadow(10.dp, RoundedCornerShape(10.dp)).clip(RoundedCornerShape(10.dp))
                    .clickable { onCover(coverBounds) },
                targetW = 400,
            )
            Column(Modifier.padding(start = 16.dp).weight(1f)) {
                // Довге натискання на назву — скопіювати
                Text(
                    manga.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                    maxLines = 4, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.combinedClickable(onClick = {}, onLongClick = onCopyTitle),
                )
                Spacer(Modifier.height(6.dp))
                val people = listOfNotNull(manga.author, manga.artist?.takeIf { it != manga.author }).filter { it.isNotBlank() }
                if (people.isNotEmpty()) {
                    Text(people.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(statusLabel(manga.status)) + (sourceName?.let { " · $it" } ?: ""),
                    style = MaterialTheme.typography.labelMedium, color = accent,
                )
                if (manga.chapters.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${chaptersText(manga.chapters.size)} · ${(manga.progress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
@Composable
private fun About(manga: MangaEntry) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).animateContentSize()) {
        val d = manga.description?.trim().orEmpty()
        if (d.isNotEmpty()) {
            Text(
                d, style = MaterialTheme.typography.bodyMedium,
                maxLines = if (expanded) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable { expanded = !expanded }.padding(vertical = 4.dp),
            )
        }
        if (manga.genres.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                (if (expanded) manga.genres else manga.genres.take(8)).forEach { g ->
                    AssistChip(onClick = { expanded = !expanded }, label = { Text(g, style = MaterialTheme.typography.labelSmall) })
                }
            }
        }
    }
}

@Composable
private fun ChapterRow(
    c: ChapterEntry,
    current: Boolean,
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
    val dim = if (c.read) 0.45f else 1f
    Box {
        Row(
            Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick)
                .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (current && !c.read) {
                        Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.primary))
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        c.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = dim),
                    )
                }
                val meta = buildList {
                    if (c.date > 0) add(DateFormat.getDateInstance(DateFormat.MEDIUM, L.locale).format(Date(c.date)))
                    c.scanlator?.takeIf { it.isNotBlank() }?.let { add(it) }
                    if (!c.read && c.lastPage > 0 && c.pages > 0) add(stringResource(R.string.m_page_of, c.lastPage + 1, c.pages))
                }.joinToString(" · ")
                if (meta.isNotEmpty()) {
                    Text(
                        meta, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = dim),
                    )
                }
            }
            IconButton(onClick = onDownload) {
                when {
                    downloaded -> Icon(Icons.Filled.DownloadDone, stringResource(R.string.m_downloaded), tint = MaterialTheme.colorScheme.primary)
                    task != null && task.error == null -> Box(contentAlignment = Alignment.Center) {
                        if (task.total > 0) {
                            CircularProgressIndicator(progress = { task.done.toFloat() / task.total }, Modifier.size(22.dp), strokeWidth = 2.dp)
                        } else {
                            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                        }
                    }
                    task?.error != null -> Icon(Icons.Filled.Refresh, null, tint = MaterialTheme.colorScheme.error)
                    else -> Icon(Icons.Filled.Download, stringResource(R.string.m_download), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
                }
            }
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

@Suppress("unused")
@Composable
private fun Pill(text: String) {
    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Text(text, Modifier.padding(horizontal = 10.dp, vertical = 4.dp), style = MaterialTheme.typography.labelSmall)
    }
}
