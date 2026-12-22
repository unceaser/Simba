package com.pylypchuk.simba.manga

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentResolver
import android.content.Context
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.pylypchuk.simba.L
import com.pylypchuk.simba.R

internal object NotificationChannels {
    const val PROGRESS = "manga_downloads"
    private const val LEGACY_CHAPTERS = "manga_chapters"
    private const val CHAPTERS = "manga_chapters_purr"
    private const val FINISHED = "manga_downloads_finished"
    const val BACKGROUND = "manga_background"

    fun chapters(context: Context) = alert(
        context, CHAPTERS, L.s(R.string.m_alert_channel), LEGACY_CHAPTERS, NotificationManager.IMPORTANCE_DEFAULT,
    )

    fun finished(context: Context) = alert(
        context, FINISHED, L.s(R.string.m_dl_done_title), PROGRESS, NotificationManager.IMPORTANCE_LOW,
    )

    /** Тихий канал постійного сповіщення. Окремий, щоб його можна було сховати, не вимкнувши сповіщень про розділи. */
    fun background(context: Context): String {
        val manager = context.getSystemService(NotificationManager::class.java)!!
        val name = L.s(R.string.m_bg_channel)
        if (manager.getNotificationChannel(BACKGROUND)?.name != name) {
            manager.createNotificationChannel(
                NotificationChannel(BACKGROUND, name, NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) },
            )
        }
        return BACKGROUND
    }

    // Android зберігає URI між оновленнями, а числовий ідентифікатор ресурсу може змінитись.
    fun sound(context: Context): Uri = Uri.Builder()
        .scheme(ContentResolver.SCHEME_ANDROID_RESOURCE)
        .authority(context.packageName)
        .appendPath("raw")
        .appendPath(context.resources.getResourceEntryName(R.raw.simba_purr))
        .build()

    // Звук створеного каналу змінює лише користувач. Переводимо на новий канал
    // тільки типові налаштування попередніх версій, зокрема не обходимо вимкнений звук.
    @Synchronized
    private fun alert(context: Context, id: String, name: String, previousId: String, previousImportance: Int): NotificationChannel {
        val manager = context.getSystemService(NotificationManager::class.java)!!
        val current = manager.getNotificationChannel(id)
        val previous = manager.getNotificationChannel(previousId)
        if (current == null && previous != null && !previous.isUnchanged(previousImportance)) return previous
        val channel = current ?: NotificationChannel(id, name, NotificationManager.IMPORTANCE_DEFAULT).apply {
            setSound(sound(context), AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build())
        }
        if (current == null || current.name != name) {
            channel.name = name
            manager.createNotificationChannel(channel)
        }
        // Не скасовуємо сповіщення, що ще видимі після оновлення. Канал поступу залишається.
        if (previousId == LEGACY_CHAPTERS && previous != null && previous.isUnchanged(previousImportance) &&
            manager.activeNotifications.none { it.notification.channelId == previousId }
        ) {
            manager.deleteNotificationChannel(previousId)
        }
        return channel
    }

    private fun NotificationChannel.isUnchanged(originalImportance: Int): Boolean =
        importance == originalImportance && sound == Settings.System.DEFAULT_NOTIFICATION_URI &&
            !(Build.VERSION.SDK_INT >= 30 && hasUserSetSound()) &&
            !(Build.VERSION.SDK_INT >= 29 && hasUserSetImportance()) &&
            !shouldVibrate() && !shouldShowLights() && !canBypassDnd() && canShowBadge()
}
