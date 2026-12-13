@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.pylypchuk.simba.reader

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.pylypchuk.simba.BuildConfig
import androidx.compose.ui.res.stringResource
import com.pylypchuk.simba.Graph
import com.pylypchuk.simba.L
import com.pylypchuk.simba.R
import com.pylypchuk.simba.SimbaAdminReceiver
import com.pylypchuk.simba.UserActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Блокування телефона через дозвіл адміністратора пристрою (лише політика force-lock). */
object SleepLock {
    private fun dpm(ctx: Context) = ctx.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
    private fun component(ctx: Context) = ComponentName(ctx, SimbaAdminReceiver::class.java)

    fun isGranted(ctx: Context): Boolean = runCatching { dpm(ctx).isAdminActive(component(ctx)) }.getOrDefault(false)

    fun requestIntent(ctx: Context): Intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
        .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, component(ctx))
        .putExtra(
            DevicePolicyManager.EXTRA_ADD_EXPLANATION,
            L.s(R.string.admin_explanation),
        )

    fun lockNow(ctx: Context) {
        if (isGranted(ctx)) runCatching { dpm(ctx).lockNow() }
    }

    fun revoke(ctx: Context) {
        runCatching { dpm(ctx).removeActiveAdmin(component(ctx)) }
    }
}

enum class SleepPhase { IDLE, WARNING, DIMMING, ASLEEP }

class SleepTimerState {
    var phase by mutableStateOf(SleepPhase.IDLE)
        internal set
    var secondsLeft by mutableIntStateOf(0)
        internal set
    val sleeping get() = phase == SleepPhase.DIMMING || phase == SleepPhase.ASLEEP
}

private const val WARN_MS = 30_000L
private const val DIM_MS = 5_000L
private const val GRACE_MS = 7_000L

/**
 * Таймер сну, що рахує від останнього дотику до екрана.
 * Час вийшов → екран плавно гасне (затемнення + мінімальна яскравість) →
 * якщо людина так і не торкнулася — телефон блокується.
 */
@Composable
fun rememberSleepTimer(
    minutes: Int,
    lockPhone: Boolean,
    paused: Boolean,
    onFellAsleep: () -> Unit,
    onWoke: () -> Unit,
): SleepTimerState {
    val state = remember { SleepTimerState() }
    val ctx = LocalContext.current
    val asleep by rememberUpdatedState(onFellAsleep)
    val woke by rememberUpdatedState(onWoke)
    LaunchedEffect(minutes, lockPhone, paused) {
        state.phase = SleepPhase.IDLE
        if (minutes <= 0 || paused) return@LaunchedEffect
        val limit = minutes * 60_000L
        while (true) {
            val left = limit - (SystemClock.elapsedRealtime() - UserActivity.last)
            if (left > WARN_MS) {
                state.phase = SleepPhase.IDLE
                delay((left - WARN_MS).coerceIn(250L, 15_000L))
                continue
            }
            if (left > 0) {
                state.phase = SleepPhase.WARNING
                state.secondsLeft = ((left + 999) / 1000).toInt()
                delay(250)
                continue
            }
            // Час вийшов: людина, найімовірніше, заснула
            val touch = UserActivity.last
            state.phase = SleepPhase.DIMMING
            asleep()
            val back = withTimeoutOrNull(DIM_MS + GRACE_MS) {
                snapshotFlow { UserActivity.last }.first { it != touch }
            }
            if (back == null) {
                state.phase = SleepPhase.ASLEEP
                if (lockPhone) SleepLock.lockNow(ctx)
                snapshotFlow { UserActivity.last }.first { it != touch }
            }
            state.phase = SleepPhase.IDLE
            woke()
        }
    }
    return state
}

/** Попередження перед сном і затемнення екрана. Розміщувати останнім у Box екрана. */
@Composable
fun BoxScope.SleepOverlay(state: SleepTimerState) {
    AnimatedVisibility(
        visible = state.phase == SleepPhase.WARNING,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
        modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 12.dp),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.inverseSurface,
            shape = RoundedCornerShape(50),
            shadowElevation = 6.dp,
        ) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Bedtime, null, tint = MaterialTheme.colorScheme.inversePrimary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                val s = state.secondsLeft
                Text(
                    stringResource(R.string.sleep_warning, "0:${s.toString().padStart(2, '0')}"),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                )
            }
        }
    }

    val dark = state.sleeping
    val alpha by animateFloatAsState(
        if (dark) 0.97f else 0f,
        tween(if (dark) DIM_MS.toInt() else 350),
        label = "sleepDim",
    )
    if (alpha > 0.01f) {
        Box(
            Modifier.fillMaxSize()
                .background(Color.Black.copy(alpha = alpha))
                // дотик лише "будить", а не гортає сторінку
                .pointerInput(Unit) { detectTapGestures { } },
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.alpha(alpha * 0.45f)) {
                Icon(Icons.Filled.Bedtime, null, tint = Color.White, modifier = Modifier.size(40.dp))
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.good_night), color = Color.White, style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.place_saved), color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

fun sleepLabel(m: Int): String = when {
    m <= 0 -> L.s(R.string.sleep_off)
    m % 60 == 0 -> L.s(R.string.dur_h, m / 60)
    m > 60 -> String.format(L.locale, L.s(R.string.dur_h_frac), m / 60.0)
    else -> L.s(R.string.dur_min, m)
}

@Composable
fun SleepTimerSheet(onDismiss: () -> Unit) {
    val s by Graph.settings.reader.collectAsState()
    val ctx = LocalContext.current
    var granted by remember { mutableStateOf(SleepLock.isGranted(ctx)) }
    LifecycleResumeEffect(Unit) {
        granted = SleepLock.isGranted(ctx)
        onPauseOrDispose { }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        granted = SleepLock.isGranted(ctx)
    }
    val options = buildList {
        add(0)
        if (BuildConfig.DEBUG) add(1)
        addAll(listOf(5, 10, 15, 20, 30, 45, 60, 90))
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)
                .padding(bottom = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Bedtime, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.sleep_timer), style = MaterialTheme.typography.titleLarge)
            }
            Text(
                stringResource(R.string.sleep_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SectionTitle(stringResource(R.string.sleep_after))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                options.forEach { m ->
                    FilterChip(
                        selected = s.sleepMinutes == m,
                        onClick = { Graph.settings.updateReader { it.copy(sleepMinutes = m) } },
                        label = { Text(sleepLabel(m)) },
                    )
                }
            }
            if (s.sleepMinutes > 0) {
                SwitchRow(stringResource(R.string.sleep_lock), stringResource(R.string.sleep_lock_sub), s.sleepLock) { v ->
                    Graph.settings.updateReader { it.copy(sleepLock = v) }
                }
            }
            // Дозвіл можна відкликати й після вимкнення блокування.
            if (granted || (s.sleepMinutes > 0 && s.sleepLock)) {
                if (granted) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.sleep_granted), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        TextButton(onClick = { SleepLock.revoke(ctx); granted = false }) { Text(stringResource(R.string.sleep_revoke)) }
                    }
                } else {
                    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Lock, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.sleep_need_permission), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            }
                            Text(
                                stringResource(R.string.sleep_permission_text),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(onClick = { launcher.launch(SleepLock.requestIntent(ctx)) }) { Text(stringResource(R.string.sleep_grant)) }
                        }
                    }
                }
                Text(
                    stringResource(R.string.sleep_uninstall_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Start,
                )
            }
        }
    }
}
