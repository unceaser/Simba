@file:OptIn(ExperimentalMaterial3Api::class)

package com.pylypchuk.simba.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.pylypchuk.simba.R
import com.pylypchuk.simba.data.Fmt
import com.pylypchuk.simba.data.Position
import kotlinx.coroutines.delay

@Composable
fun TocSheet(controller: ReaderController, initialTab: Int, onNavigate: (Int) -> Unit, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var tab by remember { mutableIntStateOf(initialTab) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        TabRow(selectedTabIndex = tab, containerColor = Color.Transparent) {
            listOf(R.string.contents, R.string.bookmarks, R.string.quotes, R.string.search).map { stringResource(it) }.forEachIndexed { i, t ->
                Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t, maxLines = 1) })
            }
        }
        Box(Modifier.fillMaxWidth().fillMaxHeight(0.82f)) {
            when (tab) {
                0 -> TocList(controller, onNavigate)
                1 -> BookmarkList(controller, onNavigate)
                2 -> QuoteList(controller, onNavigate)
                else -> SearchPane(controller, onNavigate)
            }
        }
    }
}

@Composable
private fun TocList(controller: ReaderController, onNavigate: (Int) -> Unit) {
    val book = controller.book ?: return
    val pag = controller.pagination ?: return
    val toc = book.toc
    val pages = remember(pag) { toc.map { pag.pageFor(Position(it.chapter, it.block, 0)) } }
    val current = remember(pag, controller.currentPage) {
        pages.indexOfLast { it <= controller.currentPage }.coerceAtLeast(0)
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (current - 3).coerceAtLeast(0))

    LazyColumn(state = listState, contentPadding = PaddingValues(vertical = 8.dp)) {
        itemsIndexed(toc) { i, e ->
            val selected = i == current
            Row(
                Modifier.fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onNavigate(pages[i]) }
                    .then(if (selected) Modifier.background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)) else Modifier)
                    .padding(start = (16 + e.level.coerceAtMost(4) * 18).dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (selected) {
                    Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.primary))
                    Spacer(Modifier.width(10.dp))
                }
                Text(
                    e.title,
                    style = if (e.level == 0) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.Bold else if (e.level == 0) FontWeight.Medium else FontWeight.Normal,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "${pages[i] + 1}", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 12.dp),
                )
            }
        }
    }
}

@Composable
private fun BookmarkList(controller: ReaderController, onNavigate: (Int) -> Unit) {
    val marks = controller.bookmarks
    if (marks.isEmpty()) {
        EmptyHint(Icons.Filled.Bookmark, stringResource(R.string.bookmarks_empty_title), stringResource(R.string.bookmarks_empty_text))
        return
    }
    LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
        items(marks, key = { it.created }) { b ->
            val page = controller.pageOf(b.position)
            Row(
                Modifier.fillMaxWidth().clickable { onNavigate(page) }.padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Bookmark, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(
                        stringResource(R.string.chapter_page, b.chapterTitle.ifBlank { stringResource(R.string.page) }, page + 1),
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(b.text, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { controller.removeBookmark(b) }) { Icon(Icons.Filled.DeleteOutline, stringResource(R.string.delete)) }
            }
            HorizontalDivider(Modifier.padding(start = 54.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        }
    }
}

@Composable
private fun QuoteList(controller: ReaderController, onNavigate: (Int) -> Unit) {
    val quotes = controller.quotes
    val ctx = LocalContext.current
    if (quotes.isEmpty()) {
        EmptyHint(
            Icons.Filled.FormatQuote, stringResource(R.string.quotes_empty_title),
            stringResource(R.string.quotes_empty_text),
        )
        return
    }
    val df = remember { SimpleDateFormat("d MMM yyyy", Locale("uk")) }
    LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(quotes, key = { it.id }) { q ->
            val page = controller.pageOf(q.start)
            QuoteCard(
                text = q.text,
                meta = stringResource(R.string.chapter_page, q.chapterTitle.ifBlank { stringResource(R.string.quote_action) }, page + 1) + " · " + Fmt.shortDate(q.created),
                onClick = { onNavigate(page) },
                onShare = {
                    val b = controller.book
                    shareText(ctx, quoteShareText(q.text, b?.title?.ifBlank { null } ?: controller.entry?.title.orEmpty(), b?.author.orEmpty()))
                },
                onDelete = { controller.removeQuote(q.id) },
            )
        }
    }
}

/** Картка цитати (використовується і в книзі, і на екрані "Мої цитати"). */
@Composable
fun QuoteCard(text: String, meta: String, onClick: () -> Unit, onShare: () -> Unit, onDelete: () -> Unit) {
    androidx.compose.material3.Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(start = 14.dp, top = 14.dp, bottom = 6.dp, end = 4.dp)) {
            Box(Modifier.width(3.dp).height(48.dp).clip(RoundedCornerShape(2.dp)).background(MaterialTheme.colorScheme.primary))
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(
                    "«$text»",
                    style = MaterialTheme.typography.bodyLarge,
                    fontFamily = FontFamily.Serif,
                    fontStyle = FontStyle.Italic,
                    maxLines = 8,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        meta, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onShare) { Icon(Icons.Filled.Share, stringResource(R.string.share), modifier = Modifier.size(20.dp)) }
                    IconButton(onClick = onDelete) { Icon(Icons.Filled.DeleteOutline, stringResource(R.string.delete), modifier = Modifier.size(20.dp)) }
                }
            }
        }
    }
}

@Composable
private fun SearchPane(controller: ReaderController, onNavigate: (Int) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var submitted by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<SearchHit>?>(null) }
    var loading by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(250)
        runCatching { focus.requestFocus() }
    }
    LaunchedEffect(submitted) {
        if (submitted.length < 2) {
            results = null; return@LaunchedEffect
        }
        loading = true
        results = controller.search(submitted)
        loading = false
    }

    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(16.dp).focusRequester(focus),
            placeholder = { Text(stringResource(R.string.search_hint)) },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton(onClick = { query = ""; submitted = "" }) { Icon(Icons.Filled.Close, stringResource(R.string.clear)) }
            },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { submitted = query.trim() }),
        )
        when {
            loading -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            results == null -> EmptyHint(Icons.Filled.Search, stringResource(R.string.search_in_book), stringResource(R.string.search_in_book_hint))
            results!!.isEmpty() -> EmptyHint(Icons.Filled.Search, stringResource(R.string.nothing_found), stringResource(R.string.try_another_word))
            else -> {
                val list = results!!
                Text(
                    if (list.size >= 300) stringResource(R.string.search_first_300) else stringResource(R.string.search_found, list.size),
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                val highlight = SpanStyle(color = MaterialTheme.colorScheme.onPrimary, background = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                    items(list) { hit ->
                        Column(
                            Modifier.fillMaxWidth().clickable { onNavigate(controller.pageOf(hit.position)) }
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                        ) {
                            Text(
                                stringResource(R.string.chapter_page, hit.chapter, controller.pageOf(hit.position) + 1),
                                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                buildAnnotatedString {
                                    val t = hit.text
                                    val a = hit.matchStart.coerceIn(0, t.length)
                                    val b = (a + hit.matchLength).coerceAtMost(t.length)
                                    append(t.substring(0, a))
                                    withStyle(highlight) { append(t.substring(a, b)) }
                                    append(t.substring(b))
                                },
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyHint(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, text: String) {
    Column(
        Modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f), modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
