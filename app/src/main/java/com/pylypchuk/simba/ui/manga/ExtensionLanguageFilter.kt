package com.pylypchuk.simba.ui.manga

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pylypchuk.simba.R
import kotlinx.coroutines.launch
import java.util.Locale

internal data class ExtensionLanguage(val code: String, val name: String) {
    private val nativeName = if (code.isBlank() || code == "all" || code == "other") "" else
        Locale.forLanguageTag(code.replace('_', '-')).let { it.getDisplayName(it) }

    fun matches(query: String): Boolean {
        val q = query.trim()
        return name.contains(q, ignoreCase = true) || nativeName.contains(q, ignoreCase = true) ||
            code.replace('_', '-').contains(q.replace('_', '-'), ignoreCase = true)
    }
}

@Composable
internal fun ExtensionLanguageFilter(languages: List<ExtensionLanguage>, selected: String?, onSelect: (String?) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val mine = stringResource(R.string.m_my_langs)
    Surface(shape = RoundedCornerShape(20.dp), color = colors.surfaceContainer) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).clickable(role = Role.Button) { open = true }
                    .padding(start = 14.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(shape = CircleShape, color = colors.primaryContainer) {
                    Icon(Icons.Filled.Translate, null, Modifier.padding(9.dp).size(20.dp), tint = colors.onPrimaryContainer)
                }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.m_ext_language), style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant)
                    Text(selected?.let { langName(it) } ?: mine, style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold, color = colors.primary)
                }
                Icon(Icons.Filled.ExpandMore, null, tint = colors.onSurfaceVariant)
            }
            if (selected != null) {
                VerticalDivider(Modifier.height(24.dp))
                IconButton(onClick = { onSelect(null) }) {
                    Icon(Icons.Filled.Close, mine, Modifier.size(20.dp))
                }
            }
        }
    }
    if (open) {
        LanguagePicker(languages, selected, onDismiss = { open = false }) {
            open = false
            onSelect(it)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LanguagePicker(
    languages: List<ExtensionLanguage>, selected: String?, onDismiss: () -> Unit, onSelect: (String?) -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
        LanguageChoices(languages, selected, onDismiss = { scope.launch { state.hide(); onDismiss() } }) {
            scope.launch {
                state.hide()
                onSelect(it)
            }
        }
    }
}

@Composable
internal fun LanguageChoices(
    languages: List<ExtensionLanguage>, selected: String?, onDismiss: () -> Unit, onSelect: (String?) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val results = remember(languages, query) { languages.filter { it.matches(query) } }
    val list = rememberLazyListState()
    LaunchedEffect(query) { list.scrollToItem(0) }
    Column(Modifier.fillMaxWidth().fillMaxHeight(0.8f).padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.m_ext_language), Modifier.weight(1f).padding(start = 6.dp).semantics { heading() },
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, stringResource(R.string.upd_close)) }
        }
        OutlinedTextField(
            value = query, onValueChange = { query = it }, singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), shape = RoundedCornerShape(20.dp),
            placeholder = { Text(stringResource(R.string.m_find_language)) },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                    Icon(Icons.Filled.Close, stringResource(R.string.clear))
                }
            },
        )
        LazyColumn(
            state = list, modifier = Modifier.weight(1f).selectableGroup(),
            contentPadding = PaddingValues(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (query.isBlank()) {
                item(key = "preferred") {
                    LanguageRow(null, selected == null) { onSelect(null) }
                }
            }
            items(results, key = { "lang_${it.code}" }) { lang ->
                LanguageRow(lang, selected == lang.code) { onSelect(if (selected == lang.code) null else lang.code) }
            }
            if (results.isEmpty() && query.isNotBlank()) {
                item { Text(stringResource(R.string.nothing_found), Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}

@Composable
private fun LanguageRow(language: ExtensionLanguage?, active: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (active) colors.primaryContainer else colors.surfaceContainerLow,
        contentColor = if (active) colors.onPrimaryContainer else colors.onSurface,
    ) {
        Row(
            Modifier.fillMaxWidth().selectable(active, role = Role.RadioButton, onClick = onClick)
                .heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                color = if (active) colors.primary else colors.surfaceContainerHighest,
                shape = RoundedCornerShape(11.dp),
            ) {
                Box(Modifier.sizeIn(minWidth = 40.dp, minHeight = 32.dp).padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center) {
                    if (language == null || language.code.isBlank() || language.code == "all" || language.code == "other") {
                        Icon(Icons.Filled.Translate, null, Modifier.size(18.dp))
                    } else {
                        Text(language.code.uppercase(Locale.ROOT), style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold)
                    }
                }
            }
            Text(language?.name ?: stringResource(R.string.m_my_langs), Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium)
            if (active) Icon(Icons.Filled.CheckCircle, null, Modifier.size(22.dp))
        }
    }
}
