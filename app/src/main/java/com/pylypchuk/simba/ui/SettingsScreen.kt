@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.pylypchuk.simba.ui

import androidx.compose.foundation.layout.imePadding
import androidx.compose.material.icons.filled.Extension
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import com.pylypchuk.simba.manga.MangaGraph
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import com.pylypchuk.simba.ui.theme.bannerBrush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.pylypchuk.simba.BuildConfig
import com.pylypchuk.simba.Graph
import com.pylypchuk.simba.L
import com.pylypchuk.simba.R
import com.pylypchuk.simba.reader.SleepLock
import com.pylypchuk.simba.reader.SwitchRow
import com.pylypchuk.simba.reader.findActivity
import com.pylypchuk.simba.reader.sleepLabel
import com.pylypchuk.simba.data.AppPalette
import com.pylypchuk.simba.ui.components.AnimatedCatBadge
import com.pylypchuk.simba.ui.components.CatLogo
import com.pylypchuk.simba.ui.components.CatLook
import com.pylypchuk.simba.ui.components.CatLooks
import com.pylypchuk.simba.ui.theme.simbaColorScheme
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape

@Composable
fun SettingsScreen(onBack: () -> Unit, onStats: () -> Unit, onQuotes: () -> Unit, onReadLists: () -> Unit) {
    var reposOpen by remember { mutableStateOf(false) }
    val app by Graph.settings.app.collectAsState()
    val reader by Graph.settings.reader.collectAsState()
    val ctx = LocalContext.current
    var adminGranted by remember { mutableStateOf(SleepLock.isGranted(ctx)) }
    LifecycleResumeEffect(Unit) {
        adminGranted = SleepLock.isGranted(ctx)
        onPauseOrDispose { }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        // Прокрутка заходить під системну панель навігації; знизу — лише її висота й невеликий відступ
        Column(
            Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()).verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = padding.calculateBottomPadding() + 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            AboutHero()

            SettingsCard(stringResource(R.string.settings_my_data)) {
                LinkRow(Icons.Filled.Insights, stringResource(R.string.stats_title), stringResource(R.string.settings_stats_all_sub), onStats)
                LinkRow(Icons.Filled.CollectionsBookmark, stringResource(R.string.readlists_title), stringResource(R.string.settings_readlists_sub), onReadLists)
                LinkRow(Icons.Filled.FormatQuote, stringResource(R.string.quotes_title), stringResource(R.string.settings_quotes_sub), onQuotes)
                val backups = rememberBackupMenu()
                LinkRow(Icons.Filled.Restore, stringResource(R.string.bk_menu_title), stringResource(R.string.bk_menu_sub), backups)
                LinkRow(Icons.Filled.Extension, stringResource(R.string.m_repos), stringResource(R.string.settings_repos_sub)) { reposOpen = true }
            }
            if (reposOpen) {
                val snack = remember { androidx.compose.material3.SnackbarHostState() }
                androidx.compose.material3.ModalBottomSheet(
                    onDismissRequest = { reposOpen = false },
                    sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
                ) {
                    Box {
                        com.pylypchuk.simba.ui.manga.ReposContent(
                            snack, Modifier.padding(bottom = 24.dp).navigationBarsPadding().imePadding(),
                        )
                        androidx.compose.material3.SnackbarHost(snack, Modifier.align(Alignment.BottomCenter))
                    }
                }
            }

            SettingsCard(stringResource(R.string.settings_language)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Translate, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Text(
                        stringResource(R.string.settings_language_sub),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 10.dp),
                    )
                }
                val options = listOf("" to stringResource(R.string.language_system)) + L.languages.map { it.key to it.value }
                options.forEach { (code, label) ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .selectable(selected = app.language == code, role = Role.RadioButton) {
                                if (app.language != code) {
                                    Graph.settings.updateApp { it.copy(language = code) }
                                    L.init(ctx.applicationContext, code)
                                    // Перезапускаємо екран — весь інтерфейс одразу новою мовою
                                    ctx.findActivity()?.recreate()
                                }
                            }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = app.language == code, onClick = null)
                        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }

            SettingsCard(stringResource(R.string.settings_appearance)) {
                listOf(R.string.theme_mode_system, R.string.theme_mode_light, R.string.theme_mode_dark).forEachIndexed { i, label ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .selectable(selected = app.themeMode == i, role = Role.RadioButton) {
                                Graph.settings.updateApp { it.copy(themeMode = i) }
                            }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = app.themeMode == i, onClick = null)
                        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp))
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.color_theme), style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(R.string.palette_sub),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
                    val columns = (maxWidth.value / (90 * LocalDensity.current.fontScale)).toInt().coerceIn(2, 5)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val palettes = AppPalette.entries.sortedBy { it.tones == null }
                        palettes.chunked(columns).forEach { row ->
                            val empty = columns - row.size
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                repeat(empty / 2) { Spacer(Modifier.weight(1f)) }
                                row.forEach { style ->
                                    PaletteSwatch(style, app.palette == style, Modifier.weight(1f)) {
                                        Graph.settings.updateApp { it.copy(palette = style) }
                                    }
                                }
                                repeat(empty - empty / 2) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }

            SettingsCard(stringResource(R.string.settings_home)) {
                Text(
                    stringResource(R.string.settings_home_sub),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SwitchRow(stringResource(R.string.home_continue), null, app.homeContinue) { v ->
                    Graph.settings.updateApp { it.copy(homeContinue = v) }
                }
                SwitchRow(stringResource(R.string.home_shortcuts), null, app.homeShortcuts) { v ->
                    Graph.settings.updateApp { it.copy(homeShortcuts = v) }
                }
                SwitchRow(stringResource(R.string.home_readlists), null, app.homeReadLists) { v ->
                    Graph.settings.updateApp { it.copy(homeReadLists = v) }
                }
            }

            SettingsCard(stringResource(R.string.settings_reading)) {
                Text(
                    stringResource(R.string.settings_reading_hint),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                VolumeKeysRow(reader.volumeKeys)
                SwitchRow(stringResource(R.string.opt_keep_screen), null, reader.keepScreenOn) { v ->
                    Graph.settings.updateReader { it.copy(keepScreenOn = v) }
                }
                SwitchRow(stringResource(R.string.opt_fullscreen), null, reader.fullscreen) { v ->
                    Graph.settings.updateReader { it.copy(fullscreen = v) }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    if (reader.sleepMinutes > 0) stringResource(R.string.settings_sleep_on, sleepLabel(reader.sleepMinutes))
                    else stringResource(R.string.settings_sleep_off),
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (adminGranted) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.sleep_granted),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { SleepLock.revoke(ctx); adminGranted = false }) { Text(stringResource(R.string.sleep_revoke)) }
                    }
                }
            }

            SettingsCard(stringResource(R.string.settings_formats)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("EPUB", "FB2", "FB2.ZIP", "MOBI", "AZW", "PRC", "PDF", "DOCX", "ODT", "RTF", "TXT", "HTML", "CBZ")
                        .forEach { AssistChip(onClick = {}, label = { Text(it) }) }
                }
                Text(
                    stringResource(R.string.settings_formats_note),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Наприкінці й без нав'язливості: версія, перевірка оновлень і автоматична перевірка
            SettingsCard(stringResource(R.string.upd_title)) { UpdateRows() }

            Text(
                stringResource(R.string.settings_footer) + "\n" + stringResource(R.string.settings_fonts_license),
                style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Клавіші гучності — окремо для книг і манги: два чипи замість двох перемикачів. */
@Composable
private fun VolumeKeysRow(books: Boolean) {
    val manga by MangaGraph.library.prefs.collectAsState()
    Column(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.opt_volume_keys), style = MaterialTheme.typography.bodyLarge)
        Text(
            stringResource(R.string.opt_volume_keys_sub),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VolumeChip(Icons.AutoMirrored.Filled.MenuBook, stringResource(R.string.lib_shelf_books), books) { v ->
                Graph.settings.updateReader { it.copy(volumeKeys = v) }
            }
            VolumeChip(Icons.Filled.AutoStories, stringResource(R.string.lib_shelf_manga), manga.volumeKeys) { v ->
                MangaGraph.library.updatePrefs { it.copy(volumeKeys = v) }
            }
        }
    }
}

@Composable
private fun VolumeChip(icon: ImageVector, label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    FilterChip(
        selected = on,
        onClick = { onChange(!on) },
        label = { Text(label) },
        leadingIcon = { Icon(if (on) Icons.Filled.Check else icon, null, Modifier.size(FilterChipDefaults.IconSize)) },
    )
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
        Box(contentAlignment = Alignment.Center) {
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
private fun AboutHero() {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth().shadow(4.dp, RoundedCornerShape(28.dp)),
    ) {
        Box(
            Modifier.background(bannerBrush()),
        ) {
            CatLogo(Modifier.size(220.dp).align(Alignment.BottomEnd).offset(x = 70.dp, y = 60.dp), alpha = 0.10f)
            Column(
                Modifier.fillMaxWidth().padding(vertical = 20.dp, horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Живий котик: кліпає, ворушить вухами; дотик — "мяу" і сердечка
                AnimatedCatBadge(104.dp)
                Text(
                    "Simba", color = Color.White, fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Black, fontSize = 40.sp, letterSpacing = 1.sp,
                )
                Text(
                    stringResource(R.string.about_subtitle, BuildConfig.VERSION_NAME),
                    color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    stringResource(R.string.developers),
                    color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.titleSmall,
                    letterSpacing = 0.6.sp, fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(4.dp))
                // Колонки однакової ширини: котики й підписи симетричні відносно центру картки
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    DeveloperCat(
                        look = CatLooks.Ragdoll, name = "Y. Pylypchuk",
                        description = stringResource(R.string.cat_ragdoll_description),
                        say = stringResource(R.string.cat_meow), seed = 1,
                    )
                    DeveloperCat(
                        look = CatLooks.Black, name = "Derves",
                        description = stringResource(R.string.cat_black_description),
                        say = stringResource(R.string.cat_purr), seed = 2,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.cat_tap_hint),
                    color = Color.White.copy(alpha = 0.55f), style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

/** Розробник — живий котик і ім'я під ним. */
@Composable
private fun DeveloperCat(look: CatLook, name: String, description: String, say: String, seed: Int) {
    Column(Modifier.width(136.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        AnimatedCatBadge(74.dp, look = look, description = description, say = say, seed = seed)
        Spacer(Modifier.height(6.dp))
        Surface(shape = RoundedCornerShape(50), color = Color.White.copy(alpha = 0.16f)) {
            Text(
                name,
                color = Color.White, fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Center, maxLines = 1,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun LinkRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(4.dp))
            content()
        }
    }
}
