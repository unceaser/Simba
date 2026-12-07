package com.pylypchuk.simba.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.pylypchuk.simba.R
import com.pylypchuk.simba.data.SimbaBackup
import com.pylypchuk.simba.manga.MihonBackup
import com.pylypchuk.simba.ui.manga.errorText
import com.pylypchuk.simba.ui.manga.rememberMihonImporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private sealed interface BkState {
    data object Menu : BkState
    data class Working(val text: Int) : BkState
    data class Saved(val text: String) : BkState
    data class Failed(val message: String, val saving: Boolean = false) : BkState
    data class ConfirmRestore(val uri: Uri, val info: SimbaBackup.Info) : BkState
}

/**
 * Резервні копії: створити копію Simba (усе) або копію для Mihon (манга), відновити з будь-якої з них.
 * Повертає дію "відкрити меню резервних копій".
 */
@Composable
fun rememberBackupMenu(): () -> Unit {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<BkState?>(null) }
    val mihonImport = rememberMihonImporter()
    val stamp = remember { SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(Date()) }

    val saveSimba = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri == null) { state = null; return@rememberLauncherForActivityResult }
        state = BkState.Working(R.string.bk_saving)
        scope.launch {
            state = runCatching { SimbaBackup.export(ctx, uri) }.fold(
                onSuccess = { BkState.Saved(ctx.getString(R.string.bk_saved_simba)) },
                onFailure = { BkState.Failed(errorText(it), saving = true) },
            )
        }
    }
    val saveMihon = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri == null) { state = null; return@rememberLauncherForActivityResult }
        state = BkState.Working(R.string.bk_saving)
        scope.launch {
            state = runCatching { MihonBackup.export(uri) }.fold(
                onSuccess = { n -> BkState.Saved(ctx.resources.getQuantityString(R.plurals.bk_saved_mihon, n, n)) },
                onFailure = { BkState.Failed(errorText(it), saving = true) },
            )
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) { state = null; return@rememberLauncherForActivityResult }
        scope.launch {
            if (withContext(Dispatchers.IO) { SimbaBackup.isSimbaBackup(ctx, uri) }) {
                state = runCatching { SimbaBackup.inspect(ctx, uri) }.fold(
                    onSuccess = { BkState.ConfirmRestore(uri, it) },
                    onFailure = { BkState.Failed(errorText(it)) },
                )
            } else {
                state = null
                mihonImport(uri)
            }
        }
    }

    when (val s = state) {
        BkState.Menu -> {
            var size by remember { mutableStateOf(-1L) }
            androidx.compose.runtime.LaunchedEffect(Unit) { size = withContext(Dispatchers.IO) { SimbaBackup.estimate(ctx) } }
            AlertDialog(
                onDismissRequest = { state = null },
                icon = { Icon(Icons.Filled.Restore, null) },
                title = { Text(stringResource(R.string.bk_menu_title)) },
                text = {
                    // Із великим шрифтом пункти не вміщаються — прокручуємо, а не обрізаємо
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        BkOption(
                            Icons.Filled.AutoStories, stringResource(R.string.bk_make_simba),
                            stringResource(R.string.bk_make_simba_sub) +
                                if (size > 0) " · ≈ " + android.text.format.Formatter.formatShortFileSize(ctx, size) else "",
                        ) { saveSimba.launch("simba_$stamp.simba") }
                        Spacer(Modifier.size(8.dp))
                        BkOption(Icons.Filled.SwapHoriz, stringResource(R.string.bk_make_mihon), stringResource(R.string.bk_make_mihon_sub)) {
                            saveMihon.launch("simba_$stamp.tachibk")
                        }
                        Spacer(Modifier.size(8.dp))
                        BkOption(Icons.Filled.Restore, stringResource(R.string.bk_restore), stringResource(R.string.bk_restore_sub)) {
                            open.launch(arrayOf("*/*"))
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { state = null }) { Text(stringResource(R.string.cancel)) } },
            )
        }
        is BkState.Working -> AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.bk_menu_title)) },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(28.dp))
                    Spacer(Modifier.width(16.dp))
                    Text(stringResource(s.text))
                }
            },
            confirmButton = {},
        )
        is BkState.Saved -> AlertDialog(
            onDismissRequest = { state = null },
            title = { Text(stringResource(R.string.bk_menu_title)) },
            text = { Text(s.text) },
            confirmButton = { TextButton(onClick = { state = null }) { Text("OK") } },
        )
        is BkState.Failed -> AlertDialog(
            onDismissRequest = { state = null },
            title = { Text(stringResource(R.string.bk_menu_title)) },
            text = { Text(stringResource(if (s.saving) R.string.bk_save_failed else R.string.bk_failed, s.message)) },
            confirmButton = { TextButton(onClick = { state = null }) { Text("OK") } },
        )
        is BkState.ConfirmRestore -> AlertDialog(
            onDismissRequest = { state = null },
            title = { Text(stringResource(R.string.bk_restore_q)) },
            text = {
                val date = if (s.info.created > 0) DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(s.info.created)) else "—"
                Text(stringResource(R.string.bk_restore_text, date, s.info.version.ifBlank { "?" }))
            },
            confirmButton = {
                Button(
                    onClick = {
                        state = BkState.Working(R.string.bk_restoring)
                        scope.launch {
                            runCatching { SimbaBackup.restore(ctx, s.uri) }.onFailure { state = BkState.Failed(errorText(it)) }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text(stringResource(R.string.bk_restore_do)) }
            },
            dismissButton = { TextButton(onClick = { state = null }) { Text(stringResource(R.string.cancel)) } },
        )
        null -> Unit
    }
    return { state = BkState.Menu }
}

@Composable
private fun BkOption(icon: ImageVector, title: String, sub: String, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
