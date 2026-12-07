package com.pylypchuk.simba.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.pylypchuk.simba.BuildConfig
import com.pylypchuk.simba.manga.MangaGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Повна резервна копія Simba (.simba — це zip): книги з обкладинками, бібліотека манги, збірки, цитати,
 * статистика, налаштування, репозиторії й розширення. Не входять лише завантажені розділи манги та кеш —
 * їх легко отримати знову.
 */
object SimbaBackup {
    private const val MANIFEST = "simba-backup.json"
    private const val FILES = "files/"
    private const val PREFS = "shared_prefs/"

    /** Теки, які не переносимо: завантажені розділи манги (великі, відновлюються з мережі). */
    private val SKIP = setOf("manga_dl")

    private fun prefsDir(ctx: Context) = File(ctx.applicationInfo.dataDir, "shared_prefs")

    /** Розмір даних, що потраплять у копію (до стиснення). */
    fun estimate(ctx: Context): Long =
        ctx.filesDir.listFiles().orEmpty().filter { it.name !in SKIP }.sumOf { size(it) } + size(prefsDir(ctx))

    private fun size(f: File): Long = if (f.isDirectory) f.listFiles().orEmpty().sumOf { size(it) } else f.length()

    suspend fun export(ctx: Context, uri: Uri): Int = withContext(Dispatchers.IO) {
        MangaGraph.library.flush()
        var count = 0
        val out = ctx.contentResolver.openOutputStream(uri, "w") ?: throw IOException("Can't write the file")
        ZipOutputStream(out.buffered()).use { zip ->
            val manifest = JSONObject()
                .put("app", "Simba").put("format", 1)
                .put("version", BuildConfig.VERSION_NAME).put("created", System.currentTimeMillis())
            zip.putNextEntry(ZipEntry(MANIFEST))
            zip.write(manifest.toString().toByteArray())
            zip.closeEntry()
            fun add(base: File, f: File, prefix: String) {
                if (f.isDirectory) {
                    f.listFiles().orEmpty().forEach { add(base, it, prefix) }
                    return
                }
                if (f.name.endsWith(".tmp") || f.name.startsWith("profileinstaller") || f.name == "profileInstalled") return
                zip.putNextEntry(ZipEntry(prefix + f.relativeTo(base).invariantSeparatorsPath).apply { time = f.lastModified() })
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
                count++
            }
            ctx.filesDir.listFiles().orEmpty().filter { it.name !in SKIP }.forEach { add(ctx.filesDir, it, FILES) }
            prefsDir(ctx).takeIf { it.isDirectory }?.let { add(it, it, PREFS) }
        }
        count
    }

    /** Чи це копія Simba (а не Mihon). */
    fun isSimbaBackup(ctx: Context, uri: Uri): Boolean = runCatching {
        ctx.contentResolver.openInputStream(uri)?.use { s ->
            val head = ByteArray(2)
            s.read(head) == 2 && head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte()
        } ?: false
    }.getOrDefault(false)

    class Info(val version: String, val created: Long)

    /** Читає опис копії; кидає виняток, якщо файл не є копією Simba. */
    suspend fun inspect(ctx: Context, uri: Uri): Info = withContext(Dispatchers.IO) {
        val input = ctx.contentResolver.openInputStream(uri) ?: throw IOException("Can't open the file")
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                if (e.name == MANIFEST) {
                    val o = JSONObject(zip.readBytes().decodeToString())
                    if (o.optString("app") != "Simba") break
                    return@withContext Info(o.optString("version"), o.optLong("created"))
                }
            }
        }
        throw IOException("This is not a Simba backup")
    }

    /**
     * Замінює всі дані застосунку даними з копії та перезапускає застосунок. Спершу розпаковує в тимчасову
     * теку, тож пошкоджений файл не зачепить поточних даних.
     */
    suspend fun restore(ctx: Context, uri: Uri) {
        withContext(Dispatchers.IO) {
            val stage = File(ctx.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
            val input = ctx.contentResolver.openInputStream(uri) ?: throw IOException("Can't open the file")
            var manifest = false
            ZipInputStream(input.buffered()).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    if (e.isDirectory) continue
                    if (e.name == MANIFEST) {
                        manifest = JSONObject(zip.readBytes().decodeToString()).optString("app") == "Simba"
                        continue
                    }
                    if (!(e.name.startsWith(FILES) || e.name.startsWith(PREFS))) continue
                    val target = File(stage, e.name)
                    // Захист від шляхів на кшталт "../" усередині архіву
                    if (!target.canonicalPath.startsWith(stage.canonicalPath + File.separator)) continue
                    target.parentFile?.mkdirs()
                    target.outputStream().use { zip.copyTo(it) }
                }
            }
            if (!manifest) {
                stage.deleteRecursively()
                throw IOException("This is not a Simba backup")
            }
            // Заміна: усе, крім завантажених розділів
            ctx.filesDir.listFiles().orEmpty().filter { it.name !in SKIP }.forEach { it.deleteRecursively() }
            File(stage, FILES).listFiles().orEmpty().forEach { it.copyRecursively(File(ctx.filesDir, it.name), overwrite = true) }
            val prefs = prefsDir(ctx).apply { mkdirs() }
            File(stage, PREFS).listFiles().orEmpty().forEach { it.copyTo(File(prefs, it.name), overwrite = true) }
            stage.deleteRecursively()
        }
        restart(ctx)
    }

    private fun restart(ctx: Context) {
        val launch = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName) ?: return
        ctx.startActivity(Intent.makeRestartActivityTask(launch.component))
        Runtime.getRuntime().exit(0)
    }
}
