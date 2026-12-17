package com.pylypchuk.simba

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import com.pylypchuk.simba.data.AppPalette
import com.pylypchuk.simba.data.AppSettings
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Маніфест вмикає лише старий ярлик MainActivity. Сама SimbaActivity завжди доступна. */
internal object LauncherIcon {
    private fun alias(palette: AppPalette) =
        if (palette == AppPalette.CABERNET) "MainActivity" else "launcher.${palette.name}"

    /** Іконка ярлика для палітри — для попереднього перегляду в налаштуваннях. */
    fun iconRes(palette: AppPalette): Int = when (palette) {
        AppPalette.CABERNET -> R.mipmap.ic_launcher
        AppPalette.MATCHA -> R.mipmap.ic_launcher_matcha
        AppPalette.EMERALD -> R.mipmap.ic_launcher_emerald
        AppPalette.LAGOON -> R.mipmap.ic_launcher_lagoon
        AppPalette.BLUE -> R.mipmap.ic_launcher_blue
        AppPalette.PERI -> R.mipmap.ic_launcher_peri
        AppPalette.AMETHYST -> R.mipmap.ic_launcher_amethyst
        AppPalette.ORCHID -> R.mipmap.ic_launcher_orchid
        AppPalette.QUARTZ -> R.mipmap.ic_launcher_quartz
        AppPalette.TANGERINE -> R.mipmap.ic_launcher_tangerine
        AppPalette.AMBER -> R.mipmap.ic_launcher_amber
        AppPalette.SUN -> R.mipmap.ic_launcher_sun
        AppPalette.MOCHA -> R.mipmap.ic_launcher_mocha
        AppPalette.GRAPHITE -> R.mipmap.ic_launcher_graphite
        AppPalette.AMOLED -> R.mipmap.ic_launcher_amoled
    }

    // На Android 8–12 операції окремі. Навіть після переривання має залишитися
    // доступний ярлик, тому спочатку вмикаємо новий, потім прибираємо всі зайві.
    internal fun changes(selected: AppPalette, enabled: Set<AppPalette>) = buildList {
        if (selected !in enabled) add(selected to true)
        enabled.filterNot { it == selected }.forEach { add(it to false) }
    }

    suspend fun observe(context: Context, settings: Flow<AppSettings>) {
        settings.map { it.iconPalette ?: it.palette }.distinctUntilChanged().collectLatest { palette ->
            // Під час перегляду палітр змінюємо ярлик лише після останнього натискання.
            delay(500)
            try {
                apply(context, palette)
            } catch (e: RuntimeException) {
                Log.w("Simba", "Unable to update launcher icon for $palette", e)
            }
        }
    }

    private fun apply(context: Context, palette: AppPalette) {
        val pm = context.packageManager
        val components = AppPalette.entries.associateWith {
            ComponentName(context, "${context.packageName}.${alias(it)}")
        }
        val enabled = components.filter { (key, component) ->
            when (pm.getComponentEnabledSetting(component)) {
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> key == AppPalette.CABERNET
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                else -> false
            }
        }.keys
        val updates = changes(palette, enabled).map { (key, enable) ->
            val state = when {
                enable == (key == AppPalette.CABERNET) -> PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
                enable -> PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                else -> PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            components.getValue(key) to state
        }
        if (updates.isEmpty()) return
        if (Build.VERSION.SDK_INT >= 33) {
            pm.setComponentEnabledSettings(updates.map { (component, state) ->
                PackageManager.ComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP)
            })
        } else {
            for ((component, state) in updates) {
                pm.setComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP)
            }
        }
    }
}
