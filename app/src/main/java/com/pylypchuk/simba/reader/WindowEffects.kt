package com.pylypchuk.simba.reader

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.BatteryManager
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.pylypchuk.simba.ui.theme.LocalDarkTheme
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** Повноекранний режим, яскравість, "не вимикати екран" і колір системних іконок. */
@Composable
fun ReaderWindowEffects(hideBars: Boolean, keepScreenOn: Boolean, brightness: Float?, lightBars: Boolean) {
    val view = LocalView.current
    val window = view.context.findActivity()?.window ?: return
    val appDark = LocalDarkTheme.current

    DisposableEffect(hideBars) {
        val c = WindowCompat.getInsetsController(window, view)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (hideBars) c.hide(WindowInsetsCompat.Type.systemBars()) else c.show(WindowInsetsCompat.Type.systemBars())
        onDispose { c.show(WindowInsetsCompat.Type.systemBars()) }
    }
    DisposableEffect(lightBars, appDark) {
        val c = WindowCompat.getInsetsController(window, view)
        c.isAppearanceLightStatusBars = lightBars
        c.isAppearanceLightNavigationBars = lightBars
        onDispose {
            c.isAppearanceLightStatusBars = !appDark
            c.isAppearanceLightNavigationBars = !appDark
        }
    }
    DisposableEffect(keepScreenOn) {
        if (keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    DisposableEffect(brightness) {
        val attrs = window.attributes
        attrs.screenBrightness = brightness?.coerceIn(0.01f, 1f) ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window.attributes = attrs
        onDispose {
            val a = window.attributes
            a.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            window.attributes = a
        }
    }
}

/** Поточний час і заряд батареї, оновлюються раз на 20 секунд. */
@Composable
fun rememberClockAndBattery(): Pair<String, Int> {
    val ctx = LocalContext.current
    val fmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    fun battery(): Int = runCatching {
        (ctx.getSystemService(Context.BATTERY_SERVICE) as BatteryManager)
            .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    }.getOrDefault(-1)

    var state by remember { mutableStateOf(fmt.format(Date()) to battery()) }
    LaunchedEffect(Unit) {
        while (true) {
            state = fmt.format(Date()) to battery()
            delay(20_000)
        }
    }
    return state
}
