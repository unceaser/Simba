package com.pylypchuk.simba.reader

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb

/**
 * Малює одну сторінку книги: підсвічування (цитати, виділення), фрагменти StaticLayout і зображення.
 * @param quotes збережені цитати, що потрапляють на сторінку
 * @param selection поточне виділення (або null)
 */
@Composable
fun PageView(
    page: Page,
    pagination: Pagination,
    controller: ReaderController,
    textColor: Color,
    headingColor: Color,
    quotes: List<SelRange>,
    selection: SelRange?,
    modifier: Modifier = Modifier,
) {
    var images by remember(page) {
        mutableStateOf(page.images.mapNotNull { img -> controller.cachedBitmap(img.src)?.let { img.src to it } }.toMap())
    }
    if (page.images.isNotEmpty()) {
        LaunchedEffect(page) {
            val loaded = HashMap<String, Bitmap>()
            for (img in page.images) {
                controller.loadBitmap(img.src, img.rect.width().toInt())?.let { loaded[img.src] = it }
            }
            images = loaded
        }
    }
    val bitmapPaint = remember { Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG) }
    val quotePaint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    val selectionPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    val path = remember { Path() }
    val text = textColor.toArgb()
    val heading = headingColor.toArgb()
    quotePaint.color = headingColor.copy(alpha = 0.16f).toArgb()
    selectionPaint.color = headingColor.copy(alpha = 0.34f).toArgb()

    Canvas(modifier) {
        pagination.applyColors(text, heading)
        val nc = drawContext.canvas.nativeCanvas
        val ranges = ArrayList<Pair<SelRange, Paint>>(quotes.size + 1)
        quotes.forEach { ranges.add(it to quotePaint) }
        selection?.let { ranges.add(it to selectionPaint) }
        drawRanges(nc, page, ranges, path)
        for (t in page.texts) {
            val top = t.layout.getLineTop(t.first).toFloat()
            val bottom = t.layout.getLineBottom(t.last).toFloat()
            nc.save()
            nc.translate(t.x, t.y - top)
            nc.clipRect(-200f, top, t.layout.width + 200f, bottom)
            t.layout.draw(nc)
            nc.restore()
        }
        for (img in page.images) {
            images[img.src]?.let { nc.drawBitmap(it, null, img.rect, bitmapPaint) }
        }
    }
}
