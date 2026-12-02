@file:OptIn(ExperimentalLayoutApi::class)

package com.pylypchuk.simba.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.pylypchuk.simba.R
import com.pylypchuk.simba.book.BookMeta
import com.pylypchuk.simba.data.BookEntry

/**
 * Жанри й серія книги вручну. Підказки — жанри та серії, що вже є в бібліотеці,
 * щоб однакові назви не розходилися ("Фентезі" й "фентезі ").
 */
@Composable
fun BookMetaDialog(
    book: BookEntry,
    library: List<BookEntry>,
    onDismiss: () -> Unit,
    onSave: (genres: List<String>, series: String) -> Unit,
) {
    // Жанри зберігаємо як показуємо: коди FB2 одразу перекладаються в назви
    val genres = remember { mutableStateListOf<String>().apply { addAll(book.genres.map { BookMeta.genreLabel(it) }) } }
    var series by remember { mutableStateOf(book.series) }
    var input by remember { mutableStateOf("") }
    val knownGenres = remember(library) {
        library.flatMap { b -> b.genres.map { BookMeta.genreLabel(it) } }.distinctBy { it.lowercase() }.sortedBy { it.lowercase() }
    }
    val knownSeries = remember(library) { library.map { it.series }.filter { it.isNotBlank() }.distinct().sorted() }

    fun addGenre(raw: String) {
        raw.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }.forEach { g ->
            // Якщо такий жанр уже є в бібліотеці — беремо його написання
            val name = knownGenres.firstOrNull { it.equals(g, true) } ?: g.replaceFirstChar { it.titlecase() }
            if (genres.none { it.equals(name, true) }) genres += name
        }
        input = ""
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.meta_edit)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(book.title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = series,
                    onValueChange = { series = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.meta_series)) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                    trailingIcon = {
                        if (series.isNotEmpty()) IconButton(onClick = { series = "" }) { Icon(Icons.Filled.Close, stringResource(R.string.clear)) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                val seriesHints = knownSeries.filter { it != series && (series.isBlank() || it.contains(series.trim(), true)) }.take(6)
                if (seriesHints.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        seriesHints.forEach { s -> AssistChip(onClick = { series = s }, label = { Text(s) }) }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(stringResource(R.string.lib_by_genres), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                if (genres.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        genres.toList().forEach { g ->
                            InputChip(
                                selected = true,
                                onClick = { genres.remove(g) },
                                label = { Text(g) },
                                trailingIcon = { Icon(Icons.Filled.Close, null, Modifier.size(16.dp)) },
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.meta_add_genre)) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { addGenre(input) }),
                    trailingIcon = {
                        if (input.isNotBlank()) IconButton(onClick = { addGenre(input) }) { Icon(Icons.Filled.Add, stringResource(R.string.meta_add_genre)) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                val hints = knownGenres.filter { k -> genres.none { it.equals(k, true) } && (input.isBlank() || k.contains(input.trim(), true)) }.take(10)
                if (hints.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        hints.forEach { h -> AssistChip(onClick = { addGenre(h) }, label = { Text(h) }) }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (input.isNotBlank()) addGenre(input)
                onSave(genres.toList(), series)
            }) { Text(stringResource(R.string.meta_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
