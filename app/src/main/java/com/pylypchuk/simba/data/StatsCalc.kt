package com.pylypchuk.simba.data

import android.icu.text.DateIntervalFormat
import android.icu.util.DateInterval
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import android.text.format.DateFormat
import androidx.annotation.StringRes
import com.pylypchuk.simba.L
import com.pylypchuk.simba.R
import java.time.Month
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToLong

enum class StatsPeriod(
    @StringRes val label: Int,
    @StringRes val per: Int,
    @StringRes val compare: Int,
    @StringRes val first: Int,
) {
    WEEK(R.string.period_week, R.string.per_week, R.string.compare_week, R.string.first_week),
    MONTH(R.string.period_month, R.string.per_month, R.string.compare_month, R.string.first_month),
    YEAR(R.string.period_year, R.string.per_year, R.string.compare_year, R.string.first_year),
}

/** Стовпчик графіка: [value] — хвилини. */
class ChartBar(val label: String, val value: Float, val detail: String, val future: Boolean = false)

class BookTime(val bookId: String, val title: String, val ms: Long, val sessions: Int)

class CalendarDay(val date: LocalDate, val minutes: Float, val future: Boolean)

class StatsData(
    val period: StatsPeriod,
    val periodTitle: String,
    val totalMs: Long,
    val prevTotalMs: Long,
    val sessions: Int,
    val avgSessionMs: Long,
    val longestMs: Long,
    val pages: Int,
    val streak: Int,
    val bestStreak: Int,
    val bars: List<ChartBar>,
    val dailyAverageMin: Float,
    val hours: List<ChartBar>,
    val books: List<BookTime>,
    val calendar: List<CalendarDay>,
    val calendarWeeks: Int,
    val log: List<ReadingSession>,
)

/** Форматування тривалостей і дат мовою інтерфейсу. */
object Fmt {
    private val locale: Locale get() = L.locale

    private fun pattern(skeleton: String): DateTimeFormatter =
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)

    private fun String.cap() = replaceFirstChar { it.titlecase(locale) }

    fun weekdayShort(d: DayOfWeek): String = d.getDisplayName(TextStyle.SHORT_STANDALONE, locale).trimEnd('.').cap()
    fun monthShort(m: Int): String = Month.of(m).getDisplayName(TextStyle.SHORT_STANDALONE, locale).trimEnd('.').cap()
    fun monthFull(m: Int): String = Month.of(m).getDisplayName(TextStyle.FULL_STANDALONE, locale).cap()

    /** "2 год 05 хв", "45 хв", "<1 хв" — мовою інтерфейсу */
    fun duration(ms: Long): String {
        val m = (ms / 60_000.0).roundToLong()
        if (ms in 1 until 30_000) return L.s(R.string.dur_lt1)
        if (m < 60) return L.s(R.string.dur_min, m)
        val h = m / 60
        val r = m % 60
        return if (r == 0L) L.s(R.string.dur_h, h) else L.s(R.string.dur_h_min, h, r)
    }

    /** Підпис осі: 0 / 30 хв / 1 год / 1,5 год */
    fun axis(minutes: Float): String {
        val m = minutes.roundToLong()
        return when {
            m == 0L -> "0"
            m < 60 -> L.s(R.string.dur_min, m)
            m % 60 == 0L -> L.s(R.string.dur_h, m / 60)
            else -> String.format(locale, L.s(R.string.dur_h_frac), m / 60.0)
        }
    }

    fun dayMonth(d: LocalDate): String = pattern("dMMMM").format(d)

    /** Діапазон днів за правилами мови: "24–30 листопада", "November 24 – 30", "24.–30. November". */
    fun dayRange(from: LocalDate, to: LocalDate): String {
        val zone = ZoneId.systemDefault()
        val interval = DateInterval(
            from.atTime(12, 0).atZone(zone).toInstant().toEpochMilli(),
            to.atTime(12, 0).atZone(zone).toInstant().toEpochMilli(),
        )
        return DateIntervalFormat.getInstance("MMMMd", locale).format(interval)
    }
    fun weekdayDate(d: LocalDate): String = pattern("EEEEdMMMM").format(d).cap()
    fun shortDate(ms: Long): String = pattern("dMMMyyyy").format(StatsCalc.date(ms))

    /** Коротко для рядка списку: «Сьогодні», «Вчора», «пн, 14 груд.» або з роком, якщо не цього року. */
    fun compactDay(d: LocalDate, today: LocalDate): String = when (d) {
        today -> L.s(R.string.today)
        today.minusDays(1) -> L.s(R.string.yesterday)
        else -> pattern(if (d.year == today.year) "EEEdMMM" else "dMMMyyyy").format(d).cap()
    }

    fun dayTitle(d: LocalDate, today: LocalDate): String = when (d) {
        today -> L.s(R.string.today)
        today.minusDays(1) -> L.s(R.string.yesterday)
        else -> weekdayDate(d)
    }

    fun sessionsWord(n: Int): String = L.p(R.plurals.sessions, n)
    fun daysWord(n: Int): String = L.p(R.plurals.days, n)
}

object StatsCalc {
    private val zone: ZoneId get() = ZoneId.systemDefault()
    fun date(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
    private fun startOf(d: LocalDate): Long = d.atStartOfDay(zone).toInstant().toEpochMilli()
    private fun nextHour(ms: Long): Long =
        Instant.ofEpochMilli(ms).atZone(zone).truncatedTo(ChronoUnit.HOURS).plusHours(1).toInstant().toEpochMilli()

    /**
     * Розкладає активний час сесії по відрізках (дні, години), пропорційно до тривалості.
     * Сесія, що перетнула північ, правильно ділиться між двома днями.
     */
    private inline fun spread(s: ReadingSession, from: Long, to: Long, boundary: (Long) -> Long, add: (Long, Double) -> Unit) {
        val span = (s.end - s.start).coerceAtLeast(1)
        val f = s.activeMs.toDouble() / span
        var t = maxOf(s.start, from)
        val end = min(s.end, to)
        while (t < end) {
            val e = min(boundary(t), end)
            if (e <= t) break
            add(t, (e - t) * f)
            t = e
        }
    }

    /** Активний час по днях за весь журнал (для серій і календаря). */
    fun daily(sessions: List<ReadingSession>): Map<LocalDate, Double> {
        val map = HashMap<LocalDate, Double>()
        for (s in sessions) {
            spread(s, Long.MIN_VALUE, Long.MAX_VALUE, { t -> startOf(date(t).plusDays(1)) }) { t, ms ->
                map.merge(date(t), ms) { a, b -> a + b }
            }
        }
        return map
    }

    fun compute(all: List<ReadingSession>, period: StatsPeriod, today: LocalDate = LocalDate.now(zone)): StatsData {
        val (from, to, prevFrom) = when (period) {
            StatsPeriod.WEEK -> {
                val mon = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                Triple(mon, mon.plusDays(7), mon.minusDays(7))
            }

            StatsPeriod.MONTH -> {
                val first = today.withDayOfMonth(1)
                Triple(first, first.plusMonths(1), first.minusMonths(1))
            }

            StatsPeriod.YEAR -> {
                val first = today.withDayOfYear(1)
                Triple(first, first.plusYears(1), first.minusYears(1))
            }
        }
        val fromMs = startOf(from)
        val toMs = startOf(to)
        val prevMs = startOf(prevFrom)

        val daily = daily(all)
        fun dayMs(d: LocalDate) = daily[d] ?: 0.0
        val sessionsByDay = all.groupBy { date(it.start) }

        val total = generateSequence(from) { it.plusDays(1) }.takeWhile { it < to }.sumOf { dayMs(it) }
        val prevTotal = generateSequence(prevFrom) { it.plusDays(1) }.takeWhile { it < from }.sumOf { dayMs(it) }
        val inPeriod = all.filter { it.start in fromMs until toMs }

        // ---- Стовпчики за період ----
        val bars = ArrayList<ChartBar>()
        when (period) {
            StatsPeriod.WEEK, StatsPeriod.MONTH -> {
                var d = from
                var i = 0
                while (d < to) {
                    val ms = dayMs(d).toLong()
                    val n = sessionsByDay[d]?.size ?: 0
                    val label = if (period == StatsPeriod.WEEK) Fmt.weekdayShort(d.dayOfWeek)
                    else if (d.dayOfMonth == 1 || d.dayOfMonth % 5 == 0) "${d.dayOfMonth}" else ""
                    val detail = Fmt.weekdayDate(d) + "\n" +
                        (if (ms > 0) "${Fmt.duration(ms)} · ${Fmt.sessionsWord(n)}" else L.s(R.string.no_reading))
                    bars.add(ChartBar(label, (ms / 60_000.0).toFloat(), detail, future = d > today))
                    d = d.plusDays(1); i++
                }
            }

            StatsPeriod.YEAR -> {
                for (m in 0 until 12) {
                    val first = from.plusMonths(m.toLong())
                    val next = first.plusMonths(1)
                    val ms = generateSequence(first) { it.plusDays(1) }.takeWhile { it < next }.sumOf { dayMs(it) }.toLong()
                    val n = inPeriod.count { date(it.start).monthValue == m + 1 }
                    val detail = "${Fmt.monthFull(m + 1)} ${first.year}\n" +
                        (if (ms > 0) "${Fmt.duration(ms)} · ${Fmt.sessionsWord(n)}" else L.s(R.string.no_reading))
                    bars.add(ChartBar(Fmt.monthShort(m + 1), (ms / 60_000.0).toFloat(), detail, future = first > today))
                }
            }
        }
        val elapsed = bars.filter { !it.future }
        val dailyAvg = if (period == StatsPeriod.YEAR) {
            val days = (minOf(today, to.minusDays(1)).toEpochDay() - from.toEpochDay() + 1).coerceAtLeast(1)
            (total / 60_000.0 / days).toFloat()
        } else if (elapsed.isEmpty()) 0f else elapsed.sumOf { it.value.toDouble() }.toFloat() / elapsed.size

        // ---- Години доби ----
        val hourMs = DoubleArray(24)
        for (s in all) {
            if (s.end < fromMs || s.start >= toMs) continue
            spread(s, fromMs, toMs, { t -> nextHour(t) }) { t, ms ->
                hourMs[Instant.ofEpochMilli(t).atZone(zone).hour] += ms
            }
        }
        val hours = (0 until 24).map { h ->
            val ms = hourMs[h].toLong()
            val label = if (h % 6 == 0) h.toString().padStart(2, '0') else ""
            ChartBar(
                label, (ms / 60_000.0).toFloat(),
                "${h.toString().padStart(2, '0')}:00–${((h + 1) % 24).toString().padStart(2, '0')}:00\n" +
                    if (ms > 0) "${Fmt.duration(ms)} · ${L.s(period.per)}" else L.s(R.string.no_reading),
            )
        }

        // ---- Книги ----
        val books = inPeriod.groupBy { it.bookId }.map { (id, list) ->
            BookTime(id, list.maxByOrNull { it.start }?.bookTitle.orEmpty(), list.sumOf { it.activeMs }, list.size)
        }.sortedByDescending { it.ms }.take(6)

        // ---- Серії днів ----
        val minDay = 60_000.0
        var streak = 0
        var d = if (dayMs(today) >= minDay) today else today.minusDays(1)
        while (dayMs(d) >= minDay) {
            streak++; d = d.minusDays(1)
        }
        var best = 0
        var run = 0
        var prev: LocalDate? = null
        for (day in daily.filterValues { it >= minDay }.keys.sorted()) {
            run = if (prev != null && day == prev.plusDays(1)) run + 1 else 1
            best = maxOf(best, run)
            prev = day
        }

        // ---- Календар: останні 18 тижнів ----
        val weeks = 18
        val end = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
        val start = end.minusDays(weeks * 7L - 1)
        val calendar = (0 until weeks * 7).map { i ->
            val day = start.plusDays(i.toLong())
            CalendarDay(day, (dayMs(day) / 60_000.0).toFloat(), day > today)
        }

        val title = when (period) {
            StatsPeriod.WEEK -> Fmt.dayRange(from, to.minusDays(1))

            StatsPeriod.MONTH -> "${Fmt.monthFull(from.monthValue)} ${from.year}"
            StatsPeriod.YEAR -> "${from.year}"
        }

        return StatsData(
            period = period,
            periodTitle = title,
            totalMs = total.toLong(),
            prevTotalMs = prevTotal.toLong(),
            sessions = inPeriod.size,
            avgSessionMs = if (inPeriod.isEmpty()) 0 else inPeriod.sumOf { it.activeMs } / inPeriod.size,
            longestMs = inPeriod.maxOfOrNull { it.activeMs } ?: 0,
            pages = inPeriod.sumOf { it.pages },
            streak = streak,
            bestStreak = maxOf(best, streak),
            bars = bars,
            dailyAverageMin = dailyAvg,
            hours = hours,
            books = books,
            calendar = calendar,
            calendarWeeks = weeks,
            log = inPeriod.sortedByDescending { it.start },
        )
    }

    /** Хвилини за останні 7 днів (для міні-графіка в бібліотеці), останній — сьогодні. */
    fun last7Days(all: List<ReadingSession>, today: LocalDate = LocalDate.now(zone)): List<Float> {
        val daily = daily(all)
        return (6 downTo 0).map { ((daily[today.minusDays(it.toLong())] ?: 0.0) / 60_000.0).toFloat() }
    }

    fun thisWeekMs(all: List<ReadingSession>, today: LocalDate = LocalDate.now(zone)): Long {
        val daily = daily(all)
        val mon = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return (0 until 7).sumOf { daily[mon.plusDays(it.toLong())] ?: 0.0 }.toLong()
    }
}
