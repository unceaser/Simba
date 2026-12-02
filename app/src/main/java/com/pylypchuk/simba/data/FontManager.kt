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

/** Шрифт для читання. Сам Typeface створюється ліниво — запуск програми не сповільнюється. */
class FontOption(val id: String, val name: String, val custom: Boolean = false, loader: () -> Typeface) {
    val typeface: Typeface by lazy { runCatching(loader).getOrDefault(Typeface.SERIF) }
}

/** Вбудовані шрифти (Literata, Bookerly, системні) + шрифти TTF/OTF, які користувач додав сам. */
class FontManager(private val ctx: Context) {
    private val dir = File(ctx.filesDir, "fonts").apply { mkdirs() }

    /**
     * Bookerly — власність Amazon, тому в публічному репозиторії його немає. Якщо файли шрифту
     * покласти в assets/fonts (bookerly_*.ttf), він з'явиться у виборі сам.
     */
    private val hasBookerly = runCatching { ctx.assets.open("fonts/bookerly_regular.ttf").close() }.isSuccess

    private val builtIn: List<FontOption> = listOfNotNull(
        FontOption("literata", "Literata") { literata() },
        if (hasBookerly) FontOption("bookerly", "Bookerly") { bookerly() } else null,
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

    private fun bookerly(): Typeface {
        if (Build.VERSION.SDK_INT >= 29) {
            fun font(name: String, weight: Int, italic: Boolean) = Font.Builder(ctx.assets, "fonts/$name.ttf")
                .setWeight(weight)
                .setSlant(if (italic) FontStyle.FONT_SLANT_ITALIC else FontStyle.FONT_SLANT_UPRIGHT)
                .build()
            val family = FontFamily.Builder(font("bookerly_regular", 400, false))
                .addFont(font("bookerly_bold", 700, false))
                .addFont(font("bookerly_italic", 400, true))
                .addFont(font("bookerly_bold_italic", 700, true))
                .build()
            return Typeface.CustomFallbackBuilder(family).setSystemFallback("serif").build()
        }
        return Typeface.createFromAsset(ctx.assets, "fonts/bookerly_regular.ttf")
    }

    private fun loadCustom(): List<FontOption> =
        (dir.listFiles() ?: emptyArray()).sortedBy { it.name.lowercase() }.map { f ->
            FontOption("file:${f.name}", f.nameWithoutExtension, custom = true) { Typeface.createFromFile(f) }
        }

    fun typeface(id: String): Typeface = _fonts.value.firstOrNull { it.id == id }?.typeface ?: Typeface.SERIF

    suspend fun import(uri: Uri): FontOption = withContext(Dispatchers.IO) {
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
        val option = FontOption("file:${target.name}", target.nameWithoutExtension, custom = true) { tf }
        _fonts.value = _fonts.value.filterNot { it.id == option.id } + option
        option
    }

    fun delete(option: FontOption) {
        if (!option.custom) return
        File(dir, option.id.removePrefix("file:")).delete()
        _fonts.value = _fonts.value.filterNot { it.id == option.id }
    }
}
