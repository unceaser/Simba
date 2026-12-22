package com.pylypchuk.simba

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.IntOffset
import com.pylypchuk.simba.data.BookEntry
import com.pylypchuk.simba.data.Position
import com.pylypchuk.simba.reader.PagedReaderScreen
import com.pylypchuk.simba.reader.ReaderScreen
import com.pylypchuk.simba.ui.ImportProgress
import com.pylypchuk.simba.ui.GroupBy
import com.pylypchuk.simba.ui.LibraryGroupScreen
import com.pylypchuk.simba.ui.LibraryScreen
import com.pylypchuk.simba.ui.QuotesScreen
import com.pylypchuk.simba.ui.ReadListScreen
import com.pylypchuk.simba.ui.CollectionsScreen
import com.pylypchuk.simba.ui.SettingsPage
import com.pylypchuk.simba.ui.SettingsScreen
import com.pylypchuk.simba.ui.StatsScreen
import com.pylypchuk.simba.ui.SessionSpan
import com.pylypchuk.simba.ui.SessionsScreen
import com.pylypchuk.simba.data.ReadingSession
import com.pylypchuk.simba.ui.manga.MangaBrowseScreen
import com.pylypchuk.simba.ui.manga.MangaDetailsScreen
import com.pylypchuk.simba.manga.ChapterNotifications
import com.pylypchuk.simba.ui.manga.MangaGlobalSearchScreen
import com.pylypchuk.simba.ui.manga.MangaMigrateScreen
import com.pylypchuk.simba.ui.manga.MangaReaderScreen
import com.pylypchuk.simba.ui.manga.MangaSourceScreen
import com.pylypchuk.simba.ui.manga.MangaWebViewScreen
import com.pylypchuk.simba.ui.manga.SourceSettingsScreen
import com.pylypchuk.simba.ui.theme.SimbaTheme
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Тривалість переходу між екранами та невелика затримка старту (≈2 кадри — на складання нового екрана). */
private const val NAV_MS = 320
private const val NAV_DELAY = 34
/** Різкий старт і довге м'яке гальмування (Material "emphasized decelerate"). */
private val NavEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

sealed interface Screen {
    data object Library : Screen
    data class Settings(val page: SettingsPage = SettingsPage.OVERVIEW) : Screen
    data object Quotes : Screen
    data object Stats : Screen
    /** Усі сесії читання полиці книг або манги. */
    data class Sessions(val manga: Boolean, val span: SessionSpan) : Screen
    /** Усі збірки книг або манги. */
    data class ReadLists(val manga: Boolean = false) : Screen
    data class ReadList(val id: String) : Screen

    /** @param jumpTo відкрити книгу одразу в цьому місці (наприклад, на цитаті) */
    data class Reader(val id: String, val jumpTo: Position? = null) : Screen

    // ---- Манга й манхва (розширення Mihon) ----
    data class MangaBrowse(val tab: Int = 0) : Screen
    data class MangaSource(val sourceId: Long, val latest: Boolean = false, val query: String? = null) : Screen
    data class MangaSearch(val query: String) : Screen
    data class MangaDetails(val id: String) : Screen
    data class MangaReader(val id: String, val chapterUrl: String) : Screen
    data class MangaWeb(val url: String, val sourceId: Long) : Screen
    data class MangaSourceSettings(val sourceId: Long) : Screen
    data object MangaStats : Screen
    data class MangaMigrate(val id: String) : Screen
    data class MangaList(val id: String) : Screen
    /** Автор, жанр, серія… — сторінка групи на полиці книг або манги. */
    data class LibraryGroup(val manga: Boolean, val by: String, val key: String) : Screen
}

/** Роздільник полів у збереженому стеку: у посиланнях і запитах може трапитися будь-що, крім нього. */
private const val SEP = '\u001F'

/** Стек екранів переживає перезапуск активності (наприклад, після зміни мови). */
private val StackSaver = Saver<MutableList<Screen>, ArrayList<String>>(
    save = { list ->
        ArrayList(list.map { s ->
            when (s) {
                Screen.Library -> "L"
                is Screen.Settings -> "S|${s.page.name}"
                Screen.Quotes -> "Q"
                Screen.Stats -> "T"
                is Screen.Sessions -> "SS|${s.manga}|${s.span.name}"
                is Screen.ReadLists -> "RL|${s.manga}"
                is Screen.ReadList -> "R1|${s.id}"
                is Screen.Reader -> "B|${s.id}" + (s.jumpTo?.let { "|${it.chapter}|${it.block}|${it.offset}" } ?: "")
                is Screen.MangaBrowse -> "MB$SEP${s.tab}"
                is Screen.MangaSource -> "MS$SEP${s.sourceId}$SEP${s.latest}$SEP${s.query ?: ""}$SEP${s.query != null}"
                is Screen.MangaSearch -> "MQ$SEP${s.query}"
                is Screen.MangaDetails -> "MD$SEP${s.id}"
                is Screen.MangaReader -> "MR$SEP${s.id}$SEP${s.chapterUrl}"
                is Screen.MangaWeb -> "MW$SEP${s.url}$SEP${s.sourceId}"
                is Screen.MangaSourceSettings -> "MP$SEP${s.sourceId}"
                Screen.MangaStats -> "MT$SEP"
                is Screen.MangaMigrate -> "MM$SEP${s.id}"
                is Screen.MangaList -> "ML$SEP${s.id}"
                is Screen.LibraryGroup -> "MG$SEP${s.manga}$SEP${s.by}$SEP${s.key}"
            }
        })
    },
    restore = { saved ->
        saved.mapNotNull { str ->
            if (str.startsWith("M") && SEP in str) {
                val m = str.split(SEP)
                return@mapNotNull runCatching {
                    when (m[0]) {
                        "MB" -> Screen.MangaBrowse(m[1].toInt())
                        "MS" -> Screen.MangaSource(m[1].toLong(), m[2].toBoolean(), m[3].takeIf { m[4].toBoolean() })
                        "MQ" -> Screen.MangaSearch(m[1])
                        "MD" -> Screen.MangaDetails(m[1])
                        "MR" -> Screen.MangaReader(m[1], m[2])
                        "MW" -> Screen.MangaWeb(m[1], m[2].toLong())
                        "MP" -> Screen.MangaSourceSettings(m[1].toLong())
                        "MT" -> Screen.MangaStats
                        "MM" -> Screen.MangaMigrate(m[1])
                        "ML" -> Screen.MangaList(m[1])
                        "MG" -> Screen.LibraryGroup(m[1].toBoolean(), m[2], m[3])
                        else -> null
                    }
                }.getOrNull()
            }
            val p = str.split('|')
            when (p[0]) {
                "L" -> Screen.Library
                "S" -> Screen.Settings(SettingsPage.entries.find { it.name == p.getOrNull(1) } ?: SettingsPage.OVERVIEW)
                "Q" -> Screen.Quotes
                "T" -> Screen.Stats
                "SS" -> Screen.Sessions(
                    p.getOrNull(1).toBoolean(),
                    SessionSpan.entries.find { it.name == p.getOrNull(2) } ?: SessionSpan.ALL,
                )
                "RL" -> Screen.ReadLists(p.getOrNull(1).toBoolean())
                "R1" -> p.getOrNull(1)?.let { Screen.ReadList(it) }
                "B" -> p.getOrNull(1)?.let { id ->
                    val jump = if (p.size >= 5) Position(p[2].toInt(), p[3].toInt(), p[4].toInt()) else null
                    Screen.Reader(id, jump)
                }

                else -> null
            }
        }.ifEmpty { listOf(Screen.Library) }.toMutableStateList()
    },
)

class SimbaActivity : ComponentActivity() {
    private val incoming = mutableStateOf<Uri?>(null)
    private val chapterAlert = mutableStateOf<Intent?>(null)

    /** Мова інтерфейсу з налаштувань застосовується до всієї активності. */
    override fun attachBaseContext(newBase: Context) {
        val lang = Graph.settings.app.value.language
        L.init(newBase, lang)
        super.attachBaseContext(L.wrap(newBase, lang))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // На Android 15 після зміни мови вікно може відновитися з подвійними відступами.
        // Вимикаємо їх до першого доступу до decorView в enableEdgeToEdge().
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT >= 35) window.setDecorFitsSystemWindows(false)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            handleIntent(intent)
            // Справжній запуск (а не перезапуск екрана після зміни мови) — час глянути, чи є нова версія
            com.pylypchuk.simba.update.AppUpdater.onLaunch()
        }
        setContent {
            val app by Graph.settings.app.collectAsState()
            SimbaTheme(app.themeMode, app.palette) {
                // Край прокрутки — "гумкою": вміст зсувається й пружно повертається, а не розтягується
                // (системне розтягування Android 12+ спотворювало обкладинки)
                val rubber = remember { com.pylypchuk.simba.ui.components.RubberOverscrollFactory() }
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.foundation.LocalOverscrollFactory provides rubber,
                ) {
                    SimbaRoot(incoming.value, chapterAlert.value) {
                        incoming.value = null
                        chapterAlert.value = null
                    }
                }
            }
        }
        // Фон вікна потрібен лише до першого кадру: далі екрани непрозорі й самі себе зафарбовують.
        // Без нього GPU не заливає зайвий раз увесь екран на кожному кадрі.
        window.decorView.post { window.setBackgroundDrawable(null) }
        // Перше завантаження розділів — просимо дозвіл на сповіщення (Android 13+), щоб поступ
        // було видно, коли Simba закрита. Завантаження працюють і без нього, лише без сповіщення.
        if (Build.VERSION.SDK_INT >= 33) {
            lifecycleScope.launch {
                com.pylypchuk.simba.manga.MangaGraph.downloads.queue.first { it.isNotEmpty() }
                if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 41)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(i: Intent?) {
        if (i == null) return
        if (i.action == ChapterNotifications.OPEN) {
            chapterAlert.value = i
            return
        }
        val uri: Uri? = when (i.action) {
            Intent.ACTION_VIEW -> i.data
            Intent.ACTION_SEND -> if (Build.VERSION.SDK_INT >= 33) {
                i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                i.getParcelableExtra(Intent.EXTRA_STREAM)
            }

            else -> null
        }
        if (uri != null) incoming.value = uri
    }

    /** Будь-який дотик чи клавіша — людина не спить (таймер сну, облік сесій). */
    override fun onUserInteraction() {
        super.onUserInteraction()
        UserActivity.poke()
    }

    override fun onStart() {
        super.onStart()
        (application as SimbaApp).onScreenVisible()
    }

    override fun onStop() {
        (application as SimbaApp).onScreenHidden()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        // Повернулися в застосунок (наприклад, розблокували телефон після таймера сну)
        UserActivity.poke()
        // Застосунок довго відкритий — раз на добу знову перевіряємо оновлення
        com.pylypchuk.simba.update.AppUpdater.onResume()
        // Черга завантажень, що лишилась із минулого разу, — продовжуємо
        com.pylypchuk.simba.manga.MangaGraph.downloads.resume()
        // З фону Android дозволяє запустити сервіс не завжди, а звідси — завжди
        Graph.io.launch { com.pylypchuk.simba.manga.ChapterSchedule.reconcile() }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (VolumeKeys.enabled && (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP)) {
            VolumeKeys.events.tryEmit(if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) 1 else -1)
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (VolumeKeys.enabled && (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP)) {
            return true
        }
        return super.onKeyUp(keyCode, event)
    }
}

@Composable
private fun SimbaRoot(incoming: Uri?, chapterAlert: Intent?, onIncomingHandled: () -> Unit) {
    val stack = rememberSaveable(saver = StackSaver) { mutableListOf<Screen>(Screen.Library).toMutableStateList() }
    val snackbar = remember { SnackbarHostState() }
    var progress by remember { mutableStateOf<ImportProgress?>(null) }
    val scope = rememberCoroutineScope()
    val holder = rememberSaveableStateHolder()
    // Напрямок переходу: +1 — новий екран заїжджає справа, -1 — верхній від'їжджає вправо
    var navDir by remember { mutableIntStateOf(1) }

    fun push(s: Screen) {
        navDir = 1
        stack.add(s)
    }

    /** Закриває верхній екран і забуває його стан (прокрутку тощо), щоб наступне відкриття було «з нуля». */
    fun pop() {
        if (stack.size <= 1) return
        navDir = -1
        val closed = stack.removeAt(stack.lastIndex)
        if (closed !in stack) holder.removeState(closed.toString())
    }

    fun importBooks(uris: List<Uri>, openAfter: Boolean) {
        scope.launch {
            progress = ImportProgress(0, if (uris.size > 1) uris.size else 0)
            var last: BookEntry? = null
            var added = 0
            val errors = ArrayList<String>()
            uris.forEachIndexed { i, u ->
                try {
                    last = Graph.library.import(u)
                    added++
                } catch (t: Throwable) {
                    errors.add(t.message ?: L.s(R.string.error_unknown))
                }
                if (uris.size > 1) progress = ImportProgress(i + 1, uris.size)
            }
            progress = null
            val opened = last
            when {
                openAfter && opened != null -> push(Screen.Reader(opened.id))
                errors.isNotEmpty() && added == 0 -> snackbar.showSnackbar(L.s(R.string.import_failed, errors.first()))
                opened != null && uris.size == 1 -> snackbar.showSnackbar(L.s(R.string.import_added_one, opened.title))
                added > 0 -> snackbar.showSnackbar(L.p(R.plurals.import_added_many, added))
                else -> Unit
            }
        }
    }

    fun importFolder(tree: Uri) {
        scope.launch {
            progress = ImportProgress(0, 0)
            val result = runCatching {
                Graph.library.importFolder(tree) { done, total -> progress = ImportProgress(done, total) }
            }
            progress = null
            val r = result.getOrNull()
            when {
                r == null -> snackbar.showSnackbar(L.s(R.string.import_failed, result.exceptionOrNull()?.message ?: ""))
                r.total == 0 -> snackbar.showSnackbar(L.s(R.string.import_folder_empty))
                r.books.isEmpty() -> snackbar.showSnackbar(L.s(R.string.import_failed, r.folderName))
                else -> {
                    // Пропонуємо одразу зробити з папки збірку
                    val res = snackbar.showSnackbar(
                        message = if (r.added > 0) L.p(R.plurals.import_added_many, r.added) else L.s(R.string.import_all_present),
                        actionLabel = L.s(R.string.import_make_list),
                        duration = SnackbarDuration.Long,
                    )
                    if (res == SnackbarResult.ActionPerformed) {
                        val list = Graph.readlists.create(r.folderName.ifBlank { L.s(R.string.readlist_new) }, r.books.map { it.id })
                        push(Screen.ReadList(list.id))
                    }
                }
            }
        }
    }

    LaunchedEffect(chapterAlert) {
        val intent = chapterAlert ?: return@LaunchedEffect
        onIncomingHandled()
        val id = intent.data?.lastPathSegment ?: return@LaunchedEffect
        val entry = com.pylypchuk.simba.manga.MangaGraph.library.get(id) ?: return@LaunchedEffect
        if (entry.alertHistory == null) return@LaunchedEffect
        ChapterNotifications.dismiss(id)
        val chapter = intent.getStringExtra("chapter")
        val details = Screen.MangaDetails(id)
        if (stack.lastOrNull() != details) push(details)
        if (chapter != null && entry.chapters.any { it.url == chapter }) push(Screen.MangaReader(id, chapter))
    }

    LaunchedEffect(incoming) {
        if (incoming != null) {
            onIncomingHandled()
            while (stack.size > 1) pop()
            importBooks(listOf(incoming), openAfter = true)
        }
    }

    BackHandler(stack.size > 1) { pop() }

    // Постійно тримаємо слухача системних відступів. Інакше при переході між екранами
    // Compose знімає його посеред анімації панелей і "застрягає" зі старими відступами.
    WindowInsets.systemBars

    // Бібліотека — корінь: вона завжди "жива" під іншими екранами (не перескладається при
    // поверненні), але не малюється й не ловить дотики, поки її повністю закрито.
    val atRoot = stack.size == 1
    val rootTransition = updateTransition(atRoot, label = "root")
    val libShift = rootTransition.animateFloat(
        transitionSpec = { tween(NAV_MS, delayMillis = if (targetState) 0 else NAV_DELAY, easing = NavEasing) },
        label = "libShift",
    ) { root -> if (root) 0f else -0.25f }
    val libVisible = atRoot || rootTransition.isRunning

    // Без власного фону: кожен екран непрозорий сам, а зайвий шар під ним лише навантажує GPU
    Box(Modifier.fillMaxSize()) {
        holder.SaveableStateProvider(Screen.Library.toString()) {
            Box(
                Modifier.fillMaxSize().layout { measurable, constraints ->
                    val p = measurable.measure(constraints)
                    layout(p.width, p.height) {
                        // Зсув читається лише тут, при розміщенні, — без перескладання
                        if (libVisible) p.placeWithLayer(0, 0) { translationX = libShift.value * p.width }
                    }
                },
            ) {
                LibraryScreen(
                    importProgress = progress,
                    snackbar = snackbar,
                    active = atRoot,
                    onImportFiles = { importBooks(it, openAfter = false) },
                    onImportFolder = { importFolder(it) },
                    onOpen = { push(Screen.Reader(it.id)) },
                    onSettings = { push(Screen.Settings()) },
                    onStats = { push(Screen.Stats) },
                    onQuotes = { push(Screen.Quotes) },
                    onReadLists = { manga -> push(Screen.ReadLists(manga)) },
                    onOpenList = { push(Screen.ReadList(it)) },
                    onManga = { push(Screen.MangaBrowse()) },
                    onOpenManga = { push(Screen.MangaDetails(it)) },
                    onMangaStats = { push(Screen.MangaStats) },
                    onOpenGroup = { manga, by, key -> push(Screen.LibraryGroup(manga, by.name, key)) },
                    onOpenMangaList = { push(Screen.MangaList(it)) },
                )
            }
        }
        AnimatedContent(
            targetState = stack.drop(1).lastOrNull(),
            transitionSpec = {
                // "Push" як у книжкових застосунках: новий екран заїжджає справа поверх старого,
                // а старий трохи відсувається вліво (паралакс). Лише зсув — без прозорості й масштабу,
                // тож GPU не перемальовує екрани в проміжні шари. Якщо новий екран ще треба скласти,
                // рух стартує трохи пізніше — щоб важкий перший кадр не "з'їв" початок анімації.
                val dir = navDir
                val delay = if (targetState == null) 0 else NAV_DELAY
                val spec = tween<IntOffset>(NAV_MS, delayMillis = delay, easing = NavEasing)
                if (dir >= 0) {
                    (slideInHorizontally(spec) { it } togetherWith slideOutHorizontally(spec) { -it / 4 })
                        .apply { targetContentZIndex = 1f }
                } else {
                    (slideInHorizontally(spec) { -it / 4 } togetherWith slideOutHorizontally(spec) { it })
                        .apply { targetContentZIndex = -1f }
                }
            },
            label = "nav",
        ) { screen ->
            if (screen == null) {
                // Над бібліотекою нічого немає: прозора порожнеча без обробки дотиків
                Box(Modifier.fillMaxSize())
                return@AnimatedContent
            }
            holder.SaveableStateProvider(screen.toString()) {
                val back: () -> Unit = { pop() }
                val openSessions: (Boolean, SessionSpan) -> Unit = { manga, span -> push(Screen.Sessions(manga, span)) }
                // З сесії — до книги (одразу в читалку) або до сторінки тайтлу манги
                val openSession: (Boolean, ReadingSession) -> Unit = { manga, s ->
                    push(if (manga) Screen.MangaDetails(s.bookId) else Screen.Reader(s.bookId))
                }
                when (screen) {
                    Screen.Library -> Unit

                    is Screen.Settings -> SettingsScreen(
                        page = screen.page,
                        onPage = { push(Screen.Settings(it)) },
                        onBack = back,
                        // Одна статистика на дві полиці: відкриваємо ту, що зараз на головній, перемкнути можна всередині
                        onStats = { push(if (Graph.settings.app.value.shelf == 1) Screen.MangaStats else Screen.Stats) },
                        onQuotes = { push(Screen.Quotes) },
                    )

                    Screen.Quotes -> QuotesScreen(
                        onBack = back,
                        onOpenQuote = { bookId, pos -> push(Screen.Reader(bookId, pos)) },
                    )

                    Screen.Stats -> StatsScreen(onBack = back, onSessions = openSessions, onOpenSession = openSession)

                    is Screen.Sessions -> SessionsScreen(
                        manga = screen.manga,
                        startSpan = screen.span,
                        onBack = back,
                        onOpen = { openSession(screen.manga, it) },
                    )

                    is Screen.ReadLists -> CollectionsScreen(
                        startManga = screen.manga,
                        onBack = back,
                        onOpenList = { manga, id -> push(if (manga) Screen.MangaList(id) else Screen.ReadList(id)) },
                    )

                    is Screen.ReadList -> ReadListScreen(screen.id, onBack = back, onOpenBook = { push(Screen.Reader(it.id)) })

                    is Screen.Reader -> {
                        val entry = remember(screen.id) { Graph.library.get(screen.id) }
                        if (entry?.format?.isPaged == true) {
                            PagedReaderScreen(screen.id, onBack = back)
                        } else {
                            ReaderScreen(screen.id, screen.jumpTo, onBack = back)
                        }
                    }

                    is Screen.MangaBrowse -> MangaBrowseScreen(
                        onBack = back,
                        onOpenSource = { id, latest -> push(Screen.MangaSource(id, latest)) },
                        onSourceSettings = { push(Screen.MangaSourceSettings(it)) },
                        onGlobalSearch = { push(Screen.MangaSearch(it)) },
                        startTab = screen.tab,
                        onOpenManga = { push(Screen.MangaDetails(it)) },
                    )

                    is Screen.MangaSource -> MangaSourceScreen(
                        sourceId = screen.sourceId,
                        onGlobalSearch = { push(Screen.MangaSearch(it)) },
                        startLatest = screen.latest,
                        initialQuery = screen.query,
                        onBack = back,
                        onOpenManga = { push(Screen.MangaDetails(it)) },
                        onWebView = { url, id -> push(Screen.MangaWeb(url, id)) },
                        onSettings = { push(Screen.MangaSourceSettings(it)) },
                    )

                    is Screen.MangaSearch -> MangaGlobalSearchScreen(
                        query = screen.query,
                        onBack = back,
                        onOpenManga = { push(Screen.MangaDetails(it)) },
                        onOpenSource = { id, q -> push(Screen.MangaSource(id, query = q)) },
                    )

                    is Screen.MangaDetails -> MangaDetailsScreen(
                        mangaId = screen.id,
                        onBack = back,
                        onRead = { id, ch -> push(Screen.MangaReader(id, ch)) },
                        onWebView = { url, id -> push(Screen.MangaWeb(url, id)) },
                        onMigrate = { push(Screen.MangaMigrate(it)) },
                    )

                    is Screen.MangaList -> com.pylypchuk.simba.ui.manga.MangaCollectionScreen(
                        listId = screen.id,
                        onBack = back,
                        onOpenManga = { push(Screen.MangaDetails(it)) },
                    )

                    is Screen.MangaMigrate -> MangaMigrateScreen(
                        mangaId = screen.id,
                        onBack = back,
                        onMigrated = { newId ->
                            // Замість старої сторінки тайтлу — нова, вже з перенесеним прогресом
                            pop()
                            if (stack.lastOrNull() is Screen.MangaDetails) stack[stack.lastIndex] = Screen.MangaDetails(newId)
                        },
                    )

                    is Screen.MangaReader -> MangaReaderScreen(screen.id, screen.chapterUrl, onBack = back)

                    is Screen.MangaWeb -> MangaWebViewScreen(screen.url, screen.sourceId, onBack = back)

                    is Screen.MangaSourceSettings -> SourceSettingsScreen(screen.sourceId, onBack = back)

                    Screen.MangaStats -> StatsScreen(onBack = back, startManga = true, onSessions = openSessions, onOpenSession = openSession)

                    is Screen.LibraryGroup -> LibraryGroupScreen(
                        manga = screen.manga,
                        by = runCatching { GroupBy.valueOf(screen.by) }.getOrDefault(GroupBy.AUTHORS),
                        key = screen.key,
                        onBack = back,
                        onOpenBook = { push(Screen.Reader(it.id)) },
                        onOpenManga = { push(Screen.MangaDetails(it)) },
                    )
                }
            }
        }

        // Оновлення застосунку: сама пропозиція чекає на бібліотеку, щоб не заважати читанню
        com.pylypchuk.simba.ui.UpdateDialogHost(atRoot = atRoot)
    }
}
