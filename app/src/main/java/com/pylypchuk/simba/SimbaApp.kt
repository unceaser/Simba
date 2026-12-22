package com.pylypchuk.simba

import android.app.Application
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import com.pylypchuk.simba.data.FontManager
import com.pylypchuk.simba.data.LibraryRepository
import com.pylypchuk.simba.data.ReadListRepository
import com.pylypchuk.simba.data.SessionRepository
import com.pylypchuk.simba.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch

class SimbaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Graph.init(this)
        L.init(this, Graph.settings.app.value.language)
        Graph.io.launch { LauncherIcon.observe(this@SimbaApp, Graph.settings.app) }
        Graph.io.launch { com.pylypchuk.simba.manga.ChapterSchedule.reconcile() }
        com.pylypchuk.simba.update.AppUpdater.init(this)
    }

    private var screens = 0
    private var release: Job? = null

    fun onScreenVisible() {
        screens++
        release?.cancel()
    }

    /**
     * У фоновому режимі процес живе й без екранів, і картинки, потрібні лише їм, даремно займали б пам'ять.
     * Чекаємо хвилину: людина могла перемкнутися на інший застосунок і зараз повернеться.
     * onTrimMemory тут не допоможе: поки працює сервіс, Android не повідомляє, що екран сховано.
     */
    fun onScreenHidden() {
        if (--screens > 0) return
        release?.cancel()
        release = Graph.io.launch {
            delay(60_000)
            if (!com.pylypchuk.simba.manga.ChapterWatchService.running) return@launch
            com.pylypchuk.simba.manga.MangaImages.releaseMemory()
            com.pylypchuk.simba.ui.manga.releaseReaderImages()
            com.pylypchuk.simba.ui.components.releaseBookCovers()
            // Процес тепер простоює до наступної перевірки, і сам збирач сміття прийшов би аж тоді
            Runtime.getRuntime().gc()
        }
    }
}

/** Простий контейнер залежностей — без важких DI-бібліотек. */
object Graph {
    /** Фонові операції, що мають завершитися навіть після закриття екрана (запис сесій тощо). */
    val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var library: LibraryRepository
        private set
    lateinit var settings: SettingsRepository
        private set
    lateinit var fonts: FontManager
        private set
    lateinit var sessions: SessionRepository
        private set
    lateinit var readlists: ReadListRepository
        private set
    /** Сесії читання манги — окремо від книжкових, зі своєю статистикою. */
    lateinit var mangaSessions: SessionRepository
        private set
    /** Збірки манги (окремо від книжкових). */
    lateinit var mangaLists: ReadListRepository
        private set

    fun init(app: Application) {
        library = LibraryRepository(app)
        settings = SettingsRepository(app)
        fonts = FontManager(app)
        sessions = SessionRepository(app, io)
        readlists = ReadListRepository(app)
        mangaSessions = SessionRepository(app, io, "manga_sessions.jsonl")
        mangaLists = ReadListRepository(app, "manga_readlists.json")
        // Жанри й серії для книг, доданих до версії 1.4 — дочитуємо метадані у фоні
        io.launch { library.scanMetadata() }
        // Манга: середовище розширень Mihon, бібліотека манги, завантаження
        com.pylypchuk.simba.manga.MangaGraph.init(app, io)
        // Шрифти (Literata, власні) завантажуємо у фоні заздалегідь: інакше перше
        // відкриття панелі "Вигляд" читало б файли шрифтів просто під час її анімації
        io.launch {
            val current = settings.reader.value.fontId
            fonts.typeface(current)
            fonts.fonts.value.forEach { runCatching { it.typeface } }
        }
    }
}

/** Гортання сторінок клавішами гучності. */
object VolumeKeys {
    @Volatile
    var enabled = false
    val events = MutableSharedFlow<Int>(extraBufferCapacity = 8)
}

/** Остання взаємодія користувача з екраном (для таймера сну та обліку сесій). */
object UserActivity {
    var last by mutableLongStateOf(SystemClock.elapsedRealtime())
        private set

    fun poke() {
        last = SystemClock.elapsedRealtime()
    }
}
