package com.pylypchuk.simba.manga

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.pylypchuk.simba.L
import com.pylypchuk.simba.R
import com.pylypchuk.simba.SimbaActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

/**
 * Тримає завантаження розділів живими, коли Simba закрита: сервіс переднього плану зі сповіщенням
 * про поступ. Запускається, щойно в черзі з'являється робота, і зупиняється, коли вона закінчилась.
 */
class MangaDownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var wake: PowerManager.WakeLock? = null
    private var started = false
    /** Скільки розділів завантажено й скільки впало з помилкою за час роботи сервісу. */
    private var doneCount = 0
    private var lastKeys = emptySet<String>()

    override fun onBind(intent: Intent?): IBinder? = null

    @OptIn(FlowPreview::class)
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) {
            MangaGraph.downloads.cancelAll()
        }
        val q = MangaGraph.downloads.queue.value
        ServiceCompat.startForeground(
            this, ID, progress(q),
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0,
        )
        if (!started) {
            started = true
            lastKeys = q.map { it.key }.toSet()
            wake = (getSystemService(POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "simba:manga-downloads")
                .apply { setReferenceCounted(false); acquire(3 * 60 * 60 * 1000L) }
            val downloaded = MangaGraph.downloads.downloaded
            // Не частіше двох разів на секунду: Android обмежує частоту оновлень сповіщення
            MangaGraph.downloads.queue
                .sample(500)
                .onEach { list ->
                    // Розділ зник із черги і з'явився серед завантажених — рахуємо його
                    val keys = list.map { it.key }.toSet()
                    doneCount += (lastKeys - keys).count { it in downloaded.value }
                    lastKeys = keys
                    if (list.none { it.error == null }) finish(list) else nm().notify(ID, progress(list))
                }
                .launchIn(scope)
        }
        return START_NOT_STICKY
    }

    private fun finish(list: List<MangaDownloads.Task>) {
        val failed = list.size
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        if (doneCount > 0 || failed > 0) {
            val text = if (failed > 0) L.s(R.string.m_dl_done_failed, doneCount, failed) else L.s(R.string.m_dl_done_text, doneCount)
            nm().notify(
                ID_DONE,
                NotificationCompat.Builder(this, NotificationChannels.finished(this).id)
                    .setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setContentTitle(L.s(R.string.m_dl_done_title))
                    .setContentText(text)
                    .setContentIntent(openApp())
                    .setAutoCancel(true)
                    .build(),
            )
        }
        stopSelf()
    }

    private fun progress(list: List<MangaDownloads.Task>): Notification {
        val t = list.firstOrNull { it.error == null }
        val more = list.count { it.error == null } - 1
        return NotificationCompat.Builder(this, NotificationChannels.PROGRESS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(t?.mangaTitle ?: L.s(R.string.m_dl_channel))
            .setContentText(t?.let { if (it.total > 0) "${it.chapterName} · ${it.done}/${it.total}" else it.chapterName })
            .setSubText(if (more > 0) L.s(R.string.m_dl_queued, more) else null)
            .setProgress(t?.total ?: 0, t?.done ?: 0, t == null || t.total == 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openApp())
            .addAction(
                0, L.s(R.string.m_cancel_all),
                PendingIntent.getService(
                    this, 1, Intent(this, MangaDownloadService::class.java).setAction(ACTION_CANCEL),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            .build()
    }

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        this, 0, Intent(this, SimbaActivity::class.java).setAction(Intent.ACTION_MAIN),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun nm() = getSystemService(NOTIFICATION_SERVICE) as NotificationManager

    override fun onDestroy() {
        scope.cancel()
        wake?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    companion object {
        private const val ID = 4101
        private const val ID_DONE = 4102
        private const val ACTION_CANCEL = "com.pylypchuk.simba.DOWNLOADS_CANCEL"

        /** Запускає сервіс. Android не дозволяє це з фону — тоді завантаження просто йдуть, поки живий процес. */
        fun start(ctx: Context) {
            val nm = ctx.getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(NotificationChannels.PROGRESS) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(NotificationChannels.PROGRESS, L.s(R.string.m_dl_channel), NotificationManager.IMPORTANCE_LOW),
                )
            }
            runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, MangaDownloadService::class.java)) }
        }
    }
}
