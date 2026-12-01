package com.pylypchuk.simba.reader

import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.pylypchuk.simba.L
import com.pylypchuk.simba.R
import com.pylypchuk.simba.data.Position
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

class SelectionActions(
    val onChange: (SelRange) -> Unit,
    val onQuote: () -> Unit,
    val onCopy: () -> Unit,
    val onShare: () -> Unit,
    val onDelete: () -> Unit,
)

/**
 * Де саме на екрані лежать сторінки (у координатах області сторінок).
 * Гортання — одна поточна сторінка на місці; суцільна прокрутка — кілька сторінок одна під одною.
 */
interface PageGeometry {
    /** Видимі сторінки та верхній край їхнього тексту. */
    fun visible(): List<Pair<Int, Float>>

    /** Висота області сторінок. */
    val viewportH: Float

    /** Суцільна прокрутка: біля краю екрана текст прокручується, а не гортається. */
    val scrolling: Boolean

    suspend fun scrollBy(dy: Float) {}
}

class PagedGeometry(private val page: Int, private val top: Float, override val viewportH: Float) : PageGeometry {
    override fun visible() = listOf(page to top)
    override val scrolling = false
}

class ScrollGeometry(
    private val list: LazyListState,
    private val gapOf: (Int) -> Float,
    override val viewportH: Float,
) : PageGeometry {
    override fun visible() = list.layoutInfo.visibleItemsInfo.map { it.index to it.offset + gapOf(it.index) }
    override val scrolling = true
    override suspend fun scrollBy(dy: Float) {
        list.scrollBy(dy)
    }
}

/** Тримач геометрії: її задає контейнер сторінок, а читає шар виділення. */
class GeometryHolder {
    var geo by mutableStateOf<PageGeometry?>(null)
}

/** Маркер на екрані: сторінка й точка в координатах області сторінок. */
private class Placed(val page: Int, val x: Float, val top: Float, val bottom: Float)

/**
 * Маркери виділення й панель дій поверх сторінок.
 * Якщо потягнути маркер за край тексту, сторінка перегорнеться (або текст прокрутиться) —
 * так виділяється цитата на кілька сторінок.
 */
@Composable
fun SelectionLayer(
    controller: ReaderController,
    pag: Pagination,
    geo: PageGeometry,
    sel: SelRange,
    isQuote: Boolean,
    mh: Float,
    contentH: Float,
    accent: Color,
    nav: ReaderNav,
    actions: SelectionActions,
) {
    val density = LocalDensity.current
    val r = with(density) { 11.dp.toPx() }
    val touch = with(density) { 48.dp.toPx() }
    val lift = with(density) { 24.dp.toPx() }
    val edgeZone = with(density) { 56.dp.toPx() }

    val visible = geo.visible()
    fun place(pos: Position, isEnd: Boolean): Placed? {
        for ((p, top) in visible) {
            val c = pag.caret(p, pos, isEnd) ?: continue
            return Placed(p, mh + c.x, top + c.top, top + c.bottom)
        }
        return null
    }
    val startCaret = place(sel.start, isEnd = false)
    val endCaret = place(sel.end, isEnd = true)

    var dragging by remember { mutableIntStateOf(0) } // -1 початок, +1 кінець
    var edge by remember { mutableIntStateOf(0) }
    val curGeo by rememberUpdatedState(geo)
    val curSel by rememberUpdatedState(sel)
    val onChange by rememberUpdatedState(actions.onChange)
    // Останні відомі положення маркерів і пальця (не стан — лише для жесту)
    val lastTip = remember { arrayOf(Offset.Unspecified, Offset.Unspecified) }
    val lastFinger = remember { floatArrayOf(0f, 0f) }

    fun pageHeight(p: Int) = if (curGeo.scrolling) pag.pages[p].contentBottom.coerceAtLeast(1f) else contentH

    fun dragTo(which: Int, finger: Offset) {
        lastFinger[0] = finger.x
        lastFinger[1] = finger.y
        val g = curGeo
        val x = finger.x - mh
        val fy = finger.y - lift
        // Сторінка під пальцем (або найближча до нього)
        val (page, top) = g.visible().minByOrNull { (p, top) ->
            val bottom = top + pageHeight(p)
            when {
                fy < top -> top - fy
                fy > bottom -> fy - bottom
                else -> 0f
            }
        } ?: return
        val localY = fy - top
        val h = pageHeight(page)
        edge = if (g.scrolling) {
            when {
                which > 0 && finger.y > g.viewportH - edgeZone -> 1
                which < 0 && finger.y < edgeZone -> -1
                else -> 0
            }
        } else {
            when {
                which > 0 && localY > h -> 1
                which < 0 && localY < 0f -> -1
                else -> 0
            }
        }
        val pos = pag.hitTest(page, x, localY.coerceIn(0f, h - 1f)) ?: return
        val word = controller.wordAt(pos)
        val s = curSel
        if (which < 0) {
            val ns = word?.start ?: pos
            if (ns < s.end && ns != s.start) onChange(SelRange(ns, s.end))
        } else {
            val ne = word?.end ?: pos
            if (ne > s.start && ne != s.end) onChange(SelRange(s.start, ne))
        }
    }

    // Маркер тримають біля краю: гортаємо сторінку (або плавно прокручуємо) й дотягуємо виділення до пальця
    LaunchedEffect(edge, dragging) {
        if (edge == 0 || dragging == 0) return@LaunchedEffect
        if (curGeo.scrolling) {
            var last = 0L
            while (true) {
                val now = withInfiniteAnimationFrameMillis { it }
                val dt = if (last == 0L) 16L else (now - last).coerceIn(1L, 50L)
                last = now
                curGeo.scrollBy(edge * dt * 0.9f)
                dragTo(dragging, Offset(lastFinger[0], lastFinger[1]))
            }
        } else {
            delay(600)
            while (true) {
                nav.step(edge)
                delay(450)
                dragTo(dragging, Offset(lastFinger[0], lastFinger[1]))
                delay(700)
            }
        }
    }

    @Composable
    fun Handle(which: Int, tip: Offset) {
        val cx = if (which < 0) tip.x - r else tip.x + r
        val cy = tip.y + r
        val topLeft by rememberUpdatedState(Offset(cx - touch / 2, cy - touch / 2))
        Box(
            Modifier
                .offset { IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt()) }
                .size(with(density) { touch.toDp() })
                .pointerInput(which, pag, mh, contentH) {
                    var finger = Offset.Zero
                    detectDragGestures(
                        onDragStart = { o ->
                            dragging = which
                            finger = topLeft + o
                        },
                        onDrag = { change, amount ->
                            change.consume()
                            finger += amount
                            dragTo(which, finger)
                        },
                        onDragEnd = { dragging = 0; edge = 0 },
                        onDragCancel = { dragging = 0; edge = 0 },
                    )
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val c = Offset(size.width / 2, size.height / 2)
                drawCircle(accent, r, c)
                if (which < 0) drawRect(accent, topLeft = Offset(c.x, c.y - r), size = Size(r, r))
                else drawRect(accent, topLeft = Offset(c.x - r, c.y - r), size = Size(r, r))
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        for (which in intArrayOf(-1, 1)) {
            val slot = if (which < 0) 0 else 1
            val caret = if (which < 0) startCaret else endCaret
            val tip = caret?.let { Offset(it.x, it.bottom) }
            if (tip != null) lastTip[slot] = tip
            // Під час перетягування маркер не зникає, навіть якщо його кінець — на іншій сторінці
            val shown = tip ?: lastTip[slot].takeIf { dragging == which && it != Offset.Unspecified }
            if (shown != null) key(which) { Handle(which, shown) }
        }

        if (dragging == 0) {
            val toolbarH = with(density) { 60.dp.toPx() }
            val gap = with(density) { 10.dp.toPx() }
            val above = startCaret?.let { it.top - toolbarH - gap }
            val below = endCaret?.let { it.bottom + 2 * r + gap } ?: gap
            val maxY = geo.viewportH - toolbarH
            val y = (if (above != null && above > 0f) above else below).coerceIn(0f, maxY.coerceAtLeast(0f))
            Box(
                Modifier.fillMaxWidth().offset { IntOffset(0, y.roundToInt()) },
                contentAlignment = Alignment.TopCenter,
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.inverseSurface,
                    shadowElevation = 8.dp,
                ) {
                    Row(Modifier.padding(horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (isQuote) ToolItem(Icons.Filled.DeleteOutline, stringResource(R.string.delete), actions.onDelete)
                        else ToolItem(Icons.Filled.FormatQuote, stringResource(R.string.quote_action), actions.onQuote)
                        ToolItem(Icons.Filled.ContentCopy, stringResource(R.string.copy), actions.onCopy)
                        ToolItem(Icons.Filled.Share, stringResource(R.string.share), actions.onShare)
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolItem(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(22.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.inverseOnSurface, modifier = Modifier.size(20.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.inverseOnSurface)
    }
}

/** "Повернутися туди, де зупинились" — з'являється після переходу до цитати, розділу тощо. */
@Composable
fun ReturnChip(page: Int, onReturn: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onReturn,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shadowElevation = 6.dp,
        modifier = modifier,
    ) {
        Row(Modifier.padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Filled.Undo, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.return_to_page, page), style = MaterialTheme.typography.labelLarge)
            IconButton(onClick = onDismiss, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Filled.Close, stringResource(R.string.hide), modifier = Modifier.size(16.dp))
            }
        }
    }
}

fun quoteShareText(text: String, title: String, author: String): String =
    "«$text»\n\n— $title" + if (author.isNotBlank()) ", $author" else ""

fun shareText(ctx: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    runCatching { ctx.startActivity(Intent.createChooser(send, L.s(R.string.share_quote))) }
}
