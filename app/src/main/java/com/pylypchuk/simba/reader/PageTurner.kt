package com.pylypchuk.simba.reader

import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.core.graphics.PathParser
import com.pylypchuk.simba.book.BookContent
import com.pylypchuk.simba.data.ReaderSettings
import com.pylypchuk.simba.data.TurnStyle
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh
import android.graphics.Canvas as ACanvas
import android.graphics.Color as AColor

// ---------------------------------------------------------------------------------------------
// Повна сторінка: шапка з назвою розділу, текст, підвал (час, заряд, номер сторінки, відсоток)
// ---------------------------------------------------------------------------------------------

/** Розмітка всієї сторінки на екрані (у пікселях). */
data class PageFrame(
    val width: Int,
    val height: Int,
    val contentLeft: Float,
    val contentTop: Float,
    val headerH: Float,
    val footerH: Float,
    val bottomInset: Float,
    val headerPad: Float,
    val footerPad: Float,
    val showStatus: Boolean,
    val bg: Int,
    val fg: Int,
    val heading: Int,
    val density: Float,
    val statusPx: Float,
)

data class StatusInfo(val time: String, val battery: Int, val sleep: String?)

/** Малює сторінку цілком — і на екран, і в зображення для анімації гортання. */
class FullPageRenderer(
    private val controller: ReaderController,
    private val pag: Pagination,
    private val book: BookContent,
) {
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val quotePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val selectionPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val status = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val statusMedium = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ribbon: Path = PathParser.createPathFromPathData("M17,3H7c-1.1,0 -1.99,0.9 -1.99,2L5,21l7,-3 7,3V5c0,-1.1 -0.9,-2 -2,-2z")
    private val moon = Path()
    private val moonCut = Path()

    /** Довантажує зображення сторінки; true — якщо щось додалося. */
    suspend fun ensureImages(i: Int): Boolean {
        var loaded = false
        for (img in pag.pages.getOrNull(i)?.images.orEmpty()) {
            if (controller.cachedBitmap(img.src) == null && controller.loadBitmap(img.src, img.rect.width().toInt()) != null) loaded = true
        }
        return loaded
    }

    fun draw(c: ACanvas, i: Int, f: PageFrame, info: StatusInfo, quotes: List<SelRange>, selection: SelRange?) {
        val page = pag.pages.getOrNull(i) ?: return
        c.drawColor(f.bg)
        if (f.showStatus) drawHeader(c, i, f)

        c.save()
        c.translate(f.contentLeft, f.contentTop)
        pag.applyColors(f.fg, f.heading)
        quotePaint.color = withAlpha(f.heading, 0.16f)
        selectionPaint.color = withAlpha(f.heading, 0.34f)
        val ranges = ArrayList<Pair<SelRange, Paint>>(quotes.size + 1)
        for (q in quotes) if (pag.rangeOnPage(i, q)) ranges.add(q to quotePaint)
        selection?.takeIf { pag.rangeOnPage(i, it) }?.let { ranges.add(it to selectionPaint) }
        drawRanges(c, page, ranges, path)
        for (t in page.texts) {
            val top = t.layout.getLineTop(t.first).toFloat()
            val bottom = t.layout.getLineBottom(t.last).toFloat()
            c.save()
            c.translate(t.x, t.y - top)
            c.clipRect(-200f, top, t.layout.width + 200f, bottom)
            t.layout.draw(c)
            c.restore()
        }
        for (img in page.images) {
            controller.cachedBitmap(img.src)?.let { c.drawBitmap(it, null, img.rect, bitmapPaint) }
        }
        c.restore()

        if (controller.isBookmarked(i)) {
            val s = 22f * f.density
            c.save()
            c.translate(f.width - 14f * f.density - s, f.headerH)
            c.scale(s / 24f, s / 24f)
            iconPaint.color = f.heading
            c.drawPath(ribbon, iconPaint)
            c.restore()
        }
        if (f.showStatus) drawFooter(c, i, f, info)
    }

    private fun drawHeader(c: ACanvas, i: Int, f: PageFrame) {
        val title = book.chapters.getOrNull(pag.chapterOf(i))?.title.orEmpty()
        if (title.isBlank()) return
        status.textSize = f.statusPx
        status.color = withAlpha(f.fg, 0.5f)
        val avail = f.width - 2 * f.headerPad
        val text = TextUtils.ellipsize(title, status, avail, TextUtils.TruncateAt.END).toString()
        val fm = status.fontMetrics
        // Рядок висотою 24sp притиснутий до низу шапки, текст по центру рядка
        val cy = f.headerH - f.statusPx
        val baseline = cy - (fm.ascent + fm.descent) / 2f
        c.drawText(text, (f.width - status.measureText(text)) / 2f, baseline, status)
    }

    private fun drawFooter(c: ACanvas, i: Int, f: PageFrame, info: StatusInfo) {
        val color = withAlpha(f.fg, 0.5f)
        status.textSize = f.statusPx
        status.color = color
        statusMedium.textSize = f.statusPx
        statusMedium.color = color
        val fm = status.fontMetrics
        val top = f.height - f.footerH
        val cy = (top + f.height - f.bottomInset) / 2f
        val baseline = cy - (fm.ascent + fm.descent) / 2f
        var x = f.footerPad
        val left = if (info.battery >= 0) "${info.time}   ${info.battery}%" else info.time
        c.drawText(left, x, baseline, status)
        x += status.measureText(left)
        if (info.sleep != null) {
            x += 8f * f.density
            val r = 5f * f.density
            moon.reset(); moonCut.reset()
            moon.addCircle(x + r, cy, r, Path.Direction.CW)
            moonCut.addCircle(x + r * 1.55f, cy - r * 0.45f, r * 0.85f, Path.Direction.CW)
            moon.op(moonCut, Path.Op.DIFFERENCE)
            iconPaint.color = color
            c.drawPath(moon, iconPaint)
            x += 2 * r
            val s = " ${info.sleep}"
            c.drawText(s, x, baseline, status)
            x += status.measureText(s)
        }
        val count = pag.pages.size
        val pct = if (count <= 1) 100 else (i * 100f / (count - 1)).roundToInt()
        val right = "$pct%"
        val rightW = status.measureText(right)
        val rightX = f.width - f.footerPad - rightW
        c.drawText(right, rightX, baseline, status)
        val center = "${i + 1} / $count"
        val cw = statusMedium.measureText(center)
        c.drawText(center, (x + rightX) / 2f - cw / 2f, baseline, statusMedium)
    }

    private fun withAlpha(color: Int, a: Float): Int =
        AColor.argb((AColor.alpha(color) * a).roundToInt(), AColor.red(color), AColor.green(color), AColor.blue(color))
}

/** Невеликий кеш готових зображень сторінок (поточна й сусідні). */
private class PageBitmaps(private val max: Int = 4) {
    private val map = LinkedHashMap<Int, Bitmap>(8, 0.75f, true)
    private var key: Any? = null

    fun reset(k: Any) {
        if (k != key) {
            key = k
            map.clear()
        }
    }

    fun get(i: Int): Bitmap? = map[i]
    fun remove(i: Int) {
        map.remove(i)
    }

    fun put(i: Int, b: Bitmap) {
        map[i] = b
        while (map.size > max) map.remove(map.keys.first())
    }
}

/**
 * Один перегорт: звідки й куди, висота, за яку взялися, і стан анімації.
 * end — куди сторінка рухається: 1 — перегорнути, 0 — повернути на місце.
 */
private class Turn(val dir: Int, val from: Int, val to: Int, val gy: Float) {
    var progress by mutableFloatStateOf(0f)
    var fingerY by mutableFloatStateOf(gy)
    /** Швидкість (прогрес за секунду): сторінку, розвернуту на льоту, рух підхоплює без ривка. */
    var velocity = 0f
    var end = 0f
    var job: Job? = null

    val animating get() = job?.isActive == true

    /** Сторінка в русі прямує ліворуч, на прочитану стопку: уперед — перегортається, назад — вертається туди ж. */
    val leftward get() = (dir > 0) == (end >= 1f)
}

/**
 * Режим "Гортання" з анімацією: книжковий загин сторінки (як у паперовій книзі),
 * накладання, згасання або миттєва зміна. Сторінку можна тягнути пальцем за будь-яке місце —
 * загин іде від краю, а кут нахилу повторює рух пальця.
 */
@Composable
fun PageTurner(
    controller: ReaderController,
    pag: Pagination,
    book: BookContent,
    settings: ReaderSettings,
    bg: Int,
    fg: Int,
    heading: Int,
    headerH: Float,
    footerH: Float,
    bottomInset: Float,
    mh: Float,
    mv: Float,
    nav: ReaderNav,
    selection: SelRange?,
    onTap: (Float) -> Unit,
    onLongPress: (Int, Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val count = pag.pages.size
    var size by remember { mutableStateOf(IntSize.Zero) }
    val (time, battery) = rememberClockAndBattery()
    val info = StatusInfo(time, battery, if (settings.sleepMinutes > 0) sleepLabel(settings.sleepMinutes) else null)
    val frame = PageFrame(
        width = size.width,
        height = size.height,
        contentLeft = mh,
        contentTop = headerH + mv,
        headerH = headerH,
        footerH = footerH,
        bottomInset = bottomInset,
        headerPad = (settings.marginH + 8f) * density.density,
        footerPad = (settings.marginH + 4f) * density.density,
        showStatus = settings.showStatus,
        bg = bg,
        fg = fg,
        heading = heading,
        density = density.density,
        statusPx = with(density) { 12f * fontScale * this.density },
    )
    val renderer = remember(pag, book) { FullPageRenderer(controller, pag, book) }
    val curl = remember { CurlRenderer() }
    val flat = remember { FlatTurns() }
    val cache = remember { PageBitmaps() }
    val quoteRanges = remember(controller.quotes) { controller.quotes.map { SelRange(it.start, it.end) } }
    val renderKey = listOf(pag, frame, quoteRanges, controller.bookmarks, info)
    cache.reset(renderKey)

    val style by rememberUpdatedState(settings.turnStyle)
    val speed by rememberUpdatedState(settings.turnSpeed.factor)
    val enabled by rememberUpdatedState(selection == null)
    val frameNow by rememberUpdatedState(frame)
    val infoNow by rememberUpdatedState(info)
    val quotesNow by rememberUpdatedState(quoteRanges)
    val tap by rememberUpdatedState(onTap)
    val longPress by rememberUpdatedState(onLongPress)

    // Перегорт під пальцем (або останній, що ще анімується)
    var turn by remember { mutableStateOf<Turn?>(null) }
    // Попередній перегорт, що довершується сам: наступну сторінку почали гортати, не чекаючи кінця анімації
    var leaving by remember { mutableStateOf<Turn?>(null) }
    var tick by remember { mutableIntStateOf(0) }

    fun bitmap(i: Int): Bitmap {
        cache.get(i)?.let { return it }
        val f = frameNow
        val b = Bitmap.createBitmap(f.width.coerceAtLeast(1), f.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        renderer.draw(ACanvas(b), i, f, infoNow, quotesNow, null)
        b.prepareToDraw()
        cache.put(i, b)
        return b
    }

    /** Сторінка лягла на місце. Перегорт, що довершувався сам, свою сторінку вже відкрив (див. [release]). */
    fun commit(t: Turn) {
        t.job = null
        if (t === leaving) {
            leaving = null
            return
        }
        if (t !== turn) return
        if (t.end >= 1f) controller.onPageChanged(t.to)
        turn = null
        // Сторінка лягла праворуч цілою й закрила собою попередню, що туди ж поверталася
        val l = leaving
        if (l != null && t.end >= 1f && !l.leftward) {
            l.job?.cancel()
            commit(l)
        }
    }

    /** Довершує перегорт миттєво. */
    fun finish(t: Turn?) {
        if (t == null) return
        t.job?.cancel()
        commit(t)
    }

    fun finishAll() {
        finish(leaving)
        finish(turn)
    }

    /**
     * Перегорт ще анімується, а вже гортають далі в той самий бік: він довершується сам, його сторінка
     * вважається відкритою, і наступну гортають з неї. Ще давніший перегорт, якщо є, довершується одразу.
     */
    fun release(t: Turn) {
        finish(leaving)
        turn = null
        if (t.end >= 1f) controller.onPageChanged(t.to)
        leaving = t
    }

    /** Автогортання (дотик, кнопки гучності): плавний розгін і гальмування; кут піднімається й опускається. */
    fun animateTo(t: Turn, end: Float, durationMs: Int, easing: Easing) {
        t.job?.cancel()
        t.end = end
        val startP = t.progress
        val h = frameNow.height.toFloat()
        t.job = scope.launch {
            animate(0f, 1f, animationSpec = tween(durationMs, easing = easing)) { v, vel ->
                t.progress = startP + (end - startP) * v
                t.velocity = (end - startP) * vel
                t.fingerY = t.gy - h * 0.12f * sin(PI.toFloat() * t.progress)
            }
            commit(t)
        }
    }

    /**
     * Сторінку відпустили: рух продовжується з тією ж швидкістю, що й палець (пружина без відскоку,
     * стартова швидкість — швидкість пальця), тож у мить відпускання немає ривка. Пружина тягне трохи
     * далі за кінець: сторінка не сповільнюється до повзання біля краю, а з розгону лягає на місце, і
     * на цьому анімація закінчується. Кут загину вирівнюється разом із рухом.
     */
    fun settle(t: Turn, end: Float, velocity: Float) {
        t.job?.cancel()
        t.end = end
        val startP = t.progress
        val startY = t.fingerY
        val omega = SETTLE_OMEGA / speed
        val goal = if (end >= 1f) end + SETTLE_PAST else end - SETTLE_PAST_BACK
        // Пружина з критичним згасанням: x(s) = (x0 + c·s)·e^(−ωs), де x — відстань до мети
        val x0 = startP - goal
        val c = velocity + omega * x0
        t.job = scope.launch {
            var start = -1L
            while (true) {
                val now = withFrameNanos { it }
                if (start < 0L) start = now
                val s = (now - start) / 1e9f
                val e = exp(-omega * s)
                var p = goal + (x0 + c * s) * e
                val done = if (end >= 1f) p >= end else p <= end
                if (done) p = end
                t.progress = p.coerceIn(0f, 1f)
                t.velocity = (velocity - omega * c * s) * e
                val span = end - startP
                val frac = if (abs(span) < 1e-4f) 1f else ((p - startP) / span).coerceIn(0f, 1f)
                t.fingerY = startY + (t.gy - startY) * frac
                if (done) break
            }
            commit(t)
        }
    }

    fun autoTurn(dir: Int) {
        val busy = turn?.takeIf { it.animating }
        when {
            busy == null -> {
                finish(turn)
                leaving?.let { if (it.leftward != (dir > 0)) finish(it) }
            }
            // Сторінка ще летить у протилежний бік — розвертаємо її
            busy.leftward == (dir < 0) -> {
                settle(busy, if (busy.end >= 1f) 0f else 1f, busy.velocity)
                return
            }
            style == TurnStyle.CURL -> release(busy)
            else -> finishAll()
        }
        val from = controller.currentPage
        val to = from + dir
        if (to !in 0 until count) return
        if (style == TurnStyle.NONE || frameNow.width == 0) {
            controller.onPageChanged(to)
            return
        }
        bitmap(from)
        bitmap(to)
        val t = Turn(dir, from, to, gy = frameNow.height * 0.76f)
        turn = t
        val base = if (style == TurnStyle.CURL) 620f else 380f
        animateTo(t, 1f, (base * speed).toInt(), TurnEasing)
    }

    /** Малює перегорт. under = false — без сторінки під ним: на полотні вже інший перегорт, що лежить нижче. */
    fun drawTurn(nc: ACanvas, t: Turn, f: PageFrame, under: Boolean) {
        val fromB = bitmap(t.from)
        val toB = bitmap(t.to)
        val w = f.width.toFloat()
        val h = f.height.toFloat()
        val p = t.progress
        when (style) {
            TurnStyle.CURL -> {
                val travel = curlTravel(w)
                if (t.dir > 0) {
                    curl.draw(nc, fromB, toB.takeIf { under }, w, h, w, t.gy, w - p * travel, t.fingerY, w * CURL_RADIUS, f.bg, f.density)
                } else {
                    curl.draw(nc, toB, fromB.takeIf { under }, w, h, w, t.gy, w - (1f - p) * travel, t.fingerY, w * CURL_RADIUS, f.bg, f.density)
                }
            }
            TurnStyle.COVER -> flat.cover(nc, fromB, toB, t.dir, p, w, h, f.density)
            TurnStyle.FADE -> flat.fade(nc, fromB, toB, p)
            else -> nc.drawBitmap(fromB, 0f, 0f, null)
        }
    }

    SideEffect {
        nav.jump = { p ->
            finishAll()
            controller.onPageChanged(p.coerceIn(0, count - 1))
        }
        nav.step = { d -> autoTurn(d) }
    }

    // Заздалегідь готуємо зображення поточної й сусідніх сторінок, поки ніхто не гортає
    val cur = controller.currentPage
    val idle = turn == null && leaving == null
    LaunchedEffect(renderKey, cur, idle, size) {
        if (!idle || size.width == 0) return@LaunchedEffect
        for (i in intArrayOf(cur, cur + 1, cur - 1)) {
            if (i !in 0 until count) continue
            if (renderer.ensureImages(i)) cache.remove(i)
            if (cache.get(i) == null) {
                withFrameNanos { }
                bitmap(i)
                if (i == cur) tick++
            }
        }
    }

    Canvas(
        modifier
            .onSizeChanged { size = it }
            .pointerInput(pag) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!enabled) return@awaitEachGesture
                    // Анімацію, що ще йде, не обриваємо: що з нею робити, видно лише з напрямку руху
                    val vt = VelocityTracker()
                    vt.addPointerInputChange(down)
                    var over = Offset.Zero
                    val slop = awaitTouchSlopOrCancellation(down.id) { change, o ->
                        // Швидкий змах — це кілька подій, тож рахується й рух до порогу
                        vt.addPointerInputChange(change)
                        change.consume()
                        over = o
                    } ?: return@awaitEachGesture
                    val horizontal = abs(over.x) > abs(over.y) * 0.7f
                    val dir = if (over.x < 0f) 1 else -1
                    val f = frameNow
                    if (!horizontal || f.width == 0) {
                        drag(slop.id) { it.consume() }
                        return@awaitEachGesture
                    }
                    val w = f.width.toFloat()
                    val total = curlTravel(w)
                    val busy = turn?.takeIf { it.animating }
                    val t: Turn
                    val p0: Float
                    val fy0: Float
                    val ref: Offset
                    if (busy != null && busy.leftward == (dir < 0)) {
                        // Сторінка летить назустріч пальцю — палець її перехоплює й веде далі
                        busy.job?.cancel()
                        busy.job = null
                        t = busy
                        p0 = busy.progress
                        fy0 = busy.fingerY
                        ref = slop.position
                    } else {
                        when {
                            busy == null -> leaving?.let { if (it.leftward != (dir > 0)) finish(it) }
                            // Гортають далі в той самий бік: попередня сторінка долітає сама, наступна вже рушає
                            style == TurnStyle.CURL -> release(busy)
                            else -> finishAll()
                        }
                        val from = controller.currentPage
                        val to = from + dir
                        if (to !in 0 until count) {
                            drag(slop.id) { it.consume() }
                            return@awaitEachGesture
                        }
                        if (style == TurnStyle.NONE) {
                            controller.onPageChanged(to)
                            drag(slop.id) { it.consume() }
                            return@awaitEachGesture
                        }
                        bitmap(from)
                        bitmap(to)
                        t = Turn(dir, from, to, gy = down.position.y)
                        p0 = 0f
                        fy0 = down.position.y
                        ref = down.position
                    }
                    fun update(pos: Offset) {
                        val dx = pos.x - ref.x
                        val d = when (style) {
                            TurnStyle.CURL -> if (t.dir > 0) -dx / total else 2f * dx / total
                            else -> if (t.dir > 0) -dx / w else dx / w
                        }
                        t.progress = (p0 + d).coerceIn(0f, 1f)
                        t.fingerY = fy0 + (pos.y - ref.y) * (if (t.dir > 0) 1f else 0.5f)
                    }
                    t.end = 0f
                    turn = t
                    update(slop.position)
                    val ok = drag(slop.id) { change ->
                        vt.addPointerInputChange(change)
                        update(change.position)
                        change.consume()
                    }
                    val v = if (ok) vt.calculateVelocity().x else 0f
                    val toward = if (t.dir > 0) -v else v // > 0 — рух у бік завершення
                    val complete = ok && (toward > 900f || (t.progress > 0.2f && toward > -500f))
                    // Швидкість пальця в одиницях прогресу за секунду (та сама формула, що й у update)
                    val pv = when (style) {
                        TurnStyle.CURL -> if (t.dir > 0) -v / total else 2f * v / total
                        else -> if (t.dir > 0) -v / w else v / w
                    }.coerceIn(-8f, 8f)
                    settle(t, if (complete) 1f else 0f, pv)
                }
            }
            .pointerInput(pag) {
                detectTapGestures(
                    onTap = { o -> tap(o.x / size.width.coerceAtLeast(1)) },
                    onLongPress = { o ->
                        // Виділення — на сторінці, що лежить рівно
                        finishAll()
                        val f = frameNow
                        longPress(controller.currentPage, o.x - f.contentLeft, o.y - f.contentTop)
                    },
                )
            },
    ) {
        tick // перемалювати, коли готове зображення поточної сторінки
        val nc = drawContext.canvas.nativeCanvas
        val t = turn
        val l = leaving
        val f = frame
        when {
            f.width == 0 || (t == null && l == null) -> {
                val b = if (selection == null) cache.get(controller.currentPage) else null
                if (b != null) nc.drawBitmap(b, 0f, 0f, null)
                else renderer.draw(nc, controller.currentPage, f, info, quoteRanges, selection)
            }
            l == null -> drawTurn(nc, t!!, f, under = true)
            // Сторінка, що раніше пішла на прочитану стопку, лежить над наступною
            l.leftward -> {
                if (t != null) drawTurn(nc, t, f, under = true) else nc.drawBitmap(bitmap(controller.currentPage), 0f, 0f, null)
                drawTurn(nc, l, f, under = false)
            }
            // Сторінка, що вертається праворуч, лягає під ту, яку вертають слідом
            else -> {
                drawTurn(nc, l, f, under = true)
                if (t != null) drawTurn(nc, t, f, under = false)
            }
        }
    }
}

/** Радіус загину — частка ширини сторінки. */
private const val CURL_RADIUS = 0.12f

/** Автогортання: м'який розгін і довге плавне гальмування, без різкого старту. */
private val TurnEasing = CubicBezierEasing(0.35f, 0f, 0.15f, 1f)

/** Наскільки має зсунутися "палець", щоб сторінка перегорнулась повністю. */
private fun curlTravel(w: Float) = 2f * w + 2.4f * w * CURL_RADIUS

/** Пружина, що доводить відпущену сторінку: ω = √280 — та сама жорсткість, що й досі. */
private val SETTLE_OMEGA = sqrt(280f)

/**
 * Наскільки мета пружини лежить за кінцем руху (у частках перегортання): уперед — щоб сторінка
 * зникала за краєм з розгону, назад — щоб тонка смужка біля краю не танула довго.
 */
private const val SETTLE_PAST = 0.15f
private const val SETTLE_PAST_BACK = 0.04f

// ---------------------------------------------------------------------------------------------
// Накладання й згасання
// ---------------------------------------------------------------------------------------------

private class FlatTurns {
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fadePaint = Paint(Paint.FILTER_BITMAP_FLAG)

    /** Сторінка від'їжджає вліво й відкриває наступну (назад — попередня наїжджає зліва). */
    fun cover(c: ACanvas, from: Bitmap, to: Bitmap, dir: Int, p: Float, w: Float, h: Float, density: Float) {
        val under = if (dir > 0) to else from
        val moving = if (dir > 0) from else to
        val x = if (dir > 0) -p * w else -(1f - p) * w
        val strength = if (dir > 0) 1f - p else p
        c.drawBitmap(under, 0f, 0f, null)
        val edge = x + w
        val sw = 26f * density
        shadow.shader = LinearGradient(
            edge, 0f, edge + sw, 0f,
            AColor.argb((95 * strength).roundToInt(), 0, 0, 0), 0, Shader.TileMode.CLAMP,
        )
        c.drawRect(edge, 0f, edge + sw, h, shadow)
        c.drawBitmap(moving, x, 0f, null)
    }

    fun fade(c: ACanvas, from: Bitmap, to: Bitmap, p: Float) {
        c.drawBitmap(from, 0f, 0f, null)
        fadePaint.alpha = (p * 255).roundToInt().coerceIn(0, 255)
        c.drawBitmap(to, 0f, 0f, fadePaint)
    }
}

// ---------------------------------------------------------------------------------------------
// Книжковий загин
// ---------------------------------------------------------------------------------------------

/**
 * Сторінка загинається навколо циліндра радіуса R, вісь якого перпендикулярна напрямку руху.
 * Точка сторінки на відстані u від осі: u ≤ 0 — лежить рівно; 0 < u < πR — на циліндрі
 * (кут θ = u/R); u ≥ πR — перегорнута частина, що лежить зверху зворотом догори.
 * Сторінка малюється двома сітками (drawBitmapMesh): лицем і зворотом. Зворот — це та сама
 * сторінка дзеркально, крізь папір ледь видно текст. Освітлення — через кольори вершин.
 */
private class CurlRenderer {
    private val cols = 50
    private var rows = 0
    private var meshW = 0f
    private var meshH = 0f
    private var verts = FloatArray(0)
    private var vertsBack = FloatArray(0)
    private var colors = IntArray(0)
    private var shade = IntArray(0)

    private val meshPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val backPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val shadePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val white = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply { eraseColor(AColor.WHITE) }
    private var backFor = 0
    private var backReady = false

    // Контур для тіней: многокутник у координатах (u, v), з нього — ланцюжок екранних точок
    private val qu = FloatArray(12)
    private val qv = FloatArray(12)
    private val qt = IntArray(12)
    private val pu = FloatArray(12)
    private val pv = FloatArray(12)
    private val pt = IntArray(12)
    private val chX = FloatArray(CHAIN)
    private val chY = FloatArray(CHAIN)
    private val chS = FloatArray(CHAIN)
    private var chN = 0
    private var chClosed = false
    private val segNx = FloatArray(CHAIN)
    private val segNy = FloatArray(CHAIN)
    private val colX = FloatArray(CHAIN * 2)
    private val colY = FloatArray(CHAIN * 2)
    private val colNx = FloatArray(CHAIN * 2)
    private val colNy = FloatArray(CHAIN * 2)
    private val colS = FloatArray(CHAIN * 2)
    private val stripVerts = FloatArray(CHAIN * 12)
    private val stripColors = IntArray(CHAIN * 6)

    // Геометрія поточного кадру: напрям D, вісь A, радіус R
    private var dx = 1f
    private var dy = 0f
    private var r = 0f
    private var ax = 0f
    private var ay = 0f

    /** under = null — сторінку під загином не малювати: на полотні вже те, що лежить нижче. */
    fun draw(
        c: ACanvas, front: Bitmap, under: Bitmap?, w: Float, h: Float,
        gx: Float, gy: Float, fx: Float, fy: Float, rMax: Float, paper: Int, density: Float,
    ) {
        if (under != null) c.drawBitmap(under, 0f, 0f, null)
        if (!solve(h, gx, gy, fx, fy, rMax)) {
            c.drawBitmap(front, 0f, 0f, null)
            return
        }
        ensureMesh(w, h)
        buildMesh(w, h)
        // Тінь піднятої частини на сторінці, що відкривається. Іде вздовж усього її краю:
        // від нуля там, де папір лягає на сторінку, до повної біля лінії загину
        if (outline(w, h, outer = true)) strip(c, min(r * 1.1f + 10f * density, w * 0.3f), 0.35f, 92, 30, 2f)
        // Сторінка не сягає далі лінії загину. Схована частина кожної сітки стягнута на цю лінію:
        // її трикутники вироджені, але через округлення чіпляють окремі пікселі вздовж лінії.
        // Тож сітки обрізані трохи раніше, а тонку смужку біля лінії закриває тінь того ж відтінку
        c.save()
        val deg = Math.toDegrees(atan2(dy, dx).toDouble()).toFloat()
        c.translate(ax, ay)
        c.rotate(deg)
        c.clipRect(-CLIP_FAR, -CLIP_FAR, r - min(1f, r / 2f), CLIP_FAR)
        c.rotate(-deg)
        c.translate(-ax, -ay)
        c.drawBitmapMesh(front, cols, rows, verts, 0, colors, 0, meshPaint)
        // Тінь верхнього шару (зворот на загині й перегорнута частина) на те, що під ним
        if (outline(w, h, outer = false)) strip(c, 10f * density, 0.4f, 64, 22, 1f)
        if (!backReady || backFor != paper) {
            backPaint.colorFilter = paperFilter(paper)
            backFor = paper
            backReady = true
        }
        c.drawBitmapMesh(front, cols, rows, vertsBack, 0, null, 0, backPaint)
        c.drawBitmapMesh(white, cols, rows, vertsBack, 0, shade, 0, shadePaint)
        c.restore()
    }

    /**
     * Наскільки "палець" може відійти вгору чи вниз від висоти, за яку взялися (pull — наскільки сторінку
     * відвели від краю). Похила лінія загину тягнеться через усю сторінку, тож поки сторінку відвели
     * лише трохи, навіть невеликий рух пальця вгору чи вниз давав величезний трикутник — від кута аж до
     * корінця, що ще й перекидався між верхнім і нижнім кутом. Тому там, де лінія загину сягає верхнього
     * чи нижнього краю, піднята частина може бути ширшою, ніж на висоті пальця, щонайбільше на TILT·pull.
     * Біля самого кута до краю близько — куточок і далі йде за пальцем; посередині сторінки загин лишається
     * майже прямим, поки сторінку не відведуть далі. Обмеження м'яке (tanh), без різкого упору.
     */
    private fun tilt(h: Float, pull: Float, gy: Float, dy: Float): Float {
        if (pull <= 0f || dy == 0f) return 0f
        // Відстань від пальця до краю, куди тягнеться піднята частина: палець нижче — до верхнього
        val e = (if (dy > 0f) gy else h - gy).coerceAtLeast(0f)
        val max = sqrt(e * e + 2f * TILT * pull * pull) - e
        return if (max < 1e-3f) 0f else max * tanh(dy / max)
    }

    /** Знаходить вісь загину. Корінець (лівий край сторінки) не повинен відриватися. */
    private fun solve(h: Float, gx: Float, gy: Float, fx: Float, fingerY: Float, rMax: Float): Boolean {
        val fy = gy + tilt(h, gx - fx, gy, fingerY - gy)
        fun compute(y: Float): Boolean {
            val vx = gx - fx
            val vy = gy - y
            val len = hypot(vx, vy)
            if (len < 0.5f) return false
            dx = vx / len
            dy = vy / len
            r = min(rMax, len / PI.toFloat())
            val a = (len - PI.toFloat() * r) / 2f
            ax = fx + a * dx
            ay = y + a * dy
            return true
        }

        fun spineOk(): Boolean {
            val s0 = -ax * dx - ay * dy
            val s1 = -ax * dx + (h - ay) * dy
            return (s0 <= 0f) == (s1 <= 0f)
        }
        if (!compute(fy)) return false
        if (!spineOk()) {
            var lo = 0f
            var hi = 1f
            repeat(14) {
                val mid = (lo + hi) / 2f
                compute(fy + (gy - fy) * mid)
                if (spineOk()) hi = mid else lo = mid
            }
            if (!compute(fy + (gy - fy) * hi)) return false
        }
        return true
    }

    private fun ensureMesh(w: Float, h: Float) {
        if (w == meshW && h == meshH && verts.isNotEmpty()) return
        meshW = w
        meshH = h
        rows = max(8, (cols * h / w).roundToInt())
        val n = (cols + 1) * (rows + 1)
        verts = FloatArray(n * 2)
        vertsBack = FloatArray(n * 2)
        colors = IntArray(n)
        shade = IntArray(n)
    }

    private fun buildMesh(w: Float, h: Float) {
        val pi = PI.toFloat()
        val half = pi / 2f
        val rr = r
        val rimLight = gray(0.56f)
        // Вершини лиця в сітці звороту стягнуті на лінію загину. Вони мають той самий відтінок,
        // що й зворот біля неї, інакше вздовж лінії проступає світла переривчаста смужка
        val rimShade = AColor.argb(((1f - 0.62f) * 255).roundToInt(), 0, 0, 0)
        var k = 0
        for (j in 0..rows) {
            val py = h * j / rows
            for (i in 0..cols) {
                val px = w * i / cols
                val rx = px - ax
                val ry = py - ay
                val u = rx * dx + ry * dy
                val v = -rx * dy + ry * dx
                val u2: Float
                val front: Boolean
                val light: Float
                when {
                    u <= 0f -> {
                        u2 = u; front = true; light = 1f
                    }
                    u < pi * rr -> {
                        val th = u / rr
                        u2 = rr * sin(th)
                        front = th <= half
                        val cs = cos(th)
                        light = if (front) 0.56f + 0.44f * cs else 0.62f - 0.38f * cs
                    }
                    else -> {
                        u2 = pi * rr - u; front = false; light = 0.97f
                    }
                }
                val sx = ax + u2 * dx - v * dy
                val sy = ay + u2 * dy + v * dx
                val rimX = ax + rr * dx - v * dy
                val rimY = ay + rr * dy + v * dx
                val k2 = k * 2
                if (front) {
                    verts[k2] = sx; verts[k2 + 1] = sy
                    vertsBack[k2] = rimX; vertsBack[k2 + 1] = rimY
                    colors[k] = gray(light)
                    shade[k] = rimShade
                } else {
                    verts[k2] = rimX; verts[k2 + 1] = rimY
                    vertsBack[k2] = sx; vertsBack[k2 + 1] = sy
                    colors[k] = rimLight
                    shade[k] = AColor.argb(((1f - light) * 255).roundToInt().coerceIn(0, 255), 0, 0, 0)
                }
                k++
            }
        }
    }

    /**
     * Збирає край піднятої частини в ланцюжок екранних точок chX/chY, у chS — сила тіні 0..1.
     * outer: край усього, що відірвалося від сторінки (0 ≤ u ≤ πR/2), разом із лінією загину;
     * сила — висота паперу: 1 − cos θ, на лінії загину 1. Інакше — край верхнього шару
     * (u ≥ πR/2: зворот на загині й перегорнута частина) без лінії загину; сила — висота над тим,
     * що під ним: −cos θ на загині, 1 на перегорнутій частині.
     */
    private fun outline(w: Float, h: Float, outer: Boolean): Boolean {
        chN = 0
        // Сторінка в координатах (u, v)
        for (i in 0..3) {
            val rx = (if (i == 1 || i == 2) w else 0f) - ax
            val ry = (if (i >= 2) h else 0f) - ay
            qu[i] = rx * dx + ry * dy
            qv[i] = -rx * dy + ry * dx
            qt[i] = EDGE
        }
        val half = PI.toFloat() * r / 2f
        val n: Int
        val fu: FloatArray
        val fv: FloatArray
        val ft: IntArray
        if (outer) {
            val n1 = clip(qu, qv, qt, 4, pu, pv, pt, 0f, true, AXIS)
            n = clip(pu, pv, pt, n1, qu, qv, qt, half, false, RIM)
            fu = qu; fv = qv; ft = qt
        } else {
            n = clip(qu, qv, qt, 4, pu, pv, pt, half, true, RIM)
            fu = pu; fv = pv; ft = pt
        }
        if (n < 3) return false
        // Ланцюжок — усі ребра, крім осі загину (outer) чи лінії загину (верхній шар). Опуклий
        // многокутник має щонайбільше одне таке ребро; якщо його нема, контур замкнений
        val skip = if (outer) AXIS else RIM
        var e = -1
        for (k in 0 until n) if (ft[k] == skip) { e = k; break }
        chClosed = e < 0
        val start = if (chClosed) 0 else e + 1
        val edges = if (chClosed) n else n - 1
        for (q in 0 until edges) {
            val k = (start + q) % n
            val j = (k + 1) % n
            addEdge(fu[k], fv[k], fu[j], fv[j], ft[k], outer)
        }
        if (chClosed) {
            if (chN > 1 && abs(chX[chN - 1] - chX[0]) < 0.5f && abs(chY[chN - 1] - chY[0]) < 0.5f) chN--
            chX[chN] = chX[0]; chY[chN] = chY[0]; chS[chN] = chS[0]; chN++
        } else {
            val k = (start + edges) % n
            addPoint(fu[k], fv[k], outer)
        }
        return chN >= 2
    }

    /** Відтинає опуклий многокутник півплощиною u ≥ c (above) чи u ≤ c; нове ребро дістає мітку tag. */
    private fun clip(
        su: FloatArray, sv: FloatArray, sTag: IntArray, n: Int,
        ou: FloatArray, ov: FloatArray, oTag: IntArray, c: Float, above: Boolean, tag: Int,
    ): Int {
        var m = 0
        for (k in 0 until n) {
            val j = if (k + 1 == n) 0 else k + 1
            val a = if (above) su[k] - c else c - su[k]
            val b = if (above) su[j] - c else c - su[j]
            if (a >= 0f) {
                ou[m] = su[k]; ov[m] = sv[k]; oTag[m] = sTag[k]; m++
            }
            if ((a >= 0f) != (b >= 0f)) {
                ou[m] = c
                ov[m] = sv[k] + a / (a - b) * (sv[j] - sv[k])
                oTag[m] = if (a >= 0f) tag else sTag[k]
                m++
            }
        }
        return m
    }

    /** Ребро контуру без кінцевої точки. На загині ребро криве, тож його розбито дрібно. */
    private fun addEdge(u0: Float, v0: Float, u1: Float, v1: Float, tag: Int, outer: Boolean) {
        if (tag == RIM) {
            addPoint(u0, v0, outer)
            return
        }
        val cyl = PI.toFloat() * r
        if ((u0 < cyl) != (u1 < cyl)) {
            val vm = v0 + (cyl - u0) / (u1 - u0) * (v1 - v0)
            addPiece(u0, v0, cyl, vm, outer)
            addPiece(cyl, vm, u1, v1, outer)
        } else {
            addPiece(u0, v0, u1, v1, outer)
        }
    }

    private fun addPiece(u0: Float, v0: Float, u1: Float, v1: Float, outer: Boolean) {
        val cyl = PI.toFloat() * r
        val steps = if (max(u0, u1) > 0f && min(u0, u1) < cyl) (abs(u1 - u0) / (cyl / 24f)).toInt() + 1 else 1
        for (k in 0 until steps) {
            val t = k.toFloat() / steps
            addPoint(u0 + t * (u1 - u0), v0 + t * (v1 - v0), outer)
        }
    }

    private fun addPoint(u: Float, v: Float, outer: Boolean) {
        if (chN >= CHAIN - 1) return
        val pi = PI.toFloat()
        val u2 = when {
            u <= 0f -> u
            u < pi * r -> r * sin(u / r)
            else -> pi * r - u
        }
        val x = ax + u2 * dx - v * dy
        val y = ay + u2 * dy + v * dx
        // Надто близькі точки дають випадковий напрям відрізка, тож їх пропущено
        if (chN > 0 && abs(x - chX[chN - 1]) < 0.5f && abs(y - chY[chN - 1]) < 0.5f) return
        val th = u / r
        chX[chN] = x
        chY[chN] = y
        chS[chN] = when {
            outer -> 1f - cos(th.coerceIn(0f, pi / 2f))
            th >= pi -> 1f
            else -> max(0f, -cos(th))
        }
        chN++
    }

    /**
     * Смуга тіні вздовж ланцюжка: від краю (із запасом inset під папір) назовні на width·s,
     * непрозорість a0·s → aMid·s (на частці mid ширини) → 0. Сітка з трьох рядів: край, середина, зовні.
     */
    private fun strip(c: ACanvas, width: Float, mid: Float, a0: Int, aMid: Int, inset: Float) {
        val n = chN
        // «Назовні» — за знаком площі контуру (відкритий ланцюжок замикає пряма вісь чи лінія загину)
        var area = 0f
        for (i in 0 until n) {
            val j = if (i + 1 == n) 0 else i + 1
            area += chX[i] * chY[j] - chX[j] * chY[i]
        }
        val sg = if (area >= 0f) 1f else -1f
        val segs = n - 1
        for (i in 0 until segs) {
            val tx = chX[i + 1] - chX[i]
            val ty = chY[i + 1] - chY[i]
            val len = max(hypot(tx, ty), 1e-3f)
            segNx[i] = sg * ty / len
            segNy[i] = -sg * tx / len
        }
        // Стовпці смуги. У вершині — скіс між нормалями сусідніх відрізків. На різкому повороті
        // (більш ніж на 120°) скіс ліг би вздовж контуру й звузив смугу, тож вершина двоїться:
        // по стовпцю з кожною нормаллю, а між ними — клин
        var m = 0
        for (i in 0 until n) {
            val hasPrev = i > 0 || chClosed
            val hasNext = i < n - 1 || chClosed
            val sp = if (i > 0) i - 1 else segs - 1
            val sn = if (i < n - 1) i else 0
            if (hasPrev && hasNext) {
                val pnx = segNx[sp]
                val pny = segNy[sp]
                val qnx = segNx[sn]
                val qny = segNy[sn]
                val d = 1f + pnx * qnx + pny * qny
                if (d >= 0.5f) {
                    m = column(m, i, (pnx + qnx) / d, (pny + qny) / d)
                } else {
                    if (!(chClosed && i == 0)) m = column(m, i, pnx, pny)
                    m = column(m, i, qnx, qny)
                }
            } else if (hasPrev) {
                m = column(m, i, segNx[sp], segNy[sp])
            } else {
                m = column(m, i, segNx[sn], segNy[sn])
            }
        }
        for (k in 0 until m) {
            val s = colS[k]
            val wd = width * s
            val x = colX[k]
            val y = colY[k]
            val nx = colNx[k]
            val ny = colNy[k]
            val k0 = k * 2
            val k1 = (m + k) * 2
            val k2 = (2 * m + k) * 2
            stripVerts[k0] = x - nx * inset; stripVerts[k0 + 1] = y - ny * inset
            stripVerts[k1] = x + nx * wd * mid; stripVerts[k1 + 1] = y + ny * wd * mid
            stripVerts[k2] = x + nx * wd; stripVerts[k2 + 1] = y + ny * wd
            stripColors[k] = AColor.argb((a0 * s).roundToInt(), 0, 0, 0)
            stripColors[m + k] = AColor.argb((aMid * s).roundToInt(), 0, 0, 0)
            stripColors[2 * m + k] = 0
        }
        if (m >= 2) c.drawBitmapMesh(white, m - 1, 2, stripVerts, 0, stripColors, 0, shadePaint)
    }

    private fun column(m: Int, i: Int, nx: Float, ny: Float): Int {
        colX[m] = chX[i]
        colY[m] = chY[i]
        colNx[m] = nx
        colNy[m] = ny
        colS[m] = chS[i]
        return m + 1
    }

    /** Зворот сторінки: папір трохи світліший, крізь нього ледь проступає текст. */
    private fun paperFilter(paper: Int): ColorMatrixColorFilter {
        val lum = (0.299f * AColor.red(paper) + 0.587f * AColor.green(paper) + 0.114f * AColor.blue(paper)) / 255f
        val lift = if (lum > 0.5f) 0.45f else 0.07f
        val pr = AColor.red(paper) + (255 - AColor.red(paper)) * lift
        val pg = AColor.green(paper) + (255 - AColor.green(paper)) * lift
        val pb = AColor.blue(paper) + (255 - AColor.blue(paper)) * lift
        val k = 0.17f
        return ColorMatrixColorFilter(
            ColorMatrix(
                floatArrayOf(
                    k, 0f, 0f, 0f, pr * (1f - k),
                    0f, k, 0f, 0f, pg * (1f - k),
                    0f, 0f, k, 0f, pb * (1f - k),
                    0f, 0f, 0f, 1f, 0f,
                )
            )
        )
    }

    private fun gray(l: Float): Int {
        val v = (l * 255).roundToInt().coerceIn(0, 255)
        return AColor.argb(255, v, v, v)
    }

    private companion object {
        // Мітки ребер контуру: край сторінки, вісь загину (u = 0), лінія загину (u = πR/2)
        const val EDGE = 0
        const val AXIS = 1
        const val RIM = 2
        // Найбільше точок у ланцюжку контуру
        const val CHAIN = 160
        // Межі відсікання, що свідомо виходять за екран
        const val CLIP_FAR = 100_000f
        // Наскільки ширшою біля верхнього чи нижнього краю може бути піднята частина (у частках відводу), див. tilt
        const val TILT = 0.8f
    }
}
