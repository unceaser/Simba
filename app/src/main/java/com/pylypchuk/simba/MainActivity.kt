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
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Modifier
import com.pylypchuk.simba.data.BookEntry
import com.pylypchuk.simba.data.Position
import com.pylypchuk.simba.reader.PagedReaderScreen
import com.pylypchuk.simba.reader.ReaderScreen
import com.pylypchuk.simba.ui.ImportProgress
import com.pylypchuk.simba.ui.LibraryScreen
import com.pylypchuk.simba.ui.QuotesScreen
import com.pylypchuk.simba.ui.ReadListScreen
import com.pylypchuk.simba.ui.ReadListsScreen
import com.pylypchuk.simba.ui.SettingsScreen
import com.pylypchuk.simba.ui.StatsScreen
import com.pylypchuk.simba.ui.theme.SimbaTheme
import kotlinx.coroutines.launch

sealed interface Screen {
    data object Library : Screen
    data object Settings : Screen
    data object Quotes : Screen
    data object Stats : Screen
    data object ReadLists : Screen
    data class ReadList(val id: String) : Screen

    /** @param jumpTo відкрити книгу одразу в цьому місці (наприклад, на цитаті) */
    data class Reader(val id: String, val jumpTo: Position? = null) : Screen
}

/** Стек екранів переживає перезапуск активності (наприклад, після зміни мови). */
private val StackSaver = Saver<MutableList<Screen>, ArrayList<String>>(
    save = { list ->
        ArrayList(list.map { s ->
            when (s) {
                Screen.Library -> "L"
                Screen.Settings -> "S"
                Screen.Quotes -> "Q"
                Screen.Stats -> "T"
                Screen.ReadLists -> "RL"
                is Screen.ReadList -> "R1|${s.id}"
                is Screen.Reader -> "B|${s.id}" + (s.jumpTo?.let { "|${it.chapter}|${it.block}|${it.offset}" } ?: "")
            }
        })
    },
    restore = { saved ->
        saved.mapNotNull { str ->
            val p = str.split('|')
            when (p[0]) {
                "L" -> Screen.Library
                "S" -> Screen.Settings
                "Q" -> Screen.Quotes
                "T" -> Screen.Stats
                "RL" -> Screen.ReadLists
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

class MainActivity : ComponentActivity() {
    private val incoming = mutableStateOf<Uri?>(null)

    /** Мова інтерфейсу з налаштувань застосовується до всієї активності. */
    override fun attachBaseContext(newBase: Context) {
        val lang = Graph.settings.app.value.language
        L.init(newBase, lang)
        super.attachBaseContext(L.wrap(newBase, lang))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            val app by Graph.settings.app.collectAsState()
            SimbaTheme(app.themeMode, app.darkStyle) {
                SimbaRoot(incoming.value) { incoming.value = null }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(i: Intent?) {
        if (i == null) return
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

    override fun onResume() {
        super.onResume()
        // Повернулися в застосунок (наприклад, розблокували телефон після таймера сну)
        UserActivity.poke()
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
private fun SimbaRoot(incoming: Uri?, onIncomingHandled: () -> Unit) {
    val stack = rememberSaveable(saver = StackSaver) { mutableListOf<Screen>(Screen.Library).toMutableStateList() }
    val snackbar = remember { SnackbarHostState() }
    var progress by remember { mutableStateOf<ImportProgress?>(null) }
    val scope = rememberCoroutineScope()
    val holder = rememberSaveableStateHolder()

    /** Закриває верхній екран і забуває його стан (прокрутку тощо), щоб наступне відкриття було «з нуля». */
    fun pop() {
        if (stack.size <= 1) return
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
                openAfter && opened != null -> stack.add(Screen.Reader(opened.id))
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
                        stack.add(Screen.ReadList(list.id))
                    }
                }
            }
        }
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

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        AnimatedContent(
            targetState = stack.last(),
            transitionSpec = {
                (fadeIn(tween(240)) + scaleIn(tween(240), initialScale = 0.98f)) togetherWith fadeOut(tween(160))
            },
            label = "nav",
        ) { screen ->
            holder.SaveableStateProvider(screen.toString()) {
                val back: () -> Unit = { pop() }
                when (screen) {
                    Screen.Library -> LibraryScreen(
                        importProgress = progress,
                        snackbar = snackbar,
                        onImportFiles = { importBooks(it, openAfter = false) },
                        onImportFolder = { importFolder(it) },
                        onOpen = { stack.add(Screen.Reader(it.id)) },
                        onSettings = { stack.add(Screen.Settings) },
                        onStats = { stack.add(Screen.Stats) },
                        onQuotes = { stack.add(Screen.Quotes) },
                        onReadLists = { stack.add(Screen.ReadLists) },
                        onOpenList = { stack.add(Screen.ReadList(it)) },
                    )

                    Screen.Settings -> SettingsScreen(
                        onBack = back,
                        onStats = { stack.add(Screen.Stats) },
                        onQuotes = { stack.add(Screen.Quotes) },
                        onReadLists = { stack.add(Screen.ReadLists) },
                    )

                    Screen.Quotes -> QuotesScreen(
                        onBack = back,
                        onOpenQuote = { bookId, pos -> stack.add(Screen.Reader(bookId, pos)) },
                    )

                    Screen.Stats -> StatsScreen(onBack = back)

                    Screen.ReadLists -> ReadListsScreen(onBack = back, onOpenList = { stack.add(Screen.ReadList(it)) })

                    is Screen.ReadList -> ReadListScreen(screen.id, onBack = back, onOpenBook = { stack.add(Screen.Reader(it.id)) })

                    is Screen.Reader -> {
                        val entry = remember(screen.id) { Graph.library.get(screen.id) }
                        if (entry?.format?.isPaged == true) {
                            PagedReaderScreen(screen.id, onBack = back)
                        } else {
                            ReaderScreen(screen.id, screen.jumpTo, onBack = back)
                        }
                    }
                }
            }
        }
    }
}
