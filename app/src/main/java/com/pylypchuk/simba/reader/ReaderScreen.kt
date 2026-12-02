@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.pylypchuk.simba.reader

import android.graphics.Typeface
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.toArgb
import com.pylypchuk.simba.data.TurnStyle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Toc
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Pageview
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.ui.res.stringResource
import com.pylypchuk.simba.Graph
import com.pylypchuk.simba.L
import com.pylypchuk.simba.R
import com.pylypchuk.simba.UserActivity
import com.pylypchuk.simba.VolumeKeys
import com.pylypchuk.simba.book.BookContent
import com.pylypchuk.simba.data.PageMode
import com.pylypchuk.simba.data.Position
import com.pylypchuk.simba.data.Quote
import com.pylypchuk.simba.data.ReaderSettings
import com.pylypchuk.simba.ui.components.CatLogo
import com.pylypchuk.simba.ui.theme.simbaColorScheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Міст між зовнішніми елементами керування (повзунок, зміст, кнопки гучності) і пейджером. */
class ReaderNav {
    var jump: (Int) -> Unit = {}
    var step: (Int) -> Unit = {}
}

enum class ReaderSheet { NONE, SETTINGS, TOC, BOOKMARKS, QUOTES, SEARCH, SLEEP }

/** Панелі й діалоги читалки беруть темну або світлу палітру відповідно до теми читання. */
@Composable
fun ReaderScreen(bookId: String, jumpTo: Position? = null, onBack: () -> Unit) {
    val settings by Graph.settings.reader.collectAsState()
    val app by Graph.settings.app.collectAsState()
    MaterialTheme(colorScheme = simbaColorScheme(settings.theme().dark, app.darkStyle), typography = MaterialTheme.typography) {
        ReaderScreenBody(bookId, jumpTo, onBack)
    }
}

@Composable
private fun ReaderScreenBody(bookId: String, jumpTo: Position?, onBack: () -> Unit) {
    val controller = remember(bookId) { ReaderController(bookId, jumpTo) }
    DisposableEffect(controller) { onDispose { controller.dispose() } }
    // Сесія читання: починається, коли екран на передньому плані, закінчується при згортанні/виході
    LifecycleResumeEffect(controller) {
        controller.onResume()
        onPauseOrDispose { controller.onPause() }
    }
    LaunchedEffect(controller) { snapshotFlow { UserActivity.last }.collect { controller.onUserActivity() } }

    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current
    val settings by Graph.settings.reader.collectAsState()
    val fonts by Graph.fonts.fonts.collectAsState()
    val typeface = remember(settings.fontId, fonts) { Graph.fonts.typeface(settings.fontId) }
    val theme = settings.theme()
    val bg = Color(theme.bg)
    val fg = Color(theme.fg)
    val headingColor = Color(theme.heading)

    var menuVisible by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf(ReaderSheet.NONE) }
    var gotoDialog by remember { mutableStateOf(false) }
    var selection by remember { mutableStateOf<SelRange?>(null) }
    var selectedQuote by remember { mutableStateOf<Quote?>(null) }
    var bottomBarPx by remember { mutableIntStateOf(0) }
    val nav = remember { ReaderNav() }

    fun clearSelection() {
        selection = null
        selectedQuote = null
    }

    val sleep = rememberSleepTimer(
        minutes = settings.sleepMinutes,
        lockPhone = settings.sleepLock,
        paused = sheet != ReaderSheet.NONE || gotoDialog,
        onFellAsleep = {
            clearSelection()
            menuVisible = false
            controller.onFellAsleep()
        },
        onWoke = { controller.onResume() },
    )

    ReaderWindowEffects(
        hideBars = settings.fullscreen && !menuVisible && sheet == ReaderSheet.NONE,
        keepScreenOn = settings.keepScreenOn && sleep.phase != SleepPhase.ASLEEP,
        brightness = if (sleep.sleeping) 0.01f else if (settings.systemBrightness) null else settings.brightness,
        lightBars = !theme.dark,
    )

    DisposableEffect(settings.volumeKeys, sheet, gotoDialog) {
        VolumeKeys.enabled = settings.volumeKeys && sheet == ReaderSheet.NONE && !gotoDialog
        onDispose { VolumeKeys.enabled = false }
    }
    LaunchedEffect(Unit) { VolumeKeys.events.collect { nav.step(it) } }
    BackHandler(menuVisible || selection != null) {
        if (selection != null) clearSelection() else menuVisible = false
    }

    /** Далекий перехід: запам'ятовуємо, звідки, щоб можна було повернутися. */
    fun goTo(page: Int) {
        controller.beginJump(page)
        nav.jump(page)
    }

    val onTap: (Float) -> Unit = { fx ->
        when {
            selection != null -> clearSelection()
            menuVisible -> menuVisible = false
            !settings.tapZones -> menuVisible = true
            fx < 0.3f -> nav.step(-1)
            fx > 0.7f -> nav.step(1)
            else -> menuVisible = true
        }
    }
    val onLongPress: (Int, Float, Float) -> Unit = { page, x, y ->
        val pos = controller.pagination?.hitTest(page, x, y)
        if (pos != null) {
            val q = controller.quoteAt(pos)
            val range = if (q != null) SelRange(q.start, q.end) else controller.wordAt(pos)
            if (range != null) {
                selection = range
                selectedQuote = q
                menuVisible = false
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        }
    }
    // Один і той самий об'єкт на весь час: інакше кожне перескладання читалки (гортання сторінки)
    // змушувало б перескладатися й сторінки під ним
    val selectionActions = remember(controller) {
      SelectionActions(
        onChange = { selection = it },
        onQuote = {
            selection?.let { r ->
                if (controller.addQuote(r) != null) Toast.makeText(ctx, L.s(R.string.quote_saved), Toast.LENGTH_SHORT).show()
            }
            clearSelection()
        },
        onCopy = {
            selection?.let { clipboard.setText(AnnotatedString(controller.textOf(it))) }
            Toast.makeText(ctx, L.s(R.string.copied), Toast.LENGTH_SHORT).show()
            clearSelection()
        },
        onShare = {
            selection?.let { r ->
                val b = controller.book
                shareText(ctx, quoteShareText(controller.textOf(r), b?.title?.ifBlank { null } ?: controller.entry?.title.orEmpty(), b?.author.orEmpty()))
            }
            clearSelection()
        },
        onDelete = {
            selectedQuote?.let { controller.removeQuote(it.id) }
            Toast.makeText(ctx, L.s(R.string.quote_deleted), Toast.LENGTH_SHORT).show()
            clearSelection()
        },
      )
    }

    Box(Modifier.fillMaxSize().background(bg)) {
        val book = controller.book
        val error = controller.error
        when {
            error != null -> ReaderMessage(fg, stringResource(R.string.open_book_failed), error, onBack)
            book == null -> ReaderLoading(fg, stringResource(R.string.opening_book))
            else -> ReaderContent(
                controller, book, settings, typeface, fg, headingColor, nav,
                onTap, onLongPress, selection, selectedQuote != null, selectionActions,
            )
        }

        val pag = controller.pagination
        val chapterTitle = book?.chapters?.getOrNull(pag?.chapterOf(controller.currentPage) ?: 0)?.title.orEmpty()
        val returnPoint = controller.returnPoint
        val returnPage = if (returnPoint != null && pag != null) controller.pageOf(returnPoint) else null

        AnimatedVisibility(
            visible = menuVisible,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            ReaderTopBar(
                title = book?.title?.ifBlank { null } ?: controller.entry?.title.orEmpty(),
                subtitle = chapterTitle,
                bookmarked = pag != null && controller.isBookmarked(controller.currentPage),
                onBack = onBack,
                onSearch = { sheet = ReaderSheet.SEARCH },
                onBookmark = { controller.toggleBookmark() },
                onToc = { sheet = ReaderSheet.TOC },
            )
        }

        AnimatedVisibility(
            visible = menuVisible && pag != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).onSizeChanged { bottomBarPx = it.height },
        ) {
            if (pag != null && book != null) {
                ReaderBottomBar(
                    page = controller.currentPage,
                    count = pag.pages.size,
                    chapterTitle = chapterTitle,
                    chapterAt = { p -> book.chapters.getOrNull(pag.chapterOf(p))?.title.orEmpty() },
                    dark = theme.dark,
                    sleepMinutes = settings.sleepMinutes,
                    onSlideStart = { controller.beginSlide() },
                    onSlideEnd = { target -> controller.endSlide(target) },
                    onJump = { nav.jump(it) },
                    onPrevChapter = {
                        val ch = pag.chapterOf(controller.currentPage)
                        val start = pag.chapterStart.getOrElse(ch) { 0 }
                        goTo(if (controller.currentPage > start) start else pag.chapterStart.getOrElse(ch - 1) { 0 })
                    },
                    onNextChapter = {
                        val ch = pag.chapterOf(controller.currentPage)
                        pag.chapterStart.getOrNull(ch + 1)?.let { goTo(it) }
                    },
                    onToc = { sheet = ReaderSheet.TOC },
                    onSettings = { sheet = ReaderSheet.SETTINGS },
                    onGoto = { gotoDialog = true },
                    onSleep = { sheet = ReaderSheet.SLEEP },
                    onToggleNight = {
                        Graph.settings.updateReader { s ->
                            if (s.theme().dark) s.copy(themeId = s.lastDayTheme, lastNightTheme = s.themeId)
                            else s.copy(themeId = s.lastNightTheme, lastDayTheme = s.themeId)
                        }
                    },
                )
            }
        }

        // "Повернутися туди, де зупинились": видно завжди, а коли відкрите меню —
        // кнопка плавно піднімається над нижньою панеллю
        val density = LocalDensity.current
        val navInset = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
        // Анімоване значення читається лише при розміщенні (offset { }), тож поки меню
        // виїжджає, увесь екран читалки не перескладається на кожному кадрі
        val chipBottom = animateDpAsState(
            if (menuVisible && bottomBarPx > 0) with(density) { bottomBarPx.toDp() } + 12.dp
            else navInset + if (settings.showStatus) 32.dp else 12.dp,
            animationSpec = tween(260, easing = FastOutSlowInEasing),
            label = "returnChip",
        )
        AnimatedVisibility(
            visible = returnPage != null && selection == null,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter).offset { IntOffset(0, -chipBottom.value.roundToPx()) },
        ) {
            ReturnChip(
                page = (returnPage ?: 0) + 1,
                onReturn = { controller.takeReturn()?.let { nav.jump(it) } },
                onDismiss = { controller.clearReturn() },
            )
        }

        SleepOverlay(sleep)
    }

    when (sheet) {
        ReaderSheet.SETTINGS -> ReaderSettingsSheet(onDismiss = { sheet = ReaderSheet.NONE })
        ReaderSheet.SLEEP -> SleepTimerSheet(onDismiss = { sheet = ReaderSheet.NONE })
        ReaderSheet.TOC, ReaderSheet.BOOKMARKS, ReaderSheet.QUOTES, ReaderSheet.SEARCH -> TocSheet(
            controller = controller,
            initialTab = when (sheet) {
                ReaderSheet.BOOKMARKS -> 1
                ReaderSheet.QUOTES -> 2
                ReaderSheet.SEARCH -> 3
                else -> 0
            },
            onNavigate = { page ->
                sheet = ReaderSheet.NONE
                menuVisible = false
                goTo(page)
            },
            onDismiss = { sheet = ReaderSheet.NONE },
        )

        ReaderSheet.NONE -> Unit
    }

    if (gotoDialog) {
        val count = controller.pagination?.pages?.size ?: 0
        GoToPageDialog(count, controller.currentPage, onDismiss = { gotoDialog = false }) { p ->
            gotoDialog = false
            goTo(p)
        }
    }
}

@Composable
private fun ReaderContent(
    controller: ReaderController,
    book: BookContent,
    settings: ReaderSettings,
    typeface: Typeface,
    fg: Color,
    heading: Color,
    nav: ReaderNav,
    onTap: (Float) -> Unit,
    onLongPress: (Int, Float, Float) -> Unit,
    selection: SelRange?,
    selectionIsQuote: Boolean,
    selectionActions: SelectionActions,
) {
    val density = LocalDensity.current
    val topInset = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val bottomInset = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    val headerH = if (settings.showStatus) topInset + 22.dp else topInset + 4.dp
    val footerH = if (settings.showStatus) bottomInset + 26.dp else bottomInset + 4.dp
    val pag = controller.pagination
    // "Гортання" з книжковою/іншою анімацією: сторінка разом із шапкою й підвалом малюється цілком
    val turner = settings.pageMode == PageMode.HORIZONTAL && settings.turnStyle != TurnStyle.SLIDE
    val geoHolder = remember { GeometryHolder() }
    val mh = with(density) { settings.marginH.dp.toPx() }
    val mv = with(density) { settings.marginV.dp.toPx() }

    Box(Modifier.fillMaxSize()) {
        if (turner && pag != null) {
            key(pag) {
                PageTurner(
                    controller = controller,
                    pag = pag,
                    book = book,
                    settings = settings,
                    bg = settings.theme().bg,
                    fg = fg.toArgb(),
                    heading = heading.toArgb(),
                    headerH = with(density) { headerH.toPx() },
                    footerH = with(density) { footerH.toPx() },
                    bottomInset = with(density) { bottomInset.toPx() },
                    mh = mh,
                    mv = mv,
                    nav = nav,
                    selection = selection,
                    onTap = onTap,
                    onLongPress = onLongPress,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Column(Modifier.fillMaxSize()) {
            Box(
                Modifier.fillMaxWidth().height(headerH).padding(horizontal = (settings.marginH + 8f).dp),
                contentAlignment = Alignment.BottomCenter,
            ) {
                if (!turner && settings.showStatus && pag != null) {
                    Text(
                        book.chapters.getOrNull(pag.chapterOf(controller.currentPage))?.title.orEmpty(),
                        color = fg.copy(alpha = 0.5f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val fontPx = with(density) { settings.fontSize.sp.toPx() }
                val metrics = PageMetrics(
                    (constraints.maxWidth - 2 * mh).toInt(),
                    (constraints.maxHeight - 2 * mv).toInt(),
                    density.density,
                    fontPx,
                )
                LaunchedEffect(settings.layoutKey(), metrics, typeface, book) {
                    delay(90) // невелика затримка, щоб повзунки налаштувань не перезапускали розбиття щокадру
                    controller.paginate(settings, typeface, metrics)
                }

                if (pag == null) {
                    ReaderLoading(fg, stringResource(R.string.preparing_pages, (controller.progress * 100).roundToInt()))
                } else {
                    if (!turner) PagesHost(controller, pag, settings, fg, heading, nav, onTap, onLongPress, selection, mh, mv, geoHolder)
                    val geo = if (settings.pageMode == PageMode.SCROLL) geoHolder.geo
                    else PagedGeometry(controller.currentPage, mv, constraints.maxHeight.toFloat())
                    if (selection != null && geo != null) {
                        SelectionLayer(
                            controller = controller,
                            pag = pag,
                            geo = geo,
                            sel = selection,
                            isQuote = selectionIsQuote,
                            mh = mh,
                            contentH = metrics.height.toFloat(),
                            accent = heading,
                            nav = nav,
                            actions = selectionActions,
                        )
                    }
                    if (controller.paginating) {
                        LinearProgressIndicator(
                            progress = { controller.progress },
                            modifier = Modifier.fillMaxWidth().height(2.dp).align(Alignment.TopCenter),
                            color = heading,
                            trackColor = Color.Transparent,
                        )
                    }
                }
            }

            Box(
                Modifier.fillMaxWidth().height(footerH).padding(bottom = bottomInset)
                    .padding(horizontal = (settings.marginH + 4f).dp),
                contentAlignment = Alignment.Center,
            ) {
                if (!turner && settings.showStatus && pag != null) StatusFooter(controller.currentPage, pag.pages.size, fg, settings.sleepMinutes)
            }
        }
    }
}

@Composable
private fun StatusFooter(page: Int, count: Int, fg: Color, sleepMinutes: Int) {
    val (time, battery) = rememberClockAndBattery()
    val color = fg.copy(alpha = 0.5f)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(if (battery >= 0) "$time   $battery%" else time, color = color, fontSize = 12.sp)
        if (sleepMinutes > 0) {
            Spacer(Modifier.width(8.dp))
            Icon(Icons.Filled.Bedtime, stringResource(R.string.sleep_timer), tint = color, modifier = Modifier.size(12.dp))
            Text(" ${sleepLabel(sleepMinutes)}", color = color, fontSize = 12.sp)
        }
        Spacer(Modifier.weight(1f))
        Text("${page + 1} / $count", color = color, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.weight(1f))
        val pct = if (count <= 1) 100 else (page * 100f / (count - 1)).roundToInt()
        Text("$pct%", color = color, fontSize = 12.sp)
    }
}

@Composable
private fun PagesHost(
    controller: ReaderController,
    pag: Pagination,
    settings: ReaderSettings,
    fg: Color,
    heading: Color,
    nav: ReaderNav,
    onTap: (Float) -> Unit,
    onLongPress: (Int, Float, Float) -> Unit,
    selection: SelRange?,
    mh: Float,
    mv: Float,
    geoHolder: GeometryHolder,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val count = pag.pages.size
    val tap by rememberUpdatedState(onTap)
    val longPress by rememberUpdatedState(onLongPress)
    val animate by rememberUpdatedState(settings.animation)
    val quoteRanges = remember(controller.quotes) { controller.quotes.map { SelRange(it.start, it.end) } }
    val scrollEnabled = selection == null

    val slot: @Composable (Int, Modifier) -> Unit = { i, mod ->
        // Власний шар (RenderNode) на сторінку: під час перегортання сторінка лише зсувається,
        // а текст не перемальовується наново на кожному кадрі
        Box(
            mod.graphicsLayer().pointerInput(Unit) {
                detectTapGestures(
                    onTap = { o -> tap(o.x / size.width) },
                    onLongPress = { o -> longPress(i, o.x - mh, o.y - mv) },
                )
            }
        ) {
            PageView(
                page = pag.pages[i],
                pagination = pag,
                controller = controller,
                textColor = fg,
                headingColor = heading,
                quotes = quoteRanges.filter { pag.rangeOnPage(i, it) },
                selection = selection?.takeIf { pag.rangeOnPage(i, it) },
                modifier = Modifier.fillMaxSize().padding(horizontal = settings.marginH.dp, vertical = settings.marginV.dp),
            )
            if (controller.isBookmarked(i)) {
                Icon(
                    Icons.Filled.Bookmark, null,
                    tint = heading,
                    modifier = Modifier.align(Alignment.TopEnd).padding(end = 14.dp).size(22.dp),
                )
            }
        }
    }

    key(pag, settings.pageMode) {
        when (settings.pageMode) {
            PageMode.HORIZONTAL, PageMode.VERTICAL -> {
                val state = rememberPagerState(initialPage = controller.currentPage.coerceIn(0, count - 1)) { count }
                LaunchedEffect(state) { snapshotFlow { state.currentPage }.collect { controller.onPageChanged(it) } }
                SideEffect {
                    nav.jump = { p -> scope.launch { state.scrollToPage(p.coerceIn(0, count - 1)) } }
                    nav.step = { d ->
                        val t = state.currentPage + d
                        if (t in 0 until count) scope.launch {
                            if (animate) state.animateScrollToPage(t) else state.scrollToPage(t)
                        }
                    }
                }
                if (settings.pageMode == PageMode.HORIZONTAL) {
                    HorizontalPager(
                        state = state, modifier = Modifier.fillMaxSize(), beyondViewportPageCount = 1,
                        userScrollEnabled = scrollEnabled, key = { it },
                    ) { i -> slot(i, Modifier.fillMaxSize()) }
                } else {
                    VerticalPager(
                        state = state, modifier = Modifier.fillMaxSize(), beyondViewportPageCount = 1,
                        userScrollEnabled = scrollEnabled, key = { it },
                    ) { i -> slot(i, Modifier.fillMaxSize()) }
                }
            }

            // Суцільна прокрутка: сторінки "склеєні" — без полів і порожнечі між ними. Кожна сторінка
            // займає рівно висоту свого тексту, а на межі повертається звичайний проміжок між абзацами.
            PageMode.SCROLL -> BoxWithConstraints(Modifier.fillMaxSize()) {
                val hPx = constraints.maxHeight
                val chapterGap = with(density) { (settings.fontSize * 2.6f).sp.toPx() }
                val gaps = remember(pag, chapterGap) {
                    FloatArray(count) { i ->
                        when {
                            i == 0 -> 0f
                            pag.pages[i].chapterStart -> chapterGap
                            else -> pag.pages[i].gapBefore
                        }
                    }
                }
                fun itemH(i: Int): Float = (gaps[i] + pag.pages[i].contentBottom).coerceAtLeast(1f)
                // Відновлюємо не лише сторінку, а й точну прокрутку всередині неї
                val start = controller.currentPage.coerceIn(0, count - 1)
                val listState = rememberLazyListState(
                    initialFirstVisibleItemIndex = start,
                    initialFirstVisibleItemScrollOffset = (controller.scrollFrac * itemH(start)).roundToInt(),
                )
                LaunchedEffect(listState) {
                    snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
                        .collect { (i, off) -> controller.onScrolled(i, off, itemH(i).roundToInt()) }
                }
                SideEffect {
                    geoHolder.geo = ScrollGeometry(listState, { gaps.getOrElse(it) { 0f } }, hPx.toFloat())
                    nav.jump = { p -> scope.launch { listState.scrollToItem(p.coerceIn(0, count - 1)) } }
                    // Зони дотику й клавіші гучності прокручують майже на екран, лишаючи рядок для орієнтиру
                    nav.step = { d ->
                        scope.launch {
                            val dy = d * (hPx - 2.2f * with(density) { settings.fontSize.sp.toPx() } * settings.lineSpacing)
                            if (animate) listState.animateScrollBy(dy) else listState.scrollBy(dy)
                        }
                    }
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    userScrollEnabled = scrollEnabled,
                    contentPadding = PaddingValues(top = settings.marginV.dp, bottom = settings.marginV.dp + 24.dp),
                ) {
                    items(count, key = { it }) { i ->
                        val gap = gaps[i]
                        Box(
                            Modifier.fillMaxWidth().height(with(density) { itemH(i).toDp() })
                                .graphicsLayer()
                                .pointerInput(i, gap) {
                                    detectTapGestures(
                                        onTap = { o -> tap(o.x / size.width) },
                                        onLongPress = { o -> longPress(i, o.x - mh, o.y - gap) },
                                    )
                                },
                        ) {
                            if (i > 0 && pag.pages[i].chapterStart) {
                                ChapterBreak(fg, Modifier.align(Alignment.TopCenter).height(with(density) { gap.toDp() }))
                            }
                            PageView(
                                page = pag.pages[i],
                                pagination = pag,
                                controller = controller,
                                textColor = fg,
                                headingColor = heading,
                                quotes = quoteRanges.filter { pag.rangeOnPage(i, it) },
                                selection = selection?.takeIf { pag.rangeOnPage(i, it) },
                                modifier = Modifier.fillMaxSize()
                                    .padding(start = settings.marginH.dp, end = settings.marginH.dp, top = with(density) { gap.toDp() }),
                            )
                            if (controller.isBookmarked(i)) {
                                Icon(
                                    Icons.Filled.Bookmark, null,
                                    tint = heading,
                                    modifier = Modifier.align(Alignment.TopEnd)
                                        .padding(top = with(density) { gap.toDp() }).size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Ледь помітний розділювач між розділами в суцільній прокрутці: — ◆ — */
@Composable
private fun ChapterBreak(fg: Color, modifier: Modifier) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(40.dp).height(1.dp).background(fg.copy(alpha = 0.16f)))
        Canvas(Modifier.padding(horizontal = 10.dp).size(7.dp)) {
            rotate(45f) { drawRect(fg.copy(alpha = 0.32f)) }
        }
        Box(Modifier.width(40.dp).height(1.dp).background(fg.copy(alpha = 0.16f)))
    }
}

@Composable
private fun ReaderTopBar(
    title: String,
    subtitle: String,
    bookmarked: Boolean,
    onBack: () -> Unit,
    onSearch: () -> Unit,
    onBookmark: () -> Unit,
    onToc: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 6.dp, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.statusBarsPadding().fillMaxWidth().height(62.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
            Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle.isNotBlank()) {
                    Text(
                        subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(onClick = onSearch) { Icon(Icons.Filled.Search, stringResource(R.string.search)) }
            IconButton(onClick = onBookmark) {
                Icon(
                    if (bookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder, stringResource(R.string.bookmark),
                    tint = if (bookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
            }
            IconButton(onClick = onToc) { Icon(Icons.AutoMirrored.Filled.Toc, stringResource(R.string.contents)) }
        }
    }
}

@Composable
private fun ReaderBottomBar(
    page: Int,
    count: Int,
    chapterTitle: String,
    chapterAt: (Int) -> String,
    dark: Boolean,
    sleepMinutes: Int,
    onSlideStart: () -> Unit,
    onSlideEnd: (Int?) -> Unit,
    onJump: (Int) -> Unit,
    onPrevChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onToc: () -> Unit,
    onSettings: () -> Unit,
    onGoto: () -> Unit,
    onSleep: () -> Unit,
    onToggleNight: () -> Unit,
) {
    var drag by remember { mutableStateOf<Float?>(null) }
    Column(Modifier.fillMaxWidth()) {
        // Підказка під час перетягування повзунка
        drag?.let { v ->
            val p = v.roundToInt()
            Surface(
                color = MaterialTheme.colorScheme.inverseSurface,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 10.dp).shadow(8.dp, RoundedCornerShape(14.dp)),
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.page_of, p + 1, count), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.inverseOnSurface)
                    Text(
                        chapterAt(p), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.8f), modifier = Modifier.width(240.dp),
                    )
                }
            }
        }
        Surface(color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 6.dp, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.navigationBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text(
                        chapterTitle, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val pct = if (count <= 1) 100 else (page * 100f / (count - 1)).roundToInt()
                    Text(
                        "${page + 1} / $count  ·  $pct%", style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onPrevChapter) { Icon(Icons.Filled.SkipPrevious, stringResource(R.string.prev_chapter)) }
                    Slider(
                        value = drag ?: page.toFloat(),
                        onValueChange = {
                            if (drag == null) onSlideStart()
                            drag = it
                            onJump(it.roundToInt())
                        },
                        onValueChangeFinished = {
                            // Куди відпустили повзунок — беремо з нього самого, а не з пейджера,
                            // який міг ще не встигнути перегорнути сторінку
                            val target = drag?.roundToInt()
                            drag = null
                            onSlideEnd(target)
                        },
                        valueRange = 0f..(count - 1).coerceAtLeast(1).toFloat(),
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onNextChapter) { Icon(Icons.Filled.SkipNext, stringResource(R.string.next_chapter)) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    BarAction(Icons.AutoMirrored.Filled.Toc, stringResource(R.string.contents), onToc)
                    BarAction(Icons.Filled.Tune, stringResource(R.string.appearance), onSettings)
                    BarAction(if (dark) Icons.Filled.LightMode else Icons.Filled.DarkMode, stringResource(if (dark) R.string.day else R.string.night), onToggleNight)
                    BarAction(
                        Icons.Filled.Bedtime,
                        if (sleepMinutes > 0) sleepLabel(sleepMinutes) else stringResource(R.string.sleep),
                        onSleep,
                        active = sleepMinutes > 0,
                    )
                    BarAction(Icons.Filled.Pageview, stringResource(R.string.go_to), onGoto)
                }
            }
        }
    }
}

@Composable
private fun BarAction(icon: ImageVector, label: String, onClick: () -> Unit, active: Boolean = false) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).padding(2.dp),
    ) {
        IconButton(onClick = onClick) {
            Icon(icon, label, tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
        }
        Text(
            label, style = MaterialTheme.typography.labelSmall,
            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun GoToPageDialog(count: Int, current: Int, onDismiss: () -> Unit, onGo: (Int) -> Unit) {
    // Поточний номер одразу виділено — новий номер просто замінює його
    var field by remember {
        val s = (current + 1).toString()
        mutableStateOf(TextFieldValue(s, selection = TextRange(0, s.length)))
    }
    val value = field.text.toIntOrNull()
    val valid = value != null && value in 1..count
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(100)
        runCatching { focus.requestFocus() }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.go_to_page)) },
        text = {
            OutlinedTextField(
                value = field,
                onValueChange = { v ->
                    val digits = v.text.filter { it.isDigit() }.take(7)
                    field = if (digits == v.text) v else TextFieldValue(digits, TextRange(digits.length))
                },
                label = { Text(stringResource(R.string.page_number, count)) },
                singleLine = true,
                isError = field.text.isNotEmpty() && !valid,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { if (valid) value?.let { onGo(it - 1) } }),
                modifier = Modifier.focusRequester(focus),
            )
        },
        confirmButton = { Button(onClick = { value?.let { onGo(it - 1) } }, enabled = valid) { Text(stringResource(R.string.go_to)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun ReaderLoading(fg: Color, text: String) {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CatLogo(Modifier.size(84.dp), pulse = true)
        Spacer(Modifier.height(18.dp))
        Text(text, color = fg.copy(alpha = 0.7f), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun ReaderMessage(fg: Color, title: String, message: String, onBack: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CatLogo(Modifier.size(84.dp))
        Spacer(Modifier.height(18.dp))
        Text(title, color = fg, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text(message, color = fg.copy(alpha = 0.7f), style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(20.dp))
        Button(onClick = onBack) { Text(stringResource(R.string.to_library)) }
    }
}
