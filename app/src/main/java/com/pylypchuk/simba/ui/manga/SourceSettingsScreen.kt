@file:SuppressLint("RestrictedApi")

package com.pylypchuk.simba.ui.manga

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.edit
import androidx.preference.CheckBoxPreference
import androidx.preference.DialogPreference
import androidx.preference.EditTextPreference
import androidx.preference.ListPreference
import androidx.preference.MultiSelectListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceDataStore
import androidx.preference.PreferenceGroup
import androidx.preference.PreferenceManager
import androidx.preference.PreferenceScreen
import androidx.preference.TwoStatePreference
import com.pylypchuk.simba.Graph
import com.pylypchuk.simba.R
import com.pylypchuk.simba.manga.Extensions
import eu.kanade.tachiyomi.source.ConfigurableSource
import eu.kanade.tachiyomi.source.sourcePreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Налаштування джерела (дзеркала, мова, якість зображень…), які описує саме розширення через
 * [ConfigurableSource.setupPreferenceScreen]. Об'єкти androidx.preference лишаються моделлю,
 * а малюємо їх у Compose — так само робить Mihon (Apache-2.0).
 */
@Composable
fun SourceSettingsScreen(sourceId: Long, onBack: () -> Unit) {
    val context = LocalContext.current
    val source = remember(sourceId) { Extensions.source(sourceId) as? ConfigurableSource }
    val screen by produceState<ExtPrefScreen?>(null, source) {
        if (source != null) {
            val prefs = withContext(Dispatchers.IO) { source.sourcePreferences().apply { all } }
            value = ExtPrefScreen(context, source, prefs)
        }
    }
    val s = screen
    DisposableEffect(s) {
        onDispose {
            s?.dispose()
            // Джерела читають налаштування (наприклад, адресу сайту) під час створення —
            // перестворюємо їх, щоб зміни діяли одразу, без перезапуску застосунку
            if (s?.changed == true) Graph.io.launch { Extensions.reloadForSource(sourceId) }
        }
    }

    Scaffold(topBar = { MangaTopBar(source?.name ?: "", onBack, subtitle = stringResource(R.string.m_source_settings)) }) { padding ->
        if (s == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                if (source == null) Text(stringResource(R.string.m_no_results)) else CircularProgressIndicator()
            }
            return@Scaffold
        }
        val items = remember(s.version) { s.items() }
        LazyColumn(contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = 32.dp)) {
            items(items) { PrefRow(it) }
        }
    }

    s?.dialog?.let { PrefDialog(it) { s.dialog = null } }
}

@Stable
private class ExtPrefScreen(context: Context, source: ConfigurableSource, prefs: SharedPreferences) {
    var version by mutableIntStateOf(0)
        private set
    var dialog by mutableStateOf<DialogPreference?>(null)
    var changed = false
        private set
    private val screen: PreferenceScreen

    init {
        val manager = PreferenceManager(context)
        manager.preferenceDataStore = PrefsDataStore(prefs) { changed = true }
        manager.setOnDisplayPreferenceDialogListener { dialog = it as? DialogPreference }
        screen = manager.createPreferenceScreen(context)
        source.setupPreferenceScreen(screen)
        manager.setPreferences(screen)
        screen.onAttached()
        observe(screen)
    }

    private fun observe(p: Preference) {
        androidx.preference.SimbaPreferenceBridge.onStateChange(p) { bump(it) }
        if (p is PreferenceGroup) repeat(p.preferenceCount) { observe(p.getPreference(it)) }
    }

    private fun bump(p: Preference) {
        if (p is PreferenceGroup) observe(p)
        version++
    }

    fun items(): List<PrefItem> = buildList { addVisible(screen) }

    private fun MutableList<PrefItem>.addVisible(group: PreferenceGroup) {
        repeat(group.preferenceCount) {
            val p = group.getPreference(it)
            if (!p.isVisible) return@repeat
            add(PrefItem.of(p))
            if (p is PreferenceGroup) addVisible(p)
        }
    }

    fun dispose() = screen.onDetached()
}

private class PrefsDataStore(private val prefs: SharedPreferences, private val onWrite: () -> Unit) : PreferenceDataStore() {
    override fun getBoolean(key: String?, defValue: Boolean) = prefs.getBoolean(key, defValue)
    override fun putBoolean(key: String?, value: Boolean) { prefs.edit { putBoolean(key, value) }; onWrite() }
    override fun getInt(key: String?, defValue: Int) = prefs.getInt(key, defValue)
    override fun putInt(key: String?, value: Int) { prefs.edit { putInt(key, value) }; onWrite() }
    override fun getLong(key: String?, defValue: Long) = prefs.getLong(key, defValue)
    override fun putLong(key: String?, value: Long) { prefs.edit { putLong(key, value) }; onWrite() }
    override fun getFloat(key: String?, defValue: Float) = prefs.getFloat(key, defValue)
    override fun putFloat(key: String?, value: Float) { prefs.edit { putFloat(key, value) }; onWrite() }
    override fun getString(key: String?, defValue: String?) = prefs.getString(key, defValue)
    override fun putString(key: String?, value: String?) { prefs.edit { putString(key, value) }; onWrite() }
    override fun getStringSet(key: String?, defValues: MutableSet<String>?) = prefs.getStringSet(key, defValues)
    override fun putStringSet(key: String?, values: MutableSet<String>?) { prefs.edit { putStringSet(key, values) }; onWrite() }
}

private data class PrefItem(val p: Preference, val title: String?, val summary: String?, val enabled: Boolean, val checked: Boolean?) {
    companion object {
        fun of(p: Preference): PrefItem {
            val summary = when {
                p !is TwoStatePreference -> p.summary
                p.isChecked && !p.summaryOn.isNullOrEmpty() -> p.summaryOn
                !p.isChecked && !p.summaryOff.isNullOrEmpty() -> p.summaryOff
                else -> p.summary
            }
            return PrefItem(p, p.title?.toString(), summary?.toString(), p.isEnabled, (p as? TwoStatePreference)?.isChecked)
        }
    }
}

@Composable
private fun PrefRow(item: PrefItem) {
    val p = item.p
    val alpha = if (item.enabled) 1f else 0.45f
    if (p is PreferenceGroup) {
        Text(
            item.title.orEmpty(), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 6.dp),
        )
        return
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .clickable(enabled = item.enabled && p.isSelectable) { p.performClick() }
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            item.title?.let {
                Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha))
            }
            item.summary?.takeIf { it.isNotBlank() }?.let {
                Text(
                    it, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
                )
            }
        }
        when {
            p is CheckBoxPreference -> Checkbox(item.checked == true, onCheckedChange = { p.performClick() }, enabled = item.enabled)
            item.checked != null -> {
                Spacer(Modifier.width(12.dp))
                Switch(item.checked, onCheckedChange = { p.performClick() }, enabled = item.enabled)
            }
        }
    }
}

@Composable
private fun PrefDialog(p: DialogPreference, onDismiss: () -> Unit) {
    val title = (p.dialogTitle?.takeIf { it.isNotEmpty() } ?: p.title)?.toString()
    val message = p.dialogMessage?.toString()
    when (p) {
        is ListPreference -> {
            val entries = p.entryValues.orEmpty().zip(p.entries.orEmpty()) { v, e -> v.toString() to e.toString() }
            AlertDialog(
                onDismissRequest = onDismiss,
                title = title?.let { { Text(it) } },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        message?.let { Text(it, Modifier.padding(bottom = 8.dp)) }
                        entries.forEach { (value, label) ->
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    if (p.callChangeListener(value)) p.value = value
                                    onDismiss()
                                }.padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(selected = p.value == value, onClick = null)
                                Spacer(Modifier.width(12.dp))
                                Text(label)
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
            )
        }
        is MultiSelectListPreference -> {
            val entries = p.entryValues.orEmpty().zip(p.entries.orEmpty()) { v, e -> v.toString() to e.toString() }
            var chosen by remember { mutableStateOf(p.values.toSet()) }
            AlertDialog(
                onDismissRequest = onDismiss,
                title = title?.let { { Text(it) } },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        message?.let { Text(it, Modifier.padding(bottom = 8.dp)) }
                        entries.forEach { (value, label) ->
                            Row(
                                Modifier.fillMaxWidth().clickable { chosen = if (value in chosen) chosen - value else chosen + value }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(value in chosen, onCheckedChange = null)
                                Spacer(Modifier.width(12.dp))
                                Text(label)
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val v = chosen.toHashSet()
                        if (v != p.values && p.callChangeListener(v)) p.values = v
                        onDismiss()
                    }) { Text(stringResource(R.string.m_apply)) }
                },
                dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
            )
        }
        is EditTextPreference -> {
            var field by remember { mutableStateOf<EditText?>(null) }
            var okEnabled by remember { mutableStateOf(true) }
            AlertDialog(
                onDismissRequest = onDismiss,
                title = title?.let { { Text(it) } },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        message?.let { Text(it) }
                        // Справжній EditText: розширення можуть налаштовувати його й вимикати кнопку OK
                        AndroidView(factory = { ctx ->
                            LinearLayout(ctx).apply {
                                addView(object : android.widget.Button(ctx) {
                                    init {
                                        id = android.R.id.button1
                                        visibility = GONE
                                    }

                                    override fun setEnabled(enabled: Boolean) {
                                        super.setEnabled(enabled)
                                        okEnabled = enabled
                                    }
                                })
                                val et = EditText(ctx).apply {
                                    setText(p.text)
                                    setSelection(text.length)
                                    androidx.preference.SimbaPreferenceBridge.bindEditText(p, this)
                                    post { requestFocus() }
                                }
                                addView(et, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                                field = et
                            }
                        }, modifier = Modifier.fillMaxWidth())
                    }
                },
                confirmButton = {
                    TextButton(enabled = okEnabled, onClick = {
                        val v = field?.text?.toString()
                        if (v != null && p.callChangeListener(v)) p.text = v
                        onDismiss()
                    }) { Text("OK") }
                },
                dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
            )
        }
        else -> androidx.compose.runtime.LaunchedEffect(p) { onDismiss() }
    }
}
