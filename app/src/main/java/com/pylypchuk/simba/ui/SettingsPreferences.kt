package com.pylypchuk.simba.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pylypchuk.simba.Graph
import com.pylypchuk.simba.R
import com.pylypchuk.simba.data.AppPalette
import com.pylypchuk.simba.data.SortMode
import com.pylypchuk.simba.reader.ReaderSettingsSheet
import com.pylypchuk.simba.reader.SleepTimerSheet
import com.pylypchuk.simba.reader.SwitchRow
import com.pylypchuk.simba.reader.sleepLabel
import com.pylypchuk.simba.ui.theme.simbaColorScheme

internal fun themeModeLabel(mode: Int) = when (mode) {
    1 -> R.string.theme_mode_light
    2 -> R.string.theme_mode_dark
    else -> R.string.theme_mode_system
}

@Composable
internal fun AppearancePreferences() {
    val app by Graph.settings.app.collectAsState()
    SettingsCard(stringResource(R.string.settings_display_mode)) {
        BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
            if (maxWidth.value / LocalDensity.current.fontScale < 285) {
                Column {
                    for (mode in 0..2) {
                        SettingsChoice(stringResource(themeModeLabel(mode)), app.themeMode == mode) {
                            Graph.settings.updateApp { it.copy(themeMode = mode) }
                        }
                    }
                }
            } else {
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val icons = listOf(Icons.Filled.BrightnessAuto, Icons.Filled.LightMode, Icons.Filled.DarkMode)
                    icons.forEachIndexed { mode, icon ->
                        val selected = app.themeMode == mode
                        val colors = MaterialTheme.colorScheme
                        val shape = RoundedCornerShape(16.dp)
                        Surface(
                            modifier = Modifier.weight(1f).fillMaxHeight().clip(shape)
                                .selectable(selected, role = Role.RadioButton) { Graph.settings.updateApp { it.copy(themeMode = mode) } },
                            shape = shape,
                            color = if (selected) colors.primary else colors.surfaceContainer,
                            contentColor = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                        ) {
                            Column(
                                Modifier.padding(vertical = 12.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                            ) {
                                Icon(icon, null, Modifier.size(22.dp))
                                Text(stringResource(themeModeLabel(mode)), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
            }
        }
    }
    SettingsCard(stringResource(R.string.color_theme)) {
        Text(stringResource(R.string.palette_sub), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
            val capacity = maxWidth.value / (90 * LocalDensity.current.fontScale)
            val columns = when {
                capacity >= 5 -> 5
                capacity >= 3 -> 3
                else -> 2
            }
            val width = (maxWidth - 6.dp * (columns - 1)) / columns
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AppPalette.entries.chunked(columns).forEach { row ->
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                        row.forEach { style ->
                            PaletteSwatch(style, app.palette == style, Modifier.width(width).fillMaxHeight()) {
                                Graph.settings.updateApp { it.copy(palette = style) }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Ліворуч світлий варіант, праворуч темний, незалежно від режиму системи. */
@Composable
private fun PaletteSwatch(style: AppPalette, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val ring by animateDpAsState(if (selected) 2.dp else 1.dp, label = "swatchRing")
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier.clip(shape).selectable(selected, role = Role.RadioButton, onClick = onClick)
            .border(ring, if (selected) colors.primary else colors.outlineVariant, shape)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
            Row(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(10.dp))) {
                for (dark in listOf(false, true)) {
                    val scheme = simbaColorScheme(dark, style)
                    Box(Modifier.weight(1f).fillMaxSize().background(scheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center) {
                        Text(if (LocalDensity.current.fontScale > 1.35f) "A" else "Aa", color = scheme.primary, fontFamily = FontFamily.Serif,
                            fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
            if (selected) {
                Icon(Icons.Filled.Check, null, tint = colors.onPrimary,
                    modifier = Modifier.size(20.dp).background(colors.primary, CircleShape).padding(3.dp))
            }
        }
        Text(
            stringResource(style.label), modifier = Modifier.padding(vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center,
            color = if (selected) colors.primary else colors.onSurfaceVariant,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}


@Composable
internal fun HomePreferences() {
    val app by Graph.settings.app.collectAsState()
    SettingsCard(stringResource(R.string.settings_library_view)) {
        Column(Modifier.selectableGroup()) {
            SettingsChoice(stringResource(R.string.settings_grid), app.grid) {
                Graph.settings.updateApp { it.copy(grid = true) }
            }
            SettingsChoice(stringResource(R.string.settings_list), !app.grid) {
                Graph.settings.updateApp { it.copy(grid = false) }
            }
        }
    }
    SettingsCard(stringResource(R.string.sorting)) {
        Column(Modifier.selectableGroup()) {
            SortMode.entries.forEach { mode ->
                SettingsChoice(stringResource(mode.label), app.sort == mode) {
                    Graph.settings.updateApp { it.copy(sort = mode) }
                }
            }
        }
    }
    SettingsCard(stringResource(R.string.settings_home_sub)) {
        SwitchRow(stringResource(R.string.home_continue), null, app.homeContinue) { v ->
            Graph.settings.updateApp { it.copy(homeContinue = v) }
        }
        SwitchRow(stringResource(R.string.settings_shortcuts), stringResource(R.string.settings_shortcuts_sub), app.homeShortcuts) { v ->
            Graph.settings.updateApp { it.copy(homeShortcuts = v) }
        }
        SwitchRow(stringResource(R.string.home_readlists), null, app.homeReadLists) { v ->
            Graph.settings.updateApp { it.copy(homeReadLists = v) }
        }
    }
}

@Composable
internal fun BookPreferences() {
    val reader by Graph.settings.reader.collectAsState()
    var appearance by rememberSaveable { mutableStateOf(false) }
    var timer by rememberSaveable { mutableStateOf(false) }
    SettingsCard {
        SettingsLink(Icons.Filled.TextFields, stringResource(R.string.settings_book_look),
            stringResource(R.string.settings_book_look_sub)) { appearance = true }
        SettingsLink(Icons.Filled.Bedtime, stringResource(R.string.sleep_timer),
            sleepLabel(reader.sleepMinutes)) { timer = true }
    }
    SettingsCard(stringResource(R.string.settings_controls)) {
        SwitchRow(stringResource(R.string.opt_volume_keys), stringResource(R.string.opt_volume_keys_sub), reader.volumeKeys) { v ->
            Graph.settings.updateReader { it.copy(volumeKeys = v) }
        }
        SwitchRow(stringResource(R.string.opt_fullscreen), stringResource(R.string.opt_fullscreen_sub), reader.fullscreen) { v ->
            Graph.settings.updateReader { it.copy(fullscreen = v) }
        }
        SwitchRow(stringResource(R.string.opt_keep_screen), null, reader.keepScreenOn) { v ->
            Graph.settings.updateReader { it.copy(keepScreenOn = v) }
        }
    }
    if (appearance) ReaderSettingsSheet { appearance = false }
    if (timer) SleepTimerSheet { timer = false }
}
