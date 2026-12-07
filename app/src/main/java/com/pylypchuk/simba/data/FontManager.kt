package com.pylypchuk.simba.data

import android.content.Context
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.graphics.fonts.FontStyle
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import com.pylypchuk.simba.L
import com.pylypchuk.simba.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Шрифт для читання. Сам Typeface створюється ліниво — запуск програми не сповільнюється.
 * [files] — файли власного шрифту (усі накреслення родини).
 */
class FontOption(
    val id: String,
    val name: String,
    val custom: Boolean = false,
    val files: List<File> = emptyList(),
    loader: () -> Typeface,
) {
    val typeface: Typeface by lazy { runCatching(loader).getOrDefault(Typeface.SERIF) }
}

/**
 * Вбудовані шрифти (Literata, системні) + шрифти TTF/OTF, які користувач додав сам.
 * Файли однієї родини (Name-Regular, Name-Bold, Name-Italic, Name-BoldItalic…) стають одним шрифтом
 * зі справжніми жирним і курсивом — так можна додати й будь-який шрифт, якого немає серед вбудованих.
 */
class FontManager(private val ctx: Context) {
    private val dir = File(ctx.filesDir, "fonts").apply { mkdirs() }

    private val builtIn: List<FontOption> = listOf(
        FontOption("literata", "Literata") { literata() },
        FontOption("serif", "Noto Serif") { Typeface.SERIF },
        FontOption("sans", "Roboto") { Typeface.SANS_SERIF },
        FontOption("sans-light", "Roboto Light") { Typeface.create("sans-serif-light", Typeface.NORMAL) },
        FontOption("sans-medium", "Roboto Medium") { Typeface.create("sans-serif-medium", Typeface.NORMAL) },
        FontOption("condensed", "Condensed") { Typeface.create("sans-serif-condensed", Typeface.NORMAL) },
        FontOption("mono", "Monospace") { Typeface.MONOSPACE },
        FontOption("serif-mono", "Courier") { Typeface.create("serif-monospace", Typeface.NORMAL) },
        FontOption("casual", "Casual") { Typeface.create("casual", Typeface.NORMAL) },
        FontOption("cursive", "Cursive") { Typeface.create("cursive", Typeface.NORMAL) },
        FontOption("smallcaps", "Small Caps") { Typeface.create("sans-serif-smallcaps", Typeface.NORMAL) },
    )

    private val _fonts = MutableStateFlow(builtIn + loadCustom())
    val fonts: StateFlow<List<FontOption>> = _fonts.asStateFlow()

    /**
     * Literata — варіативний шрифт (вісь wght). На Android 10+ збираємо справжню родину:
     * звичайний, жирний і два курсиви, тож жирне й курсив у книгах виглядають як слід.
     */
    private fun literata(): Typeface {
        val up = "fonts/literata_upright.ttf"
        val ital = "fonts/literata_italic.ttf"
        if (Build.VERSION.SDK_INT >= 29) {
            fun font(path: String, weight: Int, italic: Boolean) = Font.Builder(ctx.assets, path)
                .setFontVariationSettings("'wght' $weight")
                .setWeight(weight)
                .setSlant(if (italic) FontStyle.FONT_SLANT_ITALIC else FontStyle.FONT_SLANT_UPRIGHT)
                .build()
            val family = FontFamily.Builder(font(up, 400, false))
                .addFont(font(up, 700, false))
                .addFont(font(ital, 400, true))
                .addFont(font(ital, 700, true))
                .build()
            return Typeface.CustomFallbackBuilder(family).setSystemFallback("serif").build()
        }
        return Typeface.Builder(ctx.assets, up).setFontVariationSettings("'wght' 400").build()
    }

    /** Файл власного шрифту, розібраний за назвою: "Merriweather_Bold_Italic" → родина Merriweather, жирний курсив. */
    private class Face(val file: File, val key: String, val family: String, val bold: Boolean, val italic: Boolean)

    private fun face(f: File): Face {
        val words = f.nameWithoutExtension.split(SEPARATORS).flatMap { it.split(CAMEL) }.filter { it.isNotEmpty() }
        var end = words.size
        var bold = false
        var italic = false
        while (end > 1) {
            when (words[end - 1].lowercase()) {
                "regular", "normal" -> Unit
                "bold" -> bold = true
                "italic", "oblique" -> italic = true
                "bolditalic", "boldoblique" -> { bold = true; italic = true }
                else -> break
            }
            end--
        }
        if (end == words.size) return Face(f, f.nameWithoutExtension.lowercase(), f.nameWithoutExtension, false, false)
        val base = words.subList(0, end)
        return Face(
            f, base.joinToString("") { it.lowercase() },
            base.joinToString(" ").replaceFirstChar { it.titlecase() }, bold, italic,
        )
    }

    private fun loadCustom(): List<FontOption> =
        (dir.listFiles() ?: emptyArray()).filter { it.isFile }.map(::face).groupBy { it.key }.values
            .map { group ->
                // Звичайне накреслення — головне: за ним шрифт і впізнається (id лишається тим самим, що й до родин)
                val faces = group.sortedWith(compareBy({ it.bold }, { it.italic }, { it.file.name.lowercase() }))
                val main = faces.first()
                FontOption("file:${main.file.name}", main.family, custom = true, files = faces.map { it.file }) { family(faces) }
            }
            .sortedBy { it.name.lowercase() }

    private fun family(faces: List<Face>): Typeface {
        if (faces.size == 1 || Build.VERSION.SDK_INT < 29) return Typeface.createFromFile(faces.first().file)
        var builder: FontFamily.Builder? = null
        val seen = HashSet<Pair<Boolean, Boolean>>()
        for (f in faces) {
            if (!seen.add(f.bold to f.italic)) continue
            val font = Font.Builder(f.file)
                .setWeight(if (f.bold) 700 else 400)
                .setSlant(if (f.italic) FontStyle.FONT_SLANT_ITALIC else FontStyle.FONT_SLANT_UPRIGHT)
                .build()
            builder = builder?.addFont(font) ?: FontFamily.Builder(font)
        }
        return Typeface.CustomFallbackBuilder(builder!!.build()).setSystemFallback("serif").build()
    }

    /**
     * Шрифт, яким насправді читаємо. Невідомий id (видалений шрифт або колишній вбудований) —
     * беремо власний шрифт з тією ж назвою, якщо людина його додала, інакше Literata.
     */
    fun resolve(id: String): String {
        val list = _fonts.value
        if (list.any { it.id == id }) return id
        return list.firstOrNull { it.custom && it.name.equals(id, ignoreCase = true) }?.id ?: builtIn.first().id
    }

    fun typeface(id: String): Typeface {
        val real = resolve(id)
        return _fonts.value.firstOrNull { it.id == real }?.typeface ?: Typeface.SERIF
    }

    /** Додає один або кілька файлів (наприклад, усі накреслення родини); повертає шрифт, до якого вони увійшли. */
    suspend fun import(uris: List<Uri>): FontOption = withContext(Dispatchers.IO) {
        var last: File? = null
        var error: Throwable? = null
        for (uri in uris) {
            try {
                last = copy(uri)
            } catch (t: Throwable) {
                error = t
            }
        }
        _fonts.value = builtIn + loadCustom()
        val target = last ?: throw (error ?: IllegalArgumentException(L.s(R.string.font_error_read)))
        _fonts.value.first { o -> o.files.any { it.name == target.name } }
    }

    private fun copy(uri: Uri): File {
        var name = "font.ttf"
        runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst() && !c.isNull(0)) name = c.getString(0)
            }
        }
        val safe = name.replace(Regex("[^\\p{L}\\p{N}._ -]"), "_")
        val target = File(dir, if (safe.endsWith(".ttf", true) || safe.endsWith(".otf", true)) safe else "$safe.ttf")
        ctx.contentResolver.openInputStream(uri)?.use { input -> target.outputStream().use { input.copyTo(it) } }
        val tf = try {
            Typeface.createFromFile(target)
        } catch (t: Throwable) {
            target.delete(); throw IllegalArgumentException(L.s(R.string.font_error_not_font))
        }
        if (tf == Typeface.DEFAULT) {
            target.delete(); throw IllegalArgumentException(L.s(R.string.font_error_read))
        }
        return target
    }

    fun delete(option: FontOption) {
        if (!option.custom) return
        option.files.forEach { it.delete() }
        _fonts.value = builtIn + loadCustom()
    }

    private companion object {
        val SEPARATORS = Regex("[ _.-]+")
        val CAMEL = Regex("(?<=[a-z])(?=[A-Z])")
    }
}
