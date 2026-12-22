package com.pylypchuk.simba.manga

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import java.util.concurrent.ConcurrentHashMap

private const val MINUTE = 60_000L

/** Неточний будильник Android може затримати ще на три чверті цього часу, тож виходить приблизно раз на годину. */
internal const val CHECK_AFTER = 40 * MINUTE
internal const val RETRY_AFTER = 15 * MINUTE

/** Підсумок останньої фонової перевірки. Зберігаємо: між перевірками процес зазвичай не живе. */
internal data class ChapterCheck(
    val at: Long = 0L,
    /** Скільки було підписок і скільки з них вдалося перевірити. */
    val total: Int = 0,
    val checked: Int = 0,
    /** Скільки перевірок поспіль не вдалися повністю: немає мережі або сайти не відповідають. */
    val misses: Int = 0,
    /** Тайтли, які не вдалося перевірити минулого разу. */
    val failed: Set<String> = emptySet(),
) {
    fun next(at: Long, total: Int, checked: Int, failed: Set<String>) =
        ChapterCheck(at, total, checked, if (total > 0 && checked == 0) misses + 1 else 0, failed)
}

/** Коли перевіряти знову. Після повної невдачі двічі пробуємо раніше, а далі не марнуємо заряд. */
internal fun nextCheckAt(last: ChapterCheck, now: Long): Long = when {
    last.at !in 1..now -> now
    last.misses in 1..2 -> last.at + RETRY_AFTER
    else -> last.at + CHECK_AFTER
}

/** Будильник мав спрацювати, але не спрацював, — тоді перевіряє запасна задача. */
internal fun isCheckOverdue(last: ChapterCheck, now: Long): Boolean =
    last.at !in 1..now || now - nextCheckAt(last, now) > CHECK_AFTER

/**
 * Давно не перевірені тайтли — першими: якщо Android зупинить перевірку посередині, наступна продовжить з решти.
 * Невдалі минулого разу — останніми, щоб один зламаний тайтл не тримав усю чергу.
 */
internal fun checkOrder(titles: Collection<MangaEntry>, failedBefore: Set<String>): List<MangaEntry> =
    titles.sortedWith(compareBy({ it.id in failedBefore }, { it.chaptersCheckedAt }))

/**
 * Перевіряє тайтли одного сайту по черзі й повертає, скільки вдалося. Після двох невдач поспіль сайт, схоже, лежить:
 * не чекаємо на кожен його тайтл, решту перевіримо наступного разу. Невдалі складає у [failed] одразу,
 * бо Android може зупинити перевірку будь-якої миті.
 */
internal suspend fun checkInTurn(
    titles: List<MangaEntry>, failedBefore: Set<String>, failed: MutableSet<String>, check: suspend (MangaEntry) -> Boolean,
): Int {
    var checked = 0
    var misses = 0
    for ((i, title) in titles.withIndex()) {
        if (check(title)) {
            checked++
            misses = 0
            continue
        }
        failed += title.id
        if (++misses < 2) continue
        // Хто не вдався раніше, лишається в кінці черги, інакше зламані тайтли по черзі не пускали б справні
        titles.drop(i + 1).mapNotNullTo(failed) { rest -> rest.id.takeIf { it in failedBefore } }
        break
    }
    return checked
}

/**
 * Фонова перевірка підписок. Періодичні задачі Android відкладає на години, щойно телефон засинає,
 * тому будить нас будильник, який спрацьовує і вві сні. Перевіряє тоді термінова задача (Android 12+)
 * або сервіс; звичайна періодична задача лишається запасною.
 */
internal object ChapterSchedule {
    const val CHECK = "com.pylypchuk.simba.CHECK_CHAPTERS"
    const val BACKGROUND_OFF = "com.pylypchuk.simba.BACKGROUND_OFF"
    private val app get() = MangaRuntime.app
    private val store by lazy { app.getSharedPreferences("chapter_checks", Context.MODE_PRIVATE) }
    private val _last by lazy { MutableStateFlow(load()) }
    val last: StateFlow<ChapterCheck> get() = _last

    // Будильник, запасна задача й сервіс можуть збігтися, а перевірка потрібна одна.
    private val lock = Mutex()

    fun watched(): Int = MangaGraph.library.entries.value.values.count { it.alertHistory != null }

    /** Чи тримати Simba у фоні: режим увімкнено, і є про що сповіщати. */
    fun keepAlive(): Boolean =
        MangaGraph.library.prefs.value.background && watched() > 0 && ChapterNotifications.allowed()

    fun setBackground(on: Boolean) {
        MangaGraph.library.updatePrefs { it.copy(background = on, backgroundOffered = true) }
        reconcile()
    }

    /** Приводить будильник, запасну задачу й сервіс у відповідність до підписок. Викликати можна будь-коли. */
    @Synchronized
    fun reconcile(): Boolean = runCatching {
        if (watched() == 0) {
            alarms().cancel(alarm())
            ChapterCheckJob.cancel(app)
            ChapterWatchService.sync(app)
            return true
        }
        val planned = ChapterCheckJob.plan(app)
        val now = System.currentTimeMillis()
        // Процес щойно піднявся, а перевіряти вже час: даємо йому (і мережі після перезавантаження) хвилину
        arm((nextCheckAt(last.value, now) - now).coerceAtLeast(MINUTE))
        ChapterWatchService.sync(app)
        planned
    }.getOrDefault(false)

    /** Спрацював будильник. */
    fun wake() {
        if (watched() == 0) return
        // Наступний ставимо одразу: ланцюжок має пережити вбивство процесу посеред перевірки
        arm(CHECK_AFTER)
        val now = System.currentTimeMillis()
        if (now < nextCheckAt(last.value, now) || lock.isLocked || !ChapterNotifications.allowed()) return
        val power = app.getSystemService(PowerManager::class.java)!!
        // Щоб телефон не заснув знову, поки Android запускає перевірку
        power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "simba:chapter-alarm").acquire(10_000L)
        // До Android 12 термінових задач немає, і вві сні мережу дає лише сервіс переднього плану
        val asleep = Build.VERSION.SDK_INT < 31 && power.isDeviceIdleMode
        // Без мережі сервісу нема чого робити, а задача сама дочекається з'єднання
        if ((asleep || (keepAlive() && online())) && ChapterWatchService.check(app)) return
        ChapterCheckJob.now(app)
    }

    suspend fun check() {
        if (!ChapterNotifications.allowed() || !lock.tryLock()) return
        val before = last.value
        val failed: MutableSet<String> = ConcurrentHashMap.newKeySet()
        try {
            val (total, checked) = MangaUpdates.checkSubscriptions(before.failed, failed)
            val done = before.next(System.currentTimeMillis(), total, checked, failed.toSet())
            save(done)
            arm(nextCheckAt(done, done.at) - done.at)
        } catch (e: CancellationException) {
            // Android зупинив перевірку. Час не чіпаємо, але пам'ятаємо, на чому вона застрягла
            save(before.copy(failed = before.failed + failed))
            throw e
        } finally {
            lock.unlock()
        }
    }

    fun overdue(): Boolean = isCheckOverdue(last.value, System.currentTimeMillis())

    private fun arm(wait: Long) = alarms().setAndAllowWhileIdle(
        AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + wait, alarm(),
    )

    private fun alarms() = app.getSystemService(AlarmManager::class.java)!!

    private fun alarm(): PendingIntent = PendingIntent.getBroadcast(
        app, 0, Intent(app, ChapterAlarm::class.java).setAction(CHECK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun online() = app.getSystemService(ConnectivityManager::class.java)!!.activeNetwork != null

    private fun load() = ChapterCheck(
        store.getLong("at", 0L), store.getInt("total", 0), store.getInt("checked", 0), store.getInt("misses", 0),
        store.getStringSet("failed", null).orEmpty().toSet(),
    )

    private fun save(check: ChapterCheck) {
        _last.value = check
        store.edit().putLong("at", check.at).putInt("total", check.total).putInt("checked", check.checked)
            .putInt("misses", check.misses).putStringSet("failed", check.failed).apply()
    }
}

/** Будильник перевірки. Перезавантаження й оновлення Simba його стирають, тож після них ставимо знову. */
class ChapterAlarm : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ChapterSchedule.CHECK -> ChapterSchedule.wake()
            ChapterSchedule.BACKGROUND_OFF -> ChapterSchedule.setBackground(false)
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> ChapterSchedule.reconcile()
        }
    }
}
