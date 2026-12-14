package com.pylypchuk.simba.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pylypchuk.simba.R
import kotlinx.coroutines.launch

@Composable
internal fun ShelfControls(
    manga: Boolean,
    group: GroupBy,
    filter: LibFilter,
    counts: Map<LibFilter, Int>,
    onGroup: (GroupBy) -> Unit,
    onFilter: (LibFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    var choosingGroup by rememberSaveable(manga) { mutableStateOf(false) }
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = colors.surfaceContainerLow) {
        Column {
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button) { choosingGroup = true }
                    .heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(group.icon(), null, Modifier.size(20.dp), tint = colors.primary)
                Spacer(Modifier.width(10.dp))
                Text(
                    stringResource(R.string.lib_group_by), Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall, color = colors.onSurface,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(group.label), Modifier.weight(1f),
                    style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
                    color = colors.primary, textAlign = TextAlign.End,
                )
                Icon(Icons.Filled.ExpandMore, null, Modifier.padding(start = 4.dp).size(20.dp), tint = colors.primary)
            }
            ReadingFilters(filter, counts, onFilter)
        }
    }
    if (choosingGroup) {
        GroupPicker(manga, group, onDismiss = { choosingGroup = false }) {
            choosingGroup = false
            onGroup(it)
        }
    }
}

@Composable
private fun ReadingFilters(selected: LibFilter, counts: Map<LibFilter, Int>, onSelect: (LibFilter) -> Unit) {
    val labels = LibFilter.entries.associateWith { stringResource(it.label) }
    val labelStyle = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
    val numberStyle = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
    val measurer = rememberTextMeasurer()
    val gap = 4.dp
    // Враховуємо довжину перекладу, масштаб шрифту і кількість цифр у лічильнику.
    BoxWithConstraints(Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, bottom = 6.dp)) {
        val widest = LibFilter.entries.maxOf { f ->
            maxOf(
                measurer.measure(labels.getValue(f), labelStyle).size.width,
                measurer.measure(counts.getValue(f).toString(), numberStyle).size.width,
            )
        }
        val columns = with(LocalDensity.current) {
            val cell = widest + 8.dp.roundToPx()
            val spacing = gap.roundToPx()
            when {
                4 * cell + 3 * spacing <= constraints.maxWidth -> 4
                2 * cell + spacing <= constraints.maxWidth -> 2
                else -> 1
            }
        }
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(gap)) {
            LibFilter.entries.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEach { f ->
                        val active = f == selected
                        val colors = MaterialTheme.colorScheme
                        val background by animateColorAsState(
                            if (active) colors.primary else colors.surfaceContainerLow, tween(160), label = "filterBg",
                        )
                        val foreground by animateColorAsState(
                            if (active) colors.onPrimary else colors.onSurface, tween(160), label = "filterText",
                        )
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(background)
                                .selectable(active, role = Role.RadioButton) { onSelect(f) }
                                .heightIn(min = 56.dp).padding(horizontal = 3.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(counts.getValue(f).toString(), style = numberStyle, color = foreground)
                            Text(
                                labels.getValue(f), style = labelStyle, textAlign = TextAlign.Center,
                                color = if (active) foreground else colors.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GroupPicker(manga: Boolean, group: GroupBy, onDismiss: () -> Unit, onSelect: (GroupBy) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Text(
                stringResource(R.string.lib_group_by),
                Modifier.padding(start = 12.dp, bottom = 16.dp).semantics { heading() },
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
            )
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                GroupBy.entries.filter { if (manga) it.manga else it.books }.forEach { option ->
                    val active = option == group
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                            .background(if (active) colors.primaryContainer else colors.surfaceContainerLow)
                            .selectable(active, role = Role.RadioButton) {
                                scope.launch {
                                    state.hide()
                                    onSelect(option)
                                }
                            }
                            .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        val ink = if (active) colors.onPrimaryContainer else colors.onSurface
                        Icon(option.icon(), null, Modifier.size(22.dp), tint = if (active) ink else colors.primary)
                        Text(
                            stringResource(if (option == GroupBy.ALL) R.string.lib_no_group else option.label),
                            Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = ink,
                        )
                        if (active) Icon(Icons.Filled.CheckCircle, null, tint = ink)
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
