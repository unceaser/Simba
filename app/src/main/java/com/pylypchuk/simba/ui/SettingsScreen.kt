@file:OptIn(ExperimentalMaterial3Api::class)

package com.pylypchuk.simba.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.pylypchuk.simba.Graph
import com.pylypchuk.simba.L
import com.pylypchuk.simba.R
import com.pylypchuk.simba.manga.MangaGraph
import com.pylypchuk.simba.reader.findActivity
import com.pylypchuk.simba.ui.components.CatLogo
import com.pylypchuk.simba.ui.manga.MangaPreferences
import com.pylypchuk.simba.ui.manga.label

enum class SettingsPage(@StringRes val title: Int) {
    OVERVIEW(R.string.settings_title),
    APPEARANCE(R.string.settings_appearance),
    HOME(R.string.settings_home),
    BOOKS(R.string.lib_shelf_books),
    MANGA(R.string.lib_shelf_manga),
    UPDATES(R.string.upd_title),
    ABOUT(R.string.settings_about),
}

@Composable
fun SettingsScreen(
    page: SettingsPage,
    onPage: (SettingsPage) -> Unit,
    onBack: () -> Unit,
    onStats: () -> Unit,
    onQuotes: () -> Unit,
) {
    val title = stringResource(page.title)
    Scaffold(
        modifier = Modifier.semantics { paneTitle = title },
        topBar = {
            // Висота залежить від назви й масштабу шрифту, зокрема в альбомній орієнтації.
            Row(
                Modifier.fillMaxWidth().windowInsetsPadding(TopAppBarDefaults.windowInsets)
                    .heightIn(min = 64.dp).padding(start = 4.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                }
                Text(title, Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge)
            }
        },
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            val wide = page == SettingsPage.OVERVIEW && maxWidth >= 760.dp && LocalDensity.current.fontScale <= 1.3f
            Column(
                Modifier.widthIn(max = if (wide) 1000.dp else 640.dp).fillMaxSize()
                    .verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                when (page) {
                    SettingsPage.OVERVIEW -> SettingsOverview(wide, onPage, onStats, onQuotes)
                    SettingsPage.APPEARANCE -> AppearancePreferences()
                    SettingsPage.HOME -> HomePreferences()
                    SettingsPage.BOOKS -> BookPreferences()
                    SettingsPage.MANGA -> MangaPreferences()
                    SettingsPage.UPDATES -> SettingsCard { UpdateRows() }
                    SettingsPage.ABOUT -> SettingsAbout()
                }
            }
        }
    }
}

@Composable
private fun SettingsOverview(wide: Boolean, onPage: (SettingsPage) -> Unit, onStats: () -> Unit, onQuotes: () -> Unit) {
    val app by Graph.settings.app.collectAsState()
    val manga by MangaGraph.library.prefs.collectAsState()
    val backups = rememberBackupMenu()
    var languageOpen by rememberSaveable { mutableStateOf(false) }
    val system = stringResource(R.string.language_system)
    val language = L.languages[app.language] ?: "$system · ${L.languages.getValue(L.effective(""))}"

    @Composable
    fun preferences() {
        MenuGroup(R.string.settings_interface) {
            SettingsLink(Icons.Filled.Palette, stringResource(SettingsPage.APPEARANCE.title),
                "${stringResource(themeModeLabel(app.themeMode))} · ${stringResource(app.palette.label)}") {
                onPage(SettingsPage.APPEARANCE)
            }
            MenuDivider()
            SettingsLink(Icons.Filled.Home, stringResource(SettingsPage.HOME.title),
                "${stringResource(if (app.grid) R.string.settings_grid else R.string.settings_list)} · ${stringResource(app.sort.label)}") {
                onPage(SettingsPage.HOME)
            }
            MenuDivider()
            SettingsLink(Icons.Filled.Translate, stringResource(R.string.settings_language), language) { languageOpen = true }
        }
        MenuGroup(R.string.settings_reading) {
            SettingsLink(Icons.AutoMirrored.Filled.MenuBook, stringResource(SettingsPage.BOOKS.title),
                stringResource(R.string.settings_books_sub)) { onPage(SettingsPage.BOOKS) }
            MenuDivider()
            SettingsLink(Icons.Filled.AutoStories, stringResource(SettingsPage.MANGA.title),
                "${stringResource(manga.defaultMode.label())} · ${stringResource(R.string.m_repos)}") {
                onPage(SettingsPage.MANGA)
            }
        }
    }

    @Composable
    fun dataAndApp() {
        MenuGroup(R.string.settings_my_data) {
            SettingsLink(Icons.Filled.Restore, stringResource(R.string.bk_menu_title), stringResource(R.string.settings_backup_short), backups)
            MenuDivider()
            SettingsLink(Icons.Filled.Insights, stringResource(R.string.stats_title), stringResource(R.string.settings_stats_all_sub), onStats)
            MenuDivider()
            SettingsLink(Icons.Filled.FormatQuote, stringResource(R.string.quotes_title), stringResource(R.string.settings_quotes_sub), onQuotes)
        }
        MenuGroup(R.string.settings_app) {
            SettingsLink(Icons.Filled.SystemUpdate, stringResource(SettingsPage.UPDATES.title), UpdateSummary()) {
                onPage(SettingsPage.UPDATES)
            }
            MenuDivider()
            SettingsLink(null, stringResource(SettingsPage.ABOUT.title), stringResource(R.string.settings_about_sub)) {
                onPage(SettingsPage.ABOUT)
            }
        }
    }

    if (wide) {
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) { preferences() }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) { dataAndApp() }
        }
    } else {
        preferences()
        dataAndApp()
    }

    if (languageOpen) {
        val ctx = LocalContext.current
        AlertDialog(
            onDismissRequest = { languageOpen = false },
            title = { Text(stringResource(R.string.settings_language)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                    for ((code, label) in mapOf("" to system) + L.languages) {
                        SettingsChoice(label, app.language == code) {
                            languageOpen = false
                            if (app.language != code) {
                                L.init(ctx.applicationContext, code)
                                Graph.settings.updateApp { it.copy(language = code) }
                                ctx.findActivity()?.recreate()
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { languageOpen = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun MenuGroup(@StringRes title: Int, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionHeading(stringResource(title), Modifier.padding(start = 16.dp))
        Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) { content() }
        }
    }
}

@Composable
private fun MenuDivider() {
    HorizontalDivider(Modifier.padding(start = 54.dp, end = 8.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .55f))
}

@Composable
internal fun SettingsLink(icon: ImageVector?, title: String, subtitle: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 68.dp).padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon == null) {
            CatLogo(Modifier.size(36.dp).clearAndSetSemantics { })
        } else {
            Icon(icon, null, tint = colors.primary,
                modifier = Modifier.size(36.dp).background(colors.surfaceContainerHigh, CircleShape).padding(7.dp))
        }
        Column(Modifier.weight(1f).padding(start = 14.dp, end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun SectionHeading(title: String, modifier: Modifier = Modifier) {
    Text(title, modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
}

@Composable
internal fun SettingsCard(title: String? = null, content: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (title != null) SectionHeading(title)
            content()
        }
    }
}

@Composable
internal fun SettingsChoice(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .selectable(selected, role = Role.RadioButton, onClick = onSelect)
            .heightIn(min = 48.dp).padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, Modifier.padding(start = 14.dp), style = MaterialTheme.typography.bodyLarge)
    }
}
