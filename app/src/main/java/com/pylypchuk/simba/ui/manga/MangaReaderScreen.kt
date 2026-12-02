package com.pylypchuk.simba.ui.manga

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.os.Build
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.pylypchuk.simba.R
import com.pylypchuk.simba.UserActivity
import com.pylypchuk.simba.VolumeKeys
import com.pylypchuk.simba.manga.ChapterEntry
import com.pylypchuk.simba.manga.Extensions
import com.pylypchuk.simba.manga.MangaGraph
import com.pylypchuk.simba.manga.MangaImages
import com.pylypchuk.simba.manga.MangaMode
import com.pylypchuk.simba.manga.toSChapter
import com.pylypchuk.simba.reader.ReaderWindowEffects
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

/** Стан однієї сторінки розділу. */
private sealed interface PageState {
    data class Loading(val progress: Int = 0) : PageState
    data class Ready(val file: File) : PageState
    data class Failed(val message: String) : PageState
}

/** Завантажувач сторінок розділу: з диска (завантажені) або з мережі через джерело. */
private class ChapterPages(val chapter: ChapterEntry) {
    val states = mutableStateListOf<PageState>()
    var error by mutableStateOf<String?>(null)
    var ready by mutableStateOf(false)
    private var retry: (suspend (Int) -> Unit)? = null
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val lastStep = java.util.concurrent.ConcurrentHashMap<Int, Int>()

    suspend fun load(mangaId: String, sourceId: Long) {
        try {
            val local = MangaGraph.downloads.pages(mangaId, chapter.url)
            if (MangaGraph.downloads.isDownloaded(mangaId, chapter.url) && local.isNotEmpty()) {
                states.addAll(local.map { PageState.Ready(it) })
                ready = true
                return
            }
            val source = Extensions.source(sourceId) ?: error("Source is not installed")
            val pages = withContext(Dispatchers.IO) { source.getPageList(chapter.toSChapter()) }
            if (pages.isEmpty()) error("No pages")
            states.addAll(pages.map { PageState.Loading() })
            ready = true
            val limit = Semaphore(3)
            val fetch: suspend (Int) -> Unit = { i ->
                limit.withPermit {
                    states[i] = try {
                        PageState.Ready(
                            MangaImages.pageFile(source, pages[i], "$sourceId|${chapter.url}|$i") { p ->
                                // Прогрес приходить із мережевого потоку, а стан Compose можна міняти
                                // лише з головного: інакше гонка з малюванням (падіння "Reading a state…").
                                // Заодно не смикаємо екран частіше, ніж раз на 10 %.
                                val step = p / 10 * 10
                                if (step != lastStep[i]) {
                                    lastStep[i] = step
                                    mainHandler.post {
                                        if (states.getOrNull(i) is PageState.Loading) states[i] = PageState.Loading(step)
                                    }
                                }
                            },
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        PageState.Failed(errorText(e))
                    }
                }
            }
            retry = fetch
            kotlinx.coroutines.coroutineScope { pages.indices.forEach { i -> launch { fetch(i) } } }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            error = errorText(e)
        }
    }

    suspend fun retry(i: Int) {
        states[i] = PageState.Loading()
        retry?.invoke(i)
    }
}

/** Декодовані смуги зображення (довгі сторінки вебтунів ріжемо, щоб не впертися в ліміти GPU). */
private class Decoded(val strips: List<ImageBitmap>, val width: Int, val height: Int)

private val decodedCache = object : LruCache<String, Decoded>((Runtime.getRuntime().maxMemory() / 5).toInt()) {
    override fun sizeOf(key: String, value: Decoded) = value.strips.sumOf { it.width * it.height * 4 }
}

private const val MAX_STRIP = 2800

private fun decode(file: File, targetW: Int): Decoded? {
    val key = "${file.absolutePath}@$targetW"
    decodedCache.get(key)?.let { return it }
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, o)
    val w = o.outWidth
    val h = o.outHeight
    if (w <= 0 || h <= 0) return null
    var sample = 1
    while (w / (sample * 2) >= targetW) sample *= 2
    val outH = h / sample
    val strips = if (outH <= MAX_STRIP) {
        val bmp = BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        listOf(bmp.asImageBitmap())
    } else {
        val dec = if (Build.VERSION.SDK_INT >= 31) {
            BitmapRegionDecoder.newInstance(file.absolutePath)
        } else {
            @Suppress("DEPRECATION")
            BitmapRegionDecoder.newInstance(file.absolutePath, false)
        } ?: return null
        val step = MAX_STRIP * sample
        val list = ArrayList<ImageBitmap>()
        var y = 0
        val opts = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        while (y < h) {
            val bottom = minOf(h, y + step)
            dec.decodeRegion(Rect(0, y, w, bottom), opts)?.let { list += it.asImageBitmap() }
            y = bottom
        }
        dec.recycle()
        list
    }
    return Decoded(strips, w, h).also { decodedCache.put(key, it) }
}

/** Читалка манги й манхви — окремий "рушій" для зображень, а книжки й далі відкриває читалка Simba. */
@Composable
fun MangaReaderScreen(mangaId: String, startChapterUrl: String, onBack: () -> Unit) {
    val entries by MangaGraph.library.entries.collectAsState()
    val manga = entries[mangaId]
    if (manga == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val prefs by MangaGraph.library.prefs.collectAsState()
    val mode = manga.mode ?: prefs.defaultMode
    var chapterUrl by remember { mutableStateOf(startChapterUrl) }
    val chapterIndex = manga.chapters.indexOfFirst { it.url == chapterUrl }
    val chapter = manga.chapters.getOrNull(chapterIndex)
    if (chapter == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    // У списку джерела новіші розділи вище, тож "наступний" за читанням — на позицію вище
    val nextChapter = manga.chapters.getOrNull(chapterIndex - 1)
    val prevChapter = manga.chapters.getOrNull(chapterIndex + 1)
    var menuVisible by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val bus = remember { JumpBus() }

    ReaderWindowEffects(hideBars = !menuVisible, keepScreenOn = prefs.keepScreenOn, brightness = null, lightBars = false)
    DisposableEffect(Unit) {
        VolumeKeys.enabled = true
        onDispose {
            VolumeKeys.enabled = false
            MangaGraph.library.flush()
        }
    }
    BackHandler(menuVisible) { menuVisible = false }

    // Сесії читання манги — у власний журнал (окрема статистика)
    val tracker = remember(mangaId) {
        com.pylypchuk.simba.data.SessionTracker(mangaId, manga.title, "MANGA") { com.pylypchuk.simba.Graph.mangaSessions.add(it) }
    }
    androidx.lifecycle.compose.LifecycleResumeEffect(tracker) {
        tracker.begin(MangaGraph.library.get(mangaId)?.progress ?: 0f)
        onPauseOrDispose { tracker.end(MangaGraph.library.get(mangaId)?.progress ?: 0f) }
    }
    LaunchedEffect(tracker) { snapshotFlow { UserActivity.last }.collect { tracker.activity() } }

    val loader = remember(chapterUrl) { ChapterPages(chapter) }
    LaunchedEffect(loader) { loader.load(mangaId, manga.sourceId) }

    // Поточна сторінка (у межах розділу); count + 1 — сторінка-перехід до наступного розділу
    var current by remember(chapterUrl) { mutableIntStateOf(chapter.lastPage.takeIf { !chapter.read } ?: 0) }
    val count = loader.states.size

    fun goChapter(c: ChapterEntry?) {
        if (c == null) return
        chapterUrl = c.url
    }

    // Зберігаємо місце; остання сторінка — розділ прочитано
    LaunchedEffect(chapterUrl, count) {
        if (count == 0) return@LaunchedEffect
        snapshotFlow { current }.distinctUntilChanged().collect { p ->
            val page = p.coerceIn(0, count - 1)
            MangaGraph.library.setProgress(mangaId, chapterUrl, page, count, read = p >= count - 1)
            UserActivity.poke()
            tracker.pageTurn()
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        when {
            loader.error != null -> ErrorBox(loader.error!!, onRetry = null, Modifier.align(Alignment.Center))
            !loader.ready -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.m_loading_pages), color = Color.White.copy(alpha = 0.7f))
            }
            mode == MangaMode.WEBTOON -> androidx.compose.runtime.key(chapterUrl, mode) {
                WebtoonView(
                    loader, startPage = current, onPage = { current = it },
                    next = nextChapter, onNext = { goChapter(nextChapter) },
                    onToggleMenu = { menuVisible = !menuVisible },
                    jump = bus,
                )
            }
            else -> androidx.compose.runtime.key(chapterUrl, mode) {
                PagedView(
                    loader, mode, startPage = current, onPage = { current = it },
                    next = nextChapter, onNext = { goChapter(nextChapter) },
                    onToggleMenu = { menuVisible = !menuVisible },
                    jump = bus,
                )
            }
        }

        // Тонкий індикатор сторінки, коли меню сховане
        if (!menuVisible && count > 0) {
            Text(
                "${(current + 1).coerceAtMost(count)} / $count",
                color = Color.White.copy(alpha = 0.75f),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 6.dp)
                    .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }

        ReaderMenu(
            visible = menuVisible,
            title = manga.title,
            chapterName = chapter.name,
            mode = mode,
            page = current,
            count = count,
            hasPrev = prevChapter != null,
            hasNext = nextChapter != null,
            onBack = onBack,
            onMode = { MangaGraph.library.setMode(mangaId, it) },
            onSeek = { p -> scope.launch { bus.jump?.invoke(p) } },
            onPrev = { goChapter(prevChapter) },
            onNext = { goChapter(nextChapter) },
        )
    }
}

/** Канал "перейти на сторінку" від повзунка до активного режиму. */
private class JumpBus {
    var jump: (suspend (Int) -> Unit)? = null
}


@Composable
private fun ErrorBox(message: String, onRetry: (() -> Unit)?, modifier: Modifier) {
    Column(modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.m_page_error), color = Color.White, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(message, color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        if (onRetry != null) {
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = onRetry) { Text(stringResource(R.string.m_retry)) }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Вебтун: суцільна стрічка
// ---------------------------------------------------------------------------------------------

@Composable
private fun WebtoonView(
    loader: ChapterPages,
    startPage: Int,
    onPage: (Int) -> Unit,
    next: ChapterEntry?,
    onNext: () -> Unit,
    onToggleMenu: () -> Unit,
    jump: JumpBus,
) {
    val list = rememberLazyListState(initialFirstVisibleItemIndex = startPage.coerceIn(0, maxOf(0, loader.states.size - 1)))
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val screenH = with(density) { LocalConfiguration.current.screenHeightDp.dp.toPx() }
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }

    jump.jump = { p -> list.scrollToItem(p) }
    LaunchedEffect(list) {
        snapshotFlow { list.firstVisibleItemIndex }.collect { i -> if (i < loader.states.size) onPage(i) else onPage(loader.states.size - 1) }
    }
    LaunchedEffect(Unit) {
        VolumeKeys.events.collect { d -> list.animateScrollBy(d * screenH * 0.75f) }
    }

    BoxWithConstraints(
        Modifier.fillMaxSize().clipToBounds()
            // Двома пальцями — масштаб; одним, коли збільшено, — зсув убік (прокрутку не чіпаємо)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val pointers = event.changes.count { it.pressed }
                        if (pointers >= 2) {
                            val z = event.calculateZoom()
                            scale = (scale * z).coerceIn(1f, 3f)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                        if (scale > 1f) {
                            val pan = event.calculatePan()
                            val maxX = size.width * (scale - 1f) / 2f
                            offsetX = (offsetX + pan.x).coerceIn(-maxX, maxX)
                        } else {
                            offsetX = 0f
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = {
                        scale = if (scale > 1f) 1f else 2f
                        offsetX = 0f
                    },
                    onTap = { o ->
                        val h = size.height
                        when {
                            o.y < h * 0.25f -> scope.launch { list.animateScrollBy(-h * 0.75f) }
                            o.y > h * 0.75f -> scope.launch { list.animateScrollBy(h * 0.75f) }
                            else -> onToggleMenu()
                        }
                    },
                )
            },
    ) {
        val targetW = constraints.maxWidth
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offsetX
            },
        ) {
            itemsIndexed(loader.states, key = { i, _ -> i }) { i, st ->
                PageImage(st, targetW, fit = false, onRetry = { scope.launch { loader.retry(i) } })
            }
            item(key = "end") { ChapterEnd(loader.chapter, next, onNext) }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Посторінковий режим
// ---------------------------------------------------------------------------------------------

@Composable
private fun PagedView(
    loader: ChapterPages,
    mode: MangaMode,
    startPage: Int,
    onPage: (Int) -> Unit,
    next: ChapterEntry?,
    onNext: () -> Unit,
    onToggleMenu: () -> Unit,
    jump: JumpBus,
) {
    val count = loader.states.size
    val pager = rememberPagerState(initialPage = startPage.coerceIn(0, maxOf(0, count - 1))) { count + 1 }
    val scope = rememberCoroutineScope()
    var zoomed by remember { mutableStateOf(false) }
    jump.jump = { p -> pager.scrollToPage(p) }

    LaunchedEffect(pager) {
        snapshotFlow { pager.currentPage }.collect { p -> onPage(p.coerceAtMost(count - 1)) }
    }
    // Догорнули до кінця — за мить відкриваємо наступний розділ
    LaunchedEffect(pager, next) {
        snapshotFlow { pager.settledPage }.collect { p ->
            if (p == count && next != null) {
                delay(650)
                if (pager.settledPage == count) onNext()
            }
        }
    }
    LaunchedEffect(Unit) {
        VolumeKeys.events.collect { d -> pager.animateScrollToPage((pager.currentPage + d).coerceIn(0, count)) }
    }

    fun turn(d: Int) = scope.launch { pager.animateScrollToPage((pager.currentPage + d).coerceIn(0, count)) }

    val tapHandler = Modifier.pointerInput(mode) {
        detectTapGestures { o ->
            val w = size.width
            val h = size.height
            if (mode == MangaMode.VERTICAL) {
                when {
                    o.y < h * 0.3f -> turn(-1)
                    o.y > h * 0.7f -> turn(1)
                    else -> onToggleMenu()
                }
            } else {
                val forward = if (mode == MangaMode.RTL) -1 else 1
                when {
                    o.x < w * 0.3f -> turn(-forward)
                    o.x > w * 0.7f -> turn(forward)
                    else -> onToggleMenu()
                }
            }
        }
    }

    val pageContent: @Composable (Int) -> Unit = { i ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            if (i >= count) {
                Box(Modifier.fillMaxSize().then(tapHandler), contentAlignment = Alignment.Center) {
                    ChapterEnd(loader.chapter, next, onNext)
                }
            } else {
                ZoomablePage(onZoomChange = { zoomed = it }, onTap = tapHandler) {
                    PageImage(loader.states[i], constraints.maxWidth, fit = true, onRetry = { scope.launch { loader.retry(i) } })
                }
            }
        }
    }

    if (mode == MangaMode.VERTICAL) {
        VerticalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = !zoomed, beyondViewportPageCount = 1) { pageContent(it) }
    } else {
        val dir = if (mode == MangaMode.RTL) LayoutDirection.Rtl else LayoutDirection.Ltr
        androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides dir) {
            HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = !zoomed, beyondViewportPageCount = 1) { i ->
                androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { pageContent(i) }
            }
        }
    }
}

/** Сторінка зі щипковим масштабом і подвійним дотиком. */
@Composable
private fun ZoomablePage(onZoomChange: (Boolean) -> Unit, onTap: Modifier, content: @Composable () -> Unit) {
    val scale = remember { Animatable(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val scope = rememberCoroutineScope()
    BoxWithConstraints(
        Modifier.fillMaxSize().clipToBounds()
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val multi = event.changes.count { it.pressed } >= 2
                        if (multi || scale.value > 1.01f) {
                            val z = event.calculateZoom()
                            val pan = event.calculatePan()
                            val s = (scale.value * z).coerceIn(1f, 4f)
                            scope.launch { scale.snapTo(s) }
                            val maxX = size.width * (s - 1f) / 2f
                            val maxY = size.height * (s - 1f) / 2f
                            val nx = (offset.x + pan.x).coerceIn(-maxX, maxX)
                            val ny = (offset.y + pan.y).coerceIn(-maxY, maxY)
                            // На краю збільшеної сторінки віддаємо жест гортанню
                            val atEdge = !multi && abs(pan.x) > abs(pan.y) && (nx == offset.x)
                            offset = Offset(nx, ny)
                            if (!atEdge) event.changes.forEach { if (it.positionChanged()) it.consume() }
                            onZoomChange(s > 1.01f && !atEdge)
                        }
                    } while (event.changes.any { it.pressed })
                    if (scale.value <= 1.01f) {
                        offset = Offset.Zero
                        onZoomChange(false)
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { o ->
                    scope.launch {
                        if (scale.value > 1.01f) {
                            scale.animateTo(1f, spring(stiffness = 500f))
                            offset = Offset.Zero
                            onZoomChange(false)
                        } else {
                            scale.animateTo(2.2f, spring(stiffness = 500f))
                            offset = Offset((size.width / 2f - o.x) * 1.2f, (size.height / 2f - o.y) * 1.2f)
                            onZoomChange(true)
                        }
                    }
                })
            }
            .then(onTap),
    ) {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                translationX = offset.x
                translationY = offset.y
            },
            contentAlignment = Alignment.Center,
        ) { content() }
    }
}

@Composable
private fun PageImage(st: PageState, targetW: Int, fit: Boolean, onRetry: () -> Unit) {
    when (st) {
        is PageState.Loading -> Box(
            if (fit) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(0.7f),
            contentAlignment = Alignment.Center,
        ) {
            if (st.progress > 0) {
                CircularProgressIndicator(progress = { st.progress / 100f }, color = MaterialTheme.colorScheme.primary)
            } else {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f))
            }
        }
        is PageState.Failed -> Box(
            if (fit) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(0.9f),
            contentAlignment = Alignment.Center,
        ) { ErrorBox(st.message, onRetry, Modifier) }
        is PageState.Ready -> {
            val decoded by produceState<Decoded?>(null, st.file, targetW) {
                value = withContext(Dispatchers.IO) { runCatching { decode(st.file, targetW) }.getOrNull() }
            }
            val d = decoded
            if (d == null) {
                Box(if (fit) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(0.7f))
            } else if (fit && d.strips.size == 1) {
                Image(d.strips[0], null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            } else {
                val strips: @Composable () -> Unit = {
                    d.strips.forEach { s ->
                        Image(
                            s, null,
                            Modifier.fillMaxWidth().aspectRatio(s.width.toFloat() / s.height),
                            contentScale = ContentScale.FillBounds,
                        )
                    }
                }
                if (fit) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { strips() }
                } else {
                    Column(Modifier.fillMaxWidth()) { strips() }
                }
            }
        }
    }
}

@Composable
private fun ChapterEnd(chapter: ChapterEntry, next: ChapterEntry?, onNext: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Filled.AutoStories, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.m_chapter_end, chapter.name), color = Color.White.copy(alpha = 0.75f), textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        if (next != null) {
            Text(next.name, color = Color.White, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            Button(onClick = onNext) {
                Icon(Icons.Filled.SkipNext, null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.m_next_chapter))
            }
        } else {
            Text(stringResource(R.string.m_no_next), color = Color.White.copy(alpha = 0.6f))
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Меню читалки
// ---------------------------------------------------------------------------------------------

@Composable
private fun ReaderMenu(
    visible: Boolean,
    title: String,
    chapterName: String,
    mode: MangaMode,
    page: Int,
    count: Int,
    hasPrev: Boolean,
    hasNext: Boolean,
    onBack: () -> Unit,
    onMode: (MangaMode) -> Unit,
    onSeek: (Int) -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
) {
    val bar = Color(0xF01A1012)
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible, enter = slideInVertically { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Surface(color = bar, contentColor = Color.White) {
                Row(Modifier.fillMaxWidth().statusBarsPadding().height(60.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            chapterName, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.7f),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    var open by remember { mutableStateOf(false) }
                    Box {
                        IconButton(onClick = { open = true }) { Icon(Icons.Filled.AutoStories, stringResource(R.string.m_reader_mode)) }
                        DropdownMenu(open, onDismissRequest = { open = false }) {
                            MangaMode.entries.forEach { m ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(m.label()),
                                            color = if (m == mode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        )
                                    },
                                    onClick = { open = false; onMode(m) },
                                )
                            }
                        }
                    }
                }
            }
        }
        AnimatedVisibility(
            visible, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Surface(color = bar, contentColor = Color.White) {
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 4.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(onClick = onPrev, enabled = hasPrev) { Icon(Icons.Filled.SkipPrevious, stringResource(R.string.m_prev_chapter)) }
                    Text("${(page + 1).coerceAtMost(maxOf(count, 1))}", style = MaterialTheme.typography.labelMedium)
                    if (count > 1) {
                        var drag by remember(page) { mutableFloatStateOf(page.toFloat()) }
                        Slider(
                            value = drag.coerceIn(0f, (count - 1).toFloat()),
                            onValueChange = { drag = it },
                            onValueChangeFinished = { onSeek(drag.toInt()) },
                            valueRange = 0f..(count - 1).toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                            ),
                            modifier = Modifier.weight(1f).height(40.dp)
                                .graphicsLayer { if (mode == MangaMode.RTL) scaleX = -1f },
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    Text("$count", style = MaterialTheme.typography.labelMedium)
                    IconButton(onClick = onNext, enabled = hasNext) { Icon(Icons.Filled.SkipNext, stringResource(R.string.m_next_chapter)) }
                }
            }
        }
    }
}
