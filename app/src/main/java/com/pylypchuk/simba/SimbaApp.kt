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
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow

class SimbaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Graph.init(this)
        L.init(this, Graph.settings.app.value.language)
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

    fun init(app: Application) {
        library = LibraryRepository(app)
        settings = SettingsRepository(app)
        fonts = FontManager(app)
        sessions = SessionRepository(app, io)
        readlists = ReadListRepository(app)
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
