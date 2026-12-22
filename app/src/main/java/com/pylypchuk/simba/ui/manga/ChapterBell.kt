package com.pylypchuk.simba.ui.manga

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pylypchuk.simba.R
import com.pylypchuk.simba.manga.ChapterNotifications
import com.pylypchuk.simba.manga.MangaEntry
import com.pylypchuk.simba.manga.MangaGraph
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun ChapterBell(manga: MangaEntry, canSubscribe: Boolean, snackbar: SnackbarHostState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val subscribed = manga.alertHistory != null
    var blocked by rememberSaveable(manga.id) { mutableStateOf(false) }
    val prefs by MangaGraph.library.prefs.collectAsState()
    var offer by rememberSaveable(manga.id) { mutableStateOf(false) }
    val keepInBackground = rememberBackgroundSetup()

    // Хто ввімкнув дзвіночок ще до появи фонового режиму, теж побачить пропозицію: на сторінці такого тайтлу
    LaunchedEffect(subscribed) {
        if (subscribed && !prefs.background && !prefs.backgroundOffered && ChapterNotifications.allowed()) {
            delay(400)
            offer = true
        }
    }

    fun message(res: Int) {
        val interval = if (prefs.background) R.string.m_alert_interval_bg else R.string.m_alert_interval
        val notice = ChapterNotice(res, context.getString(res),
            if (res == R.string.m_alert_enabled) context.getString(interval) else null)
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(notice)
        }
    }

    fun enable() {
        if (!ChapterNotifications.allowed()) {
            blocked = true
        } else if (!ChapterNotifications.subscribe(manga.id)) {
            message(R.string.m_alert_failed)
        } else if (prefs.background || prefs.backgroundOffered) {
            message(R.string.m_alert_enabled)
        } // Інакше спершу спитаємо про фоновий режим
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
                    settings.launch(alertSettingsIntent(context))
                }) { Text(stringResource(R.string.settings_title)) }
            },
            dismissButton = {
                TextButton(onClick = { blocked = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
    if (offer) {
        BackgroundOffer { keep ->
            offer = false
            if (keep) keepInBackground() else MangaGraph.library.updatePrefs { it.copy(backgroundOffered = true) }
            message(R.string.m_alert_enabled)
        }
    }
}

internal data class ChapterNotice(val kind: Int, val title: String, val detail: String?) : SnackbarVisuals {
    override val message = listOfNotNull(title, detail).joinToString(". ")
    override val actionLabel: String? = null
    override val withDismissAction = true
    override val duration = if (kind == R.string.m_alert_disabled) SnackbarDuration.Short else SnackbarDuration.Long
}

@Composable
internal fun ChapterNoticeCard(notice: ChapterNotice, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val icon = when (notice.kind) {
        R.string.m_alert_enabled -> Icons.Filled.NotificationsActive
        R.string.m_alert_disabled -> Icons.Filled.NotificationsOff
        else -> Icons.Outlined.ErrorOutline
    }
    Surface(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).widthIn(max = 520.dp).fillMaxWidth(),
        shape = RoundedCornerShape(24.dp), color = colors.surfaceContainerHigh,
        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.22f)), shadowElevation = 6.dp,
    ) {
        Row(
            Modifier.padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = if (notice.detail == null) Alignment.CenterVertically else Alignment.Top,
        ) {
            Surface(
                modifier = Modifier.padding(vertical = 5.dp).size(38.dp), shape = CircleShape,
                color = if (notice.kind == R.string.m_alert_enabled) colors.primary else colors.surfaceContainerHighest,
            ) {
                Icon(icon, null, Modifier.padding(9.dp))
            }
            Column(Modifier.weight(1f).padding(start = 12.dp, top = 6.dp, bottom = 6.dp)) {
                Text(notice.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface)
                notice.detail?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Filled.Close, stringResource(R.string.upd_close), Modifier.size(19.dp),
                    tint = colors.onSurfaceVariant)
            }
        }
    }
}
