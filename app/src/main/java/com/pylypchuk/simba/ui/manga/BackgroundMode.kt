package com.pylypchuk.simba.ui.manga

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.pylypchuk.simba.R
import com.pylypchuk.simba.manga.BackgroundAccess
import com.pylypchuk.simba.manga.ChapterNotifications
import com.pylypchuk.simba.manga.ChapterSchedule
import com.pylypchuk.simba.manga.MangaGraph
import com.pylypchuk.simba.manga.NotificationChannels
import com.pylypchuk.simba.reader.SwitchRow
import com.pylypchuk.simba.ui.SettingsCard
import com.pylypchuk.simba.ui.SettingsLink
import com.pylypchuk.simba.ui.checkedLabel

/** Налаштування сповіщень Simba: сам застосунок, а якщо його дозволено — лише канал розділів. */
internal fun alertSettingsIntent(context: Context): Intent {
    val enabled = context.getSystemService(NotificationManager::class.java)!!.areNotificationsEnabled()
    val intent = Intent(if (enabled) Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS else Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    if (enabled) intent.putExtra(Settings.EXTRA_CHANNEL_ID, NotificationChannels.chapters(context).id)
    return intent
}

/** Що сказати на телефоні, виробник якого обмежує фон по-своєму. */
private class MakerHint(val icon: ImageVector, val title: Int, val sub: Int, val dialogTitle: Int, val dialogText: Int)

private fun hint(maker: BackgroundAccess.Maker) = when (maker) {
    BackgroundAccess.Maker.AUTOSTART -> MakerHint(
        Icons.Filled.RestartAlt, R.string.m_bg_autostart, R.string.m_bg_autostart_sub,
        R.string.m_bg_autostart_title, R.string.m_bg_autostart_text,
    )
    // Заголовок — назва пункту в налаштуваннях телефона: так його легше знайти
    BackgroundAccess.Maker.MOTOROLA -> MakerHint(
        Icons.Filled.Apps, R.string.m_bg_moto, R.string.m_bg_moto_sub, R.string.m_bg_moto, R.string.m_bg_moto_text,
    )
}

/**
 * Вмикає фоновий режим і веде через системні дозволи: спершу обмеження батареї, а на телефонах,
 * виробник яких має власний контроль, — ще й туди. Відмова нічого не скасовує: режим працює, як може.
 */
@Composable
internal fun rememberBackgroundSetup(): () -> Unit {
    val context = LocalContext.current
    var ask by rememberSaveable { mutableStateOf<BackgroundAccess.Maker?>(null) }
    val battery = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        ask = BackgroundAccess.read(context).maker
    }
    ask?.let { maker ->
        AlertDialog(
            onDismissRequest = { ask = null },
            title = { Text(stringResource(hint(maker).dialogTitle)) },
            text = { DialogText(hint(maker).dialogText) },
            confirmButton = {
                TextButton(onClick = { ask = null; BackgroundAccess.openMaker(context, maker) }) {
                    Text(stringResource(R.string.settings_title))
                }
            },
            dismissButton = { TextButton(onClick = { ask = null }) { Text(stringResource(R.string.m_bg_later)) } },
        )
    }
    return {
        ChapterSchedule.setBackground(true)
        val access = BackgroundAccess.read(context)
        // Системного вікна може не бути на окремих прошивках
        val asked = !access.unrestricted && runCatching { battery.launch(BackgroundAccess.batteryRequest(context)) }.isSuccess
        if (!asked) ask = access.maker
    }
}

/** На малому екрані з великим шрифтом увесь текст не вміщається, тож його можна гортати. */
@Composable
private fun DialogText(res: Int) = Text(stringResource(res), Modifier.verticalScroll(rememberScrollState()))

/** Пропонуємо режим лише раз; далі він живе в налаштуваннях манги. */
@Composable
internal fun BackgroundOffer(onAnswer: (Boolean) -> Unit) {
    AlertDialog(
        onDismissRequest = { onAnswer(false) },
        icon = { Icon(painterResource(R.drawable.ic_simba_background), null, Modifier.size(32.dp)) },
        title = { Text(stringResource(R.string.m_bg_offer_title)) },
        text = { DialogText(R.string.m_bg_offer_text) },
        confirmButton = { TextButton(onClick = { onAnswer(true) }) { Text(stringResource(R.string.m_bg_keep)) } },
        dismissButton = { TextButton(onClick = { onAnswer(false) }) { Text(stringResource(R.string.m_bg_later)) } },
    )
}

/** Картка в налаштуваннях манги: фоновий режим, те, що йому заважає, і час останньої перевірки. */
@Composable
internal fun ChapterAlertSettings() {
    val context = LocalContext.current
    val prefs by MangaGraph.library.prefs.collectAsState()
    val entries by MangaGraph.library.entries.collectAsState()
    val watched = remember(entries) { ChapterSchedule.watched() }
    val last by ChapterSchedule.last.collectAsState()
    val setup = rememberBackgroundSetup()
    // Дозволи змінюють поза Simba, тож перечитуємо їх щоразу, як екран знову перед очима
    var access by remember { mutableStateOf(BackgroundAccess.read(context)) }
    var allowed by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        access = BackgroundAccess.read(context)
        allowed = ChapterNotifications.allowed()
        onPauseOrDispose { }
    }

    SettingsCard(stringResource(R.string.m_alert_settings)) {
        SwitchRow(stringResource(R.string.m_bg_title), stringResource(R.string.m_bg_sub), prefs.background) { on ->
            if (on) setup() else ChapterSchedule.setBackground(false)
        }
        if (watched > 0 && !allowed) {
            SettingsLink(Icons.Filled.NotificationsOff, stringResource(R.string.m_alert_blocked), stringResource(R.string.m_alert_blocked_sub)) {
                runCatching { context.startActivity(alertSettingsIntent(context)) }
            }
        }
        if (access.blocked) {
            SettingsLink(Icons.Filled.BatteryAlert, stringResource(R.string.m_bg_blocked), stringResource(R.string.m_bg_blocked_sub)) {
                BackgroundAccess.openAppInfo(context)
            }
        } else if (prefs.background && !access.unrestricted) {
            SettingsLink(Icons.Filled.BatteryAlert, stringResource(R.string.m_bg_battery), stringResource(R.string.m_bg_battery_sub), setup)
        }
        if (prefs.background) access.maker?.let { maker ->
            val hint = hint(maker)
            SettingsLink(hint.icon, stringResource(hint.title), stringResource(hint.sub)) {
                BackgroundAccess.openMaker(context, maker)
            }
        }
        val status = when {
            watched == 0 -> if (prefs.background) stringResource(R.string.m_bg_idle) else null
            last.at == 0L -> null
            last.checked < last.total -> stringResource(R.string.upd_checked, checkedLabel(last.at)) + "\n" +
                stringResource(R.string.m_check_partial, last.checked, last.total)
            else -> stringResource(R.string.upd_checked, checkedLabel(last.at))
        }
        if (status != null) {
            Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
