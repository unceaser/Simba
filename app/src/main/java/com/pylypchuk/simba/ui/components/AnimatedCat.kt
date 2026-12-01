package com.pylypchuk.simba.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pylypchuk.simba.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

private fun p(d: String): Path = PathParser().parsePathString(d).toPath()

/** Частини мордочки (ті самі контури, що й у логотипі ic_cat_logo, координати 0..100). */
private object CatShape {
    val earLeft = p("M16,52 L21,11 L47,31 Z")
    val earRight = p("M84,52 L79,11 L53,31 Z")
    val earInnerLeft = p("M25,40 L27,20 L41,31 Z")
    val earInnerRight = p("M75,40 L73,20 L59,31 Z")
    val head = p("M13,58 A37,32 0 1,0 87,58 A37,32 0 1,0 13,58 Z")
    val shade = p("M15,66 A37,32 0 0,0 85,66 A40,10 0 0,0 15,66 Z")
    val stripes = p("M50,28 L50,37 M42,30 L44,37 M58,30 L56,37")
    val muzzle = p("M34.5,70 A9.5,8.5 0 1,0 53.5,70 A9.5,8.5 0 1,0 34.5,70 Z M46.5,70 A9.5,8.5 0 1,0 65.5,70 A9.5,8.5 0 1,0 46.5,70 Z")
    val nose = p("M44.5,62.5 Q50,60.5 55.5,62.5 Q52.5,67.5 50,68 Q47.5,67.5 44.5,62.5 Z")
    val mouth = p("M50,68 L50,71 M50,71 Q46.5,75.5 42.5,72.5 M50,71 Q53.5,75.5 57.5,72.5")
    val whiskersLeft = p("M35,66 L9,61 M35,70 L8,71 M36,74 L11,80")
    val whiskersRight = p("M65,66 L91,61 M65,70 L92,71 M64,74 L89,80")

    /** Пухнастий "комір" регдола по щоках. */
    val ruffLeft = p("M15,60 L8,65 L15,68 L9,75 L18,75 L14,82 L23,80 L22,87 L31,83 L33,74 L22,64 Z")
    val ruffRight = p("M85,60 L92,65 L85,68 L91,75 L82,75 L86,82 L77,80 L78,87 L69,83 L67,74 L78,64 Z")

    /** Біла перевернута "V" на мордочці регдола-біколора. */
    val blaze = p("M50,33 C47,44 42,55 37,68 Q50,74 63,68 C58,55 53,44 50,33 Z")
}

/** Забарвлення котика. */
class CatLook(
    val badge: List<Color>,
    val ear: Color,
    val earInner: Color,
    val head: Color,
    val shade: Color,
    val stripes: Color? = null,
    val mask: Color? = null,
    val blaze: Color? = null,
    val ruff: Color? = null,
    val sheen: Boolean = false,
    val iris: Color,
    val irisRim: Color,
    val pupil: Color,
    val pupilWidth: Float = 5.2f,
    val muzzle: Color,
    val nose: Color,
    val mouth: Color,
    val whiskers: Color,
    val heart: Color,
    val bubbleText: Color,
)

object CatLooks {
    /** Simba — рудо-червоний таббі, логотип застосунку. */
    val Simba = CatLook(
        badge = listOf(Color(0xFFB3202F), Color(0xFF7A111B)),
        ear = Color(0xFFE53935), earInner = Color(0xFFFF8A80),
        head = Color(0xFFEF5350), shade = Color(0xFFE53935), stripes = Color(0xFFC62828),
        iris = Color(0xFFFFD54F), irisRim = Color(0xFFFFC107), pupil = Color(0xFF2B0A0A),
        muzzle = Color(0xFFFFEBEE), nose = Color(0xFFC62828), mouth = Color(0xFFB71C1C),
        whiskers = Color(0xFFFFEBEE).copy(alpha = 0.9f),
        heart = Color(0xFFFF8A80), bubbleText = Color(0xFF8B1520),
    )

    /** Регдол (seal bicolor): кремова шубка, темна маска й вушка, блакитні очі. */
    val Ragdoll = CatLook(
        badge = listOf(Color(0xFF9DB6E0), Color(0xFF4C6AA3)),
        ear = Color(0xFF5E4536), earInner = Color(0xFFC9A39B),
        head = Color(0xFFF6EEE3), shade = Color(0xFFEDE1D2),
        mask = Color(0xFF6E5444), blaze = Color(0xFFFFFFFF), ruff = Color(0xFFFBF6EE),
        iris = Color(0xFF5AA7F0), irisRim = Color(0xFF1F5FA6), pupil = Color(0xFF0F1A2B), pupilWidth = 6.4f,
        muzzle = Color(0xFFFFFFFF), nose = Color(0xFFE79AA4), mouth = Color(0xFF9A6A64),
        whiskers = Color.White,
        heart = Color(0xFFFFB3C7), bubbleText = Color(0xFF2F4F8A),
    )

    /** Чорний кіт: глянцева шерсть і жовто-зелені очі. */
    val Black = CatLook(
        badge = listOf(Color(0xFFF7C95C), Color(0xFFCF8A1E)),
        ear = Color(0xFF1D1A1E), earInner = Color(0xFF4A3A42),
        head = Color(0xFF221E23), shade = Color(0xFF161317), sheen = true,
        iris = Color(0xFFD7E35A), irisRim = Color(0xFF8DB83A), pupil = Color(0xFF0B0A0C), pupilWidth = 4.6f,
        muzzle = Color(0xFF2C272D), nose = Color(0xFF3E3339), mouth = Color(0xFF6E6268),
        whiskers = Color.White.copy(alpha = 0.85f),
        heart = Color(0xFFFFD166), bubbleText = Color(0xFF6B4A0E),
    )
}

private class Heart(val id: Int, val dx: Float, val size: Float)

/**
 * Живий котик: кліпає, роздивляється, ворушить вухами й вусами, легенько хитає головою.
 * Торкніться — підстрибне, скаже "мяу" й випустить сердечка.
 * [seed] зсуває ритм анімацій, щоб кілька котиків поруч не кліпали синхронно.
 */
@Composable
fun AnimatedCatBadge(
    size: Dp,
    modifier: Modifier = Modifier,
    look: CatLook = CatLooks.Simba,
    description: String = stringResource(R.string.cat_description),
    say: String = stringResource(R.string.cat_meow),
    seed: Int = 0,
) {
    val t = rememberInfiniteTransition(label = "cat")
    val blinkCycle = 4200 + seed * 730
    val blink by t.animateFloat(
        1f, 1f,
        infiniteRepeatable(
            keyframes {
                durationMillis = blinkCycle
                val b = blinkCycle - 1300
                1f at 0; 1f at b; 0.08f at b + 100; 1f at b + 210; 1f at b + 600; 0.08f at b + 680; 1f at b + 780
            }
        ),
        label = "blink",
    )
    val lookCycle = 7000 + seed * 1100
    val lookX by t.animateFloat(
        0f, 0f,
        infiniteRepeatable(
            keyframes {
                durationMillis = lookCycle
                val s = if (seed % 2 == 0) 1f else -1f
                0f at 0; 0f at 1200; -2.6f * s at 1600 using FastOutSlowInEasing; -2.6f * s at 2600
                2.6f * s at 3300 using FastOutSlowInEasing; 2.6f * s at 4400; 0f at 4900 using FastOutSlowInEasing
            }
        ),
        label = "look",
    )
    val earCycleR = 5300 + seed * 600
    val earR by t.animateFloat(
        0f, 0f,
        infiniteRepeatable(
            keyframes {
                durationMillis = earCycleR
                val b = earCycleR - 1000
                0f at 0; 0f at b; -14f at b + 120; 0f at b + 260; -9f at b + 380; 0f at b + 520
            }
        ),
        label = "earR",
    )
    val earCycleL = 8100 + seed * 500
    val earL by t.animateFloat(
        0f, 0f,
        infiniteRepeatable(
            keyframes {
                durationMillis = earCycleL
                val b = earCycleL - 1200
                0f at 0; 0f at b; 12f at b + 120; 0f at b + 280
            }
        ),
        label = "earL",
    )
    val whisk by t.animateFloat(
        -2.5f, 2.5f,
        infiniteRepeatable(tween(1300 + seed * 170, easing = FastOutSlowInEasing), repeatMode = RepeatMode.Reverse),
        label = "whiskers",
    )
    val tilt by t.animateFloat(
        -3f, 3f,
        infiniteRepeatable(tween(2600 + seed * 300, easing = FastOutSlowInEasing), repeatMode = RepeatMode.Reverse),
        label = "tilt",
    )

    val jump = remember { Animatable(0f) }
    val squash = remember { Animatable(1f) }
    val hearts = remember { mutableStateListOf<Heart>() }
    var meow by remember { mutableIntStateOf(0) }
    var nextHeart by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val jumpPx = with(LocalDensity.current) { (size * 0.32f).toPx() }

    Box(
        modifier.size(size * 1.5f),
        contentAlignment = Alignment.Center,
    ) {
        // Сердечка злітають угору
        hearts.forEach { h ->
            key(h.id) { FloatingHeart(h, size, look.heart) { hearts.remove(h) } }
        }
        Box(
            Modifier
                .size(size)
                .graphicsLayer {
                    translationY = jump.value
                    scaleX = 2f - squash.value
                    scaleY = squash.value
                }
                .shadow(16.dp, CircleShape)
                .clip(CircleShape)
                .background(Brush.radialGradient(look.badge))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    meow++
                    repeat(3) {
                        hearts.add(Heart(nextHeart++, Random.nextFloat() * 1.2f - 0.6f, 0.16f + Random.nextFloat() * 0.1f))
                    }
                    scope.launch {
                        squash.animateTo(0.86f, tween(90))
                        launch { squash.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy)) }
                        jump.animateTo(-jumpPx, tween(180, easing = FastOutSlowInEasing))
                        jump.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
                    }
                }
                .semantics { contentDescription = description },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize().padding(size * 0.09f)) {
                drawCat(look, blink, lookX, earL, earR, whisk, tilt)
            }
        }
        // "Мяу!" — коротка бульбашка після дотику
        if (meow > 0) {
            key(meow) { MeowBubble(size, say, look.bubbleText) }
        }
    }
}

@Composable
private fun MeowBubble(size: Dp, text: String, color: Color) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        a.animateTo(1f, tween(160))
        delay(900)
        a.animateTo(0f, tween(300))
    }
    Box(Modifier.size(size * 1.5f), contentAlignment = Alignment.TopEnd) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color.White,
            modifier = Modifier.graphicsLayer {
                alpha = a.value
                scaleX = 0.7f + 0.3f * a.value
                scaleY = 0.7f + 0.3f * a.value
            },
        ) {
            Text(
                text,
                color = color,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun FloatingHeart(h: Heart, size: Dp, color: Color, onDone: () -> Unit) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(1300, easing = LinearEasing))
        onDone()
    }
    val travel = size.value * 0.9f
    Box(
        Modifier
            .offset(x = (h.dx * size.value * 0.5f).dp, y = (-travel * progress.value).dp)
            .size(size * h.size)
            .graphicsLayer {
                alpha = 1f - progress.value
                rotationZ = h.dx * 25f * progress.value
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = this.size.width
            val heart = Path().apply {
                moveTo(w * 0.5f, w * 0.9f)
                cubicTo(w * -0.25f, w * 0.35f, w * 0.2f, w * -0.1f, w * 0.5f, w * 0.25f)
                cubicTo(w * 0.8f, w * -0.1f, w * 1.25f, w * 0.35f, w * 0.5f, w * 0.9f)
                close()
            }
            drawPath(heart, color)
        }
    }
}

private fun DrawScope.drawCat(c: CatLook, blink: Float, look: Float, earL: Float, earR: Float, whisk: Float, tilt: Float) {
    val k = size.minDimension / 100f
    scale(k, k, pivot = Offset.Zero) {
        rotate(tilt, pivot = Offset(50f, 90f)) {
            val earStroke = Stroke(width = 4f, join = StrokeJoin.Round)
            rotate(earL, pivot = Offset(30f, 45f)) {
                drawPath(CatShape.earLeft, c.ear)
                drawPath(CatShape.earLeft, c.ear, style = earStroke)
                drawPath(CatShape.earInnerLeft, c.earInner)
            }
            rotate(earR, pivot = Offset(70f, 45f)) {
                drawPath(CatShape.earRight, c.ear)
                drawPath(CatShape.earRight, c.ear, style = earStroke)
                drawPath(CatShape.earInnerRight, c.earInner)
            }
            c.ruff?.let { r ->
                drawPath(CatShape.ruffLeft, r)
                drawPath(CatShape.ruffRight, r)
            }
            drawPath(CatShape.head, c.head)
            drawPath(CatShape.shade, c.shade)
            c.stripes?.let { drawPath(CatShape.stripes, it, style = Stroke(3f, cap = StrokeCap.Round)) }
            clipPath(CatShape.head) {
                // Маска регдола: темніше довкола очей і на лобі, плавно сходить нанівець
                c.mask?.let { m ->
                    drawOval(
                        Brush.radialGradient(listOf(m, m.copy(alpha = 0.85f), m.copy(alpha = 0f)), center = Offset(50f, 47f), radius = 36f),
                        topLeft = Offset(12f, 24f), size = Size(76f, 46f),
                    )
                }
                c.blaze?.let { drawPath(CatShape.blaze, it) }
                // Глянець чорної шерсті
                if (c.sheen) {
                    drawCircle(
                        Brush.radialGradient(listOf(Color.White.copy(alpha = 0.14f), Color.Transparent), center = Offset(40f, 36f), radius = 26f),
                        radius = 26f, center = Offset(40f, 36f),
                    )
                }
            }

            // Очі кліпають (стискаються по вертикалі)
            for (cx in floatArrayOf(36f, 64f)) {
                scale(1f, blink, pivot = Offset(cx, 53f)) {
                    drawOval(c.irisRim, topLeft = Offset(cx - 9f, 43.5f), size = Size(18f, 19f))
                    drawOval(
                        Brush.radialGradient(listOf(lerp(c.iris, Color.White, 0.3f), c.iris), center = Offset(cx, 50f), radius = 9f),
                        topLeft = Offset(cx - 7.8f, 44.7f), size = Size(15.6f, 16.6f),
                    )
                    translate(left = look) {
                        val pw = c.pupilWidth
                        drawOval(c.pupil, topLeft = Offset(cx - pw / 2f, 46.8f), size = Size(pw, 14.4f))
                        drawCircle(Color.White, radius = 1.8f, center = Offset(cx + 3f, 49.5f))
                    }
                }
            }

            drawPath(CatShape.muzzle, c.muzzle)
            drawPath(CatShape.nose, c.nose)
            drawPath(CatShape.mouth, c.mouth, style = Stroke(1.6f, cap = StrokeCap.Round, join = StrokeJoin.Round))

            val ws = Stroke(1.3f, cap = StrokeCap.Round)
            rotate(whisk, pivot = Offset(35f, 70f)) { drawPath(CatShape.whiskersLeft, c.whiskers, style = ws) }
            rotate(-whisk, pivot = Offset(65f, 70f)) { drawPath(CatShape.whiskersRight, c.whiskers, style = ws) }
        }
    }
}
