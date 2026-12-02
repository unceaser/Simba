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
import androidx.compose.animation.core.spring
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
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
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

private class Turn(val dir: Int, val from: Int, val to: Int, val gy: Float)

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

    var turn by remember { mutableStateOf<Turn?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }
    var fingerY by remember { mutableFloatStateOf(0f) }
    var tick by remember { mutableIntStateOf(0) }
    val job = remember { arrayOfNulls<Job>(1) }
    val target = remember { floatArrayOf(0f) }

    fun bitmap(i: Int): Bitmap {
        cache.get(i)?.let { return it }
        val f = frameNow
        val b = Bitmap.createBitmap(f.width.coerceAtLeast(1), f.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        renderer.draw(ACanvas(b), i, f, infoNow, quotesNow, null)
        b.prepareToDraw()
        cache.put(i, b)
        return b
    }

    fun commit(t: Turn, done: Boolean) {
        if (done) controller.onPageChanged(t.to)
        turn = null
        progress = 0f
    }

    /** Автогортання (дотик, кнопки гучності): плавний розгін і гальмування; кут піднімається й опускається. */
    fun animateTo(t: Turn, end: Float, durationMs: Int, easing: Easing) {
        job[0]?.cancel()
        target[0] = end
        val startP = progress
        val h = frameNow.height.toFloat()
        job[0] = scope.launch {
            animate(0f, 1f, animationSpec = tween(durationMs, easing = easing)) { v, _ ->
                progress = startP + (end - startP) * v
                fingerY = t.gy - h * 0.12f * sin(PI.toFloat() * progress)
            }
            commit(t, end >= 1f)
        }
    }

    /**
     * Сторінку відпустили: рух продовжується з тією ж швидкістю, що й палець (пружина без
     * відскоку, стартова швидкість = швидкість пальця), тож немає ривка в момент відпускання.
     * Кут загину плавно вирівнюється разом із рухом.
     */
    fun settle(t: Turn, end: Float, velocity: Float) {
        job[0]?.cancel()
        target[0] = end
        val startP = progress
        val startY = fingerY
        val f = speed
        val stiffness = 280f / (f * f)
        job[0] = scope.launch {
            animate(
                initialValue = startP,
                targetValue = end,
                initialVelocity = velocity,
                animationSpec = spring(dampingRatio = 1f, stiffness = stiffness, visibilityThreshold = 0.0005f),
            ) { v, _ ->
                progress = v
                val span = end - startP
                val frac = if (abs(span) < 1e-4f) 1f else ((v - startP) / span).coerceIn(0f, 1f)
                fingerY = startY + (t.gy - startY) * frac
            }
            commit(t, end >= 1f)
        }
    }

    fun finishNow() {
        val t = turn ?: return
        job[0]?.cancel()
        commit(t, target[0] >= 1f)
    }

    fun autoTurn(dir: Int) {
        finishNow()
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
        progress = 0f
        fingerY = t.gy
        turn = t
        val base = if (style == TurnStyle.CURL) 620f else 380f
        animateTo(t, 1f, (base * speed).toInt(), TurnEasing)
    }

    SideEffect {
        nav.jump = { p ->
            finishNow()
            controller.onPageChanged(p.coerceIn(0, count - 1))
        }
        nav.step = { d -> autoTurn(d) }
    }

    // Заздалегідь готуємо зображення поточної й сусідніх сторінок, поки ніхто не гортає
    val cur = controller.currentPage
    val idle = turn == null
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
                    // Дотик під час анімації — довершуємо її миттєво
                    if (turn != null && job[0]?.isActive == true) finishNow()
                    val vt = VelocityTracker()
                    vt.addPosition(down.uptimeMillis, down.position)
                    var over = Offset.Zero
                    val slop = awaitTouchSlopOrCancellation(down.id) { change, o ->
                        change.consume()
                        over = o
                    } ?: return@awaitEachGesture
                    val horizontal = abs(over.x) > abs(over.y) * 0.7f
                    val dir = if (over.x < 0f) 1 else -1
                    val from = controller.currentPage
                    val to = from + dir
                    val f = frameNow
                    if (!horizontal || to !in 0 until count || f.width == 0) {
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
                    val w = f.width.toFloat()
                    val total = curlTravel(w)
                    val x0 = down.position.x
                    val y0 = down.position.y
                    val t = Turn(dir, from, to, gy = y0)
                    fun update(pos: Offset) {
                        val dx = pos.x - x0
                        progress = when (style) {
                            TurnStyle.CURL -> if (dir > 0) -dx / total else 2f * dx / total
                            else -> if (dir > 0) -dx / w else dx / w
                        }.coerceIn(0f, 1f)
                        fingerY = y0 + (pos.y - y0) * (if (dir > 0) 1f else 0.5f)
                    }
                    target[0] = 0f
                    turn = t
                    update(slop.position)
                    val ok = drag(slop.id) { change ->
                        vt.addPosition(change.uptimeMillis, change.position)
                        update(change.position)
                        change.consume()
                    }
                    val v = if (ok) vt.calculateVelocity().x else 0f
                    val toward = if (dir > 0) -v else v // > 0 — рух у бік завершення
                    val complete = ok && (toward > 900f || (progress > 0.2f && toward > -500f))
                    val end = if (complete) 1f else 0f
                    // Швидкість пальця в одиницях прогресу за секунду (та сама формула, що й у update)
                    val pv = when (style) {
                        TurnStyle.CURL -> if (dir > 0) -v / total else 2f * v / total
                        else -> if (dir > 0) -v / w else v / w
                    }.coerceIn(-8f, 8f)
                    settle(t, end, pv)
                }
            }
            .pointerInput(pag) {
                detectTapGestures(
                    onTap = { o -> tap(o.x / size.width.coerceAtLeast(1)) },
                    onLongPress = { o ->
                        val f = frameNow
                        longPress(controller.currentPage, o.x - f.contentLeft, o.y - f.contentTop)
                    },
                )
            },
    ) {
        tick // перемалювати, коли готове зображення поточної сторінки
        val nc = drawContext.canvas.nativeCanvas
        val t = turn
        val f = frame
        if (t == null || f.width == 0) {
            val b = if (selection == null) cache.get(controller.currentPage) else null
            if (b != null) nc.drawBitmap(b, 0f, 0f, null)
            else renderer.draw(nc, controller.currentPage, f, info, quoteRanges, selection)
        } else {
            val fromB = bitmap(t.from)
            val toB = bitmap(t.to)
            val w = f.width.toFloat()
            val h = f.height.toFloat()
            when (style) {
                TurnStyle.CURL -> {
                    val travel = curlTravel(w)
                    if (t.dir > 0) {
                        curl.draw(nc, fromB, toB, w, h, w, t.gy, w - progress * travel, fingerY, w * CURL_RADIUS, f.bg, f.density)
                    } else {
                        curl.draw(nc, toB, fromB, w, h, w, t.gy, w - (1f - progress) * travel, fingerY, w * CURL_RADIUS, f.bg, f.density)
                    }
                }
                TurnStyle.COVER -> flat.cover(nc, fromB, toB, t.dir, progress, w, h, f.density)
                TurnStyle.FADE -> flat.fade(nc, fromB, toB, progress)
                else -> nc.drawBitmap(fromB, 0f, 0f, null)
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
    private val gradPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dropPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val white = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply { eraseColor(AColor.WHITE) }
    private var backFor = 0
    private var backReady = false
    private val poly = Path()
    private val pu = FloatArray(12)
    private val pv = FloatArray(12)

    // Геометрія поточного кадру: напрям D, вісь A, радіус R
    private var dx = 1f
    private var dy = 0f
    private var r = 0f
    private var ax = 0f
    private var ay = 0f

    fun draw(
        c: ACanvas, front: Bitmap, under: Bitmap, w: Float, h: Float,
        gx: Float, gy: Float, fx: Float, fy: Float, rMax: Float, paper: Int, density: Float,
    ) {
        c.drawBitmap(under, 0f, 0f, null)
        if (!solve(h, gx, gy, fx, fy, rMax)) {
            c.drawBitmap(front, 0f, 0f, null)
            return
        }
        ensureMesh(w, h)
        buildMesh(w, h)
        rimShadow(c, w, h, density)
        c.drawBitmapMesh(front, cols, rows, verts, 0, colors, 0, meshPaint)
        flippedShadow(c, w, h, density)
        if (!backReady || backFor != paper) {
            backPaint.colorFilter = paperFilter(paper)
            backFor = paper
            backReady = true
        }
        c.drawBitmapMesh(front, cols, rows, vertsBack, 0, null, 0, backPaint)
        c.drawBitmapMesh(white, cols, rows, vertsBack, 0, shade, 0, shadePaint)
    }

    /** Знаходить вісь загину. Корінець (лівий край сторінки) не повинен відриватися. */
    private fun solve(h: Float, gx: Float, gy: Float, fx: Float, fy: Float, rMax: Float): Boolean {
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
                    shade[k] = 0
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

    /** Тінь від загину на сторінці, що відкривається. */
    private fun rimShadow(c: ACanvas, w: Float, h: Float, density: Float) {
        val range = vRange(PI.toFloat() * r / 2f, w, h) ?: return
        val sw = min(r * 1.1f + 10f * density, w * 0.3f)
        c.save()
        c.translate(ax, ay)
        c.rotate(Math.toDegrees(atan2(dy, dx).toDouble()).toFloat())
        gradPaint.shader = LinearGradient(
            r, 0f, r + sw, 0f,
            intArrayOf(AColor.argb(92, 0, 0, 0), AColor.argb(30, 0, 0, 0), 0),
            floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP,
        )
        c.drawRect(r - 1f, range.first, r + sw, range.second, gradPaint)
        c.restore()
    }

    /** М'яка тінь перегорнутої частини на сторінку під нею. */
    private fun flippedShadow(c: ACanvas, w: Float, h: Float, density: Float) {
        val pi = PI.toFloat()
        val cut = pi * r
        // Кути сторінки в координатах (u, v) і відсікання півплощиною u ≥ πR
        val cu = FloatArray(4)
        val cv = FloatArray(4)
        val xs = floatArrayOf(0f, w, w, 0f)
        val ys = floatArrayOf(0f, 0f, h, h)
        for (i in 0..3) {
            val rx = xs[i] - ax
            val ry = ys[i] - ay
            cu[i] = rx * dx + ry * dy
            cv[i] = -rx * dy + ry * dx
        }
        var n = 0
        for (i in 0..3) {
            val j = (i + 1) % 4
            val ina = cu[i] >= cut
            val inb = cu[j] >= cut
            if (ina) { pu[n] = cu[i]; pv[n] = cv[i]; n++ }
            if (ina != inb) {
                val t = (cut - cu[i]) / (cu[j] - cu[i])
                pu[n] = cut; pv[n] = cv[i] + t * (cv[j] - cv[i]); n++
            }
        }
        if (n < 3) return
        // Екранні координати перегорнутої частини та її центр
        var cx = 0f
        var cy = 0f
        for (i in 0 until n) {
            val u2 = cut - pu[i]
            val x = ax + u2 * dx - pv[i] * dy
            val y = ay + u2 * dy + pv[i] * dx
            pu[i] = x
            pv[i] = y
            cx += x
            cy += y
        }
        cx /= n
        cy /= n
        // М'яка тінь без розмиття (розмиття щокадру дороге): кілька збільшених напівпрозорих
        // копій контуру, трохи зсунутих до корінця
        val off = 3f * density
        val grow = 9f * density
        for (layer in 3 downTo 1) {
            val g = grow * layer / 3f
            poly.reset()
            for (i in 0 until n) {
                val vx = pu[i] - cx
                val vy = pv[i] - cy
                val len = hypot(vx, vy).coerceAtLeast(1f)
                val x = pu[i] + vx / len * g - off * dx
                val y = pv[i] + vy / len * g - off * dy
                if (i == 0) poly.moveTo(x, y) else poly.lineTo(x, y)
            }
            poly.close()
            dropPaint.color = AColor.argb(22, 0, 0, 0)
            c.drawPath(poly, dropPaint)
        }
    }

    /** Відрізок лінії u = const у межах сторінки, як діапазон v. */
    private fun vRange(uSrc: Float, w: Float, h: Float): Pair<Float, Float>? {
        var lo = -1e9f
        var hi = 1e9f
        val bx = ax + uSrc * dx
        val by = ay + uSrc * dy
        if (abs(dy) < 1e-6f) {
            if (bx < 0f || bx > w) return null
        } else {
            val v1 = bx / dy
            val v2 = (bx - w) / dy
            lo = max(lo, min(v1, v2)); hi = min(hi, max(v1, v2))
        }
        if (abs(dx) < 1e-6f) {
            if (by < 0f || by > h) return null
        } else {
            val v1 = -by / dx
            val v2 = (h - by) / dx
            lo = max(lo, min(v1, v2)); hi = min(hi, max(v1, v2))
        }
        return if (lo < hi) lo to hi else null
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
}
