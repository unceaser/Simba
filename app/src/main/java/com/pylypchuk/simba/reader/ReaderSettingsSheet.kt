@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)

package com.pylypchuk.simba.reader

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FormatAlignJustify
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import com.pylypchuk.simba.Graph
import com.pylypchuk.simba.L
import com.pylypchuk.simba.R
import com.pylypchuk.simba.data.PageMode
import com.pylypchuk.simba.data.READING_THEMES
import com.pylypchuk.simba.data.ReaderSettings
import com.pylypchuk.simba.data.ReadingTheme
import com.pylypchuk.simba.data.TurnSpeed
import com.pylypchuk.simba.data.TurnStyle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Gradient
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.ViewCarousel
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

private fun update(t: (ReaderSettings) -> ReaderSettings) = Graph.settings.updateReader(t)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderSettingsSheet(onDismiss: () -> Unit) {
    val s by Graph.settings.reader.collectAsState()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var tab by rememberSaveable { mutableIntStateOf(0) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        TabRow(selectedTabIndex = tab, containerColor = Color.Transparent) {
            listOf(R.string.tab_font, R.string.tab_page, R.string.tab_theme, R.string.tab_other).map { stringResource(it) }.forEachIndexed { i, t ->
                Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) })
            }
        }
        Column(
            Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when (tab) {
                0 -> FontTab(s)
                1 -> LayoutTab(s)
                2 -> ThemeTab(s)
                else -> OtherTab(s)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

// ---------------- Шрифт ----------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FontTab(s: ReaderSettings) {
    val fonts by Graph.fonts.fonts.collectAsState()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    // Можна обрати кілька файлів одразу — усі накреслення родини (звичайний, жирний, курсив…)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            try {
                val f = Graph.fonts.import(uris)
                update { it.copy(fontId = f.id) }
            } catch (t: Throwable) {
                Toast.makeText(ctx, t.message ?: L.s(R.string.error_unknown), Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Збережений шрифт міг зникнути (його видалили або він був вбудованим раніше) — підсвічуємо той, яким читаємо
    val current = remember(s.fontId, fonts) { Graph.fonts.resolve(s.fontId) }
    SectionTitle(stringResource(R.string.typeface))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 2.dp)) {
        items(fonts, key = { it.id }) { f ->
            val selected = f.id == current
            val family = remember(f) { FontFamily(f.typeface) }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .width(96.dp).height(84.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .combinedClickable(
                        onClick = { update { it.copy(fontId = f.id) } },
                        onLongClick = {
                            if (f.custom) {
                                Graph.fonts.delete(f)
                                if (selected) update { it.copy(fontId = "serif") }
                                Toast.makeText(ctx, L.s(R.string.font_deleted, f.name), Toast.LENGTH_SHORT).show()
                            }
                        },
                    )
                    .then(if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp)) else Modifier),
            ) {
                Column(
                    Modifier.padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(stringResource(R.string.font_sample), fontFamily = family, fontSize = 26.sp)
                    Text(f.name, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                onClick = { picker.launch(arrayOf("font/*", "application/x-font-ttf", "application/x-font-otf", "application/octet-stream", "*/*")) },
                modifier = Modifier.width(96.dp).height(84.dp),
            ) {
                Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Icon(Icons.Filled.Add, null, tint = MaterialTheme.colorScheme.primary)
                    Text(stringResource(R.string.font_own), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
    Text(
        stringResource(R.string.font_delete_hint),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    SectionTitle(stringResource(R.string.text_size))
    Row(verticalAlignment = Alignment.CenterVertically) {
        FilledTonalIconButton(onClick = { update { it.copy(fontSize = (it.fontSize - 1).coerceAtLeast(10f)) } }) {
            Icon(Icons.Filled.Remove, stringResource(R.string.smaller))
        }
        Slider(
            value = s.fontSize, onValueChange = { v -> update { it.copy(fontSize = v.roundToInt().toFloat()) } },
            valueRange = 10f..44f, modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
        )
        FilledTonalIconButton(onClick = { update { it.copy(fontSize = (it.fontSize + 1).coerceAtMost(44f)) } }) {
            Icon(Icons.Filled.Add, stringResource(R.string.bigger))
        }
        Text("${s.fontSize.roundToInt()}", modifier = Modifier.width(36.dp).padding(start = 8.dp), fontWeight = FontWeight.Bold)
    }

    LabeledSlider(stringResource(R.string.letter_spacing), s.letterSpacing, -0.05f..0.2f, String.format(Locale.US, "%.2f", s.letterSpacing)) { v ->
        update { it.copy(letterSpacing = (v * 100).roundToInt() / 100f) }
    }
    SwitchRow(stringResource(R.string.bold_text), stringResource(R.string.bold_text_sub), s.boldText) { v -> update { it.copy(boldText = v) } }
}

// ---------------- Сторінка ----------------

@Composable
private fun LayoutTab(s: ReaderSettings) {
    SectionTitle(stringResource(R.string.alignment))
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        SegmentedButton(
            selected = s.justify, onClick = { update { it.copy(justify = true) } },
            shape = SegmentedButtonDefaults.itemShape(0, 2),
            icon = { Icon(Icons.Filled.FormatAlignJustify, null, Modifier.size(18.dp)) },
        ) { Text(stringResource(R.string.align_justify)) }
        SegmentedButton(
            selected = !s.justify, onClick = { update { it.copy(justify = false) } },
            shape = SegmentedButtonDefaults.itemShape(1, 2),
            icon = { Icon(Icons.AutoMirrored.Filled.FormatAlignLeft, null, Modifier.size(18.dp)) },
        ) { Text(stringResource(R.string.align_left)) }
    }
    LabeledSlider(stringResource(R.string.line_spacing), s.lineSpacing, 1.0f..2.2f, String.format(Locale.US, "%.2f", s.lineSpacing)) { v ->
        update { it.copy(lineSpacing = (v * 20).roundToInt() / 20f) }
    }
    LabeledSlider(stringResource(R.string.paragraph_spacing), s.paragraphSpacing, 0f..1.5f, String.format(Locale.US, "%.1f", s.paragraphSpacing)) { v ->
        update { it.copy(paragraphSpacing = (v * 10).roundToInt() / 10f) }
    }
    LabeledSlider(stringResource(R.string.first_line_indent), s.indent, 0f..4f, String.format(Locale.US, "%.1f", s.indent)) { v ->
        update { it.copy(indent = (v * 2).roundToInt() / 2f) }
    }
    LabeledSlider(stringResource(R.string.margins_h), s.marginH, 0f..60f, "${s.marginH.roundToInt()} dp") { v ->
        update { it.copy(marginH = v.roundToInt().toFloat()) }
    }
    LabeledSlider(stringResource(R.string.margins_v), s.marginV, 0f..60f, "${s.marginV.roundToInt()} dp") { v ->
        update { it.copy(marginV = v.roundToInt().toFloat()) }
    }
    SwitchRow(stringResource(R.string.hyphenation), stringResource(R.string.hyphenation_sub), s.hyphenation) { v -> update { it.copy(hyphenation = v) } }
    SwitchRow(stringResource(R.string.status_line), stringResource(R.string.status_line_sub), s.showStatus) { v -> update { it.copy(showStatus = v) } }
}

// ---------------- Тема ----------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemeTab(s: ReaderSettings) {
    SectionTitle(stringResource(R.string.color_theme))
    for (dark in listOf(false, true)) {
        Text(stringResource(if (dark) R.string.theme_mode_dark else R.string.theme_mode_light),
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            READING_THEMES.filter { it.dark == dark }.forEach { t ->
                ThemeSwatch(t, s.themeId == t.id) { update { it.copy(themeId = t.id) } }
            }
        }
    }
    ThemeSwatch(
        ReadingTheme("custom", R.string.theme_custom, s.customBg, s.customFg, s.customFg, false),
        s.themeId == "custom",
    ) { update { it.copy(themeId = "custom") } }

    if (s.themeId == "custom") {
        SectionTitle(stringResource(R.string.bg_color))
        ColorPicker(Color(s.customBg)) { c -> update { it.copy(customBg = c.toArgb()) } }
        SectionTitle(stringResource(R.string.text_color))
        ColorPicker(Color(s.customFg)) { c -> update { it.copy(customFg = c.toArgb()) } }
    }

    SectionTitle(stringResource(R.string.brightness))
    SwitchRow(stringResource(R.string.system_brightness), null, s.systemBrightness) { v -> update { it.copy(systemBrightness = v) } }
    if (!s.systemBrightness) {
        Slider(value = s.brightness, onValueChange = { v -> update { it.copy(brightness = v) } }, valueRange = 0.01f..1f)
    }
}

@Composable
private fun ThemeSwatch(t: ReadingTheme, selected: Boolean, onClick: () -> Unit) {
    Column(
        modifier = Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(56.dp).clip(CircleShape).background(Color(t.bg))
                .border(
                    if (selected) 3.dp else 1.dp,
                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Icon(Icons.Filled.Check, null, tint = Color(t.heading))
            else Text(stringResource(R.string.font_sample), color = Color(t.fg),
                fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Serif)
        }
        Text(stringResource(t.name), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
    }
}

private val PRESET_COLORS = listOf(
    0xFFFFFFFF, 0xFFFBF7F0, 0xFFF3E7D3, 0xFFFFF0EE, 0xFFFDE2E2, 0xFFE6F0E8, 0xFFE9F0F7, 0xFFEDE7F6,
    0xFF9E9E9E, 0xFF5B4636, 0xFF3D2325, 0xFF1F1B1B, 0xFF2B2D31, 0xFF161214, 0xFF230A0E, 0xFF000000,
    0xFFC62828, 0xFFE57373, 0xFFEAC8C8, 0xFFD5D2CC, 0xFFFFE082, 0xFF80CBC4, 0xFF90CAF9, 0xFFB39DDB,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorPicker(current: Color, onPick: (Color) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PRESET_COLORS.forEach { v ->
            val c = Color(v)
            val sel = c.toArgb() == current.toArgb()
            Surface(
                onClick = { onPick(c) }, shape = CircleShape, color = c,
                modifier = Modifier.size(34.dp).border(
                    if (sel) 3.dp else 1.dp,
                    if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape,
                ),
            ) {}
        }
    }
    // Тонке налаштування: відтінок / насиченість / яскравість
    val hsv = remember(current) {
        FloatArray(3).also { android.graphics.Color.colorToHSV(current.toArgb(), it) }
    }
    fun emit(h: Float = hsv[0], sat: Float = hsv[1], v: Float = hsv[2]) =
        onPick(Color(android.graphics.Color.HSVToColor(floatArrayOf(h, sat, v))))

    GradientSlider(hsv[0] / 360f, Brush.horizontalGradient((0..6).map { Color.hsv(it * 60f % 360f, 1f, 1f) })) { emit(h = it * 360f) }
    GradientSlider(hsv[1], Brush.horizontalGradient(listOf(Color.hsv(hsv[0], 0f, hsv[2]), Color.hsv(hsv[0], 1f, hsv[2])))) { emit(sat = it) }
    GradientSlider(hsv[2], Brush.horizontalGradient(listOf(Color.Black, Color.hsv(hsv[0], hsv[1], 1f)))) { emit(v = it) }
}

@Composable
private fun GradientSlider(value: Float, brush: Brush, onChange: (Float) -> Unit) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().height(36.dp)) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(12.dp).clip(RoundedCornerShape(6.dp)).background(brush))
        Slider(
            value = value.coerceIn(0f, 1f), onValueChange = onChange,
            colors = SliderDefaults.colors(
                activeTrackColor = Color.Transparent, inactiveTrackColor = Color.Transparent,
                thumbColor = Color.White,
            ),
        )
    }
}

// ---------------- Інше ----------------

@Composable
private fun OtherTab(s: ReaderSettings) {
    SectionTitle(stringResource(R.string.page_turning))
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        PageMode.entries.forEachIndexed { i, m ->
            SegmentedButton(
                selected = s.pageMode == m, onClick = { update { it.copy(pageMode = m) } },
                shape = SegmentedButtonDefaults.itemShape(i, PageMode.entries.size),
                icon = {},
            ) { Text(stringResource(m.label), maxLines = 1) }
        }
    }
    if (s.pageMode == PageMode.HORIZONTAL) {
        SectionTitle(stringResource(R.string.opt_animation))
        Row(Modifier.fillMaxWidth()) {
            TurnStyle.entries.forEach { st ->
                TurnStyleCard(st, selected = s.turnStyle == st, modifier = Modifier.weight(1f)) {
                    update { it.copy(turnStyle = st) }
                }
            }
        }
        Text(
            stringResource(s.turnStyle.description),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (s.turnStyle != TurnStyle.NONE) {
            Text(stringResource(R.string.turn_speed), style = MaterialTheme.typography.bodyLarge)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                TurnSpeed.entries.forEachIndexed { i, sp ->
                    SegmentedButton(
                        selected = s.turnSpeed == sp,
                        onClick = { update { it.copy(turnSpeed = sp) } },
                        shape = SegmentedButtonDefaults.itemShape(i, TurnSpeed.entries.size),
                        icon = {},
                    ) { Text(stringResource(sp.label), maxLines = 1) }
                }
            }
        }
    } else {
        SwitchRow(stringResource(R.string.opt_animation), null, s.animation) { v ->
            update { it.copy(turnStyle = if (v) TurnStyle.CURL else TurnStyle.NONE) }
        }
    }
    SwitchRow(stringResource(R.string.opt_tap_zones), stringResource(R.string.opt_tap_zones_sub), s.tapZones) { v -> update { it.copy(tapZones = v) } }
    SwitchRow(stringResource(R.string.opt_volume_keys), stringResource(R.string.opt_volume_keys_sub), s.volumeKeys) { v -> update { it.copy(volumeKeys = v) } }
    SwitchRow(stringResource(R.string.opt_fullscreen), stringResource(R.string.opt_fullscreen_sub), s.fullscreen) { v -> update { it.copy(fullscreen = v) } }
    SwitchRow(stringResource(R.string.opt_keep_screen), null, s.keepScreenOn) { v -> update { it.copy(keepScreenOn = v) } }
    SwitchRow(stringResource(R.string.opt_pdf_night), stringResource(R.string.opt_pdf_night_sub), s.pdfNight) { v -> update { it.copy(pdfNight = v) } }
    SwitchRow(stringResource(R.string.opt_pdf_vertical), stringResource(R.string.opt_pdf_vertical_sub), s.pdfVertical) { v -> update { it.copy(pdfVertical = v) } }
}

/** Картка стилю гортання: значок і коротка назва. */
@Composable
private fun TurnStyleCard(style: TurnStyle, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val icon = when (style) {
        TurnStyle.CURL -> Icons.Filled.AutoStories
        TurnStyle.SLIDE -> Icons.Filled.ViewCarousel
        TurnStyle.COVER -> Icons.Filled.Layers
        TurnStyle.FADE -> Icons.Filled.Gradient
        TurnStyle.NONE -> Icons.Filled.FlashOn
    }
    val container = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    val content = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier.padding(horizontal = 3.dp).clip(RoundedCornerShape(14.dp)).background(container)
            .then(if (selected) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(14.dp)) else Modifier)
            .clickable(onClick = onClick).padding(vertical = 10.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = content, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(style.label), color = content, fontSize = 11.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

// ---------------- Допоміжні ----------------

@Composable
fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
}

@Composable
fun LabeledSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, display: String, onChange: (Float) -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(display, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(value = value.coerceIn(range.start, range.endInclusive), onValueChange = onChange, valueRange = range)
    }
}

@Composable
fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 48.dp).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}
