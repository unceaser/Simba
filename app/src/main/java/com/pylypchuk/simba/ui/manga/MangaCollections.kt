@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.pylypchuk.simba.ui.manga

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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pylypchuk.simba.Graph
import com.pylypchuk.simba.R
import com.pylypchuk.simba.data.ReadList
import com.pylypchuk.simba.manga.MangaEntry
import com.pylypchuk.simba.manga.MangaGraph
import com.pylypchuk.simba.ui.GroupCovers
import com.pylypchuk.simba.ui.LibGroup
import com.pylypchuk.simba.ui.ReadListNameDialog

/**
 * Ряд збірок манги на полиці: кнопка "Розумний каталог", "Нова збірка" і самі збірки.
 * Кнопка в заголовку й довге натискання на збірку відкривають вибір збірок для видалення ([onManage]).
 */
@Composable
fun MangaListsRow(
    lists: List<ReadList>,
    mangas: Map<String, MangaEntry>,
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
                IconButton(onClick = { onManage(null) }, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Outlined.DeleteSweep, stringResource(R.string.m_lists_delete_title), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
            item(key = "smart") {
                Surface(onClick = { if (!smartBusy) onSmart() }, shape = RoundedCornerShape(20.dp), color = Color.Transparent, modifier = Modifier.width(132.dp).height(178.dp)) {
                    Box(
                        Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFFD7343F), Color(0xFF8B1520), Color(0xFF4A0A10)))),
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
                                stringResource(R.string.sc_button_sub), color = Color.White.copy(alpha = 0.8f),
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
                MangaListCard(l, l.bookIds.mapNotNull { mangas[it] }, Modifier.width(132.dp), onLongClick = { onManage(l) }) { onOpen(l) }
            }
        }
    }
}

@Composable
private fun MangaListCard(list: ReadList, items: List<MangaEntry>, modifier: Modifier, onLongClick: () -> Unit, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.height(178.dp).clip(shape).combinedClickable(onLongClick = onLongClick, onClick = onClick),
    ) {
        Column(Modifier.padding(12.dp)) {
            Box {
                GroupCovers(LibGroup(list.id, list.name, mangas = items), Modifier.fillMaxWidth().height(96.dp), 54.dp)
                if (list.auto) AutoBadge(Modifier.align(Alignment.TopEnd))
            }
            Spacer(Modifier.height(8.dp))
            Text(list.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                pluralStringResource(R.plurals.m_titles, items.size, items.size),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AutoBadge(modifier: Modifier) {
    Box(
        modifier.clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.primary).padding(horizontal = 5.dp, vertical = 2.dp),
    ) {
        Icon(Icons.Filled.AutoAwesome, stringResource(R.string.sc_auto), tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(12.dp))
    }
}

/** Сторінка збірки манги. */
@Composable
fun MangaCollectionScreen(listId: String, onBack: () -> Unit, onOpenManga: (String) -> Unit) {
    val lists by Graph.mangaLists.lists.collectAsState()
    val entries by MangaGraph.library.entries.collectAsState()
    val list = lists.firstOrNull { it.id == listId }
    if (list == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val items = list.bookIds.mapNotNull { entries[it] }
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var removeItem by remember { mutableStateOf<MangaEntry?>(null) }

    Scaffold(
        topBar = {
            MangaTopBar(list.name, onBack) {
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, null) }
                    DropdownMenu(menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.rename)) }, leadingIcon = { Icon(Icons.Filled.Edit, null) },
                            onClick = { menu = false; renaming = true })
                        DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, leadingIcon = { Icon(Icons.Filled.Delete, null) },
                            onClick = { menu = false; deleting = true })
                    }
                }
            }
        },
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(108.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "head") {
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(
                        Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary.copy(alpha = 0.30f), MaterialTheme.colorScheme.primary.copy(alpha = 0.06f))),
                    ).padding(vertical = 20.dp, horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        GroupCovers(LibGroup(list.id, list.name, mangas = items), Modifier.fillMaxWidth().height(150.dp), 86.dp)
                        Spacer(Modifier.height(14.dp))
                        Text(list.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(pluralStringResource(R.plurals.m_titles, items.size, items.size), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (list.note.isNotBlank()) {
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (list.auto) {
                                    Icon(Icons.Filled.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                }
                                Text(list.note, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            if (items.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "empty") {
                    Text(
                        stringResource(R.string.m_list_empty), textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth().padding(24.dp),
                    )
                }
            }
            items(items, key = { it.id }) { m ->
                MangaCard(
                    m.title, m.thumbnail, m.sourceId,
                    badge = m.unread.takeIf { it > 0 }?.toString(), progress = m.progress,
                    onLongClick = { removeItem = m },
                ) { onOpenManga(m.id) }
            }
        }
    }

    if (renaming) {
        ReadListNameDialog(stringResource(R.string.rename), list.name, onDismiss = { renaming = false }) {
            Graph.mangaLists.rename(list.id, it)
            renaming = false
        }
    }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text(list.name) },
            text = { Text(stringResource(R.string.m_list_delete_q)) },
            confirmButton = {
                Button(
                    onClick = { deleting = false; Graph.mangaLists.delete(list.id) },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    removeItem?.let { m ->
        AlertDialog(
            onDismissRequest = { removeItem = null },
            title = { Text(m.title) },
            text = { Text(stringResource(R.string.m_list_remove_q)) },
            confirmButton = {
                Button(onClick = { Graph.mangaLists.removeBook(list.id, m.id); removeItem = null }) { Text(stringResource(R.string.m_list_remove)) }
            },
            dismissButton = { TextButton(onClick = { removeItem = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/**
 * Видалити кілька збірок одразу — наприклад, усе, що склав розумний каталог, якщо розкладка не сподобалася.
 * [initial] — що позначено від початку (довге натискання на збірку позначає її).
 */
@Composable
fun DeleteMangaListsSheet(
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
                stringResource(R.string.m_lists_delete_hint), style = MaterialTheme.typography.bodyMedium,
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
                                pluralStringResource(R.plurals.m_titles, l.bookIds.size, l.bookIds.size),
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

/** Додати тайтл до збірки (або створити нову з ним). */
@Composable
fun AddToMangaListSheet(mangaId: String, onDismiss: () -> Unit) {
    val lists by Graph.mangaLists.lists.collectAsState()
    var creating by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(stringResource(R.string.m_add_to_list), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            Column(Modifier.verticalScroll(rememberScrollState())) {
                lists.forEach { l ->
                    val checked = mangaId in l.bookIds
                    Row(
                        Modifier.fillMaxWidth().clickable { Graph.mangaLists.toggleBook(l.id, mangaId) }.padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = checked, onCheckedChange = { Graph.mangaLists.toggleBook(l.id, mangaId) })
                        Column(Modifier.weight(1f).padding(start = 8.dp)) {
                            Text(l.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                pluralStringResource(R.plurals.m_titles, l.bookIds.size, l.bookIds.size),
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (l.auto) Icon(Icons.Filled.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    }
                }
            }
            TextButton(onClick = { creating = true }, modifier = Modifier.padding(horizontal = 12.dp)) {
                Icon(Icons.AutoMirrored.Filled.PlaylistAdd, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.readlist_new), fontSize = 15.sp)
            }
        }
    }
    if (creating) {
        ReadListNameDialog(stringResource(R.string.readlist_new), "", onDismiss = { creating = false }) { name ->
            Graph.mangaLists.create(name, listOf(mangaId))
            creating = false
        }
    }
}
