package com.pylypchuk.simba.data

import android.content.Context
import androidx.annotation.ColorRes
import androidx.annotation.StringRes
import com.pylypchuk.simba.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

enum class PageMode(@StringRes val label: Int) {
    HORIZONTAL(R.string.mode_horizontal), VERTICAL(R.string.mode_vertical), SCROLL(R.string.mode_scroll)
}

/** Анімація гортання в режимі "Гортання". */
enum class TurnStyle(@StringRes val label: Int, @StringRes val description: Int) {
    CURL(R.string.turn_curl, R.string.turn_curl_sub),
    SLIDE(R.string.turn_slide, R.string.turn_slide_sub),
    COVER(R.string.turn_cover, R.string.turn_cover_sub),
    FADE(R.string.turn_fade, R.string.turn_fade_sub),
    NONE(R.string.turn_none, R.string.turn_none_sub),
}

/** Швидкість анімації гортання: множник тривалості. */
enum class TurnSpeed(@StringRes val label: Int, val factor: Float) {
    FAST(R.string.speed_fast, 0.7f), NORMAL(R.string.speed_normal, 1f), SLOW(R.string.speed_slow, 1.45f)
}

/** Екранні наближення Pantone TCX та підібрані до них кольори для читання.
 * https://pmschart.com/pantone-color-of-the-year/
 * Для тексту й кнопок використовуємо контрастні відтінки, для декору — сам зразок.
 */
data class PaletteTones(
    val seed: Int,
    val paper: Int, val ink: Int, val accent: Int,
    val night: Int, val text: Int, val highlight: Int,
)

enum class AppPalette(@StringRes val label: Int, @ColorRes val badge: Int, val tones: PaletteTones? = null) {
    // Порядок у сітці палітр. У налаштуваннях зберігається ім’я, а не індекс.
    // Greenery 15-0343
    MATCHA(R.string.palette_matcha, R.color.badge_matcha, PaletteTones(
        0x88B04B, 0xEDF3D9, 0x29351F, 0x41631F, 0x192113, 0xE4EED4, 0xBCD986,
    )),
    // Emerald 17-5641
    EMERALD(R.string.palette_emerald, R.color.badge_emerald, PaletteTones(
        0x009473, 0xE5F5ED, 0x12362E, 0x00644F, 0x0C211D, 0xD9EFE4, 0x60DDB3,
    )),
    // Turquoise 15-5519
    LAGOON(R.string.palette_lagoon, R.color.badge_lagoon, PaletteTones(
        0x45B5AA, 0xDCF4F5, 0x103338, 0x00616B, 0x09232C, 0xD0EDF1, 0x61DCE1,
    )),

    // Classic Blue 19-4052
    BLUE(R.string.palette_blue, R.color.badge_blue, PaletteTones(
        0x0F4C81, 0xE6F1FC, 0x152F4B, 0x0F4C81, 0x101D31, 0xDCE9F9, 0x89C7FF,
    )),
    // Very Peri 17-3938
    PERI(R.string.palette_peri, R.color.badge_peri, PaletteTones(
        0x6667AB, 0xEFEDFF, 0x292747, 0x504894, 0x1C1932, 0xE9E4FF, 0xBAB4FF,
    )),
    // Ultra Violet 18-3838
    AMETHYST(R.string.palette_amethyst, R.color.badge_amethyst, PaletteTones(
        0x5F4B8B, 0xF2E8FC, 0x332046, 0x693696, 0x21132F, 0xEEE2FA, 0xD1A4FF,
    )),

    // Radiant Orchid 18-3224
    ORCHID(R.string.palette_orchid, R.color.badge_orchid, PaletteTones(
        0xB163A3, 0xFCEAF6, 0x41223E, 0x843771, 0x291627, 0xF6DFEF, 0xF4AEE0,
    )),
    // Rose Quartz 13-1520
    QUARTZ(R.string.palette_quartz, R.color.badge_quartz, PaletteTones(
        0xF7CAC9, 0xFBE6EA, 0x421E2D, 0x8C314E, 0x301620, 0xF7E0E5, 0xF7B2BD,
    )),
    CABERNET(R.string.palette_cabernet, R.color.badge_cabernet),

    // Tangerine Tango 17-1463
    TANGERINE(R.string.palette_tangerine, R.color.badge_tangerine, PaletteTones(
        0xDD4124, 0xFFECDC, 0x432518, 0xA13B15, 0x2A1913, 0xFFE5D6, 0xFFAC7C,
    )),
    // Mimosa 14-0848
    AMBER(R.string.palette_amber, R.color.badge_amber, PaletteTones(
        0xF0C05A, 0xFBEBCF, 0x382917, 0x79480C, 0x281B0F, 0xF8E8CD, 0xF0C05A,
    )),
    // Illuminating 13-0647
    SUN(R.string.palette_sun, R.color.badge_sun, PaletteTones(
        0xF5DF4D, 0xFFF5CB, 0x392F13, 0x735400, 0x251F10, 0xF7EACB, 0xF5DF4D,
    )),

    MOCHA(R.string.palette_mocha, R.color.badge_mocha),
    GRAPHITE(R.string.palette_graphite, R.color.badge_graphite),
    AMOLED(R.string.palette_amoled, R.color.badge_amoled),
}

data class ReadingTheme(
    val id: String,
    @StringRes val name: Int,
    val bg: Int,
    val fg: Int,
    val heading: Int,
    val dark: Boolean,
)

private fun c(v: Long) = v.toInt()

private fun rgb(value: Int) = value or 0xFF000000.toInt()

private val pairedThemes = AppPalette.entries.flatMap { style ->
    val t = style.tones ?: return@flatMap emptyList()
    val id = style.name.lowercase()
    listOf(
        ReadingTheme("${id}_light", style.label, rgb(t.paper), rgb(t.ink), rgb(t.accent), false),
        ReadingTheme("${id}_dark", style.label, rgb(t.night), rgb(t.text), rgb(t.highlight), true),
    )
}

val READING_THEMES = listOf(
    ReadingTheme("day", R.string.theme_day, c(0xFFFFFFFF), c(0xFF1F1B1B), c(0xFFB3261E), false),
    ReadingTheme("paper", R.string.theme_paper, c(0xFFFBF7F0), c(0xFF2D2A26), c(0xFFA4262C), false),
    ReadingTheme("sepia", R.string.theme_sepia, c(0xFFF3E7D3), c(0xFF5B4636), c(0xFF8E3B2E), false),
    ReadingTheme("rose", R.string.theme_rose, c(0xFFFFF0EE), c(0xFF3D2325), c(0xFFC62828), false),
    ReadingTheme("mint", R.string.theme_mint, c(0xFFE6F0E8), c(0xFF22332A), c(0xFF2E6B4F), false),
    ReadingTheme("sky", R.string.theme_sky, c(0xFFE9F0F7), c(0xFF1E2A36), c(0xFF2F5C8A), false),
    ReadingTheme("dusk", R.string.theme_dusk, c(0xFF2B2D31), c(0xFFD5D2CC), c(0xFFF28B82), true),
    ReadingTheme("night", R.string.theme_night, c(0xFF161214), c(0xFFC9BFC0), c(0xFFE57373), true),
    ReadingTheme("crimson", R.string.theme_crimson, c(0xFF230A0E), c(0xFFEAC8C8), c(0xFFFF8A80), true),
    ReadingTheme("amoled", R.string.theme_amoled, c(0xFF000000), c(0xFFA8A8A8), c(0xFFEF5350), true),
) + pairedThemes

data class ReaderSettings(
    val fontId: String = "literata",
    val fontSize: Float = 19f,
    val lineSpacing: Float = 1.35f,
    val paragraphSpacing: Float = 0.35f,
    val indent: Float = 1.5f,
    val marginH: Float = 22f,
    val marginV: Float = 14f,
    val justify: Boolean = true,
    val hyphenation: Boolean = true,
    val letterSpacing: Float = 0f,
    val boldText: Boolean = false,
    val themeId: String = "paper",
    val customBg: Int = c(0xFFF5ECE0),
    val customFg: Int = c(0xFF3A2A20),
    val pageMode: PageMode = PageMode.HORIZONTAL,
    val turnStyle: TurnStyle = TurnStyle.CURL,
    val turnSpeed: TurnSpeed = TurnSpeed.NORMAL,
    val tapZones: Boolean = true,
    val volumeKeys: Boolean = true,
    val keepScreenOn: Boolean = true,
    val showStatus: Boolean = true,
    val fullscreen: Boolean = true,
    val systemBrightness: Boolean = true,
    val brightness: Float = 0.5f,
    val pdfNight: Boolean = false,
    /** PDF/комікси: суцільна вертикальна прокрутка замість гортання сторінок. */
    val pdfVertical: Boolean = false,
    val lastDayTheme: String = "paper",
    val lastNightTheme: String = "night",
    /** Таймер сну: хвилин бездіяльності до згасання екрана (0 — вимкнено). */
    val sleepMinutes: Int = 0,
    /** Після згасання ще й заблокувати телефон (потрібен дозвіл адміністратора пристрою). */
    val sleepLock: Boolean = true,
) {
    /** Чи анімувати переходи між сторінками (у будь-якому режимі). */
    val animation: Boolean get() = turnStyle != TurnStyle.NONE

    /** Параметри, від яких залежить розбиття на сторінки. */
    fun layoutKey(): List<Any> = listOf(
        fontId, fontSize, lineSpacing, paragraphSpacing, indent, marginH, marginV,
        justify, hyphenation, letterSpacing, boldText, showStatus,
    )

    fun theme(): ReadingTheme = if (themeId == "custom") {
        val lum = (0.299 * ((customBg shr 16) and 0xFF) + 0.587 * ((customBg shr 8) and 0xFF) + 0.114 * (customBg and 0xFF)) / 255
        ReadingTheme("custom", R.string.theme_custom, customBg, customFg, customFg, lum < 0.5)
    } else READING_THEMES.firstOrNull { it.id == themeId } ?: READING_THEMES[1]

    fun toJson(): JSONObject = JSONObject()
        .put("fontId", fontId).put("fontSize", fontSize.toDouble()).put("lineSpacing", lineSpacing.toDouble())
        .put("paragraphSpacing", paragraphSpacing.toDouble()).put("indent", indent.toDouble())
        .put("marginH", marginH.toDouble()).put("marginV", marginV.toDouble()).put("justify", justify)
        .put("hyphenation", hyphenation).put("letterSpacing", letterSpacing.toDouble()).put("boldText", boldText)
        .put("themeId", themeId).put("customBg", customBg).put("customFg", customFg).put("pageMode", pageMode.name)
        .put("turnStyle", turnStyle.name).put("turnSpeed", turnSpeed.name)
        .put("tapZones", tapZones).put("volumeKeys", volumeKeys)
        .put("keepScreenOn", keepScreenOn).put("showStatus", showStatus).put("fullscreen", fullscreen)
        .put("systemBrightness", systemBrightness).put("brightness", brightness.toDouble()).put("pdfNight", pdfNight)
        .put("pdfVertical", pdfVertical)
        .put("lastDayTheme", lastDayTheme).put("lastNightTheme", lastNightTheme)
        .put("sleepMinutes", sleepMinutes).put("sleepLock", sleepLock)

    companion object {
        fun fromJson(o: JSONObject): ReaderSettings {
            val d = ReaderSettings()
            fun f(k: String, def: Float) = o.optDouble(k, def.toDouble()).toFloat()
            return ReaderSettings(
                fontId = o.optString("fontId", d.fontId),
                fontSize = f("fontSize", d.fontSize),
                lineSpacing = f("lineSpacing", d.lineSpacing),
                paragraphSpacing = f("paragraphSpacing", d.paragraphSpacing),
                indent = f("indent", d.indent),
                marginH = f("marginH", d.marginH),
                marginV = f("marginV", d.marginV),
                justify = o.optBoolean("justify", d.justify),
                hyphenation = o.optBoolean("hyphenation", d.hyphenation),
                letterSpacing = f("letterSpacing", d.letterSpacing),
                boldText = o.optBoolean("boldText", d.boldText),
                themeId = o.optString("themeId", d.themeId),
                customBg = o.optInt("customBg", d.customBg),
                customFg = o.optInt("customFg", d.customFg),
                pageMode = runCatching { PageMode.valueOf(o.optString("pageMode")) }.getOrDefault(d.pageMode),
                // До версії 1.3 був лише перемикач "анімація": увімкнена → тепер книжкове гортання
                turnStyle = runCatching { TurnStyle.valueOf(o.optString("turnStyle")) }.getOrElse {
                    if (o.optBoolean("animation", true)) TurnStyle.CURL else TurnStyle.NONE
                },
                turnSpeed = runCatching { TurnSpeed.valueOf(o.optString("turnSpeed")) }.getOrDefault(d.turnSpeed),
                tapZones = o.optBoolean("tapZones", d.tapZones),
                volumeKeys = o.optBoolean("volumeKeys", d.volumeKeys),
                keepScreenOn = o.optBoolean("keepScreenOn", d.keepScreenOn),
                showStatus = o.optBoolean("showStatus", d.showStatus),
                fullscreen = o.optBoolean("fullscreen", d.fullscreen),
                systemBrightness = o.optBoolean("systemBrightness", d.systemBrightness),
                brightness = f("brightness", d.brightness),
                pdfNight = o.optBoolean("pdfNight", d.pdfNight),
                pdfVertical = o.optBoolean("pdfVertical", d.pdfVertical),
                lastDayTheme = o.optString("lastDayTheme", d.lastDayTheme),
                lastNightTheme = o.optString("lastNightTheme", d.lastNightTheme),
                sleepMinutes = o.optInt("sleepMinutes", d.sleepMinutes),
                sleepLock = o.optBoolean("sleepLock", d.sleepLock),
            )
        }
    }
}

enum class SortMode(@StringRes val label: Int) {
    RECENT(R.string.sort_recent), ADDED(R.string.sort_added), TITLE(R.string.sort_title), AUTHOR(R.string.sort_author)
}

data class AppSettings(
    val themeMode: Int = 0, // 0 — як у системі, 1 — світла, 2 — темна
    val sort: SortMode = SortMode.RECENT,
    val grid: Boolean = true,
    /** Мова інтерфейсу: "" — як у системі, інакше код (en, uk, de, es, it, fr). */
    val language: String = "",
    val palette: AppPalette = AppPalette.CABERNET,
    /** Колір іконки застосунку: null — як колірна тема. */
    val iconPalette: AppPalette? = null,
    /** Що показувати на головному екрані над книгами. */
    val homeContinue: Boolean = true,
    val homeShortcuts: Boolean = true,
    val homeReadLists: Boolean = true,
    /** Полиця бібліотеки: 0 — книги, 1 — манга й манхва. */
    val shelf: Int = 0,
) {
    val homeAnything: Boolean get() = homeContinue || homeShortcuts || homeReadLists
}

class SettingsRepository(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("simba", Context.MODE_PRIVATE)

    private val _reader = MutableStateFlow(
        prefs.getString("reader", null)?.let { runCatching { ReaderSettings.fromJson(JSONObject(it)) }.getOrNull() }
            ?: ReaderSettings()
    )
    val reader: StateFlow<ReaderSettings> = _reader.asStateFlow()

    private val _app = MutableStateFlow(
        AppSettings(
            themeMode = prefs.getInt("themeMode", 0),
            sort = runCatching { SortMode.valueOf(prefs.getString("sort", null) ?: "") }.getOrDefault(SortMode.RECENT),
            grid = prefs.getBoolean("grid", true),
            language = prefs.getString("language", "") ?: "",
            // Зберігаємо ключ попередніх версій, щоб не скинути вибір користувача.
            palette = runCatching { AppPalette.valueOf(prefs.getString("darkStyle", null) ?: "") }.getOrDefault(AppPalette.CABERNET),
            iconPalette = prefs.getString("iconPalette", null)?.let { n -> AppPalette.entries.firstOrNull { it.name == n } },
            homeContinue = prefs.getBoolean("homeContinue", true),
            homeShortcuts = prefs.getBoolean("homeShortcuts", true),
            homeReadLists = prefs.getBoolean("homeReadLists", true),
            shelf = prefs.getInt("shelf", 0),
        )
    )
    val app: StateFlow<AppSettings> = _app.asStateFlow()

    fun updateReader(transform: (ReaderSettings) -> ReaderSettings) {
        val v = transform(_reader.value)
        _reader.value = v
        prefs.edit().putString("reader", v.toJson().toString()).apply()
    }

    fun updateApp(transform: (AppSettings) -> AppSettings) {
        val v = transform(_app.value)
        _app.value = v
        prefs.edit().putInt("themeMode", v.themeMode).putString("sort", v.sort.name).putBoolean("grid", v.grid)
            .putString("language", v.language).putString("darkStyle", v.palette.name)
            .putString("iconPalette", v.iconPalette?.name)
            .putBoolean("homeContinue", v.homeContinue).putBoolean("homeShortcuts", v.homeShortcuts)
            .putBoolean("homeReadLists", v.homeReadLists).putInt("shelf", v.shelf).commit()
    }
}
