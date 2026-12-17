@file:OptIn(ExperimentalMaterial3Api::class)

package com.pylypchuk.simba.ui.manga

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.pylypchuk.simba.R
import com.pylypchuk.simba.manga.MangaEntry
import com.pylypchuk.simba.manga.MangaGraph
import com.pylypchuk.simba.manga.MangaMode
import com.pylypchuk.simba.reader.SwitchRow
import com.pylypchuk.simba.ui.theme.LocalDarkTheme

@Composable
private fun MangaSheet(
    title: String,
    onDismiss: () -> Unit,
    isTitleSheet: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surface,
        contentColor = colors.onSurface,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
    ) {
        // Діалог має власне вікно. Системна тема може відрізнятися від теми Simba.
        val view = LocalView.current
        val dark = LocalDarkTheme.current
        SideEffect {
            val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
            val bars = WindowCompat.getInsetsController(window, view)
            bars.isAppearanceLightNavigationBars = !dark
            bars.isAppearanceLightStatusBars = !dark && isTitleSheet
        }
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp).padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = if (isTitleSheet) 16.dp else 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    title, Modifier.weight(1f).semantics { heading() },
                    style = if (isTitleSheet) MaterialTheme.typography.titleLarge.copy(
                        fontSize = 19.sp, lineHeight = 24.sp, lineBreak = LineBreak.Heading,
                    ) else MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = if (isTitleSheet) 2 else 3, overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(12.dp))
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Filled.Close, stringResource(R.string.upd_close), Modifier.size(34.dp)
                        .background(colors.surfaceContainerHigh, CircleShape).padding(7.dp))
                }
            }
            content()
        }
    }
}

@Composable
private fun ActionGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow).padding(vertical = 4.dp),
        content = content,
    )
}

@Composable
private fun Action(
    icon: ImageVector,
    label: Int,
    count: Int? = null,
    enabled: Boolean = true,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val tint = when {
        !enabled -> colors.onSurface.copy(alpha = .38f)
        destructive -> colors.error
        else -> colors.primary
    }
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint)
        Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
            color = if (enabled && !destructive) colors.onSurface else tint)
        if (count != null) {
            Text(count.toString(), Modifier.background(tint.copy(alpha = .10f), CircleShape)
                .padding(horizontal = 10.dp, vertical = 3.dp), color = tint, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
internal fun MangaActionsSheet(
    manga: MangaEntry,
    hasSource: Boolean,
    downloadedCount: Int,
    onCollection: () -> Unit,
    onMarkRead: () -> Unit,
    onDownloadUnread: () -> Unit,
    onDownloadAll: () -> Unit,
    onDelete: () -> Unit,
    onMigrate: () -> Unit,
    onWebView: (() -> Unit)?,
    onBrowser: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    MangaSheet(manga.title, onDismiss, isTitleSheet = true) {
        ActionGroup {
            Action(Icons.AutoMirrored.Filled.PlaylistAdd, R.string.m_add_to_list, onClick = onCollection)
            Action(Icons.Filled.DoneAll, R.string.m_mark_all_read, enabled = manga.unread > 0, onClick = onMarkRead)
        }
        if (hasSource) {
            ActionGroup {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    SwitchRow(
                        stringResource(R.string.m_refresh_on_open), stringResource(R.string.m_refresh_on_open_note),
                        manga.refreshOnOpen,
                    ) { on -> MangaGraph.library.update(manga.id) { it.copy(refreshOnOpen = on) } }
                }
            }
        }
        ActionGroup {
            Action(Icons.Filled.Download, R.string.m_download_unread, manga.unread,
                enabled = hasSource && manga.unread > 0, onClick = onDownloadUnread)
            Action(Icons.Filled.DownloadForOffline, R.string.m_download_all, manga.chapters.size,
                enabled = hasSource && manga.chapters.isNotEmpty(), onClick = onDownloadAll)
            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .55f))
            Action(Icons.Filled.DeleteOutline, R.string.m_delete_downloads, downloadedCount,
                enabled = downloadedCount > 0, destructive = true, onClick = onDelete)
        }
        ActionGroup {
            Action(Icons.Filled.SwapHoriz, R.string.m_migrate, onClick = onMigrate)
            if (onWebView != null) Action(Icons.Filled.Language, R.string.m_webview, onClick = onWebView)
            if (onBrowser != null) Action(Icons.AutoMirrored.Filled.OpenInNew, R.string.m_open_site, onClick = onBrowser)
        }
    }
}

@Composable
internal fun MangaModeSheet(
    mode: MangaMode,
    onMode: (MangaMode) -> Unit,
    seamless: Boolean,
    onSeamless: (Boolean) -> Unit,
    tapTurn: Boolean,
    onTapTurn: (Boolean) -> Unit,
    volumeKeys: Boolean,
    onVolumeKeys: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    MangaSheet(stringResource(R.string.m_reader_mode), onDismiss) {
        BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
            val columns = when {
                maxWidth / LocalDensity.current.fontScale >= 564.dp -> 4
                maxWidth / LocalDensity.current.fontScale >= 236.dp -> 2
                else -> 1
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MangaMode.entries.chunked(columns).forEach { modes ->
                    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (option in modes) {
                            ModeTile(option, option == mode, columns == 1, Modifier.weight(1f).fillMaxHeight()) {
                                onMode(option)
                                onDismiss()
                            }
                        }
                    }
                }
            }
        }
        ActionGroup {
            Column(Modifier.padding(horizontal = 16.dp)) {
                if (mode == MangaMode.WEBTOON) {
                    SwitchRow(stringResource(R.string.m_seamless), null, seamless, onSeamless)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .55f))
                }
                SwitchRow(
                    stringResource(R.string.m_tap_turn),
                    stringResource(if (mode == MangaMode.WEBTOON) R.string.m_tap_turn_sub_webtoon else R.string.m_tap_turn_sub),
                    tapTurn, onTapTurn,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .55f))
                SwitchRow(stringResource(R.string.opt_volume_keys), null, volumeKeys, onVolumeKeys)
            }
        }
    }
}

@Composable
private fun ModeTile(mode: MangaMode, selected: Boolean, horizontal: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val ink = if (selected) colors.primary else colors.onSurfaceVariant
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier.clip(shape).background(if (selected) colors.primary.copy(alpha = .12f) else colors.surfaceContainerLow)
            .then(if (selected) Modifier.border(2.dp, ink, shape) else Modifier)
            .selectable(selected, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val label = stringResource(mode.label())
        if (horizontal) {
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 38.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ModeDiagram(mode, ink)
                Text(label, color = ink, style = MaterialTheme.typography.titleSmall)
            }
        } else {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ModeDiagram(mode, ink)
                Text(label, color = ink, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
            }
        }
        if (selected) Icon(
            Icons.Filled.Check, null, Modifier.align(if (horizontal) Alignment.CenterEnd else Alignment.TopEnd)
                .padding(9.dp).size(19.dp).background(ink, CircleShape).padding(3.dp), tint = colors.onPrimary,
        )
    }
}

/** На сторінках видно напрям гортання, у вебтуні — неперервну смужку панелей. */
@Composable
private fun ModeDiagram(mode: MangaMode, ink: androidx.compose.ui.graphics.Color) {
    Canvas(Modifier.size(54.dp, 38.dp)) {
        val u = size.width / 54f
        fun panel(x: Int, y: Int, w: Int, h: Int, alpha: Float) =
            drawRoundRect(ink.copy(alpha = alpha), Offset(x*u, y*u), Size(w*u, h*u), CornerRadius(2.5f*u))
        fun line(x: Int, y: Int, x2: Int, y2: Int) =
            drawLine(ink, Offset(x*u, y*u), Offset(x2*u, y2*u), 2.3f*u, StrokeCap.Round)
        when (mode) {
            MangaMode.LTR, MangaMode.RTL -> {
                val right = mode == MangaMode.LTR
                panel(2, 3, 23, 32, if (right) .30f else .13f)
                panel(29, 3, 23, 32, if (right) .13f else .30f)
                val tip = if (right) 40 else 14
                val wing = if (right) 34 else 20
                line(14, 19, 40, 19)
                line(tip, 19, wing, 13)
                line(tip, 19, wing, 25)
            }
            MangaMode.VERTICAL, MangaMode.WEBTOON -> {
                if (mode == MangaMode.VERTICAL) {
                    panel(11, 0, 32, 17, .30f)
                    panel(11, 21, 32, 17, .13f)
                } else {
                    panel(13, 0, 28, 7, .14f)
                    panel(13, 9, 28, 20, .30f)
                    panel(13, 31, 28, 7, .14f)
                }
                line(27, 8, 27, 29)
                line(21, 23, 27, 29)
                line(33, 23, 27, 29)
            }
        }
    }
}
