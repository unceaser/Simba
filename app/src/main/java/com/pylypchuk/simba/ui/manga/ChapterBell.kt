package com.pylypchuk.simba.ui.manga

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.pylypchuk.simba.R
import com.pylypchuk.simba.manga.ChapterNotifications
import com.pylypchuk.simba.manga.MangaEntry
import kotlinx.coroutines.launch

@Composable
internal fun ChapterBell(manga: MangaEntry, canSubscribe: Boolean, snackbar: SnackbarHostState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val subscribed = manga.alertHistory != null
    var blocked by rememberSaveable(manga.id) { mutableStateOf(false) }

    fun message(res: Int, duration: SnackbarDuration = SnackbarDuration.Short) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(context.getString(res), duration = duration,
                withDismissAction = duration == SnackbarDuration.Long)
        }
    }

    fun enable() {
        if (!ChapterNotifications.allowed()) {
            blocked = true
        } else if (ChapterNotifications.subscribe(manga.id)) {
            message(R.string.m_alert_enabled, SnackbarDuration.Long)
        } else {
            message(R.string.m_alert_failed)
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) enable() else blocked = true
    }
    val settings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (ChapterNotifications.allowed()) enable()
    }

    IconToggleButton(
        checked = subscribed,
        enabled = subscribed || canSubscribe,
        onCheckedChange = { checked ->
            when {
                !checked -> {
                    ChapterNotifications.unsubscribe(manga.id)
                    message(R.string.m_alert_disabled)
                }
                Build.VERSION.SDK_INT >= 33 &&
                    context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED ->
                    permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else -> enable()
            }
        },
        colors = IconButtonDefaults.iconToggleButtonColors(checkedContentColor = MaterialTheme.colorScheme.primary),
    ) {
        Icon(if (subscribed) Icons.Filled.NotificationsActive else Icons.Outlined.Notifications,
            stringResource(R.string.m_alert_channel), MaterialTheme.colorScheme.detailIcon())
    }
    if (blocked) {
        AlertDialog(
            onDismissRequest = { blocked = false },
            title = { Text(stringResource(R.string.m_alert_channel)) },
            text = { Text(stringResource(R.string.m_alert_permission)) },
            confirmButton = {
                TextButton(onClick = {
                    blocked = false
                    val enabled = context.getSystemService(android.app.NotificationManager::class.java)!!.areNotificationsEnabled()
                    val intent = Intent(if (enabled) Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS else Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        .putExtra(Settings.EXTRA_CHANNEL_ID, ChapterNotifications.CHANNEL)
                    settings.launch(intent)
                }) { Text(stringResource(R.string.settings_title)) }
            },
            dismissButton = {
                TextButton(onClick = { blocked = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}
