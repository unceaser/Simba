package com.pylypchuk.simba

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import java.util.Locale

/**
 * Мова інтерфейсу. Користувач обирає її в налаштуваннях; "" — як у системі
 * (якщо мову системи не підтримано — англійська).
 */
object L {
    /** Підтримувані мови: код → власна назва мови. */
    val languages = linkedMapOf(
        "en" to "English",
        "uk" to "Українська",
        "de" to "Deutsch",
        "es" to "Español",
        "it" to "Italiano",
        "fr" to "Français",
    )

    @Volatile
    private var resources: Resources? = null

    @Volatile
    var locale: Locale = Locale.ENGLISH
        private set

    /** Мова, якою реально показуємо інтерфейс. */
    fun effective(lang: String): String {
        if (lang in languages) return lang
        val sys = Resources.getSystem().configuration.locales[0].language
        return if (sys in languages) sys else "en"
    }

    /** Контекст із ресурсами потрібною мовою. */
    fun wrap(base: Context, lang: String): Context {
        val loc = Locale.forLanguageTag(effective(lang))
        // Порожня конфігурація, у якій задано лише мову. Копія поточної "заморозила" б у контексті орієнтацію,
        // розмір екрана й нічний режим на момент запуску: активність сама обробляє поворот (configChanges),
        // і без цього Compose так і не дізнався б, що екран повернули
        val cfg = Configuration()
        cfg.setLocale(loc)
        cfg.setLayoutDirection(loc)
        return base.createConfigurationContext(cfg)
    }

    fun init(base: Context, lang: String) {
        val ctx = wrap(base, lang)
        resources = ctx.resources
        locale = ctx.resources.configuration.locales[0]
    }

    private val res: Resources get() = resources ?: Resources.getSystem()

    fun s(@StringRes id: Int): String = res.getString(id)
    fun s(@StringRes id: Int, vararg args: Any): String = res.getString(id, *args)
    fun p(@PluralsRes id: Int, n: Int): String = res.getQuantityString(id, n, n)
}
