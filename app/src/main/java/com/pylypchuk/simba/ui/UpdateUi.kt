package com.pylypchuk.simba.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import com.pylypchuk.simba.BuildConfig
import com.pylypchuk.simba.L
import com.pylypchuk.simba.R
import com.pylypchuk.simba.reader.SwitchRow
import com.pylypchuk.simba.update.AppUpdater
import com.pylypchuk.simba.update.Release
import com.pylypchuk.simba.update.UpdateDialog
import com.pylypchuk.simba.update.UpdateError
import com.pylypchuk.simba.update.UpdateState
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

/**
 * Вікно оновлення над усіма екранами: пропозиція, завантаження, встановлення.
 * Застосунок пропонує нову версію сам лише тоді, коли людина в бібліотеці ([atRoot]), —
 * не посеред читання.
 */
@Composable
fun UpdateDialogHost(atRoot: Boolean) {
    val mode by AppUpdater.dialog.collectAsState()
    val state by AppUpdater.state.collectAsState()
    val ready = state as? UpdateState.Ready
    if (ready?.launchInstaller == true) {
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        LaunchedEffect(ready, lifecycle) {
            // Спочатку прибираємо діалог Compose, потім передаємо керування Android.
            withFrameNanos { }
            lifecycle.withResumed { AppUpdater.launchInstaller(ready) }
        }
        return
    }
    if (mode == UpdateDialog.NONE || (mode == UpdateDialog.AUTO && !atRoot)) return
    val ctx = LocalContext.current
    when (val s = state) {
        is UpdateState.Available -> OfferDialog(s.release)

        is UpdateState.Downloading -> AlertDialog(
            onDismissRequest = {},
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
            icon = { Icon(Icons.Filled.SystemUpdate, null) },
            title = { Text(stringResource(R.string.upd_downloading)) },
            text = {
                Column {
                    if (s.total > 0) {
                        LinearProgressIndicator(progress = { (s.done.toFloat() / s.total).coerceIn(0f, 1f) }, Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        if (s.total > 0) stringResource(R.string.upd_progress, size(ctx, s.done), size(ctx, s.total)) else size(ctx, s.done),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { AppUpdater.cancelDownload() }) { Text(stringResource(R.string.cancel)) } },
        )

        is UpdateState.Ready -> {
            // Людина могла сходити в налаштування дозволів — після повернення оновлюємо підказку
            var allowed by remember { mutableStateOf(AppUpdater.canInstall()) }
            LifecycleResumeEffect(Unit) {
                allowed = AppUpdater.canInstall()
                onPauseOrDispose { }
            }
            AlertDialog(
                onDismissRequest = { AppUpdater.later() },
                icon = { Icon(Icons.Filled.SystemUpdate, null) },
                title = { Text(stringResource(R.string.upd_ready_title)) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        Text(stringResource(R.string.upd_ready_version, s.release.version))
                        Spacer(Modifier.height(8.dp))
                        Text(
                            stringResource(if (allowed) R.string.upd_ready_text else R.string.upd_permission_text),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                confirmButton = { Button(onClick = { AppUpdater.requestInstall() }) { Text(stringResource(R.string.upd_install)) } },
                dismissButton = { TextButton(onClick = { AppUpdater.later() }) { Text(stringResource(R.string.upd_later)) } },
            )
        }

        is UpdateState.Failed -> {
            val r = s.release
            // Повторити має сенс лише для збою мережі чи файлу; чужий підпис повтором не виправиш
            val retry = r?.apkUrl != null && s.error.res != R.string.upd_err_signature
            AlertDialog(
                onDismissRequest = { AppUpdater.later() },
                icon = { Icon(Icons.Filled.ErrorOutline, null) },
                title = { Text(stringResource(R.string.upd_failed_title)) },
                text = { Text(errorText(s.error), Modifier.verticalScroll(rememberScrollState())) },
                confirmButton = {
                    if (retry) {
                        Button(onClick = { AppUpdater.download() }) { Text(stringResource(R.string.upd_retry)) }
                    } else {
                        Button(onClick = { openUrl(ctx, r?.page ?: AppUpdater.RELEASES); AppUpdater.later() }) {
                            Text(stringResource(R.string.upd_on_github))
                        }
                    }
                },
                dismissButton = { TextButton(onClick = { AppUpdater.later() }) { Text(stringResource(R.string.upd_close)) } },
            )
        }

        // Перевіряємо або нового немає — показувати нічого
        else -> LaunchedEffect(Unit) { if (s !is UpdateState.Checking) AppUpdater.closeDialog() }
    }
}

@Composable
private fun OfferDialog(r: Release) {
    val ctx = LocalContext.current
    AlertDialog(
        onDismissRequest = { AppUpdater.later() },
        icon = { Icon(Icons.Filled.SystemUpdate, null) },
        title = { Text(stringResource(R.string.upd_new_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.upd_new_text, r.version, AppUpdater.current))
                if (r.apkSize > 0) {
                    Text(
                        stringResource(R.string.upd_size, size(ctx, r.apkSize)),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                if (r.notes.isNotBlank()) {
                    Text(
                        stringResource(R.string.upd_whats_new), style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
                    )
                    Text(r.notes, style = MaterialTheme.typography.bodyMedium)
                }
                if (r.apkUrl != null) {
                    TextButton(
                        onClick = { openUrl(ctx, r.page) },
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                        modifier = Modifier.padding(top = 8.dp),
                    ) { Text(stringResource(R.string.upd_on_github)) }
                }
            }
        },
        confirmButton = {
            // Без APK у релізі оновитися можна лише вручну, зі сторінки релізу
            Button(onClick = { if (r.apkUrl != null) AppUpdater.download() else { openUrl(ctx, r.page); AppUpdater.later() } }) {
                Text(stringResource(if (r.apkUrl != null) R.string.upd_update else R.string.upd_on_github))
            }
        },
        dismissButton = { TextButton(onClick = { AppUpdater.later() }) { Text(stringResource(R.string.upd_later)) } },
    )
}

@Composable
internal fun UpdateSummary(): String {
    val state by AppUpdater.state.collectAsState()
    return activeUpdateLabel(state) ?: stringResource(R.string.upd_version, BuildConfig.VERSION_NAME)
}

@Composable
private fun activeUpdateLabel(state: UpdateState): String? = when (state) {
    UpdateState.Checking -> stringResource(R.string.upd_checking)
    is UpdateState.Available -> stringResource(R.string.upd_available, state.release.version)
    is UpdateState.Downloading -> {
        val pct = if (state.total > 0) " ${(state.done * 100 / state.total).coerceIn(0, 100)} %" else ""
        stringResource(R.string.upd_downloading) + pct
    }
    is UpdateState.Ready -> stringResource(R.string.upd_ready_version, state.release.version)
    else -> null
}

/** Дія під описом залишає достатньо місця для довгих повідомлень і великого шрифту. */
@Composable
fun UpdateRows() {
    val state by AppUpdater.state.collectAsState()
    val auto by AppUpdater.auto.collectAsState()
    val last by AppUpdater.lastCheck.collectAsState()
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
        Icon(Icons.Filled.SystemUpdate, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(stringResource(R.string.upd_version, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.titleMedium)
            val muted = MaterialTheme.colorScheme.onSurfaceVariant
            val line = when (val s = state) {
                UpdateState.UpToDate -> stringResource(R.string.upd_latest)
                is UpdateState.Failed -> errorText(s.error)
                UpdateState.Idle -> if (last > 0) null else stringResource(R.string.upd_never)
                else -> activeUpdateLabel(s)
            }
            val color = when (state) {
                is UpdateState.Available, is UpdateState.Ready -> MaterialTheme.colorScheme.primary
                is UpdateState.Failed -> MaterialTheme.colorScheme.error
                else -> muted
            }
            if (line != null) Text(line, style = MaterialTheme.typography.bodyMedium, color = color)
            if (last > 0 && (state == UpdateState.UpToDate || state == UpdateState.Idle)) {
                Text(stringResource(R.string.upd_checked, checkedLabel(last)), style = MaterialTheme.typography.bodySmall, color = muted)
            }
        }
    }
    when (val s = state) {
        UpdateState.Checking -> LinearProgressIndicator(Modifier.fillMaxWidth())
        is UpdateState.Downloading -> {
            if (s.total > 0) {
                LinearProgressIndicator(progress = { (s.done.toFloat() / s.total).coerceIn(0f, 1f) }, Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
        is UpdateState.Available, is UpdateState.Ready ->
            Button(onClick = { AppUpdater.download() }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(if (s is UpdateState.Ready) R.string.upd_install else R.string.upd_update))
            }
        else -> FilledTonalButton(onClick = { AppUpdater.check(manual = true) }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.upd_check))
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    SwitchRow(stringResource(R.string.upd_auto), stringResource(R.string.upd_auto_sub), auto) { AppUpdater.setAuto(it) }
}

@Composable
private fun errorText(e: UpdateError): String =
    if (e.res == R.string.upd_err_other) stringResource(e.res, e.detail ?: "?") else stringResource(e.res)

private fun size(ctx: Context, bytes: Long): String = Formatter.formatShortFileSize(ctx, bytes)

/** Сьогодні — лише час, раніше — дата. */
internal fun checkedLabel(ms: Long): String {
    val then = Calendar.getInstance().apply { timeInMillis = ms }
    val now = Calendar.getInstance()
    val today = then.get(Calendar.YEAR) == now.get(Calendar.YEAR) && then.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR)
    val fmt = if (today) DateFormat.getTimeInstance(DateFormat.SHORT, L.locale) else DateFormat.getDateInstance(DateFormat.MEDIUM, L.locale)
    return fmt.format(Date(ms))
}

private fun openUrl(ctx: Context, url: String) {
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
