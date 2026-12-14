package com.pylypchuk.simba.manga

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import com.pylypchuk.simba.Graph
import com.pylypchuk.simba.L
import com.pylypchuk.simba.SimbaActivity
import com.pylypchuk.simba.R
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

// Пам’ятаємо початок списку окремо від бібліотеки: ручне оновлення не має
// приховати новий розділ від наступної фонової перевірки.
internal fun chapterBaseline(chapters: List<ChapterEntry>, previous: List<String> = emptyList()): List<String> =
    (chapters.asSequence().map { it.url } + previous.asSequence()).distinct().take(64).toList()

internal fun publishedChapters(previous: List<String>, chapters: List<ChapterEntry>): List<ChapterEntry> {
    val known = previous.toHashSet()
    val added = chapters.takeWhile { it.url !in known }
    // Зміна всіх посилань у джерелі не повинна виглядати як вихід сотень розділів.
    if (known.isNotEmpty() && added.size == chapters.size && chapters.size > 1) return emptyList()
    return added.distinctBy { it.url }.filterNot { it.read }
}

internal object ChapterNotifications {
    const val OPEN = "com.pylypchuk.simba.OPEN_CHAPTER_ALERT"
    private const val JOB = 4201
    private const val ALERT = 4202
    private val app get() = MangaRuntime.app
    private val manager get() = app.getSystemService(NotificationManager::class.java)!!

    private fun enabledChannel(): NotificationChannel? =
        if (!manager.areNotificationsEnabled()) null
        else NotificationChannels.chapters(app).takeUnless { it.importance == NotificationManager.IMPORTANCE_NONE }

    fun allowed(): Boolean = enabledChannel() != null

    /** Одна системна задача на всі підписки. Додавання тайтлу не скидає годинний інтервал. */
    @Synchronized
    fun reconcile(): Boolean = runCatching {
        val scheduler = app.getSystemService(JobScheduler::class.java)!!
        val scheduled = scheduler.getPendingJob(JOB) != null
        val needed = MangaGraph.library.entries.value.values.any { it.alertHistory != null }
        if (!needed && scheduled) scheduler.cancel(JOB)
        if (!needed || scheduled) return true
        val job = JobInfo.Builder(JOB, ComponentName(app, ChapterCheckJob::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPeriodic(TimeUnit.HOURS.toMillis(1), TimeUnit.MINUTES.toMillis(10))
            .setPersisted(true)
            .build()
        scheduler.schedule(job) == JobScheduler.RESULT_SUCCESS
    }.getOrDefault(false)

    fun subscribe(id: String): Boolean {
        val library = MangaGraph.library
        library.update(id) { it.copy(alertHistory = chapterBaseline(it.chapters)) }
        if (!reconcile()) {
            library.update(id) { it.copy(alertHistory = null) }
            return false
        }
        Graph.io.launch { library.flush() }
        return true
    }

    fun unsubscribe(id: String) {
        MangaGraph.library.update(id) { it.copy(alertHistory = null) }
        onUnsubscribed(id)
    }

    fun onUnsubscribed(id: String) {
        dismiss(id)
        Graph.io.launch {
            reconcile()
            MangaGraph.library.flush()
        }
    }

    fun dismiss(id: String) = manager.cancel(id, ALERT)

    private fun open(id: String, chapter: String? = null): PendingIntent {
        val intent = Intent(app, SimbaActivity::class.java).setAction(OPEN)
            .setData(Uri.Builder().scheme("simba").authority("chapters").appendPath(id).build())
        if (chapter != null) intent.putExtra("chapter", chapter)
        return PendingIntent.getActivity(app, if (chapter == null) 0 else 1, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    @SuppressLint("MissingPermission") // allowed() перевіряє дозвіл застосунку й канал.
    fun check(id: String, announced: AtomicBoolean) {
        val library = MangaGraph.library
        val manga = library.get(id) ?: return
        val previous = manga.alertHistory ?: return
        val added = publishedChapters(previous, manga.chapters)
        if (added.isNotEmpty()) {
            val latest = added.first()
            val count = L.p(R.plurals.m_alert_new, added.size)
            val source = Extensions.source(manga.sourceId)?.name
            val body = buildList {
                added.take(5).forEach { c ->
                    add(listOfNotNull(c.name, c.scanlator?.takeIf { it.isNotBlank() }).joinToString(" · "))
                }
            }.joinToString("\n")
            val channel = enabledChannel() ?: return
            val builder = NotificationCompat.Builder(app, channel.id)
                .setSmallIcon(R.drawable.ic_chapter_alert)
                .setColor(app.getColor(Graph.settings.app.value.palette.badge))
                .setContentTitle(manga.title)
                .setContentText(latest.name)
                .setSubText(listOfNotNull(count, source).joinToString(" · "))
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setAutoCancel(true)
                .setContentIntent(open(id))
                .addAction(0, L.s(R.string.m_alert_read), open(id, added.last().url))
            manga.thumbnail?.let { url ->
                MangaImages.localCover(url)?.let { builder.setLargeIcon(it) }
            }
            if (library.get(id)?.alertHistory !== previous) return
            // Сповіщення окреме для кожного тайтлу, але муркіт один на всю фонову перевірку.
            if (channel.sound == NotificationChannels.sound(app) && announced.getAndSet(true)) {
                builder.setSilent(true)
            }
            manager.notify(id, ALERT, builder.build())
            if (library.get(id)?.alertHistory == null) manager.cancel(id, ALERT)
        }
        val next = chapterBaseline(manga.chapters, previous)
        if (previous != next) library.update(id) {
            if (it.alertHistory === previous) it.copy(alertHistory = next) else it
        }
    }
}
