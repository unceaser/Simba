@file:OptIn(ExperimentalMaterial3Api::class)

package com.pylypchuk.simba.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pylypchuk.simba.Graph
import com.pylypchuk.simba.R
import com.pylypchuk.simba.data.BookEntry
import com.pylypchuk.simba.data.Fmt
import com.pylypchuk.simba.data.Position
import com.pylypchuk.simba.data.Quote
import com.pylypchuk.simba.reader.QuoteCard
import com.pylypchuk.simba.reader.quoteShareText
import com.pylypchuk.simba.reader.shareText
import com.pylypchuk.simba.ui.components.BookCover
import com.pylypchuk.simba.ui.components.twoLineBarHeight

/** Усі цитати з усіх книг. Дотик — відкрити книгу на цитаті (з кнопкою повернення до місця читання). */
@Composable
fun QuotesScreen(onBack: () -> Unit, onOpenQuote: (bookId: String, position: Position) -> Unit) {
    val books by Graph.library.books.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    val ctx = LocalContext.current

    val groups: List<Pair<BookEntry, List<Quote>>> = remember(books, query) {
        val q = query.trim()
        books.mapNotNull { b ->
            val list = b.quotes.filter { q.isEmpty() || it.text.contains(q, true) || b.title.contains(q, true) }
            if (list.isEmpty()) null else b to list.sortedByDescending { it.created }
        }.sortedByDescending { (_, list) -> list.maxOf { it.created } }
    }
    val total = books.sumOf { it.quotes.size }
    val booksWithQuotes = books.count { it.quotes.isNotEmpty() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.quotes_title))
                        if (total > 0) {
                            Text(
                                pluralStringResource(R.plurals.quotes, total, total) + " · " +
                                    pluralStringResource(R.plurals.books, booksWithQuotes, booksWithQuotes),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                expandedHeight = if (total > 0) twoLineBarHeight() else TopAppBarDefaults.TopAppBarExpandedHeight,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        if (total == 0) {
            Column(
                Modifier.fillMaxSize().padding(padding).padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(Icons.Filled.FormatQuote, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(64.dp))
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.quotes_empty_title), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.quotes_empty_text),
                    style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return@Scaffold
        }
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 4.dp,
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "search") {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.quotes_search)) },
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, stringResource(R.string.clear)) }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                )
            }
            groups.forEach { (book, quotes) ->
                item(key = "b" + book.id) {
                    Row(Modifier.padding(top = 10.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        BookCover(book, Modifier.width(34.dp).aspectRatio(0.66f).clip(RoundedCornerShape(5.dp)), compact = true)
                        Column(Modifier.padding(start = 12.dp).weight(1f)) {
                            Text(book.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOf(book.author, pluralStringResource(R.plurals.quotes, quotes.size, quotes.size))
                                    .filter { it.isNotBlank() }.joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                items(quotes, key = { it.id }) { q ->
                    QuoteCard(
                        text = q.text,
                        meta = "${q.chapterTitle.ifBlank { book.title }} · ${Fmt.shortDate(q.created)}",
                        onClick = { onOpenQuote(book.id, q.start) },
                        onShare = { shareText(ctx, quoteShareText(q.text, book.title, book.author)) },
                        onDelete = { Graph.library.setQuotes(book.id, book.quotes.filterNot { it.id == q.id }) },
                    )
                }
            }
        }
    }
}
