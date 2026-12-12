@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.pylypchuk.simba.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.pylypchuk.simba.ui.theme.bannerBrush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pylypchuk.simba.R
import com.pylypchuk.simba.data.ReadList

/** Спільний ряд збірок на полицях книг і манги. */
@Composable
internal fun CollectionShelf(
    lists: List<ReadList>,
    manga: Boolean,
    groupFor: (ReadList) -> LibGroup,
    onAll: (() -> Unit)?,
    smartBusy: Boolean,
    onSmart: () -> Unit,
    onCreate: () -> Unit,
    onOpen: (ReadList) -> Unit,
    onManage: (preselected: ReadList?) -> Unit,
) {
    Column {
        Row(Modifier.height(40.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.readlists_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (lists.isNotEmpty()) {
                if (onAll != null) TextButton(onClick = onAll) { Text(stringResource(R.string.see_all)) }
                IconButton(onClick = { onManage(null) }, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Outlined.DeleteSweep, stringResource(R.string.m_lists_delete_title), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
            item(key = "smart") {
                Surface(onClick = onSmart, enabled = !smartBusy, shape = RoundedCornerShape(20.dp), color = Color.Transparent, modifier = Modifier.width(132.dp).height(178.dp)) {
                    Box(
                        Modifier.fillMaxSize().background(bannerBrush()),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            if (smartBusy) {
                                CircularProgressIndicator(Modifier.size(34.dp), color = Color.White, strokeWidth = 3.dp)
                            } else {
                                Icon(Icons.Filled.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(34.dp))
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                stringResource(R.string.sc_button), color = Color.White, fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                stringResource(if (manga) R.string.sc_button_sub else R.string.sc_books_sub), color = Color.White.copy(alpha = 0.8f),
                                style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
            item(key = "new") {
                Surface(
                    onClick = onCreate,
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.width(132.dp).height(178.dp)
                        .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(20.dp)),
                ) {
                    Column(Modifier.fillMaxSize().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Icon(Icons.AutoMirrored.Filled.PlaylistAdd, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.readlist_new), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            items(lists, key = { it.id }) { l ->
                CollectionCard(l, groupFor(l), manga, onLongClick = { onManage(l) }) { onOpen(l) }
            }
        }
    }
}

@Composable
private fun CollectionCard(list: ReadList, group: LibGroup, manga: Boolean, onLongClick: () -> Unit, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.width(132.dp).height(178.dp).clip(shape).combinedClickable(onLongClick = onLongClick, onClick = onClick),
    ) {
        Column(Modifier.padding(12.dp)) {
            Box {
                GroupCovers(group, Modifier.fillMaxWidth().height(94.dp), 54.dp)
                if (list.auto) AutoBadge(Modifier.align(Alignment.TopEnd))
            }
            Spacer(Modifier.height(8.dp))
            Text(list.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                pluralStringResource(if (manga) R.plurals.m_titles else R.plurals.books, group.size, group.size),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun AutoBadge(modifier: Modifier) {
    Box(
        modifier.clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.primary).padding(horizontal = 5.dp, vertical = 2.dp),
    ) {
        Icon(Icons.Filled.AutoAwesome, stringResource(R.string.sc_auto), tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(12.dp))
    }
}

/**
 * Видалити кілька збірок одразу — наприклад, усе, що склав розумний каталог, якщо розкладка не сподобалася.
 * [initial] — що позначено від початку (довге натискання на збірку позначає її).
 */
@Composable
internal fun DeleteListsSheet(
    manga: Boolean,
    lists: List<ReadList>,
    initial: Set<String>,
    onDismiss: () -> Unit,
    onDelete: (Set<String>) -> Unit,
) {
    var selected by remember { mutableStateOf(initial) }
    val allIds = remember(lists) { lists.map { it.id }.toSet() }
    val autoIds = remember(lists) { lists.filter { it.auto }.map { it.id }.toSet() }
    // Збірку могли видалити деінде, поки вікно відкрите
    val chosen = selected intersect allIds
    fun toggle(id: String) {
        selected = if (id in chosen) chosen - id else chosen + id
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp)) {
            Text(
                stringResource(R.string.m_lists_delete_title), style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
            Text(
                stringResource(if (manga) R.string.m_lists_delete_hint else R.string.sc_books_delete_hint), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp),
            )
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (autoIds.isNotEmpty()) {
                    FilterChip(
                        selected = chosen == autoIds,
                        onClick = { selected = if (chosen == autoIds) emptySet() else autoIds },
                        label = { Text(stringResource(R.string.m_lists_sel_auto)) },
                        leadingIcon = { Icon(Icons.Filled.AutoAwesome, null, Modifier.size(16.dp)) },
                    )
                }
                FilterChip(
                    selected = chosen == allIds,
                    onClick = { selected = if (chosen == allIds) emptySet() else allIds },
                    label = { Text(stringResource(R.string.m_lists_sel_all)) },
                )
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                lists.forEach { l ->
                    Row(
                        Modifier.fillMaxWidth().clickable { toggle(l.id) }.padding(horizontal = 16.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = l.id in chosen, onCheckedChange = { toggle(l.id) })
                        Column(Modifier.weight(1f).padding(start = 8.dp)) {
                            Text(l.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                pluralStringResource(if (manga) R.plurals.m_titles else R.plurals.books, l.bookIds.size, l.bookIds.size),
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (l.auto) {
                            Icon(
                                Icons.Filled.AutoAwesome, stringResource(R.string.sc_auto),
                                tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 8.dp).size(16.dp),
                            )
                        }
                    }
                }
            }
            Button(
                onClick = { onDelete(chosen) },
                enabled = chosen.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp).height(52.dp),
            ) {
                Icon(Icons.Filled.Delete, null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    if (chosen.isEmpty()) stringResource(R.string.delete)
                    else pluralStringResource(R.plurals.m_lists_delete_n, chosen.size, chosen.size),
                )
            }
        }
    }
}
