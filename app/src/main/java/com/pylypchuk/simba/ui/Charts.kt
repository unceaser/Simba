package com.pylypchuk.simba.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pylypchuk.simba.R
import com.pylypchuk.simba.data.BookTime
import com.pylypchuk.simba.data.CalendarDay
import com.pylypchuk.simba.data.ChartBar
import com.pylypchuk.simba.data.Fmt
import com.pylypchuk.simba.ui.theme.LocalDarkTheme
import com.pylypchuk.simba.ui.theme.activeTones
import androidx.compose.ui.graphics.lerp
import java.time.DayOfWeek
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Шкала календаря йде від нейтрального тла до кольору акценту. */
class ChartPalette(
    val bar: Color,
    val grid: Color,
    val axis: Color,
    val ink: Color,
    val muted: Color,
    val ramp: List<Color>,
    val spark: Color,
)

@Composable
fun chartPalette(): ChartPalette {
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    if (activeTones() != null) {
        val scheme = MaterialTheme.colorScheme
        val ramp = List(5) { lerp(scheme.surfaceContainerHigh, scheme.primary, it / 4f) }
        return ChartPalette(scheme.primary, scheme.outlineVariant, scheme.outline, ink, muted, ramp, ramp[1])
    }
    return if (LocalDarkTheme.current) {
        ChartPalette(
            bar = Color(0xFFF06B5E), grid = Color(0xFF3A2E2C), axis = Color(0xFF5C4C49), ink = ink, muted = muted,
            ramp = listOf(Color(0xFF2E2322), Color(0xFF5E2621), Color(0xFF922F27), Color(0xFFCC463B), Color(0xFFF7887B)),
            spark = Color(0xFF6E5A57),
        )
    } else {
        ChartPalette(
            bar = Color(0xFFC62828), grid = Color(0xFFEAD6D2), axis = Color(0xFFCDB7B3), ink = ink, muted = muted,
            ramp = listOf(Color(0xFFF2DEDA), Color(0xFFF4B1A8), Color(0xFFE5786C), Color(0xFFC8392F), Color(0xFF8A1A15)),
            spark = Color(0xFFD9C3BF),
        )
    }
}

/** Верх осі з запасом ~15% і "круглими" поділками (хвилини). */
private fun niceTop(v: Float): Float {
    val target = max(v * 1.15f, 10f)
    val steps = floatArrayOf(10f, 20f, 30f, 40f, 60f, 90f, 120f, 180f, 240f, 300f, 360f, 480f, 600f, 720f, 900f, 1200f, 1800f, 2400f, 3000f, 3600f, 4800f, 6000f)
    for (s in steps) if (s >= target) return s
    return (ceil(target / 6000.0) * 6000).toFloat()
}

/**
 * Стовпчик однією фігурою: заокруглений "кінець даних", рівна основа.
 * Одна фігура — тож напівпрозорі стовпці не мають темних смуг від накладання.
 */
private fun DrawScope.drawBar(color: Color, left: Float, top: Float, right: Float, bottom: Float, r: Float, horizontal: Boolean = false) {
    val cr = CornerRadius(r, r)
    val rr = if (horizontal) {
        RoundRect(Rect(left, top, right, bottom), topLeft = CornerRadius.Zero, topRight = cr, bottomRight = cr, bottomLeft = CornerRadius.Zero)
    } else {
        RoundRect(Rect(left, top, right, bottom), topLeft = cr, topRight = cr, bottomRight = CornerRadius.Zero, bottomLeft = CornerRadius.Zero)
    }
    drawPath(Path().apply { addRoundRect(rr) }, color)
}

/**
 * Стовпчиковий графік хвилин читання: тонкі стовпці з заокругленим верхом, тонка сітка,
 * лінія середнього, підпис лише найбільшого значення; дотик — деталі в підказці.
 */
@Composable
fun BarChart(
    bars: List<ChartBar>,
    palette: ChartPalette,
    modifier: Modifier = Modifier,
    plotHeight: Dp = 170.dp,
    average: Float? = null,
    averageLabel: String = "",
    description: String = "",
) {
    if (bars.isEmpty()) return
    val tm = rememberTextMeasurer()
    val density = LocalDensity.current
    var selected by remember(bars) { mutableStateOf<Int?>(null) }
    val grow = remember(bars) { Animatable(0f) }
    LaunchedEffect(bars) { grow.animateTo(1f, tween(650, easing = FastOutSlowInEasing)) }
    val maxV = bars.maxOf { it.value }
    val top = niceTop(max(maxV, average ?: 0f))
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = palette.muted)
    val valueStyle = MaterialTheme.typography.labelSmall.copy(color = palette.ink, fontWeight = FontWeight.SemiBold)
    val maxIndex = bars.indices.maxByOrNull { bars[it].value }?.takeIf { bars[it].value > 0f }
    val hint = stringResource(R.string.chart_hint)

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val w = constraints.maxWidth.toFloat()
        val left = with(density) { 46.dp.toPx() }
        val ph = with(density) { plotHeight.toPx() }
        val slot = (w - left) / bars.size
        val barW = min(with(density) { 24.dp.toPx() }, slot * 0.62f).coerceAtLeast(with(density) { 2.dp.toPx() })
        val r = min(with(density) { 4.dp.toPx() }, barW / 2f)

        Column {
            // Підказка (фіксована висота — без стрибків розмітки)
            Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.CenterStart) {
                val i = selected
                if (i != null) {
                    val cx = left + slot * i + slot / 2f
                    Surface(
                        color = MaterialTheme.colorScheme.inverseSurface,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.layout { m, c ->
                            val p = m.measure(c.copy(minWidth = 0))
                            val x = (cx - p.width / 2f).roundToInt().coerceIn(0, max(0, c.maxWidth - p.width))
                            layout(c.maxWidth, p.height) { p.place(x, 0) }
                        },
                    ) {
                        Text(
                            bars[i].detail,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.inverseOnSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                } else {
                    Text(hint, style = MaterialTheme.typography.labelSmall, color = palette.muted)
                }
            }
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(plotHeight + 24.dp)
                    .semantics { contentDescription = description }
                    .pointerInput(bars, w) {
                        detectTapGestures { o ->
                            val i = ((o.x - left) / slot).toInt()
                            selected = if (i in bars.indices && !bars[i].future && selected != i) i else null
                        }
                    },
            ) {
                val base = ph
                // Сітка й підписи осі Y: 0, половина, верх
                for (k in 0..2) {
                    val v = top * k / 2f
                    val y = base - ph * (v / top)
                    drawLine(if (k == 0) palette.axis else palette.grid, Offset(left, y), Offset(size.width, y), strokeWidth = 1f)
                    val lab = tm.measure(Fmt.axis(v), labelStyle)
                    drawText(lab, topLeft = Offset(left - lab.size.width - 8.dp.toPx(), y - lab.size.height / 2f))
                }
                bars.forEachIndexed { i, b ->
                    if (b.value <= 0f || b.future) return@forEachIndexed
                    val h = max(ph * (b.value / top) * grow.value, 2f)
                    val x = left + slot * i + (slot - barW) / 2f
                    val c = if (selected == null || selected == i) palette.bar else palette.bar.copy(alpha = 0.38f)
                    drawBar(c, x, base - h, x + barW, base, min(r, h))
                }
                // Середнє — тонка суцільна лінія з підписом
                if (average != null && average > 0f) {
                    val y = base - ph * (average / top)
                    drawLine(palette.ink.copy(alpha = 0.5f), Offset(left, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                    if (averageLabel.isNotEmpty()) {
                        val lab = tm.measure(averageLabel, labelStyle)
                        drawText(lab, topLeft = Offset(size.width - lab.size.width, y - lab.size.height - 2.dp.toPx()))
                    }
                }
                // Підпис лише найбільшого стовпця
                if (selected == null && maxIndex != null) {
                    val b = bars[maxIndex]
                    val h = ph * (b.value / top) * grow.value
                    val lab = tm.measure(Fmt.duration((b.value * 60_000).toLong()), valueStyle)
                    val cx = left + slot * maxIndex + slot / 2f
                    drawText(
                        lab,
                        topLeft = Offset(
                            (cx - lab.size.width / 2f).coerceIn(left, size.width - lab.size.width),
                            base - h - lab.size.height - 3.dp.toPx(),
                        ),
                    )
                }
                // Підписи під стовпцями не мають злипатися (довгі назви місяців у деяких мовах):
                // спершу трохи зменшуємо шрифт, а якщо й цього мало — показуємо кожен другий
                val room = slot - 3.dp.toPx()
                val widest = bars.maxOfOrNull { if (it.label.isEmpty()) 0 else tm.measure(it.label, labelStyle).size.width } ?: 0
                // Графіки з рідкими підписами (години 00/06/12/18) не чіпаємо — там і так просторо
                val dense = bars.none { it.label.isEmpty() }
                val fit = if (dense && widest > 0) (room / widest).coerceAtMost(1f) else 1f
                val step = if (fit >= 0.78f) 1 else 2
                val style = if (step == 1 && fit < 1f) labelStyle.copy(fontSize = labelStyle.fontSize * fit) else labelStyle
                bars.forEachIndexed { i, b ->
                    // Через один, але так, щоб останній (поточний) стовпчик завжди мав підпис
                    if (b.label.isEmpty() || (bars.lastIndex - i) % step != 0) return@forEachIndexed
                    val lab = tm.measure(b.label, style)
                    val cx = left + slot * i + slot / 2f
                    drawText(lab, topLeft = Offset(cx - lab.size.width / 2f, base + 6.dp.toPx()))
                }
            }
        }
    }
}

fun heatLevel(minutes: Float) = when {
    minutes <= 0f -> 0
    minutes <= 15f -> 1
    minutes <= 30f -> 2
    minutes <= 60f -> 3
    else -> 4
}

/** Календар читання: тижні — стовпці, дні тижня — рядки, колір — хвилини за день. */
@Composable
fun CalendarHeatmap(days: List<CalendarDay>, weeks: Int, palette: ChartPalette, modifier: Modifier = Modifier) {
    val tm = rememberTextMeasurer()
    val density = LocalDensity.current
    var selected by remember(days) { mutableStateOf<CalendarDay?>(null) }
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = palette.muted)
    val description = stringResource(R.string.calendar_description, weeks)
    val weekdayLabels = remember(Fmt.weekdayShort(DayOfWeek.MONDAY)) {
        listOf(0 to DayOfWeek.MONDAY, 2 to DayOfWeek.WEDNESDAY, 4 to DayOfWeek.FRIDAY, 6 to DayOfWeek.SUNDAY)
            .map { (row, d) -> row to Fmt.weekdayShort(d) }
    }

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val w = constraints.maxWidth.toFloat()
        val leftW = with(density) { 26.dp.toPx() }
        val topH = with(density) { 18.dp.toPx() }
        val gap = with(density) { 3.dp.toPx() }
        val cell = ((w - leftW - gap * (weeks - 1)) / weeks).coerceAtMost(with(density) { 20.dp.toPx() })
        val heightPx = topH + cell * 7 + gap * 6
        Column {
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(with(density) { heightPx.toDp() })
                    .semantics { contentDescription = description }
                    .pointerInput(days, cell) {
                        detectTapGestures { o ->
                            val col = ((o.x - leftW) / (cell + gap)).toInt()
                            val row = ((o.y - topH) / (cell + gap)).toInt()
                            val d = if (col in 0 until weeks && row in 0..6 && o.x >= leftW && o.y >= topH) days.getOrNull(col * 7 + row) else null
                            selected = if (d != null && !d.future && selected !== d) d else null
                        }
                    },
            ) {
                var lastMonth = -1
                var lastLabelEnd = -1f
                for (wk in 0 until weeks) {
                    val m = days[wk * 7].date.monthValue
                    if (m != lastMonth) {
                        val x = leftW + wk * (cell + gap)
                        val lab = tm.measure(Fmt.monthShort(m), labelStyle)
                        if (x > lastLabelEnd + 4f && x + lab.size.width <= size.width) {
                            drawText(lab, topLeft = Offset(x, 0f))
                            lastLabelEnd = x + lab.size.width
                        }
                        lastMonth = m
                    }
                }
                for ((row, text) in weekdayLabels) {
                    val lab = tm.measure(text, labelStyle)
                    drawText(lab, topLeft = Offset(0f, topH + row * (cell + gap) + (cell - lab.size.height) / 2f))
                }
                val cr = CornerRadius(3.dp.toPx())
                days.forEachIndexed { i, d ->
                    if (d.future) return@forEachIndexed
                    val x = leftW + (i / 7) * (cell + gap)
                    val y = topH + (i % 7) * (cell + gap)
                    drawRoundRect(palette.ramp[heatLevel(d.minutes)], Offset(x, y), Size(cell, cell), cr)
                    if (selected === d) {
                        drawRoundRect(
                            palette.ink, Offset(x - 1.5f, y - 1.5f), Size(cell + 3f, cell + 3f),
                            CornerRadius(4.dp.toPx()), style = Stroke(2.dp.toPx()),
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val s = selected
                Text(
                    if (s == null) stringResource(R.string.calendar_hint) else "${Fmt.weekdayDate(s.date)} · " +
                        if (s.minutes > 0f) Fmt.duration((s.minutes * 60_000).toLong()) else stringResource(R.string.no_reading),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (s == null) palette.muted else palette.ink,
                    modifier = Modifier.weight(1f),
                )
                Text(stringResource(R.string.legend_less) + " ", style = MaterialTheme.typography.labelSmall, color = palette.muted)
                palette.ramp.forEach { c ->
                    Box(Modifier.padding(horizontal = 1.5.dp).size(10.dp).clip(RoundedCornerShape(2.dp)).background(c))
                }
                Text(" " + stringResource(R.string.legend_more), style = MaterialTheme.typography.labelSmall, color = palette.muted)
            }
        }
    }
}

/** Рейтинг книг за часом читання: горизонтальні смуги одного кольору, найбільша — перша. */
@Composable
fun BookBars(books: List<BookTime>, palette: ChartPalette) {
    val maxMs = books.maxOfOrNull { it.ms }?.coerceAtLeast(1) ?: 1
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        books.forEach { b ->
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        b.title.ifBlank { stringResource(R.string.untitled) }, style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(Fmt.duration(b.ms), style = MaterialTheme.typography.labelLarge, color = palette.ink)
                }
                Spacer(Modifier.height(5.dp))
                Canvas(Modifier.fillMaxWidth().height(8.dp)) {
                    val frac = (b.ms.toFloat() / maxMs).coerceIn(0.015f, 1f)
                    val bw = size.width * frac
                    drawBar(palette.bar, 0f, 0f, bw, size.height, min(4.dp.toPx(), bw / 2f), horizontal = true)
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    pluralStringResource(R.plurals.sessions, b.sessions, b.sessions),
                    style = MaterialTheme.typography.labelSmall, color = palette.muted,
                )
            }
        }
    }
}

/** Міні-графік на 7 днів: дні — приглушені, сьогодні — акцентом. */
@Composable
fun SparkBars(values: List<Float>, accent: Color, muted: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        if (values.isEmpty()) return@Canvas
        val maxV = values.maxOrNull()?.coerceAtLeast(1f) ?: 1f
        val slot = size.width / values.size
        val bw = min(slot * 0.55f, 8.dp.toPx())
        val r = min(2.dp.toPx(), bw / 2f)
        values.forEachIndexed { i, v ->
            val h = if (v <= 0f) 2.dp.toPx() else max(size.height * (v / maxV), 3.dp.toPx())
            val x = slot * i + (slot - bw) / 2f
            val c = if (i == values.lastIndex) accent else muted
            drawBar(c, x, size.height - h, x + bw, size.height, min(r, h))
        }
    }
}
