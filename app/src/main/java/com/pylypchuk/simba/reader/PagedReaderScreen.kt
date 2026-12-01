@file:OptIn(ExperimentalMaterial3Api::class)

package com.pylypchuk.simba.reader

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.InvertColors
import androidx.compose.material.icons.filled.Pageview
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.pylypchuk.simba.Graph
import com.pylypchuk.simba.L
import com.pylypchuk.simba.R
import com.pylypchuk.simba.UserActivity
import com.pylypchuk.simba.VolumeKeys
import com.pylypchuk.simba.book.BookLoader
import com.pylypchuk.simba.book.PagedDocument
import com.pylypchuk.simba.data.SessionTracker
import com.pylypchuk.simba.ui.theme.simbaColorScheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * "Розумна" інверсія: інвертує яскравість, але повертає відтінок на 180°, тож кольори
 * лишаються впізнаваними (червоне не стає блакитним), а білий папір стає чорним.
 */
private val INVERT = ColorMatrix(
    floatArrayOf(
        0.574f, -1.430f, -0.144f, 0f, 255f,
        -0.426f, -0.430f, -0.144f, 0f, 255f,
        -0.426f, -1.430f, 0.856f, 0f, 255f,
        0f, 0f, 0f, 1f, 0f,
    )
)

/** Що саме було на екрані, щоб відкрити документ рівно так само. */
private data class PagedView(val page: Int, val zoom: Float, val panX: Float, val panY: Float, val scrollFrac: Float = 0f)

/** Керування з меню/повзунка/клавіш незалежно від режиму (гортання чи прокрутка). */
private class PagedNav {
    var page by mutableIntStateOf(0)
    var jump: (Int) -> Unit = {}
    var step: (Int) -> Unit = {}
}

/** Читач PDF і коміксів CBZ: гортання сторінок або суцільна вертикальна прокрутка. Панелі — у темній палітрі. */
@Composable
fun PagedReaderScreen(bookId: String, onBack: () -> Unit) {
    val app by Graph.settings.app.collectAsState()
    MaterialTheme(colorScheme = simbaColorScheme(dark = true, style = app.darkStyle), typography = MaterialTheme.typography) {
        PagedReaderBody(bookId, onBack)
    }
}

@Composable
private fun PagedReaderBody(bookId: String, onBack: () -> Unit) {
    val entry = remember(bookId) { Graph.library.get(bookId) }
    val settings by Graph.settings.reader.collectAsState()
    var doc by remember { mutableStateOf<PagedDocument?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var menuVisible by remember { mutableStateOf(false) }
    var gotoDialog by remember { mutableStateOf(false) }
    var sleepSheet by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val nav = remember { PagedNav() }

    var view by remember {
        mutableStateOf(
            PagedView(entry?.position?.chapter ?: 0, entry?.zoom ?: 1f, entry?.panX ?: 0f, entry?.panY ?: 0f, entry?.scrollFrac ?: 0f)
        )
    }
    var pageCount by remember { mutableIntStateOf(1) }
    val saveJob = remember { arrayOf<Job?>(null) }
    fun fraction() = if (pageCount <= 1) 1f else view.page.toFloat() / (pageCount - 1)
    fun saveNow() {
        val v = view
        Graph.library.savePagedState(bookId, v.page, fraction(), v.zoom, v.panX, v.panY, v.scrollFrac)
    }
    fun scheduleSave() {
        saveJob[0]?.cancel()
        saveJob[0] = scope.launch { delay(400); saveNow() }
    }

    val tracker = remember(bookId) {
        SessionTracker(bookId, entry?.title.orEmpty(), entry?.format?.label.orEmpty()) { Graph.sessions.add(it) }
    }
    LifecycleResumeEffect(tracker) {
        tracker.begin(fraction())
        onPauseOrDispose {
            saveNow()
            tracker.end(fraction())
        }
    }
    LaunchedEffect(tracker) { snapshotFlow { UserActivity.last }.collect { tracker.activity() } }

    LaunchedEffect(bookId) {
        try {
            val e = entry ?: throw IllegalStateException(L.s(R.string.book_not_found))
            val d = withContext(Dispatchers.IO) { BookLoader.openPaged(Graph.library.fileOf(e), e.format) }
            pageCount = d.pageCount
            doc = d
            Graph.library.markOpened(bookId)
        } catch (t: Throwable) {
            error = t.message ?: L.s(R.string.error_unknown)
        }
    }
    DisposableEffect(Unit) { onDispose { doc?.close() } }

    val sleep = rememberSleepTimer(
        minutes = settings.sleepMinutes,
        lockPhone = settings.sleepLock,
        paused = gotoDialog || sleepSheet,
        onFellAsleep = {
            menuVisible = false
            saveNow()
            tracker.end(fraction(), tailCap = 60_000)
        },
        onWoke = { tracker.begin(fraction()) },
    )

    val night = settings.pdfNight
    val bg = if (night) Color(0xFF111111) else Color(0xFF3A3436)
    ReaderWindowEffects(
        hideBars = settings.fullscreen && !menuVisible,
        keepScreenOn = settings.keepScreenOn && sleep.phase != SleepPhase.ASLEEP,
        brightness = if (sleep.sleeping) 0.01f else if (settings.systemBrightness) null else settings.brightness,
        lightBars = false,
    )
    BackHandler(menuVisible) { menuVisible = false }

    /** Зміна сторінки/масштабу з будь-якого режиму. */
    fun onView(v: PagedView) {
        if (v.page != view.page) {
            if (v.page == view.page + 1) tracker.pageTurn() else tracker.activity()
        }
        view = v
        nav.page = v.page
        scheduleSave()
    }

    Box(Modifier.fillMaxSize().background(bg)) {
        val d = doc
        when {
            error != null -> ReaderMessage(Color.White, stringResource(R.string.open_doc_failed), error!!, onBack)
            d == null -> ReaderLoading(Color.White, stringResource(R.string.opening_doc))
            else -> {
                val count = d.pageCount
                DisposableEffect(settings.volumeKeys, gotoDialog, sleepSheet) {
                    VolumeKeys.enabled = settings.volumeKeys && !gotoDialog && !sleepSheet
                    onDispose { VolumeKeys.enabled = false }
                }
                LaunchedEffect(Unit) { VolumeKeys.events.collect { nav.step(it) } }
                val onTap: (Float) -> Unit = { fx ->
                    when {
                        menuVisible -> menuVisible = false
                        settings.tapZones && fx < 0.25f -> nav.step(-1)
                        settings.tapZones && fx > 0.75f -> nav.step(1)
                        else -> menuVisible = true
                    }
                }
                key(settings.pdfVertical) {
                    if (settings.pdfVertical) {
                        VerticalHost(d, count, night, view, nav, onTap) { onView(it) }
                    } else {
                        PagerHost(d, count, night, view, nav, onTap) { onView(it) }
                    }
                }

                AnimatedVisibility(
                    visible = menuVisible,
                    enter = slideInVertically { -it } + fadeIn(),
                    exit = slideOutVertically { -it } + fadeOut(),
                    modifier = Modifier.align(Alignment.TopCenter),
                ) {
                    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 6.dp) {
                        Row(
                            Modifier.statusBarsPadding().fillMaxWidth().height(62.dp).padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                            Text(
                                entry?.title.orEmpty(), style = MaterialTheme.typography.titleMedium, maxLines = 1,
                                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                            )
                            IconButton(onClick = { Graph.settings.updateReader { it.copy(pdfVertical = !it.pdfVertical) } }) {
                                Icon(
                                    if (settings.pdfVertical) Icons.Filled.ViewCarousel else Icons.Filled.SwapVert,
                                    stringResource(if (settings.pdfVertical) R.string.pdf_mode_pages else R.string.pdf_mode_scroll),
                                    tint = if (settings.pdfVertical) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            IconButton(onClick = { sleepSheet = true }) {
                                Icon(
                                    Icons.Filled.Bedtime, stringResource(R.string.sleep_timer),
                                    tint = if (settings.sleepMinutes > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            IconButton(onClick = { Graph.settings.updateReader { it.copy(pdfNight = !it.pdfNight) } }) {
                                Icon(
                                    Icons.Filled.InvertColors, stringResource(R.string.night_mode),
                                    tint = if (night) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            IconButton(onClick = { gotoDialog = true }) { Icon(Icons.Filled.Pageview, stringResource(R.string.go_to)) }
                        }
                    }
                }
                AnimatedVisibility(
                    visible = menuVisible,
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut(),
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    var drag by remember { mutableStateOf<Float?>(null) }
                    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 6.dp) {
                        Column(Modifier.navigationBarsPadding().fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
                            val shown = drag?.roundToInt() ?: nav.page
                            Text(
                                stringResource(R.string.page_of, shown + 1, count),
                                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                            )
                            Slider(
                                value = drag ?: nav.page.toFloat(),
                                onValueChange = {
                                    drag = it
                                    nav.jump(it.roundToInt())
                                },
                                onValueChangeFinished = { drag = null },
                                valueRange = 0f..(count - 1).coerceAtLeast(1).toFloat(),
                            )
                        }
                    }
                }
                if (gotoDialog) {
                    GoToPageDialog(count, nav.page, onDismiss = { gotoDialog = false }) { p ->
                        gotoDialog = false
                        nav.jump(p)
                    }
                }
            }
        }
        SleepOverlay(sleep)
    }
    if (sleepSheet) SleepTimerSheet(onDismiss = { sleepSheet = false })
}

/** Режим гортання: по одній сторінці, масштаб щипком і подвійним дотиком. */
@Composable
private fun PagerHost(
    doc: PagedDocument,
    count: Int,
    night: Boolean,
    initial: PagedView,
    nav: PagedNav,
    onTap: (Float) -> Unit,
    onView: (PagedView) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val start = remember { initial }
    val state = rememberPagerState(initialPage = start.page.coerceIn(0, (count - 1).coerceAtLeast(0))) { count }
    var zoomed by remember { mutableStateOf(start.zoom > 1f) }
    val report by rememberUpdatedState(onView)
    LaunchedEffect(state) {
        var last = state.currentPage
        nav.page = last
        snapshotFlow { state.currentPage }.collect { p ->
            nav.page = p
            if (p != last) {
                // нова сторінка — завжди без збільшення; збережений масштаб стосується лише стартової
                last = p
                zoomed = false
                report(PagedView(p, 1f, 0f, 0f))
            }
        }
    }
    SideEffect {
        nav.jump = { p -> scope.launch { state.scrollToPage(p.coerceIn(0, count - 1)) } }
        nav.step = { d ->
            val t = state.currentPage + d
            if (t in 0 until count) scope.launch { state.animateScrollToPage(t) }
        }
    }
    HorizontalPager(
        state = state,
        modifier = Modifier.fillMaxSize(),
        beyondViewportPageCount = 1,
        userScrollEnabled = !zoomed,
        key = { it },
    ) { i ->
        ZoomablePage(
            doc = doc,
            index = i,
            night = night,
            initialScale = if (start.page == i) start.zoom else 1f,
            initialPan = if (start.page == i) Offset(start.panX, start.panY) else Offset.Zero,
            onTap = onTap,
            onTransform = { scale, panX, panY ->
                if (state.currentPage == i) {
                    zoomed = scale > 1f
                    report(PagedView(i, scale, panX, panY))
                }
            },
        )
    }
}

/**
 * Режим суцільної вертикальної прокрутки: сторінки йдуть стрічкою на всю ширину.
 * Масштаб — щипком двома пальцями (уся стрічка), зсув убік — горизонтальним рухом.
 */
@Composable
private fun VerticalHost(
    doc: PagedDocument,
    count: Int,
    night: Boolean,
    initial: PagedView,
    nav: PagedNav,
    onTap: (Float) -> Unit,
    onView: (PagedView) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val start = remember { initial }
    val report by rememberUpdatedState(onView)
    val tap by rememberUpdatedState(onTap)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat()
        val viewportH = constraints.maxHeight.toFloat()
        val startPage = start.page.coerceIn(0, (count - 1).coerceAtLeast(0))
        val startOffset = remember { (start.scrollFrac * w * doc.pageAspect(startPage)).roundToInt() }
        val listState = rememberLazyListState(startPage, startOffset)
        var scale by remember { mutableFloatStateOf(start.zoom.coerceIn(1f, 4f)) }
        var panX by remember { mutableFloatStateOf(start.panX * w) }

        fun clampPan(x: Float, s: Float): Float {
            val max = w * (s - 1f) / 2f
            return x.coerceIn(-max, max)
        }

        fun emit() {
            val first = listState.layoutInfo.visibleItemsInfo.firstOrNull()
            val frac = if (first != null && first.size > 0) listState.firstVisibleItemScrollOffset.toFloat() / first.size else 0f
            report(PagedView(listState.firstVisibleItemIndex, scale, if (w > 0) panX / w else 0f, 0f, frac.coerceIn(0f, 1f)))
        }

        LaunchedEffect(listState) {
            snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
                .collect { (i, _) ->
                    nav.page = i
                    emit()
                }
        }
        SideEffect {
            nav.jump = { p -> scope.launch { listState.scrollToItem(p.coerceIn(0, count - 1)) } }
            nav.step = { d -> scope.launch { listState.animateScrollBy(d * viewportH * 0.85f / scale) } }
        }

        Box(
            Modifier
                .fillMaxSize()
                // Щипок двома пальцями — масштаб; перехоплюємо раніше за список, щоб він не прокручувався
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.changes.size > 1) {
                                val zoom = event.calculateZoom()
                                val pan = event.calculatePan()
                                scale = (scale * zoom).coerceIn(1f, 4f)
                                panX = clampPan(panX + pan.x, scale)
                                emit()
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
                // Збільшено — горизонтальний рух зсуває сторінку вбік
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { change, amount ->
                        if (scale > 1f) {
                            change.consume()
                            panX = clampPan(panX + amount, scale)
                            emit()
                        }
                    }
                },
        ) {
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = panX
                        transformOrigin = TransformOrigin(0.5f, 0f)
                    },
            ) {
                items(count, key = { it }) { i ->
                    val aspect = remember(i) { doc.pageAspect(i).coerceIn(0.3f, 4f) }
                    val bitmap by produceState<ImageBitmap?>(null, doc, i) {
                        value = withContext(Dispatchers.IO) {
                            runCatching { doc.render(i, (w * 1.5f).toInt())?.asImageBitmap() }.getOrNull()
                        }
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f / aspect)
                            .background(if (night) Color(0xFF1A1A1A) else Color.White)
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onTap = { o -> tap(o.x / size.width) },
                                    onDoubleTap = {
                                        scale = if (scale > 1f) 1f else 2f
                                        panX = clampPan(panX, scale)
                                        emit()
                                    },
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        val img = bitmap
                        if (img == null) {
                            CircularProgressIndicator(color = Color.Gray.copy(alpha = 0.5f))
                        } else {
                            Image(
                                bitmap = img,
                                contentDescription = null,
                                contentScale = ContentScale.FillWidth,
                                colorFilter = if (night) ColorFilter.colorMatrix(INVERT) else null,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Сторінка з масштабуванням (щипок, подвійний дотик).
 * [initialPan] і зсув у [onTransform] — у частках розміру сторінки, щоб не залежати від пікселів.
 */
@Composable
private fun ZoomablePage(
    doc: PagedDocument,
    index: Int,
    night: Boolean,
    initialScale: Float,
    initialPan: Offset,
    onTap: (Float) -> Unit,
    onTransform: (scale: Float, panX: Float, panY: Float) -> Unit,
) {
    val tap by rememberUpdatedState(onTap)
    val transformCb by rememberUpdatedState(onTransform)
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val widthPx = constraints.maxWidth
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val bitmap by produceState<ImageBitmap?>(null, doc, index, widthPx) {
            value = withContext(Dispatchers.IO) {
                runCatching { doc.render(index, (widthPx * 1.6f).toInt())?.asImageBitmap() }.getOrNull()
            }
        }
        var scale by remember { mutableFloatStateOf(initialScale.coerceIn(1f, 5f)) }
        var offset by remember { mutableStateOf(Offset(initialPan.x * w, initialPan.y * h)) }

        fun clamp(o: Offset, s: Float): Offset {
            val maxX = w * (s - 1f) / 2f
            val maxY = h * (s - 1f) / 2f
            return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
        }

        fun report() = transformCb(scale, if (w > 0) offset.x / w else 0f, if (h > 0) offset.y / h else 0f)

        val img = bitmap
        if (img == null) {
            CircularProgressIndicator(color = Color.White.copy(alpha = 0.6f))
        } else {
            Image(
                bitmap = img,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                colorFilter = if (night) ColorFilter.colorMatrix(INVERT) else null,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { o -> tap(o.x / size.width) },
                            onDoubleTap = { o ->
                                if (scale > 1f) {
                                    scale = 1f; offset = Offset.Zero
                                } else {
                                    scale = 2.5f
                                    val center = Offset(size.width / 2f, size.height / 2f)
                                    offset = clamp((center - o) * 1.5f, scale)
                                }
                                report()
                            },
                        )
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                val multi = event.changes.size > 1
                                if (multi || scale > 1f) {
                                    val zoom = event.calculateZoom()
                                    val pan = event.calculatePan()
                                    scale = (scale * zoom).coerceIn(1f, 5f)
                                    offset = if (scale <= 1f) Offset.Zero else clamp(offset + pan, scale)
                                    report()
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    }
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    },
            )
        }
    }
}
