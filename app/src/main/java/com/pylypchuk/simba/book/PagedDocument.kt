package com.pylypchuk.simba.book

import com.pylypchuk.simba.L
import com.pylypchuk.simba.R
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.Closeable
import java.io.File
import java.util.zip.ZipFile

/** Документ із "готовими" сторінками-зображеннями: PDF та комікси CBZ. */
interface PagedDocument : Closeable {
    val pageCount: Int

    /** Відношення висоти до ширини сторінки. */
    fun pageAspect(index: Int): Float

    fun render(index: Int, targetWidth: Int): Bitmap?
}

class PdfPagedDocument(file: File) : PagedDocument {
    private val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer = try {
        PdfRenderer(pfd)
    } catch (t: Throwable) {
        pfd.close()
        throw UnsupportedBookException(L.s(R.string.error_pdf))
    }
    private val lock = Any()
    private val aspects = HashMap<Int, Float>()
    private var closed = false

    override val pageCount: Int = renderer.pageCount

    override fun pageAspect(index: Int): Float {
        synchronized(lock) {
            if (closed) return 1.41f
            return aspects.getOrPut(index) {
                renderer.openPage(index).use { it.height.toFloat() / it.width.coerceAtLeast(1) }
            }
        }
    }

    override fun render(index: Int, targetWidth: Int): Bitmap? {
        synchronized(lock) {
            if (closed || index !in 0 until pageCount) return null
            return renderPage(index, targetWidth)
        }
    }

    private fun renderPage(index: Int, targetWidth: Int): Bitmap =
        renderer.openPage(index).use { page ->
            var w = targetWidth.coerceIn(64, 2400)
            var h = (w.toLong() * page.height / page.width.coerceAtLeast(1)).toInt()
            if (h > 3600) {
                w = (w.toLong() * 3600 / h).toInt(); h = 3600
            }
            val bmp = Bitmap.createBitmap(w, h.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            bmp.eraseColor(Color.WHITE)
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bmp
        }

    override fun close() {
        synchronized(lock) {
            if (!closed) {
                closed = true
                renderer.close()
                pfd.close()
            }
        }
    }
}

class CbzPagedDocument(file: File) : PagedDocument {
    private val zip = ZipFile(file)
    private val entries = zip.entries().asSequence()
        .filter { !it.isDirectory && IMAGE_EXT.any { ext -> it.name.endsWith(ext, true) } && !it.name.contains("__MACOSX") }
        .sortedWith { a, b -> naturalCompare(a.name, b.name) }
        .toList()
    private val aspects = HashMap<Int, Float>()

    init {
        if (entries.isEmpty()) {
            zip.close(); throw UnsupportedBookException(L.s(R.string.error_cbz_no_images))
        }
    }

    override val pageCount: Int get() = entries.size

    private fun bytes(i: Int) = zip.getInputStream(entries[i]).use { it.readBytes() }

    override fun pageAspect(index: Int): Float = synchronized(aspects) {
        aspects.getOrPut(index) {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            val b = bytes(index)
            BitmapFactory.decodeByteArray(b, 0, b.size, o)
            if (o.outWidth > 0) o.outHeight.toFloat() / o.outWidth else 1.5f
        }
    }

    override fun render(index: Int, targetWidth: Int): Bitmap? {
        if (index !in entries.indices) return null
        return decodeSampled(bytes(index), targetWidth)
    }

    override fun close() = zip.close()

    companion object {
        val IMAGE_EXT = listOf(".jpg", ".jpeg", ".png", ".webp", ".gif", ".bmp")
    }
}

fun decodeSampled(b: ByteArray, maxWidth: Int, maxHeight: Int = maxWidth * 4): Bitmap? {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(b, 0, b.size, o)
    if (o.outWidth <= 0) return null
    var sample = 1
    while (o.outWidth / (sample * 2) >= maxWidth || o.outHeight / (sample * 2) >= maxHeight) sample *= 2
    return BitmapFactory.decodeByteArray(b, 0, b.size, BitmapFactory.Options().apply { inSampleSize = sample })
}

/** Порівняння "img2" < "img10". */
fun naturalCompare(a: String, b: String): Int {
    var i = 0
    var j = 0
    while (i < a.length && j < b.length) {
        val ca = a[i]
        val cb = b[j]
        if (ca.isDigit() && cb.isDigit()) {
            val si = i
            val sj = j
            while (i < a.length && a[i].isDigit()) i++
            while (j < b.length && b[j].isDigit()) j++
            val na = a.substring(si, i).trimStart('0')
            val nb = b.substring(sj, j).trimStart('0')
            if (na.length != nb.length) return na.length - nb.length
            val c = na.compareTo(nb)
            if (c != 0) return c
        } else {
            val c = ca.lowercaseChar().compareTo(cb.lowercaseChar())
            if (c != 0) return c
            i++; j++
        }
    }
    return (a.length - i) - (b.length - j)
}
