package com.pylypchuk.simba.manga

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.online.HttpSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Обкладинки, іконки й сторінки манги. Запити йдуть через клієнт і заголовки самого джерела
 * (Referer, кукі Cloudflare тощо), інакше багато сайтів віддають 403.
 */
object MangaImages {
    private val ctx get() = MangaRuntime.app
    // Android може очистити кеш, поки Simba працює, — тож папки перевіряємо щоразу, а не один раз
    private val coverDir get() = File(ctx.cacheDir, "manga_covers").apply { if (!isDirectory) mkdirs() }
    private val pageDir get() = File(ctx.cacheDir, "manga_pages").apply { if (!isDirectory) mkdirs() }
    private val netLimit = Semaphore(6)

    private val mem = object : LruCache<String, ImageBitmap>((Runtime.getRuntime().maxMemory() / 10).toInt()) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    fun cached(url: String): ImageBitmap? = mem.get(url)

    /** Для сповіщень не робимо окремого мережевого запиту за обкладинкою. */
    internal fun localCover(url: String): Bitmap? {
        val file = File(coverDir, mangaKey(url))
        return if (file.isFile) decodeScaled(file, 144) else null
    }

    private suspend fun fetch(url: String, sourceId: Long?): ByteArray = netLimit.withPermit {
        val src = sourceId?.let { Extensions.source(it) } as? HttpSource
        val req = if (src != null) GET(url, src.headers) else GET(url)
        val client = src?.client ?: MangaRuntime.network.client
        client.newCall(req).awaitSuccess().body.use { it.bytes() }
    }

    /** Обкладинка, зменшена приблизно до [targetW] пікселів завширшки. */
    suspend fun cover(url: String, sourceId: Long?, targetW: Int = 360): ImageBitmap? {
        if (url.isBlank()) return null
        // Велика версія (перегляд обкладинки) кешується окремо від мініатюр
        val key = if (targetW > 600) "$url#hq" else url
        mem.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val f = File(coverDir, mangaKey(url))
                if (!f.isFile || f.length() == 0L) {
                    val bytes = fetch(url, sourceId)
                    val tmp = File(coverDir, f.name + ".tmp")
                    tmp.writeBytes(bytes)
                    tmp.renameTo(f)
                }
                decodeScaled(f, targetW)?.asImageBitmap()?.also { mem.put(key, it) }
            }.getOrNull()
        }
    }

    fun decodeScaled(f: File, targetW: Int): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.absolutePath, o)
        if (o.outWidth <= 0) return null
        var sample = 1
        while (o.outWidth / (sample * 2) >= targetW) sample *= 2
        return BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    /**
     * Файл сторінки: із завантажених, з кешу або щойно з мережі.
     * [key] — унікальний ключ сторінки (джерело + розділ + номер).
     */
    suspend fun pageFile(source: CatalogueSource, page: Page, key: String, onProgress: (Int) -> Unit = {}): File =
        withContext(Dispatchers.IO) {
            val f = File(pageDir, mangaKey(key))
            if (f.isFile && f.length() > 0) return@withContext f
            val src = source as? HttpSource ?: throw IOException("Source can't load pages")
            netLimit.withPermit {
                if (page.imageUrl.isNullOrEmpty()) page.imageUrl = src.getImageUrl(page)
                val resp = src.getImage(page)
                val tmp = File(pageDir, f.name + ".tmp")
                resp.body.use { body ->
                    val total = body.contentLength()
                    tmp.outputStream().use { out ->
                        val input = body.byteStream()
                        val buf = ByteArray(32 * 1024)
                        var read = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            read += n
                            if (total > 0) onProgress((read * 100 / total).toInt())
                        }
                    }
                }
                if (!tmp.renameTo(f)) throw IOException("Can't save page")
            }
            f
        }

    /** Кеш сторінок не має розростатися: лишаємо найсвіжіші ~300 МБ. */
    fun trimPageCache(maxBytes: Long = 300L * 1024 * 1024) {
        val files = pageDir.listFiles().orEmpty().sortedByDescending { it.lastModified() }
        var total = 0L
        files.forEach { f ->
            total += f.length()
            if (total > maxBytes) f.delete()
        }
    }

    /** Лише пам'ять: файли на диску лишаються. */
    fun releaseMemory() = mem.evictAll()

    fun clearCaches() {
        pageDir.listFiles()?.forEach { it.delete() }
        coverDir.listFiles()?.forEach { it.delete() }
        mem.evictAll()
    }

    fun cacheSize(): Long =
        pageDir.listFiles().orEmpty().sumOf { it.length() } + coverDir.listFiles().orEmpty().sumOf { it.length() }
}

/** Картинка з мережі (обкладинка/іконка) з м'якою заглушкою, поки вантажиться. */
@Composable
fun RemoteImage(
    url: String?,
    sourceId: Long?,
    modifier: Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    targetW: Int = 360,
    alpha: Float = 1f,
    placeholder: Boolean = true,
) {
    val img by produceState(url?.let { MangaImages.cached(it) }, url, sourceId) {
        if (value == null && !url.isNullOrBlank()) value = MangaImages.cover(url, sourceId, targetW)
    }
    val bmp = img
    if (bmp != null) {
        Image(bmp, null, modifier, contentScale = contentScale, alpha = alpha)
    } else if (placeholder) {
        Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest))
    }
}
