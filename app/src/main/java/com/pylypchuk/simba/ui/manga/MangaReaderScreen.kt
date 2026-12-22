package com.pylypchuk.simba.ui.manga

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.os.Build
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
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
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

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

    suspend fun load(mangaId: String, sourceId: Long, fromEnd: Boolean) {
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
            // До попереднього розділу заходимо знизу. Завантажуємо спершу його останні сторінки.
            val order = if (fromEnd) pages.indices.reversed() else pages.indices
            kotlinx.coroutines.coroutineScope { order.forEach { i -> launch { fetch(i) } } }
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

private val sizeCache = java.util.concurrent.ConcurrentHashMap<String, IntArray>()

/** Ширина й висота зображення — лише із заголовка файлу, без декодування. */
private fun imageSize(file: File): IntArray? = sizeCache[file.absolutePath] ?: run {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    runCatching { BitmapFactory.decodeFile(file.absolutePath, o) }
    if (o.outWidth > 0 && o.outHeight > 0) intArrayOf(o.outWidth, o.outHeight).also { sizeCache[file.absolutePath] = it } else null
}

/** Співвідношення ширини до висоти зображення (0 — невідомо). */
private fun imageRatio(file: File): Float = imageSize(file)?.let { it[0].toFloat() / it[1] } ?: 0f

// ---- Вебтун: довгу сторінку ріжемо на смуги, і кожна смуга — окремий рядок стрічки ----
// Декодуються лише смуги на екрані й поруч. Раніше сторінка декодувалася цілою (вебтун — це 40+ МБ),
// кеш вміщав одну-дві, і сторінка, що поверталася на екран, до секунди лишалася чорною.

/** Найбільша висота смуги, у ширинах сторінки: на телефоні це трохи більше пів екрана. */
private const val STRIP_ASPECT = 1.5f

/** Скільки смуг у сторінці; звичайна сторінка манги — одна. */
private fun stripCount(w: Int, h: Int): Int = maxOf(1, kotlin.math.ceil(h / (w * STRIP_ASPECT)).toInt())

/** Верхня межа смуги [j] з [n] у пікселях файлу (межа [n] — висота сторінки). */
private fun stripTop(h: Int, n: Int, j: Int): Int = (h.toLong() * j / n).toInt()

private val stripCache = object : LruCache<String, ImageBitmap>((Runtime.getRuntime().maxMemory() / 4).toInt()) {
    override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
}
private val stripLocks = java.util.concurrent.ConcurrentHashMap<String, Any>()

/** Забуває декодовані сторінки; ті, що зараз на екрані, лишаються. */
internal fun releaseReaderImages() {
    stripCache.evictAll()
    decodedCache.evictAll()
}

private fun stripKey(file: File, top: Int, bottom: Int, targetW: Int) = "${file.absolutePath}#$top-$bottom@$targetW"

/** Декодує смугу [top, bottom) файлу під ширину стрічки [targetW]. Ту саму смугу двічі одночасно не декодуємо. */
private fun decodeStrip(file: File, w: Int, h: Int, top: Int, bottom: Int, targetW: Int): ImageBitmap? {
    val key = stripKey(file, top, bottom, targetW)
    stripCache.get(key)?.let { return it }
    val lock = stripLocks.getOrPut(key) { Any() }
    try {
        synchronized(lock) {
            stripCache.get(key)?.let { return it }
            var sample = 1
            while (w / (sample * 2) >= targetW) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = if (top == 0 && bottom >= h) {
                BitmapFactory.decodeFile(file.absolutePath, opts)
            } else {
                runCatching {
                    val dec = if (Build.VERSION.SDK_INT >= 31) {
                        BitmapRegionDecoder.newInstance(file.absolutePath)
                    } else {
                        @Suppress("DEPRECATION")
                        BitmapRegionDecoder.newInstance(file.absolutePath, false)
                    }
                    try { dec?.decodeRegion(Rect(0, top, w, bottom), opts) } finally { dec?.recycle() }
                }.getOrNull() ?: cropStrip(file, opts, sample, top, bottom)
            } ?: return null
            return bmp.asImageBitmap().also { stripCache.put(key, it) }
        }
    } finally {
        stripLocks.remove(key, lock)
    }
}

/** Для форматів, які не декодуються частинами (як-от GIF): декодуємо цілим і вирізаємо смугу. */
private fun cropStrip(file: File, opts: BitmapFactory.Options, sample: Int, top: Int, bottom: Int): Bitmap? {
    val full = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
    val y = (top / sample).coerceIn(0, full.height - 1)
    val sh = ((bottom - top) / sample).coerceIn(1, full.height - y)
    return Bitmap.createBitmap(full, 0, y, full.width, sh).also { if (it !== full) full.recycle() }
}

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
    // Вимкнені клавіші гучності знову змінюють гучність, як у будь-якому застосунку
    DisposableEffect(prefs.volumeKeys) {
        VolumeKeys.enabled = prefs.volumeKeys
        onDispose { VolumeKeys.enabled = false }
    }
    DisposableEffect(Unit) { onDispose { MangaGraph.library.flush() } }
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

    // Завантажувачі розділів живуть, поки відкрита читалка: у безшовній стрічці кілька розділів показуються
    // разом, і повернення до попереднього не завантажує його знову
    val loadScope = rememberCoroutineScope()
    val loaders = remember { HashMap<String, ChapterPages>() }
    fun loaderFor(c: ChapterEntry, fromEnd: Boolean = false): ChapterPages = loaders.getOrPut(c.url) {
        ChapterPages(c).also { l -> loadScope.launch { l.load(mangaId, manga.sourceId, fromEnd) } }
    }
    val loader = loaderFor(chapter)

    // Поточна сторінка (у межах розділу); count + 1 — сторінка-перехід до наступного розділу
    var current by remember { mutableIntStateOf(chapter.lastPage.takeIf { !chapter.read } ?: 0) }
    // Явний перехід (кнопки, кінець розділу) перебудовує стрічку; безшовна прокрутка — ні
    var epoch by remember { mutableIntStateOf(0) }
    val count = loader.states.size

    fun goChapter(c: ChapterEntry?) {
        if (c == null) return
        chapterUrl = c.url
        current = c.lastPage.takeIf { !c.read } ?: 0
        epoch++
    }
    // Зберігаємо місце; остання сторінка — розділ прочитано
    LaunchedEffect(chapterUrl, count) {
        if (count == 0) return@LaunchedEffect
        snapshotFlow { current }.distinctUntilChanged().collect { p ->
            // Під час переходу нова сторінка вже відома, а лічильник ще від попереднього розділу.
            if (chapterUrl != chapter.url) return@collect
            val page = p.coerceIn(0, count - 1)
            MangaGraph.library.setProgress(mangaId, chapter.url, page, count, read = p >= count - 1)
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
            mode == MangaMode.WEBTOON -> androidx.compose.runtime.key(epoch, mode, prefs.seamless) {
                WebtoonView(
                    chapters = manga.chapters,
                    start = chapter,
                    startPage = current,
                    seamless = prefs.seamless,
                    tapTurn = prefs.tapTurn,
                    loaderFor = ::loaderFor,
                    onPosition = { c, page ->
                        if (c.url != chapterUrl) chapterUrl = c.url
                        current = page
                    },
                    onChapterDone = { c, n -> if (n > 0) MangaGraph.library.markDone(mangaId, c.url, n) },
                    onNext = { goChapter(it) },
                    onToggleMenu = { menuVisible = !menuVisible },
                    jump = bus,
                )
            }
            else -> androidx.compose.runtime.key(chapterUrl, mode) {
                PagedView(
                    loader, mode, startPage = current, onPage = { current = it }, tapTurn = prefs.tapTurn,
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
            seamless = prefs.seamless,
            onSeamless = { v -> MangaGraph.library.updatePrefs { it.copy(seamless = v) } },
            tapTurn = prefs.tapTurn,
            onTapTurn = { v -> MangaGraph.library.updatePrefs { it.copy(tapTurn = v) } },
            volumeKeys = prefs.volumeKeys,
            onVolumeKeys = { v -> MangaGraph.library.updatePrefs { it.copy(volumeKeys = v) } },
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

/** Рядок стрічки: сторінка розділу, роздільник між розділами, кінець, завантаження чи помилка розділу. */
private sealed interface Row_ {
    val key: String
    /** Смуга [strip] сторінки [i]. */
    data class Page(
        val ch: ChapterEntry,
        val loader: ChapterPages,
        val i: Int,
        val strip: Int,
        val pendingFromEnd: Boolean,
    ) : Row_ {
        override val key get() = if (strip == 0) "p|${ch.url}|$i" else "p|${ch.url}|$i|$strip"
    }
    data class Divider(val done: ChapterEntry, val next: ChapterEntry) : Row_ { override val key get() = "d|${done.url}" }
    data class End(val ch: ChapterEntry, val next: ChapterEntry?) : Row_ { override val key get() = "e|${ch.url}" }
    data class Loading(val ch: ChapterEntry) : Row_ { override val key get() = "l|${ch.url}" }
    data class Error(val ch: ChapterEntry, val message: String) : Row_ { override val key get() = "x|${ch.url}" }
}

/** Після зміни стрічки layoutInfo ще один кадр може містити індекси старих рядків. */
private fun List<Row_>.measuredRow(item: LazyListItemInfo): Row_? =
    getOrNull(item.index)?.takeIf { it.key == item.key }

/** При додаванні зверху тримаємо на місці видиму сторінку або межу під заглушкою. */
private fun LazyListState.keepWebtoonPosition(old: List<Row_>, rows: List<Row_>) {
    val first = layoutInfo.visibleItemsInfo.firstOrNull() ?: return
    val before = old.measuredRow(first) ?: return
    val index = if (rows.measuredRow(first) != null) first.index else rows.indexOfFirst { it.key == first.key }
    val below = old.getOrNull(first.index + 1)
    val replaced = when (before) {
        is Row_.Loading -> below is Row_.Divider && index < 0
        is Row_.Page -> before.pendingFromEnd && (rows.getOrNull(index) as? Row_.Page)?.pendingFromEnd == false
        else -> false
    }
    if (replaced && below != null) {
        // Замість заглушки з'явився цілий розділ або смуги довгої сторінки.
        // Рахуємо від нижнього краю заглушки, навіть якщо наступний рядок ще за екраном.
        val key = below.key
        val anchor = rows.indexOfFirst { it.key == key }
        if (anchor >= 0) requestScrollToItem(anchor, -first.offset - first.size)
    } else if (index - first.index >= 100) {
        // LazyColumn шукає ключі в межах 100 додаткових рядків. При менших зсувах
        // лишаємо прив'язку самій стрічці, щоб не переривати жест чи інерцію.
        requestScrollToItem(index, -first.offset)
    }
}

@Composable
private fun WebtoonView(
    chapters: List<ChapterEntry>,
    start: ChapterEntry,
    startPage: Int,
    seamless: Boolean,
    tapTurn: Boolean,
    loaderFor: (ChapterEntry, Boolean) -> ChapterPages,
    onPosition: (ChapterEntry, Int) -> Unit,
    onChapterDone: (ChapterEntry, Int) -> Unit,
    onNext: (ChapterEntry) -> Unit,
    onToggleMenu: () -> Unit,
    jump: JumpBus,
) {
    // У списку джерела новіші розділи вище: наступний за читанням має менший індекс
    val byUrl = remember(chapters) { chapters.withIndex().associate { it.value.url to it.index } }
    fun nextOf(c: ChapterEntry) = byUrl[c.url]?.let { chapters.getOrNull(it - 1) }
    fun prevOf(c: ChapterEntry) = byUrl[c.url]?.let { chapters.getOrNull(it + 1) }

    // Розділи, що зараз у стрічці (у безшовному режимі їх стає більше під час читання)
    val initial = remember { loaderFor(start, false) }
    val segments = remember { mutableStateListOf(initial) }
    val initialIndex = segments.indexOf(initial)
    val rows: List<Row_> = segments.flatMapIndexed { si, l ->
        val ch = l.chapter
        val out = ArrayList<Row_>()
        when {
            l.error != null -> out += Row_.Error(ch, l.error!!)
            !l.ready -> out += Row_.Loading(ch)
            else -> l.states.forEachIndexed { i, st ->
                // Довга сторінка — кілька смуг; розмір відомий із заголовка, щойно файл завантажено
                val n = (st as? PageState.Ready)?.let { r -> imageSize(r.file)?.let { stripCount(it[0], it[1]) } } ?: 1
                val pendingFromEnd = si < initialIndex && st is PageState.Loading
                for (j in 0 until n) out += Row_.Page(ch, l, i, j, pendingFromEnd)
            }
        }
        val next = nextOf(ch)
        if (si < segments.lastIndex) {
            out += Row_.Divider(ch, segments[si + 1].chapter)
        } else if (!seamless || next == null) {
            out += Row_.End(ch, next)
        } else if (l.ready) {
            out += Row_.Divider(ch, next)
        }
        out
    }

    val list = rememberLazyListState(
        initialFirstVisibleItemIndex = rows.indexOfFirst { it is Row_.Page && it.ch.url == start.url && it.i == startPage }
            .takeIf { it >= 0 } ?: startPage.coerceIn(0, maxOf(0, rows.size - 1)),
    )
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val screenH = with(density) { LocalConfiguration.current.screenHeightDp.dp.toPx() }
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var zoomAnim by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val tapTurnNow by androidx.compose.runtime.rememberUpdatedState(tapTurn)
    var targetW by remember { mutableIntStateOf(0) }
    var latestRows by remember(list) { mutableStateOf(rows) }
    SideEffect {
        if (seamless) list.keepWebtoonPosition(latestRows, rows)
        latestRows = rows
    }

    jump.jump = { p ->
        val url = start.url
        val idx = latestRows.indexOfFirst { it is Row_.Page && it.ch.url == url && it.i == p }
        if (idx >= 0) list.scrollToItem(idx)
    }

    // Де читач: перша видима сторінка
    LaunchedEffect(list) {
        var lastUrl: String? = null
        snapshotFlow {
            val first = list.layoutInfo.visibleItemsInfo.firstOrNull { (it.key as? String)?.startsWith("p|") == true }
            first?.let { latestRows.measuredRow(it) as? Row_.Page }
        }.distinctUntilChanged().collect { r ->
            if (r == null) return@collect
            val was = lastUrl
            if (was != null && was != r.ch.url) {
                // Перейшли вниз до наступного розділу — попередні, що були вище, прочитані повністю
                val from = segments.indexOfFirst { it.chapter.url == was }
                val to = segments.indexOf(r.loader)
                if (from in 0 until to) for (k in from until to) segments[k].let { onChapterDone(it.chapter, it.states.size) }
            }
            lastUrl = r.ch.url
            onPosition(r.ch, r.i)
        }
    }

    // Розділ прочитано, щойно на екрані з'явився його кінець (позначка "далі" чи роздільник). Перша видима
    // сторінка до останньої часто не доходить: остання сторінка коротша за екран і не стає "першою".
    LaunchedEffect(list) {
        snapshotFlow {
            list.layoutInfo.visibleItemsInfo.mapNotNull { info ->
                when (val r = latestRows.measuredRow(info)) {
                    is Row_.End -> r.ch
                    is Row_.Divider -> r.done
                    else -> null
                }
            }.map { it.url }.toSet()
        }.distinctUntilChanged().collect { urls ->
            for (u in urls) segments.firstOrNull { it.chapter.url == u }?.let { loader ->
                val n = loader.states.size
                if (n > 0) onChapterDone(loader.chapter, n)
            }
        }
    }

    // Безшовно: наближаємось до кінця — дочіплюємо наступний розділ; тягнемо вгору на самому початку — попередній
    if (seamless) {
        LaunchedEffect(list) {
            snapshotFlow {
                val info = list.layoutInfo
                val last = info.visibleItemsInfo.lastOrNull() ?: return@snapshotFlow false to false
                // "Близько до кінця" рахуємо в сторінках: довга сторінка займає кілька рядків стрічки
                val nearEnd = when (val r = latestRows.measuredRow(last)) {
                    is Row_.Page -> r.loader == segments.last() && r.i >= r.loader.states.size - 4
                    null -> false
                    else -> last.index >= info.totalItemsCount - 4
                }
                // Заглушка на самому верху ще не є початком розділу. Не перестрибуємо через нього.
                val atTop = !list.canScrollBackward && list.isScrollInProgress &&
                    when (val head = latestRows.measuredRow(info.visibleItemsInfo.first())) {
                        is Row_.Page -> head.loader == segments.first() && !head.pendingFromEnd
                        is Row_.Error -> head.ch.url == segments.first().chapter.url
                        else -> false
                    }
                nearEnd to atTop
            }.distinctUntilChanged().collect { (nearEnd, atTop) ->
                if (nearEnd) {
                    val tail = segments.last()
                    val next = nextOf(tail.chapter)
                    if (next != null && tail.ready) segments.add(loaderFor(next, false))
                }
                if (atTop) {
                    val prev = prevOf(segments.first().chapter)
                    if (prev != null) segments.add(0, loaderFor(prev, true))
                }
            }
        }
    }

    // Наперед декодуємо сусідні смуги (близько трьох екранів униз і одного вгору), щоб під час прокрутки
    // вони не з'являлися порожніми. Нова позиція скасовує застарілий список.
    LaunchedEffect(list, targetW) {
        if (targetW <= 0) return@LaunchedEffect
        snapshotFlow { list.firstVisibleItemIndex }.distinctUntilChanged().collectLatest { i ->
            withContext(Dispatchers.IO) {
                for (k in listOf(i + 1, i + 2, i + 3, i + 4, i + 5, i - 1, i - 2)) {
                    ensureActive()
                    val r = latestRows.getOrNull(k) as? Row_.Page ?: continue
                    val st = r.loader.states.getOrNull(r.i) as? PageState.Ready ?: continue
                    val sz = imageSize(st.file) ?: continue
                    val n = stripCount(sz[0], sz[1])
                    if (r.strip >= n) continue
                    runCatching { decodeStrip(st.file, sz[0], sz[1], stripTop(sz[1], n, r.strip), stripTop(sz[1], n, r.strip + 1), targetW) }
                }
            }
        }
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
                            zoomAnim?.cancel()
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
                    onDoubleTap = { o ->
                        // Плавно, і місце під пальцем лишається під пальцем: інакше після різкого стрибка
                        // масштабу важко зрозуміти, де ти на сторінці
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val s0 = scale
                        val s1 = if (s0 > 1.01f) 1f else 2f
                        val x0 = offsetX
                        // Точка стрічки під пальцем (відносно центру, у масштабі 1)
                        val fx = (o.x - cx - x0) / s0
                        var scrolled = 0f
                        zoomAnim?.cancel()
                        zoomAnim = scope.launch {
                            androidx.compose.animation.core.animate(0f, 1f, animationSpec = tween(280, easing = FastOutSlowInEasing)) { t, _ ->
                                val s = s0 + (s1 - s0) * t
                                val maxX = size.width * (s - 1f) / 2f
                                offsetX = (o.x - cx - fx * s).coerceIn(-maxX, maxX)
                                scale = s
                                // Вертикаль — прокруткою стрічки (вона сама масштабується навколо центру)
                                val want = (o.y - cy) * (1f / s0 - 1f / s)
                                list.dispatchRawDelta(want - scrolled)
                                scrolled = want
                            }
                        }
                    },
                    onTap = { o ->
                        val h = size.height
                        when {
                            !tapTurnNow -> onToggleMenu()
                            o.y < h * 0.25f -> scope.launch { list.animateScrollBy(-h * 0.75f) }
                            o.y > h * 0.75f -> scope.launch { list.animateScrollBy(h * 0.75f) }
                            else -> onToggleMenu()
                        }
                    },
                )
            },
    ) {
        targetW = constraints.maxWidth
        val w = constraints.maxWidth
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offsetX
            },
        ) {
            items(rows, key = { it.key }, contentType = { it::class }) { r ->
                when (r) {
                    is Row_.Page -> {
                        val st = r.loader.states[r.i]
                        val sz = (st as? PageState.Ready)?.let { imageSize(it.file) }
                        if (st is PageState.Ready && sz != null) {
                            PageStrip(st.file, sz[0], sz[1], r.strip, w)
                        } else {
                            PageImage(st, w, fit = false, onRetry = { scope.launch { r.loader.retry(r.i) } })
                        }
                    }
                    is Row_.Divider -> ChapterDivider(r.done, r.next)
                    is Row_.End -> ChapterEnd(r.ch, r.next) { r.next?.let(onNext) }
                    is Row_.Loading -> Box(Modifier.fillMaxWidth().height(with(density) { (screenH * 0.6f).toDp() }), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                    is Row_.Error -> ErrorBox(r.message, onRetry = null, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

/**
 * Смуга сторінки вебтуна. Висота відома одразу (із заголовка файлу), тож стрічка не відскакує, а декодується
 * лише ця смуга. Межі смуг округлюємо від початку сторінки, щоб сусідні смуги стикувалися без щілин.
 */
@Composable
private fun PageStrip(file: File, w: Int, h: Int, strip: Int, targetW: Int) {
    val n = stripCount(w, h)
    val top = stripTop(h, n, strip.coerceIn(0, n - 1))
    val bottom = stripTop(h, n, strip.coerceIn(0, n - 1) + 1)
    val key = stripKey(file, top, bottom, targetW)
    // Готова смуга з кешу — одразу, без порожнього кадру
    val bmp by produceState(stripCache.get(key), key) {
        if (value == null) value = withContext(Dispatchers.IO) { runCatching { decodeStrip(file, w, h, top, bottom, targetW) }.getOrNull() }
    }
    Box(
        Modifier.fillMaxWidth().layout { m, c ->
            val width = c.maxWidth
            val y0 = (top.toDouble() * width / w).roundToInt()
            val y1 = (bottom.toDouble() * width / w).roundToInt()
            val p = m.measure(Constraints.fixed(width, maxOf(1, y1 - y0)))
            layout(width, p.height) { p.place(0, 0) }
        },
    ) {
        bmp?.let { StripImage(it, Modifier.fillMaxSize()) }
    }
}

/** Пензель для смуг: з фільтрацією, але без згладжування країв. */
private val stripPaint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)

/**
 * Смуга сторінки, розтягнута на весь свій рядок. Малюємо без згладжування країв: коли стрічку збільшено
 * щипком, межа між сусідніми смугами падає посеред пікселя, і два згладжені краї разом не вкривали його
 * повністю. Крізь такий піксель просвічував чорний фон, і на межі проступала тонка сіра лінія.
 * Без згладжування кожен піксель на межі цілком належить одній зі смуг.
 */
@Composable
private fun StripImage(bmp: ImageBitmap, modifier: Modifier) {
    Spacer(
        modifier.drawWithCache {
            val src = bmp.asAndroidBitmap()
            val dst = Rect(0, 0, size.width.roundToInt(), size.height.roundToInt())
            onDrawBehind { drawIntoCanvas { it.nativeCanvas.drawBitmap(src, null, dst, stripPaint) } }
        },
    )
}

/** Позначка між розділами в безшовній стрічці. */
@Composable
private fun ChapterDivider(done: ChapterEntry, next: ChapterEntry) {
    Column(
        Modifier.fillMaxWidth().background(Color(0xFF120A0C)).padding(horizontal = 32.dp, vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.width(56.dp).height(3.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp)))
        Spacer(Modifier.height(14.dp))
        Text(
            stringResource(R.string.m_chapter_done, done.name), color = Color.White.copy(alpha = 0.6f),
            style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(R.string.m_next_up, next.name), color = Color.White,
            style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(14.dp))
        Box(Modifier.width(56.dp).height(3.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp)))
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
    tapTurn: Boolean,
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

    // Прогрес — лише коли сторінка вже стала: запис у бібліотеку перескладає весь екран, і посеред
    // анімації гортання це давало пропущений кадр (сторінка "смикалась" під кінець)
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { p -> onPage(p.coerceAtMost(count - 1)) }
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

    val tapHandler = Modifier.pointerInput(mode, tapTurn) {
        detectTapGestures { o ->
            val w = size.width
            val h = size.height
            if (!tapTurn) {
                onToggleMenu()
            } else if (mode == MangaMode.VERTICAL) {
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

    // Типова доводка — пружина, що бере швидкість пальця: на швидкому свайпі сторінка проскакує
    // ціль і повертається назад ("трусіння" в кінці). tween не проскакує, але ігнорує швидкість —
    // ривок на стику. SmoothSnapSpec підхоплює швидкість і зупиняється рівно на сторінці.
    val fling = androidx.compose.foundation.pager.PagerDefaults.flingBehavior(
        state = pager,
        snapAnimationSpec = remember { SmoothSnapSpec() },
    )
    if (mode == MangaMode.VERTICAL) {
        VerticalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = !zoomed, beyondViewportPageCount = 1, flingBehavior = fling) { pageContent(it) }
    } else {
        val dir = if (mode == MangaMode.RTL) LayoutDirection.Rtl else LayoutDirection.Ltr
        androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides dir) {
            HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = !zoomed, beyondViewportPageCount = 1, flingBehavior = fling) { i ->
                androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { pageContent(i) }
            }
        }
    }
}

/** Сторінка зі щипковим масштабом і подвійним дотиком. */
@Composable
private fun ZoomablePage(onZoomChange: (Boolean) -> Unit, onTap: Modifier, content: @Composable () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val scope = rememberCoroutineScope()
    var zoomAnim by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    BoxWithConstraints(
        Modifier.fillMaxSize().clipToBounds()
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val multi = event.changes.count { it.pressed } >= 2
                        if (multi || scale > 1.01f) {
                            if (multi) zoomAnim?.cancel()
                            val z = event.calculateZoom()
                            val pan = event.calculatePan()
                            val s = (scale * z).coerceIn(1f, 4f)
                            scale = s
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
                    if (scale <= 1.01f && zoomAnim?.isActive != true) {
                        scale = 1f
                        offset = Offset.Zero
                        onZoomChange(false)
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { o ->
                    // Масштаб і зсув їдуть разом: місце під пальцем лишається під пальцем
                    val zoomIn = scale <= 1.01f
                    val s1 = if (zoomIn) 2.2f else 1f
                    val o1 = if (zoomIn) Offset((size.width / 2f - o.x) * (s1 - 1f), (size.height / 2f - o.y) * (s1 - 1f)) else Offset.Zero
                    val s0 = scale
                    val o0 = offset
                    onZoomChange(zoomIn)
                    zoomAnim?.cancel()
                    zoomAnim = scope.launch {
                        androidx.compose.animation.core.animate(0f, 1f, animationSpec = tween(280, easing = FastOutSlowInEasing)) { t, _ ->
                            scale = s0 + (s1 - s0) * t
                            offset = o0 + (o1 - o0) * t
                        }
                    }
                })
            }
            .then(onTap),
    ) {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale
                scaleY = scale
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
            // Готове зображення з кешу — одразу, без порожнього кадру
            val decoded by produceState(decodedCache.get("${st.file.absolutePath}@$targetW"), st.file, targetW) {
                if (value == null) value = withContext(Dispatchers.IO) { runCatching { decode(st.file, targetW) }.getOrNull() }
            }
            val d = decoded
            // У стрічці сторінка одразу займає свою справжню висоту (розмір читаємо із заголовка файлу).
            // Інакше сторінка, що повертається на екран, спершу була б заглушкою іншої висоти, і стрічка
            // відскакувала б на початок цієї сторінки
            val ratio = if (fit) 0f else remember(st.file) { imageRatio(st.file) }
            if (!fit && ratio > 0f) {
                Column(Modifier.fillMaxWidth().aspectRatio(ratio)) {
                    d?.strips?.forEach { s -> StripImage(s, Modifier.fillMaxWidth().weight(s.height.toFloat())) }
                }
            } else if (d == null) {
                Box(if (fit) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(0.7f))
            } else if (fit && d.strips.size == 1) {
                Image(d.strips[0], null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            } else {
                val strips: @Composable () -> Unit = {
                    d.strips.forEach { s -> StripImage(s, Modifier.fillMaxWidth().aspectRatio(s.width.toFloat() / s.height)) }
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
    seamless: Boolean,
    onSeamless: (Boolean) -> Unit,
    tapTurn: Boolean,
    onTapTurn: (Boolean) -> Unit,
    volumeKeys: Boolean,
    onVolumeKeys: (Boolean) -> Unit,
    onSeek: (Int) -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
) {
    val bar = if (com.pylypchuk.simba.ui.theme.LocalDarkTheme.current) {
        MaterialTheme.colorScheme.surfaceContainer.copy(alpha = .96f)
    } else Color.Black.copy(alpha = .88f)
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
                    IconButton(onClick = { open = true }) {
                        Icon(Icons.Filled.AutoStories, stringResource(R.string.m_reader_mode))
                    }
                    if (open) {
                        MangaModeSheet(
                            mode = mode, onMode = onMode,
                            seamless = seamless, onSeamless = onSeamless,
                            tapTurn = tapTurn, onTapTurn = onTapTurn,
                            volumeKeys = volumeKeys, onVolumeKeys = onVolumeKeys,
                            onDismiss = { open = false },
                        )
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
