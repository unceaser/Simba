package com.pylypchuk.simba.reader

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import com.pylypchuk.simba.data.Position

/** Виділений діапазон тексту [start, end). */
data class SelRange(val start: Position, val end: Position) {
    operator fun contains(p: Position) = p >= start && p < end
    val isEmpty get() = start >= end
}

/** Положення курсора/маркера на сторінці (у координатах області тексту). */
class Caret(val x: Float, val top: Float, val bottom: Float)

/** Який символ книги під точкою (x, y) сторінки. Якщо точка між рядками — найближчий рядок. */
fun Pagination.hitTest(pageIndex: Int, x: Float, y: Float): Position? {
    val page = pages.getOrNull(pageIndex) ?: return null
    var best: TextSlice? = null
    var bestDist = Float.MAX_VALUE
    for (t in page.texts) {
        val top = t.y
        val bottom = t.y + t.height
        val d = when {
            y < top -> top - y
            y > bottom -> y - bottom
            else -> 0f
        }
        if (d < bestDist) {
            bestDist = d; best = t
        }
    }
    val t = best ?: return null
    val l = t.layout
    val localY = (y - t.y + t.top).coerceIn(t.top.toFloat(), (l.getLineBottom(t.last) - 1).toFloat())
    val line = l.getLineForVertical(localY.toInt()).coerceIn(t.first, t.last)
    val off = l.getOffsetForHorizontal(line, x - t.x).coerceIn(l.getLineStart(line), l.getLineEnd(line))
    return Position(t.chapter, t.block, off)
}

/** Точка маркера виділення: для початку — перед символом, для кінця — після останнього символу. */
fun Pagination.caret(pageIndex: Int, pos: Position, isEnd: Boolean): Caret? {
    val page = pages.getOrNull(pageIndex) ?: return null
    for (t in page.texts) {
        if (t.chapter != pos.chapter || t.block != pos.block) continue
        val s = t.startOffset
        val e = t.endOffset
        val inside = if (isEnd) pos.offset in (s + 1)..e else pos.offset in s until e
        if (!inside) continue
        val l = t.layout
        val line = (if (isEnd) l.getLineForOffset(pos.offset - 1) else l.getLineForOffset(pos.offset)).coerceIn(t.first, t.last)
        val x = if (isEnd && pos.offset >= l.getLineEnd(line)) l.getLineRight(line) else l.getPrimaryHorizontal(pos.offset)
        return Caret(t.x + x, t.y + (l.getLineTop(line) - t.top), t.y + (l.getLineBottom(line) - t.top))
    }
    return null
}

/** Чи перетинається діапазон зі сторінкою. */
fun Pagination.rangeOnPage(pageIndex: Int, r: SelRange): Boolean {
    val start = pages.getOrNull(pageIndex)?.start ?: return false
    val next = pages.getOrNull(pageIndex + 1)?.start
    return r.end > start && (next == null || r.start < next)
}

/** Малює заливку діапазонів під текстом сторінки (викликати до малювання тексту). */
fun drawRanges(canvas: Canvas, page: Page, ranges: List<Pair<SelRange, Paint>>, path: Path) {
    if (ranges.isEmpty()) return
    for (t in page.texts) {
        val sliceStart = Position(t.chapter, t.block, t.startOffset)
        val sliceEnd = Position(t.chapter, t.block, t.endOffset)
        for ((r, paint) in ranges) {
            val a = maxOf(r.start, sliceStart)
            val b = minOf(r.end, sliceEnd)
            if (a >= b) continue
            val from = if (a.chapter == t.chapter && a.block == t.block) a.offset else t.startOffset
            val to = if (b.chapter == t.chapter && b.block == t.block) b.offset else t.endOffset
            if (to <= from) continue
            path.reset()
            t.layout.getSelectionPath(from, to, path)
            canvas.save()
            canvas.translate(t.x, t.y - t.top)
            canvas.clipRect(-200f, t.top.toFloat(), t.layout.width + 200f, (t.top + t.height).toFloat())
            canvas.drawPath(path, paint)
            canvas.restore()
        }
    }
}
