package com.pylypchuk.simba.ui.manga

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.pylypchuk.simba.R
import com.pylypchuk.simba.manga.Extensions
import com.pylypchuk.simba.manga.MihonBackup
import kotlinx.coroutines.launch

private sealed interface ImportState {
    data object Working : ImportState
    data class Done(val r: MihonBackup.Result) : ImportState
    data class Failed(val message: String) : ImportState
}

/**
 * Імпорт резервної копії Mihon: повертає дію "вибрати файл", а діалоги прогресу й підсумку малює сам.
 */
@Composable
fun rememberMihonImport(): () -> Unit {
    val importer = rememberMihonImporter()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) importer(uri) }
    return { picker.launch(arrayOf("*/*")) }
}

/** Імпорт уже вибраного файлу Mihon (з діалогами прогресу й підсумку). */
@Composable
fun rememberMihonImporter(): (android.net.Uri) -> Unit {
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<ImportState?>(null) }
    var installing by remember { mutableStateOf(false) }
    val start: (android.net.Uri) -> Unit = { uri ->
        state = ImportState.Working
        scope.launch {
            state = runCatching { MihonBackup.import(uri) }.fold(
                onSuccess = { ImportState.Done(it) },
                onFailure = { ImportState.Failed(errorText(it)) },
            )
        }
    }

    when (val s = state) {
        ImportState.Working -> AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.bk_title)) },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(28.dp))
                    Spacer(Modifier.width(16.dp))
                    Text(stringResource(R.string.bk_working))
                }
            },
            confirmButton = {},
        )
        is ImportState.Failed -> AlertDialog(
            onDismissRequest = { state = null },
            title = { Text(stringResource(R.string.bk_title)) },
            text = { Text(stringResource(R.string.bk_failed, s.message)) },
            confirmButton = { TextButton(onClick = { state = null }) { Text("OK") } },
        )
        is ImportState.Done -> {
            val r = s.r
            val exts = remember(r) { MihonBackup.extensionsFor(r.missingSources.keys) }
            AlertDialog(
                onDismissRequest = { if (!installing) state = null },
                title = { Text(stringResource(R.string.bk_done_title)) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        Text(stringResource(R.string.bk_done_text, r.library, r.total, r.chapters, r.readChapters))
                        if (r.sessions > 0) {
                            Spacer(Modifier.height(6.dp))
                            Text(stringResource(R.string.bk_done_sessions, r.sessions))
                        }
                        if (r.stores > 0) {
                            Spacer(Modifier.height(6.dp))
                            Text(stringResource(R.string.bk_done_stores, r.stores))
                        }
                        if (r.missingSources.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                stringResource(R.string.bk_missing, r.missingSources.values.distinct().sorted().joinToString()),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        if (installing) {
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(10.dp))
                                Text(stringResource(R.string.bk_installing))
                            }
                        }
                    }
                },
                confirmButton = {
                    if (exts.isNotEmpty() && !installing) {
                        Button(onClick = {
                            installing = true
                            scope.launch {
                                exts.forEach { Extensions.install(it) }
                                installing = false
                                state = null
                            }
                        }) { Text(stringResource(R.string.bk_install, exts.size)) }
                    } else if (!installing) {
                        TextButton(onClick = { state = null }) { Text("OK") }
                    }
                },
                dismissButton = {
                    if (exts.isNotEmpty() && !installing) TextButton(onClick = { state = null }) { Text(stringResource(R.string.bk_later)) }
                },
            )
        }
        null -> Unit
    }

    return start
}
