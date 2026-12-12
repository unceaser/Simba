@file:OptIn(ExperimentalMaterial3Api::class)

package com.pylypchuk.simba.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pylypchuk.simba.Graph
import com.pylypchuk.simba.R
import com.pylypchuk.simba.data.BookEntry
import com.pylypchuk.simba.data.ListSort
import com.pylypchuk.simba.data.ReadList
import com.pylypchuk.simba.ui.components.BookCover
import com.pylypchuk.simba.ui.components.twoLineBarHeight
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

// ---------------------------------------------------------------------------------------------
// Усі збірки
// ---------------------------------------------------------------------------------------------

/** Усі збірки: порядок змінюється перетягуванням за ручку ≡ або швидким сортуванням. */
@Composable
fun ReadListsScreen(onBack: () -> Unit, onOpenList: (String) -> Unit) {
    val lists by Graph.readlists.lists.collectAsState()
    val books by Graph.library.books.collectAsState()
    val byId = remember(books) { books.associateBy { it.id } }
    var creating by remember { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val reorder = rememberReorderState(
        listState,
        canMove = { key -> key is String && lists.any { it.id == key } },
        onMove = { from, to ->
            val ids = lists.map { it.id }.toMutableList()
            val a = ids.indexOf(from)
            val b = ids.indexOf(to)
            if (a >= 0 && b >= 0) {
                ids.add(b, ids.removeAt(a))
                Graph.readlists.setListOrder(ids)
            }
        },
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.readlists_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                actions = {
                    if (lists.size > 1) {
                        Box {
                            IconButton(onClick = { sortMenu = true }) { Icon(Icons.AutoMirrored.Filled.Sort, stringResource(R.string.sorting)) }
                            DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.lists_sort_name)) }, onClick = {
                                    sortMenu = false
                                    Graph.readlists.setListOrder(lists.sortedBy { it.name.lowercase() }.map { it.id })
                                })
                                DropdownMenuItem(text = { Text(stringResource(R.string.lists_sort_size)) }, onClick = {
                                    sortMenu = false
                                    Graph.readlists.setListOrder(lists.sortedByDescending { it.bookIds.size }.map { it.id })
                                })
                                DropdownMenuItem(text = { Text(stringResource(R.string.lists_sort_newest)) }, onClick = {
                                    sortMenu = false
                                    Graph.readlists.setListOrder(lists.sortedByDescending { it.created }.map { it.id })
                                })
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { creating = true },
                icon = { Icon(Icons.Filled.Add, null) },
                text = { Text(stringResource(R.string.readlist_new)) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
    ) { padding ->
        if (lists.isEmpty()) {
            EmptyHint(
                Modifier.padding(padding),
                stringResource(R.string.readlists_empty_title),
                stringResource(R.string.readlists_empty_text),
            )
        } else {
            val canReorder = lists.size > 1
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 4.dp,
                    bottom = padding.calculateBottomPadding() + 96.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (canReorder) {
                    item(key = "hint") {
                        Text(
                            stringResource(R.string.reorder_hint),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(lists, key = { it.id }) { l ->
                    val listBooks = l.bookIds.mapNotNull { byId[it] }
                    Surface(
                        onClick = { onOpenList(l.id) },
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        // Сусіди плавно роз'їжджаються; сам перетягуваний елемент веде палець
                        modifier = Modifier.fillMaxWidth()
                            .then(if (reorder.dragging == l.id) Modifier else Modifier.animateItem())
                            .reorderItem(reorder, l.id),
                    ) {
                        Row(
                            Modifier.padding(start = if (canReorder) 4.dp else 14.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (canReorder) {
                                Box(Modifier.size(44.dp).dragHandle(reorder, l.id), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Filled.DragHandle, stringResource(R.string.drag_to_reorder), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Box {
                                CoverStack(listBooks, Modifier.width(96.dp).height(84.dp), coverWidth = 48.dp)
                                if (l.auto) AutoBadge(Modifier.align(Alignment.TopEnd))
                            }
                            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                Text(l.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    pluralStringResource(R.plurals.books, listBooks.size, listBooks.size),
                                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (listBooks.isNotEmpty()) {
                                    val done = listBooks.count { it.isFinished }
                                    LinearProgressIndicator(
                                        progress = { done.toFloat() / listBooks.size },
                                        modifier = Modifier.padding(top = 6.dp).fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                                    )
                                    Text(
                                        stringResource(R.string.readlist_finished, done, listBooks.size),
                                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (creating) {
        ReadListNameDialog(stringResource(R.string.readlist_new), "", onDismiss = { creating = false }) { name ->
            creating = false
            onOpenList(Graph.readlists.create(name).id)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Одна збірка
// ---------------------------------------------------------------------------------------------

@Composable
fun ReadListScreen(listId: String, onBack: () -> Unit, onOpenBook: (BookEntry) -> Unit) {
    val lists by Graph.readlists.lists.collectAsState()
    val books by Graph.library.books.collectAsState()
    val list = lists.firstOrNull { it.id == listId }
    LaunchedEffect(list == null) { if (list == null) onBack() }
    if (list == null) return

    val byId = remember(books) { books.associateBy { it.id } }
    val listBooks = list.bookIds.mapNotNull { byId[it] }
    var menu by remember { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val reorder = rememberReorderState(
        listState,
        canMove = { key -> key is String && key in list.bookIds },
        onMove = { from, to ->
            val ids = list.bookIds.toMutableList()
            val a = ids.indexOf(from)
            val b = ids.indexOf(to)
            if (a >= 0 && b >= 0) {
                ids.add(b, ids.removeAt(a))
                Graph.readlists.setBookOrder(list.id, ids)
            }
        },
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(list.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            pluralStringResource(R.plurals.books, listBooks.size, listBooks.size),
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                expandedHeight = twoLineBarHeight(),
                actions = {
                    if (listBooks.size > 1) {
                        Box {
                            IconButton(onClick = { sortMenu = true }) { Icon(Icons.AutoMirrored.Filled.Sort, stringResource(R.string.sorting)) }
                            DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                                ListSort.entries.forEach { s ->
                                    DropdownMenuItem(text = { Text(stringResource(s.label)) }, onClick = {
                                        sortMenu = false
                                        Graph.readlists.sortBooks(list.id, s, books)
                                    })
                                }
                            }
                        }
                    }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.actions)) }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.rename)) },
                                leadingIcon = { Icon(Icons.Filled.Edit, null) },
                                onClick = { menu = false; renaming = true },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.readlist_delete), color = MaterialTheme.colorScheme.error) },
                                leadingIcon = { Icon(Icons.Filled.DeleteOutline, null, tint = MaterialTheme.colorScheme.error) },
                                onClick = { menu = false; confirmDelete = true },
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { adding = true },
                icon = { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, null) },
                text = { Text(stringResource(R.string.readlist_add_books)) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
    ) { padding ->
        if (listBooks.isEmpty()) {
            EmptyHint(
                Modifier.padding(padding),
                stringResource(R.string.readlist_empty_title),
                stringResource(R.string.readlist_empty_text),
            )
        } else {
            val canReorder = listBooks.size > 1
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 4.dp,
                    bottom = padding.calculateBottomPadding() + 96.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (list.auto && list.note.isNotBlank()) {
                    item(key = "reason") {
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        ) {
                            AutoBadge(Modifier)
                            Text(list.note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                item(key = "header") {
                    Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            CoverStack(listBooks, Modifier.width(110.dp).height(90.dp), coverWidth = 52.dp)
                            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                                val done = listBooks.count { it.isFinished }
                                val avg = listBooks.map { it.progress }.average().toFloat()
                                Text(stringResource(R.string.readlist_finished, done, listBooks.size), style = MaterialTheme.typography.titleSmall)
                                LinearProgressIndicator(
                                    progress = { avg },
                                    modifier = Modifier.padding(vertical = 6.dp).fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                                )
                                Text(
                                    stringResource(R.string.readlist_progress, (avg * 100).roundToInt()),
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                if (canReorder) {
                    item(key = "hint") {
                        Text(
                            stringResource(R.string.reorder_hint),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
                items(listBooks, key = { it.id }) { b ->
                    BookListItem(
                        b,
                        Modifier.then(if (reorder.dragging == b.id) Modifier else Modifier.animateItem())
                            .reorderItem(reorder, b.id),
                        onClick = { onOpenBook(b) },
                        onMore = {},
                        leading = if (canReorder) {
                            {
                                Box(Modifier.size(40.dp).dragHandle(reorder, b.id), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Filled.DragHandle, stringResource(R.string.drag_to_reorder), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        } else null,
                        trailing = {
                            IconButton(onClick = { Graph.readlists.removeBook(list.id, b.id) }) {
                                Icon(Icons.Filled.Close, stringResource(R.string.readlist_remove_book))
                            }
                        },
                    )
                }
            }
        }
    }

    if (adding) {
        PickBooksSheet(
            books = books,
            selected = list.bookIds.toSet(),
            onDismiss = { adding = false },
            onToggle = { Graph.readlists.toggleBook(list.id, it) },
        )
    }
    if (renaming) {
        ReadListNameDialog(stringResource(R.string.rename), list.name, onDismiss = { renaming = false }) { name ->
            renaming = false
            Graph.readlists.rename(list.id, name)
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.readlist_delete_title)) },
            text = { Text(stringResource(R.string.readlist_delete_text, list.name)) },
            confirmButton = {
                Button(
                    onClick = { confirmDelete = false; Graph.readlists.delete(list.id) },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Спільні діалоги
// ---------------------------------------------------------------------------------------------

@Composable
private fun EmptyHint(modifier: Modifier, title: String, text: String) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Filled.CollectionsBookmark, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(64.dp))
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun ReadListNameDialog(title: String, initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var field by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(100)
        runCatching { focus.requestFocus() }
    }
    val valid = field.text.isNotBlank()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = field,
                onValueChange = { field = it },
                label = { Text(stringResource(R.string.readlist_name)) },
                placeholder = { Text(stringResource(R.string.readlist_name_hint)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (valid) onConfirm(field.text.trim()) }),
                modifier = Modifier.focusRequester(focus),
            )
        },
        confirmButton = { Button(onClick = { onConfirm(field.text.trim()) }, enabled = valid) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** "Додати до збірки" з меню книги: галочки біля збірок + створення нової. */
@Composable
fun AddToReadListSheet(book: BookEntry, lists: List<ReadList>, onDismiss: () -> Unit) {
    var creating by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
            Text(
                stringResource(R.string.action_add_to_list),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            Text(
                book.title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 24.dp),
            )
            Spacer(Modifier.height(8.dp))
            LazyColumn(Modifier.weight(1f, fill = false)) {
                items(lists, key = { it.id }) { l ->
                    val checked = book.id in l.bookIds
                    Row(
                        Modifier.fillMaxWidth().clickable { Graph.readlists.toggleBook(l.id, book.id) }.padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = checked, onCheckedChange = { Graph.readlists.toggleBook(l.id, book.id) })
                        Text(l.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(start = 8.dp))
                        if (l.auto) AutoBadge(Modifier.padding(horizontal = 6.dp))
                        Text(
                            pluralStringResource(R.plurals.books, l.bookIds.size, l.bookIds.size),
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (lists.isNotEmpty()) HorizontalDivider(Modifier.padding(vertical = 6.dp))
            Row(
                Modifier.fillMaxWidth().clickable { creating = true }.padding(horizontal = 28.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Add, null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    stringResource(R.string.readlist_new), style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 16.dp),
                )
            }
        }
    }
    if (creating) {
        ReadListNameDialog(stringResource(R.string.readlist_new), "", onDismiss = { creating = false }) { name ->
            creating = false
            Graph.readlists.create(name, listOf(book.id))
        }
    }
}

/** Вибір книг для збірки: уся бібліотека з галочками. */
@Composable
private fun PickBooksSheet(books: List<BookEntry>, selected: Set<String>, onDismiss: () -> Unit, onToggle: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.navigationBarsPadding()) {
            Text(
                stringResource(R.string.readlist_add_books),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.search_title_author)) },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            )
            val q = query.trim()
            val shown = books.filter { q.isEmpty() || it.title.contains(q, true) || it.author.contains(q, true) }
                .sortedBy { it.title.lowercase() }
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 520.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
                items(shown, key = { it.id }) { b ->
                    val checked = b.id in selected
                    Row(
                        Modifier.fillMaxWidth().clickable { onToggle(b.id) }.padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = checked, onCheckedChange = { onToggle(b.id) })
                        BookCover(b, Modifier.width(34.dp).aspectRatio(0.66f).clip(RoundedCornerShape(4.dp)), compact = true)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(b.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (b.author.isNotBlank()) {
                                Text(
                                    b.author, style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
