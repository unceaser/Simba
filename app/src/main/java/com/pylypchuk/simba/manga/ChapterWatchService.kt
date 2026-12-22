package com.pylypchuk.simba.manga

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.pylypchuk.simba.Graph
import com.pylypchuk.simba.L
import com.pylypchuk.simba.R
import com.pylypchuk.simba.SimbaActivity
import com.pylypchuk.simba.ui.checkedLabel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Тримає Simba живою, коли її закрито: сервіс переднього плану з тихим сповіщенням, як у месенджерів.
 * Вмикає його користувач. На Android 8–11 сервіс також ненадовго запускається для однієї перевірки,
 * коли телефон спить: інакше система не дає мережі.
 */
class ChapterWatchService : Service() {
    // immediate: будильник тримає телефон притомним лише до кінця onReceive, а свій wake lock беремо вже в ньому
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var foreground = false
    private var checking = false
    private var lastStart = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        current = this
        combine(ChapterSchedule.last, MangaGraph.library.entries, Graph.settings.app) { check, _, app ->
            Triple(check.at, ChapterSchedule.watched(), app.language)
        }.distinctUntilChanged().drop(1).onEach {
            // Змахнуте користувачем сповіщення не повертаємо: сервіс працює і без нього
            val manager = getSystemService(NotificationManager::class.java)
            if (foreground && manager.activeNotifications.any { it.id == ID }) manager.notify(ID, notification())
        }.launchIn(scope)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStart = startId
        if (!foreground) {
            try {
                ServiceCompat.startForeground(
                    this, ID, notification(),
                    if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0,
                )
                foreground = true
            } catch (e: RuntimeException) {
                // Android 12+ не завжди дозволяє сервісу повернутися після вбивства процесу. Лишаються будильник і задачі
                Log.w(TAG, "Not allowed to return to the foreground", e)
                stopSelf(startId)
                return START_NOT_STICKY
            }
        }
        if (intent?.action == ChapterSchedule.CHECK) check()
        settle()
        return if (ChapterSchedule.keepAlive()) START_STICKY else START_NOT_STICKY
    }

    private fun check() {
        if (checking) return
        checking = true
        scope.launch {
            // Без цього процесор заснув би посеред перевірки
            val wake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "simba:chapter-check")
            wake.setReferenceCounted(false)
            wake.acquire(MAX_CHECK)
            try {
                withContext(Dispatchers.IO) { withTimeoutOrNull(MAX_CHECK) { ChapterSchedule.check() } }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Chapter check failed", e)
            } finally {
                wake.release()
                checking = false
            }
            settle()
        }
    }

    /** Режим вимкнено, підписок не лишилось або разову перевірку закінчено — зупиняємось. */
    private fun settle() {
        if (checking || ChapterSchedule.keepAlive()) return
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        foreground = false
        // Саме з номером запуску: якщо тим часом надійшов новий, Android не зупинить сервіс.
        // Зупинений забуваємо одразу, щоб повторне ввімкнення запустило новий, не чекаючи на onDestroy
        if (stopSelfResult(lastStart)) current = null
    }

    private fun notification(): Notification {
        val last = ChapterSchedule.last.value.at
        val builder = NotificationCompat.Builder(this, NotificationChannels.background(this))
            .setSmallIcon(R.drawable.ic_simba_background)
            .setColor(getColor(Graph.settings.app.value.palette.badge))
            .setContentTitle(L.s(R.string.m_bg_notice))
            .setContentText(listOfNotNull(
                L.p(R.plurals.m_titles, ChapterSchedule.watched()),
                if (last > 0) L.s(R.string.upd_checked, checkedLabel(last)) else null,
            ).joinToString(" · "))
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setContentIntent(PendingIntent.getActivity(
                this, 0, Intent(this, SimbaActivity::class.java).setAction(Intent.ACTION_MAIN), FLAGS,
            ))
        if (ChapterSchedule.keepAlive()) {
            builder.addAction(0, L.s(R.string.m_bg_hide), PendingIntent.getActivity(
                this, 2,
                Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                    .putExtra(Settings.EXTRA_CHANNEL_ID, NotificationChannels.BACKGROUND),
                FLAGS,
            )).addAction(0, L.s(R.string.m_bg_off), PendingIntent.getBroadcast(
                this, 3, Intent(this, ChapterAlarm::class.java).setAction(ChapterSchedule.BACKGROUND_OFF), FLAGS,
            ))
        }
        return builder.build()
    }

    override fun onDestroy() {
        if (current === this) current = null
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "ChapterWatchService"
        private const val ID = 4203
        private const val MAX_CHECK = 10 * 60_000L
        private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

        @Volatile
        private var current: ChapterWatchService? = null

        /** Чи Simba зараз тримається у фоні. */
        val running: Boolean get() = current != null

        /** Запускає або зупиняє сервіс відповідно до налаштувань і підписок. */
        fun sync(context: Context) {
            val service = current
            if (service != null) service.scope.launch { service.settle() }
            else if (ChapterSchedule.keepAlive()) start(context, null)
        }

        /** Перевіряє розділи в сервісі; false — Android не дозволив його запустити. */
        fun check(context: Context): Boolean {
            val service = current ?: return start(context, ChapterSchedule.CHECK)
            service.scope.launch { service.check() }
            return true
        }

        /** З фону Android 12+ дозволяє це лише інколи, зокрема без обмежень батареї чи після перезавантаження. */
        private fun start(context: Context, action: String?): Boolean = try {
            ContextCompat.startForegroundService(context, Intent(context, ChapterWatchService::class.java).setAction(action))
            true
        } catch (e: RuntimeException) {
            Log.w(TAG, "Not allowed to start from the background", e)
            false
        }
    }
}
