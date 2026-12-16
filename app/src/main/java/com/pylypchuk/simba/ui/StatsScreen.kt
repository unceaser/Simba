@file:OptIn(ExperimentalMaterial3Api::class)

package com.pylypchuk.simba.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import com.pylypchuk.simba.ui.theme.bannerBrush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pylypchuk.simba.Graph
import com.pylypchuk.simba.L
import com.pylypchuk.simba.R
import com.pylypchuk.simba.data.Fmt
import com.pylypchuk.simba.data.ReadingSession
import com.pylypchuk.simba.data.StatsCalc
import com.pylypchuk.simba.data.StatsData
import com.pylypchuk.simba.data.StatsPeriod
import com.pylypchuk.simba.ui.components.CatBadge
import com.pylypchuk.simba.ui.components.CatLogo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
/**
 * Статистика книг і манги (у манги свій журнал сесій); перемикач "Книги | Манга" — угорі екрана.
 * @param startManga з чого почати: з манги чи з книг
 * @param onSessions відкрити екран усіх сесій полиці, починаючи з поточного періоду
 * @param onOpenSession відкрити книгу чи тайтл, з якого сесія
 */
fun StatsScreen(
    onBack: () -> Unit,
    startManga: Boolean = false,
    onSessions: (manga: Boolean, span: SessionSpan) -> Unit = { _, _ -> },
    onOpenSession: (manga: Boolean, session: ReadingSession) -> Unit = { _, _ -> },
) {
    var manga by rememberSaveable { mutableStateOf(startManga) }
    val repo = if (manga) Graph.mangaSessions else Graph.sessions
    val sessions by repo.sessions.collectAsState()
    var loaded by remember(manga) { mutableStateOf(false) }
    LaunchedEffect(manga) {
        withContext(Dispatchers.IO) { repo.ensureLoaded() }
        loaded = true
    }
    var period by rememberSaveable { mutableStateOf(StatsPeriod.WEEK) }
    val data = remember(sessions, period) { StatsCalc.compute(sessions, period) }
    val palette = chartPalette()
    val recent = remember(data) { data.log.sortedByDescending { it.start }.take(3) }
    var details by remember { mutableStateOf<ReadingSession?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val deletedText = stringResource(R.string.ses_deleted)
    val undoText = stringResource(R.string.ses_undo)

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.stats_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        val empty = loaded && sessions.isEmpty()
        val per = stringResource(period.per)
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 4.dp,
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Перемикач завжди той самий елемент списку, навіть коли одна з полиць порожня:
            // інакше він створюється наново й "пігулка" не перекочується, а з'являється одразу
            item(key = "kind") { ShelfSwitch(manga, null, null) { manga = it } }
            if (empty) {
                item(key = "empty") { EmptyStats(Modifier.fillParentMaxHeight(0.8f), manga) }
                return@LazyColumn
            }
            // Один ряд фільтра над усім, що він охоплює
            item(key = "period") {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    StatsPeriod.entries.forEachIndexed { i, p ->
                        SegmentedButton(
                            selected = p == period,
                            onClick = { period = p },
                            shape = SegmentedButtonDefaults.itemShape(i, StatsPeriod.entries.size),
                        ) { Text(stringResource(p.label)) }
                    }
                }
            }
            item(key = "hero") { HeroCard(data) }
            item(key = "kpi") { KpiGrid(data, per) }
            item(key = "bars") {
                ChartCard(
                    title = stringResource(if (period == StatsPeriod.YEAR) R.string.stats_by_month else R.string.stats_by_day),
                    subtitle = data.periodTitle,
                ) {
                    BarChart(
                        bars = data.bars,
                        palette = palette,
                        average = data.dailyAverageMin.takeIf { period != StatsPeriod.YEAR },
                        averageLabel = stringResource(R.string.stats_avg_short, Fmt.axis(data.dailyAverageMin)),
                        description = stringResource(R.string.stats_bars_description, per, Fmt.duration(data.totalMs)),
                    )
                    if (period == StatsPeriod.YEAR && data.dailyAverageMin > 0f) {
                        Text(
                            stringResource(R.string.stats_avg_per_day, Fmt.duration((data.dailyAverageMin * 60_000).toLong())),
                            style = MaterialTheme.typography.labelMedium, color = palette.muted,
                        )
                    }
                }
            }
            item(key = "hours") {
                val peak = data.hours.withIndex().maxByOrNull { it.value.value }
                ChartCard(
                    title = stringResource(R.string.stats_when),
                    subtitle = if (peak != null && peak.value.value > 0f) stringResource(
                        R.string.stats_peak_hour,
                        "${peak.index.toString().padStart(2, '0')}:00–${((peak.index + 1) % 24).toString().padStart(2, '0')}:00",
                    ) else stringResource(R.string.stats_by_hour),
                ) {
                    BarChart(
                        bars = data.hours,
                        palette = palette,
                        plotHeight = 120.dp,
                        description = stringResource(R.string.stats_by_hour),
                    )
                }
            }
            item(key = "calendar") {
                ChartCard(title = stringResource(R.string.stats_calendar), subtitle = stringResource(R.string.stats_last_weeks, data.calendarWeeks)) {
                    CalendarHeatmap(data.calendar, data.calendarWeeks, palette)
                }
            }
            if (data.books.isNotEmpty()) {
                item(key = "books") {
                    ChartCard(title = stringResource(if (manga) R.string.m_stats_titles else R.string.stats_books), subtitle = stringResource(R.string.stats_books_time, per)) {
                        BookBars(data.books, palette)
                    }
                }
            }
            // Повний журнал живе на окремому екрані; тут лише останні сесії періоду й вхід туди
            item(key = "recent") {
                RecentSessions(
                    recent = recent, total = data.log.size, per = per, manga = manga,
                    onDetails = { details = it },
                    onAll = { onSessions(manga, SessionSpan.of(period)) },
                )
            }
        }
    }

    details?.let { s ->
        SessionSheet(
            s = s, manga = manga,
            onDismiss = { details = null },
            onOpen = { details = null; onOpenSession(manga, s) },
            onDelete = {
                details = null
                repo.delete(s.id)
                scope.launch {
                    if (snackbar.showSnackbar(deletedText, undoText, withDismissAction = true) == SnackbarResult.ActionPerformed) repo.add(s)
                }
            },
        )
    }
}

@Composable
private fun RecentSessions(
    recent: List<ReadingSession>,
    total: Int,
    per: String,
    manga: Boolean,
    onDetails: (ReadingSession) -> Unit,
    onAll: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 4.dp, top = 6.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.ses_recent), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (total > 0) {
                Text(Fmt.sessionsWord(total) + " " + per, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (recent.isEmpty()) {
            Text(
                stringResource(R.string.stats_no_sessions, per),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
            )
        }
        recent.forEachIndexed { i, s ->
            SessionListItem(s, manga, groupShape(i, recent.size), showDate = true, onClick = { onDetails(s) })
        }
        Spacer(Modifier.height(10.dp))
        FilledTonalButton(onClick = onAll, modifier = Modifier.fillMaxWidth().height(48.dp)) {
            Text(stringResource(R.string.ses_see_all))
            Spacer(Modifier.width(6.dp))
            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(18.dp))
        }
    }
}

@Composable
private fun HeroCard(d: StatsData) {
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth().shadow(4.dp, RoundedCornerShape(26.dp)),
    ) {
        Box(Modifier.background(bannerBrush())) {
            CatLogo(Modifier.size(170.dp).align(Alignment.CenterEnd).offset(x = 50.dp), alpha = 0.12f)
            Column(Modifier.padding(20.dp)) {
                Text(
                    stringResource(R.string.stats_reading_time, d.periodTitle).uppercase(L.locale),
                    style = MaterialTheme.typography.labelSmall, letterSpacing = 1.sp, color = Color.White.copy(alpha = 0.8f),
                )
                Spacer(Modifier.height(6.dp))
                // Головна цифра екрана (одна на весь екран), рубаний шрифт
                Text(
                    if (d.totalMs > 0) Fmt.duration(d.totalMs) else Fmt.axis(0f),
                    fontSize = 44.sp, fontWeight = FontWeight.SemiBold, color = Color.White, lineHeight = 48.sp,
                )
                Spacer(Modifier.height(8.dp))
                val prev = d.prevTotalMs
                val label = when {
                    prev <= 0 && d.totalMs <= 0 -> null
                    prev <= 0 -> stringResource(d.period.first)
                    else -> {
                        val pct = ((d.totalMs - prev) * 100.0 / prev).roundToInt()
                        stringResource(d.period.compare, "${if (pct >= 0) "+" else "−"}${abs(pct)}%")
                    }
                }
                if (label != null) {
                    Surface(shape = RoundedCornerShape(50), color = Color.White.copy(alpha = 0.16f)) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (prev > 0) {
                                Icon(
                                    if (d.totalMs >= prev) Icons.AutoMirrored.Filled.TrendingUp else Icons.AutoMirrored.Filled.TrendingDown,
                                    null, tint = Color.White, modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KpiGrid(d: StatsData, per: String) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile(Icons.Filled.AutoStories, stringResource(R.string.stats_sessions), d.sessions.toString(), per, Modifier.weight(1f))
            StatTile(
                Icons.Filled.Timer, stringResource(R.string.stats_avg_session),
                if (d.sessions > 0) Fmt.duration(d.avgSessionMs) else "—",
                if (d.longestMs > 0) stringResource(R.string.stats_longest, Fmt.duration(d.longestMs)) else "", Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile(Icons.AutoMirrored.Filled.MenuBook, stringResource(R.string.stats_pages), d.pages.toString(), stringResource(R.string.stats_pages_sub), Modifier.weight(1f))
            StatTile(
                Icons.Filled.LocalFireDepartment, stringResource(R.string.stats_streak), Fmt.daysWord(d.streak),
                stringResource(R.string.stats_best_streak, Fmt.daysWord(d.bestStreak)), Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun StatTile(icon: ImageVector, label: String, value: String, sub: String, modifier: Modifier) {
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = modifier) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(6.dp))
            Text(value, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub.isNotEmpty()) {
                Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ChartCard(title: String, subtitle: String, content: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            content()
        }
    }
}

@Composable
private fun EmptyStats(modifier: Modifier, manga: Boolean = false) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CatBadge(112.dp)
        Spacer(Modifier.height(24.dp))
        Text(stringResource(R.string.stats_empty_title), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(if (manga) R.string.m_stats_empty_text else R.string.stats_empty_text),
            style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
