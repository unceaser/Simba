package com.pylypchuk.simba.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.compose.ui.graphics.Brush
import androidx.core.graphics.ColorUtils
import com.pylypchuk.simba.data.AppPalette
import com.pylypchuk.simba.data.PaletteTones
import com.pylypchuk.simba.reader.findActivity

val SimbaCrimson = Color(0xFF8B1520)
val SimbaRed = Color(0xFFE53935)
val SimbaCoral = Color(0xFFFF8A80)

val LocalDarkTheme = staticCompositionLocalOf { false }

private val LightColors = lightColorScheme(
    primary = Color(0xFFB3261E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDAD5),
    onPrimaryContainer = Color(0xFF410001),
    secondary = Color(0xFF775651),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFDAD5),
    onSecondaryContainer = Color(0xFF2C1512),
    tertiary = Color(0xFF8C4A00),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDCC2),
    onTertiaryContainer = Color(0xFF2E1500),
    background = Color(0xFFFFF8F6),
    onBackground = Color(0xFF231918),
    surface = Color(0xFFFFF8F6),
    onSurface = Color(0xFF231918),
    surfaceVariant = Color(0xFFF5DDDA),
    onSurfaceVariant = Color(0xFF534341),
    surfaceTint = Color(0xFFB3261E),
    inverseSurface = Color(0xFF392E2C),
    inverseOnSurface = Color(0xFFFFEDEA),
    inversePrimary = Color(0xFFFFB4A9),
    outline = Color(0xFF857370),
    outlineVariant = Color(0xFFD8C2BE),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFFF0EE),
    surfaceContainer = Color(0xFFFCEAE7),
    surfaceContainerHigh = Color(0xFFF6E4E1),
    surfaceContainerHighest = Color(0xFFF1DEDB),
)

/*
 * Темні палітри. Акценти натхненні відтінками Pantone:
 * Living Coral 16-1546, Viva Magenta 18-1750, Peach Fuzz 13-1023, Mocha Mousse 17-1230,
 * Cabernet 19-1724, Chili Pepper 19-1557, Black Beauty 19-3911. Значення — наближені sRGB.
 */

/** Спільний "кістяк" темної схеми: різняться лише поверхні та акценти. */
private fun darkScheme(
    primary: Color,
    onPrimary: Color,
    primaryContainer: Color,
    onPrimaryContainer: Color,
    secondary: Color,
    secondaryContainer: Color,
    onSecondaryContainer: Color,
    tertiary: Color,
    tertiaryContainer: Color,
    background: Color,
    lowest: Color,
    low: Color,
    container: Color,
    high: Color,
    highest: Color,
    variant: Color,
    onSurface: Color,
    onVariant: Color,
    outline: Color,
) = darkColorScheme(
    primary = primary,
    onPrimary = onPrimary,
    primaryContainer = primaryContainer,
    onPrimaryContainer = onPrimaryContainer,
    secondary = secondary,
    onSecondary = Color(0xFF3E2215),
    secondaryContainer = secondaryContainer,
    onSecondaryContainer = onSecondaryContainer,
    tertiary = tertiary,
    onTertiary = Color(0xFF3A2219),
    tertiaryContainer = tertiaryContainer,
    onTertiaryContainer = Color(0xFFF7DDD0),
    background = background,
    onBackground = onSurface,
    surface = background,
    onSurface = onSurface,
    surfaceVariant = variant,
    onSurfaceVariant = onVariant,
    surfaceTint = primary,
    inverseSurface = onSurface,
    inverseOnSurface = high,
    inversePrimary = Color(0xFFB3261E),
    outline = outline,
    outlineVariant = variant,
    surfaceContainerLowest = lowest,
    surfaceContainerLow = low,
    surfaceContainer = container,
    surfaceContainerHigh = high,
    surfaceContainerHighest = highest,
    scrim = Color.Black,
)

/** Cabernet — теплий винний нуар: Living Coral на глибокому бордо, контейнери Viva Magenta. */
private val CabernetColors = darkScheme(
    primary = Color(0xFFFF6F61), onPrimary = Color(0xFF3D0B08),
    primaryContainer = Color(0xFFBB2649), onPrimaryContainer = Color(0xFFFFF0F2),
    secondary = Color(0xFFFFBE98), secondaryContainer = Color(0xFF5A3A2C), onSecondaryContainer = Color(0xFFFFDCC6),
    tertiary = Color(0xFFD8B3A0), tertiaryContainer = Color(0xFF5C4033),
    background = Color(0xFF160F10), lowest = Color(0xFF100A0B), low = Color(0xFF1F1517),
    container = Color(0xFF251A1C), high = Color(0xFF2F2124), highest = Color(0xFF3A2A2E), variant = Color(0xFF4A3337),
    onSurface = Color(0xFFF3E4E2), onVariant = Color(0xFFD9BFC1), outline = Color(0xFFA38689),
)

/** Mocha — еспресо з теплим коралом (Mocha Mousse, Peach Fuzz). */
private val MochaColors = darkScheme(
    primary = Color(0xFFF08A70), onPrimary = Color(0xFF3E130A),
    primaryContainer = Color(0xFF7A5444), onPrimaryContainer = Color(0xFFFFF1EA),
    secondary = Color(0xFFFFBE98), secondaryContainer = Color(0xFF5E4232), onSecondaryContainer = Color(0xFFFFDCC6),
    tertiary = Color(0xFFE2C1A8), tertiaryContainer = Color(0xFF5C4537),
    background = Color(0xFF15110F), lowest = Color(0xFF0F0C0A), low = Color(0xFF1E1916),
    container = Color(0xFF241E1A), high = Color(0xFF2E2621), highest = Color(0xFF39302A), variant = Color(0xFF4A3F37),
    onSurface = Color(0xFFF1E6DF), onVariant = Color(0xFFD6C3B8), outline = Color(0xFF9F8D82),
)

/** Graphite — холодний нейтральний графіт (Black Beauty) з коралово-червоним акцентом. */
private val GraphiteColors = darkScheme(
    primary = Color(0xFFFF6F61), onPrimary = Color(0xFF3D0B08),
    primaryContainer = Color(0xFF9B1B30), onPrimaryContainer = Color(0xFFFFE3E3),
    secondary = Color(0xFFFFBE98), secondaryContainer = Color(0xFF4A3B33), onSecondaryContainer = Color(0xFFFFDCC6),
    tertiary = Color(0xFFC9C3D6), tertiaryContainer = Color(0xFF45434F),
    background = Color(0xFF121214), lowest = Color(0xFF0C0C0E), low = Color(0xFF1B1B1E),
    container = Color(0xFF212125), high = Color(0xFF2A2A2F), highest = Color(0xFF35353A), variant = Color(0xFF45454B),
    onSurface = Color(0xFFECEBEF), onVariant = Color(0xFFC7C5CC), outline = Color(0xFF918F97),
)

/** AMOLED — чисто чорне тло: пікселі OLED-екрана вимкнені, батарея економиться. */
private val AmoledColors = darkScheme(
    primary = Color(0xFFFF6F61), onPrimary = Color(0xFF3D0B08),
    primaryContainer = Color(0xFF8E1022), onPrimaryContainer = Color(0xFFFFDAD7),
    secondary = Color(0xFFFFBE98), secondaryContainer = Color(0xFF3D2A22), onSecondaryContainer = Color(0xFFFFDCC6),
    tertiary = Color(0xFFD8B3A0), tertiaryContainer = Color(0xFF3A2C25),
    background = Color.Black, lowest = Color.Black, low = Color(0xFF0B0B0C),
    container = Color(0xFF111113), high = Color(0xFF19191C), highest = Color(0xFF222226), variant = Color(0xFF2C2C31),
    onSurface = Color(0xFFEDEDED), onVariant = Color(0xFFBDBDC2), outline = Color(0xFF7E7E86),
)

// Тоновані нейтральні поверхні. Змішуємо в sRGB, щоб кольори збігалися зі зразками.
private fun rgb(value: Int) = Color(value or 0xFF000000.toInt())

private fun tone(from: Int, to: Int, amount: Float) =
    rgb(ColorUtils.blendARGB(from, to, amount))

private fun pairedScheme(t: PaletteTones, dark: Boolean): ColorScheme {
    val ink = if (dark) t.text else t.ink
    val base = if (dark) t.night else t.paper
    val accent = if (dark) t.highlight else t.accent
    fun surface(level: Float) = if (dark) tone(base, ink, level) else tone(0xFFFFFF, base, level)
    fun text(fade: Float) = tone(ink, base, fade)
    val background = surface(if (dark) 0f else .34f)
    val primary = rgb(accent)
    val foreground = text(0f)
    val onAccent = if (dark) surface(0f) else Color.White
    val muted = text(.24f)
    val strong = tone(base, t.seed, if (dark) .29f else .34f)
    val soft = tone(base, accent, .11f)
    val scheme = if (dark) darkColorScheme() else lightColorScheme()
    return scheme.copy(
        primary = primary, onPrimary = onAccent,
        primaryContainer = strong, onPrimaryContainer = foreground,
        secondary = muted, onSecondary = onAccent,
        secondaryContainer = soft, onSecondaryContainer = foreground,
        tertiary = tone(accent, ink, .32f), onTertiary = onAccent,
        tertiaryContainer = tone(base, t.seed, .17f), onTertiaryContainer = foreground,
        surfaceTint = primary, background = background, onBackground = foreground,
        surface = background, onSurface = foreground,
        surfaceVariant = soft, onSurfaceVariant = muted,
        outline = text(.43f), outlineVariant = text(.79f),
        inverseSurface = foreground, inverseOnSurface = background,
        inversePrimary = rgb(if (dark) t.accent else t.highlight),
        surfaceDim = if (dark) background else text(.93f),
        surfaceBright = if (dark) surface(.16f) else Color.White,
        surfaceContainerLowest = if (dark) tone(base, 0, .25f) else Color.White,
        surfaceContainerLow = surface(if (dark) .028f else .55f),
        surfaceContainer = surface(if (dark) .052f else .80f),
        surfaceContainerHigh = surface(if (dark) .082f else 1f),
        surfaceContainerHighest = if (dark) surface(.12f) else text(.95f),
    )
}

// Класичні палітри зберігають оригінальні темні схеми. Світлі варіанти
// стосуються лише інтерфейсу й не додають дублікати тем до читалки.
private val AppPalette.lightTones: PaletteTones?
    get() = when (this) {
        AppPalette.MOCHA -> PaletteTones(
            0xA47864, 0xF4E5D8, 0x38251B, 0x774127, 0x271810, 0xF1E6DF, 0xFFBE98,
        )
        AppPalette.GRAPHITE -> PaletteTones(
            0x8794A5, 0xE6ECF2, 0x192430, 0x384C63, 0x151D28, 0xECEBEF, 0xC1D4EA,
        )
        AppPalette.AMOLED -> PaletteTones(
            0xA0A0A0, 0xFFFFFF, 0x101010, 0x000000, 0x000000, 0xEDEDED, 0xFFFFFF,
        )
        else -> tones
    }

private val schemes = AppPalette.entries.associateWith { style ->
    val light = style.lightTones?.let { pairedScheme(it, false) } ?: LightColors
    val dark = when (style) {
        AppPalette.CABERNET -> CabernetColors
        AppPalette.MOCHA -> MochaColors
        AppPalette.GRAPHITE -> GraphiteColors
        AppPalette.AMOLED -> AmoledColors
        else -> pairedScheme(requireNotNull(style.tones), true)
    }
    light to dark
}

fun simbaColorScheme(dark: Boolean, style: AppPalette = AppPalette.CABERNET): ColorScheme {
    val pair = schemes.getValue(style)
    return if (dark) pair.second else pair.first
}

val LocalPalette = staticCompositionLocalOf { AppPalette.CABERNET }

@Composable
fun simbaBadgeColors(): List<Color> {
    val palette = LocalPalette.current
    val center = colorResource(palette.badge)
    val edge = if (palette == AppPalette.CABERNET) Color(0xFF7A111B) else lerp(center, Color.Black, .28f)
    return listOf(center, edge)
}

@Composable
fun activeTones(): PaletteTones? =
    if (LocalDarkTheme.current) LocalPalette.current.tones else LocalPalette.current.lightTones

/** Білий текст на обкладинках та шапках має читатися й у жовтій палітрі. */
@Composable
fun bannerBrush(): Brush {
    val t = activeTones()
    val stops = if (t == null) listOf(Color(0xFFC62835), Color(0xFF8B1520), Color(0xFF4A0A10))
    else listOf(tone(t.accent, t.seed, .14f), tone(t.accent, t.night, .42f), tone(t.night, 0, .15f))
    return Brush.linearGradient(stops)
}

private val base = Typography()
private val SimbaTypography = base.copy(
    headlineSmall = base.headlineSmall.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold),
    headlineMedium = base.headlineMedium.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold),
    displaySmall = base.displaySmall.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
)

val LogoTextStyle = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Black, fontSize = 26.sp, letterSpacing = 0.5.sp)

/** @param mode 0 — як у системі, 1 — світла, 2 — темна */
@Composable
fun SimbaTheme(mode: Int, palette: AppPalette = AppPalette.CABERNET, content: @Composable () -> Unit) {
    val dark = when (mode) {
        1 -> false
        2 -> true
        else -> isSystemInDarkTheme()
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        DisposableEffect(dark) {
            view.context.findActivity()?.window?.let { w ->
                val c = WindowCompat.getInsetsController(w, view)
                c.isAppearanceLightStatusBars = !dark
                c.isAppearanceLightNavigationBars = !dark
            }
            onDispose { }
        }
    }
    CompositionLocalProvider(LocalDarkTheme provides dark, LocalPalette provides palette) {
        MaterialTheme(
            colorScheme = simbaColorScheme(dark, palette),
            typography = SimbaTypography,
            content = content,
        )
    }
}
