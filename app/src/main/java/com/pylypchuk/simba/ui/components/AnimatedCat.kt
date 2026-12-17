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
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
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
import com.pylypchuk.simba.ui.theme.simbaBadgeColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.random.Random

private fun p(d: String): Path = PathParser().parsePathString(d).toPath()

/** Частини мордочки (ті самі контури, що й у векторному логотипі та іконці; координати 0..100). */
private object CatShape {
    val earLeft = p(CatPaths.EAR_L)
    val earRight = p(CatPaths.EAR_R)
    val earInnerLeft = p(CatPaths.EAR_IN_L)
    val earInnerRight = p(CatPaths.EAR_IN_R)
    val fluffLeft = p(CatPaths.EAR_FLUFF_L)
    val fluffRight = p(CatPaths.EAR_FLUFF_R)
    val head = p(CatPaths.HEAD)
    val stripes = p(CatPaths.TABBY)
    val cheekStripes = p(CatPaths.CHEEK_STRIPES)
    val muzzle = p(CatPaths.MUZZLE)
    val nose = p(CatPaths.NOSE)
    val mouth = p(CatPaths.MOUTH)
    val catSmile = p(CatPaths.CAT_SMILE)
    val whiskersLeft = p(CatPaths.WHISKERS_L)
    val whiskersRight = p(CatPaths.WHISKERS_R)
    val eyeLeft = p(CatPaths.EYE_L)
    val eyeRight = p(CatPaths.EYE_R)
    val lidLeft = p(CatPaths.LID_L)
    val lidRight = p(CatPaths.LID_R)
    val ruff = p(CatPaths.RUFF)
    val blaze = p(CatPaths.BLAZE)
    val mask = p(CatPaths.MASK)
}

/** Забарвлення котика: пласкі кольори й тонкий контур, без об'ємних градієнтів. */
class CatLook(
    val badge: List<Color>? = null,
    /** Колір контуру. */
    val ink: Color,
    val fur: Color,
    val ear: Color = fur,
    val earInner: Color,
    val fluff: Color,
    val stripes: Color? = null,
    val mask: Color? = null,
    val blaze: Color? = null,
    val ruff: Color? = null,
    val muzzle: Color? = null,
    val iris: Color,
    val pupil: Color,
    val pupilWidth: Float = 5f,
    val nose: Color,
    val mouth: Color,
    val whiskers: Color,
    /** Легка котяча усмішка: рот "ω" з піднятими кінчиками (Simba). */
    val smile: Boolean = false,
    val heart: Color,
    val bubbleText: Color,
    /** Готовий малюнок замість векторної мордочки (Simba — авторський малюнок). */
    val image: Int? = null,
    /** Накладка із заплющеними очима (лише ділянка очей) — для кліпання. */
    val blinkImage: Int? = null,
)

object CatLooks {
    /** Simba — рудий таббі, логотип застосунку. */
    val Simba = CatLook(
        ink = Color(0xFF4A2420), fur = Color(0xFFE0684E),
        earInner = Color(0xFFF2B49F), fluff = Color(0xFFFBEBDD), stripes = Color(0xFFB5463A),
        muzzle = Color(0xFFFBEBDD),
        iris = Color(0xFFD9B43A), pupil = Color(0xFF2A1612), pupilWidth = 5f,
        nose = Color(0xFFA8403A), mouth = Color(0xFF4A2420), whiskers = Color(0xFF4A2420).copy(alpha = 0.5f),
        smile = true,
        image = R.drawable.simba_cat, blinkImage = R.drawable.simba_cat_blink,
        heart = Color(0xFFFF8A80), bubbleText = Color(0xFF8B1520),
    )

    /** Регдол (seal bicolor): кремова шубка, темна маска й вушка, блакитні очі. */
    val Ragdoll = CatLook(
        badge = listOf(Color(0xFF9DB6E0), Color(0xFF4C6AA3)),
        ink = Color(0xFF3E2C24), fur = Color(0xFFF4ECDF),
        ear = Color(0xFF6A4E3E), earInner = Color(0xFFC79C92), fluff = Color(0xFFEFE3D3),
        mask = Color(0xFF8A6C58), blaze = Color(0xFFFBF7F0), ruff = Color(0xFFFBF6EE),
        iris = Color(0xFF5A9FD8), pupil = Color(0xFF14213A), pupilWidth = 5.6f,
        nose = Color(0xFFD48E96), mouth = Color(0xFF3E2C24), whiskers = Color(0xFF3E2C24).copy(alpha = 0.45f),
        heart = Color(0xFFFFB3C7), bubbleText = Color(0xFF2F4F8A),
        image = R.drawable.cat_ragdoll, blinkImage = R.drawable.cat_ragdoll_blink,
    )

    /** Чорний кіт: глибока чорна шерсть, жовто-зелені очі. */
    val Black = CatLook(
        badge = listOf(Color(0xFFF7C95C), Color(0xFFCF8A1E)),
        ink = Color(0xFF0C0A0E), fur = Color(0xFF2B2730),
        earInner = Color(0xFF55444F), fluff = Color(0xFF5E5466), muzzle = Color(0xFF36313B),
        iris = Color(0xFFC8D456), pupil = Color(0xFF0B0A0C), pupilWidth = 4.4f,
        nose = Color(0xFF55454E), mouth = Color(0xFF8A7C84), whiskers = Color.White.copy(alpha = 0.6f),
        heart = Color(0xFFFFD166), bubbleText = Color(0xFF6B4A0E),
        image = R.drawable.cat_black, blinkImage = R.drawable.cat_black_blink,
    )
}
private class Heart(val id: Int, val dx: Float, val size: Float)

/** Рухи котика (кліпання, погляд, вушка, вуса, нахил голови). */
private class CatMotion(
    val blink: State<Float>,
    val lookX: State<Float>,
    val earR: State<Float>,
    val earL: State<Float>,
    val whisk: State<Float>,
    val tilt: State<Float>,
    /** Дихання: 0..1 (вдих). */
    val breathe: State<Float>,
)

private val StillMotion = CatMotion(
    mutableFloatStateOf(1f), mutableFloatStateOf(0f), mutableFloatStateOf(0f),
    mutableFloatStateOf(0f), mutableFloatStateOf(0f), mutableFloatStateOf(0f), mutableFloatStateOf(0f),
)

@Composable
private fun rememberCatMotion(seed: Int): CatMotion {
    val t = rememberInfiniteTransition(label = "cat")
    val blinkCycle = 4200 + seed * 730
    val blink = t.animateFloat(
        1f, 1f,
        infiniteRepeatable(
            keyframes {
                durationMillis = blinkCycle
                val b = blinkCycle - 1300
                // М'яке кліпання: повіки опускаються, мить тримаються, плавно піднімаються
                1f at 0; 1f at b using FastOutSlowInEasing; 0.08f at b + 170 using FastOutSlowInEasing
                0.08f at b + 260; 1f at b + 480 using FastOutSlowInEasing
                1f at b + 700 using FastOutSlowInEasing; 0.08f at b + 860 using FastOutSlowInEasing
                0.08f at b + 920; 1f at b + 1120
            }
        ),
        label = "blink",
    )
    val lookCycle = 7000 + seed * 1100
    val lookX = t.animateFloat(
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
    val earR = t.animateFloat(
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
    val earL = t.animateFloat(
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
    // Вуса й нахил голови — епізодами з паузами, як у живого кота. Між рухами нічого не перемальовується:
    // безперервна анімація не давала черзі кадрів спорожніти (відчутна затримка дотиків після розблокування)
    val whiskCycle = 5200 + seed * 650
    val whisk = t.animateFloat(
        0f, 0f,
        infiniteRepeatable(
            keyframes {
                durationMillis = whiskCycle
                val b = whiskCycle - 1500
                0f at 0; 0f at b using FastOutSlowInEasing; -2.5f at b + 350 using FastOutSlowInEasing
                2.5f at b + 900 using FastOutSlowInEasing; 0f at b + 1300 using FastOutSlowInEasing
            }
        ),
        label = "whiskers",
    )
    val tiltCycle = 9000 + seed * 900
    val tilt = t.animateFloat(
        0f, 0f,
        infiniteRepeatable(
            keyframes {
                durationMillis = tiltCycle
                val b = tiltCycle - 3200
                val s = if (seed % 2 == 0) 1f else -1f
                0f at 0; 0f at b using FastOutSlowInEasing; 3f * s at b + 900 using FastOutSlowInEasing
                3f * s at b + 1500 using FastOutSlowInEasing; -2f * s at b + 2400 using FastOutSlowInEasing
                0f at b + 3100 using FastOutSlowInEasing
            }
        ),
        label = "tilt",
    )

    // Спокійне дихання: повільний вдих, трохи швидший видих
    val breatheCycle = 3400 + seed * 260
    val breathe = t.animateFloat(
        0f, 0f,
        infiniteRepeatable(
            keyframes {
                durationMillis = breatheCycle
                0f at 0; 1f at (breatheCycle * 0.45f).toInt() using FastOutSlowInEasing
                0f at breatheCycle using FastOutSlowInEasing
            }
        ),
        label = "breathe",
    )

    return CatMotion(blink, lookX, earR, earL, whisk, tilt, breathe)
}
/**
 * Компанія котиків на одній картці: коли торкаються одного, інші повертають до нього погляд і насторожують вушка.
 */
class CatChorus {
    internal var event by mutableStateOf<CatCall?>(null)
        private set
    private var next = 0

    internal fun call(from: Int, x: Float) {
        event = CatCall(next++, from, x)
    }
}

internal class CatCall(val id: Int, val from: Int, val x: Float)

/**
 * Живий котик: дихає, кліпає, роздивляється, ворушить вухами й вусами, легенько хитає головою.
 * Торкніться — [voice] нявкне чи замурчить: при нявканні котик підстрибне й примружиться, при
 * мурчанні — заплющить очі й тремтітиме, а від нього розходитимуться хвилі. Сердечка — завжди.
 * [seed] зсуває ритм анімацій, щоб кілька котиків поруч не кліпали синхронно.
 * [badge] — фіксовані кольори кружечка замість кольорів теми.
 */
@Composable
fun AnimatedCatBadge(
    size: Dp,
    modifier: Modifier = Modifier,
    look: CatLook = CatLooks.Simba,
    description: String = stringResource(R.string.cat_description),
    say: String = stringResource(R.string.cat_meow),
    seed: Int = 0,
    badge: List<Color>? = null,
    voice: CatVoice? = null,
    chorus: CatChorus? = null,
    appearDelay: Long = -1,
) {
    // Після повернення на екран (розблокування тощо) котик якусь мить стоїть: інакше безперервна
    // анімація не дає черзі кадрів спорожніти, і дотики відчутно запізнюються (~3 кадри)
    // Тому чекаємо, поки вікно справді отримає фокус (після зникнення екрана блокування), і ще мить стоїмо
    var live by remember { mutableStateOf(false) }
    val focused = androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused
    var resumed by remember { mutableStateOf(false) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        resumed = true
        onPauseOrDispose { resumed = false }
    }
    LaunchedEffect(focused, resumed) {
        live = false
        if (focused && resumed) {
            delay(600)
            live = true
        }
    }
    // Поки людина торкається екрана чи гортає — котик завмирає, і прокрутка не стоїть у черзі за його кадрами
    var touchQuiet by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        androidx.compose.runtime.snapshotFlow { com.pylypchuk.simba.UserActivity.last }
            .drop(1)
            .collectLatest {
                touchQuiet = false
                delay(900)
                touchQuiet = true
            }
    }
    val motion = if (live && touchQuiet) rememberCatMotion(seed) else StillMotion
    val blink by motion.blink
    val lookX by motion.lookX
    val earR by motion.earR
    val earL by motion.earL
    val whisk by motion.whisk
    val tilt by motion.tilt
    val breathe by motion.breathe

    val jump = remember { Animatable(0f) }
    val squash = remember { Animatable(1f) }
    val spin = remember { Animatable(0f) }
    // Реакції на дотик і на сусідів: примруження, погляд убік, насторожені вушка, тремтіння від мурчання
    val eyes = remember { Animatable(1f) }
    val glance = remember { Animatable(0f) }
    val perk = remember { Animatable(0f) }
    val rumble = remember { Animatable(0f) }
    val appear = remember { Animatable(if (appearDelay >= 0) 0f else 1f) }
    val hearts = remember { mutableStateListOf<Heart>() }
    val rings = remember { mutableStateListOf<Int>() }
    var meow by remember { mutableIntStateOf(0) }
    var nextHeart by remember { mutableIntStateOf(0) }
    var centerX by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    val view = androidx.compose.ui.platform.LocalView.current
    val jumpPx = with(LocalDensity.current) { (size * 0.32f).toPx() }
    val purrs = voice == CatVoice.PURR
    // Час для тремтіння мурчання: тікає лише, поки котик мурчить
    var buzzTime by remember { mutableFloatStateOf(0f) }
    val rumbling = rumble.value > 0f
    LaunchedEffect(rumbling) {
        if (!rumbling) return@LaunchedEffect
        val start = androidx.compose.runtime.withFrameNanos { it }
        while (true) androidx.compose.runtime.withFrameNanos { buzzTime = (it - start) / 1e9f }
    }

    // Поява: котики по черзі вистрибують на картку
    LaunchedEffect(Unit) {
        if (appearDelay >= 0) {
            delay(appearDelay)
            appear.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 320f))
        }
    }
    // Сусіда торкнулися — дивимося на нього, вушка вгору
    LaunchedEffect(chorus?.event) {
        val e = chorus?.event ?: return@LaunchedEffect
        if (e.from == seed) return@LaunchedEffect
        val dir = if (e.x < centerX) -1f else 1f
        launch { perk.animateTo(1f, tween(160)); delay(900); perk.animateTo(0f, tween(400)) }
        glance.animateTo(dir * 3.2f, tween(220, easing = FastOutSlowInEasing))
        delay(1300)
        glance.animateTo(0f, tween(500, easing = FastOutSlowInEasing))
    }

    fun react() {
        meow++
        chorus?.call(seed, centerX)
        repeat(if (purrs) 2 else 3) {
            hearts.add(Heart(nextHeart++, Random.nextFloat() * 1.2f - 0.6f, 0.16f + Random.nextFloat() * 0.1f))
        }
        if (purrs) {
            scope.launch {
                eyes.animateTo(0.08f, tween(260, easing = FastOutSlowInEasing))
                delay(1300)
                eyes.animateTo(1f, tween(380, easing = FastOutSlowInEasing))
            }
            scope.launch {
                repeat(3) { rings.add(nextHeart++); delay(420) }
            }
            scope.launch {
                rumble.animateTo(1f, tween(200))
                delay(1200)
                rumble.animateTo(0f, tween(300))
            }
            // Мурчання ще й відчувається: легкі тактильні "тики" (з урахуванням системних налаштувань)
            scope.launch {
                repeat(30) {
                    view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                    delay(50)
                }
            }
        } else {
            scope.launch {
                eyes.animateTo(0.35f, tween(120))
                delay(520)
                eyes.animateTo(1f, tween(260))
            }
            scope.launch { perk.animateTo(-1f, tween(120)); perk.animateTo(0f, spring(dampingRatio = 0.4f, stiffness = 300f)) }
            scope.launch {
                squash.animateTo(0.86f, tween(90))
                launch { squash.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy)) }
                // Кошеня на радощах ще й перекидається в повітрі
                if (voice == CatVoice.KITTEN_MEOW && meow % 3 == 0) {
                    launch { spin.snapTo(0f); spin.animateTo(360f, tween(520, easing = FastOutSlowInEasing)); spin.snapTo(0f) }
                }
                jump.animateTo(-jumpPx, tween(180, easing = FastOutSlowInEasing))
                jump.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
            }
        }
    }

    Box(
        modifier.size(size * 1.5f).onGloballyPositioned {
            centerX = it.positionInRoot().x + it.size.width / 2f
        },
        contentAlignment = Alignment.Center,
    ) {
        // Хвилі мурчання
        rings.forEach { id -> key(id) { PurrRing(size, look.heart) { rings.remove(id) } } }
        // Сердечка злітають угору
        hearts.forEach { h ->
            key(h.id) { FloatingHeart(h, size, look.heart) { hearts.remove(h) } }
        }
        Box(
            Modifier
                .size(size)
                .graphicsLayer {
                    val a = appear.value
                    val b = breathe * 0.022f
                    // Тремтіння мурчання: дрібно й часто, не зсуваючи котика з місця
                    val r = rumble.value
                    val buzz = if (r > 0f) kotlin.math.sin(buzzTime * 2 * Math.PI * 14).toFloat() * r else 0f
                    translationY = jump.value + (1f - a) * size.toPx() * 0.25f - breathe * size.toPx() * 0.012f
                    translationX = buzz * size.toPx() * 0.012f
                    scaleX = (2f - squash.value) * (0.4f + 0.6f * a) * (1f + b * 0.5f)
                    scaleY = squash.value * (0.4f + 0.6f * a) * (1f + b)
                    rotationZ = spin.value + buzz * 1.2f
                    alpha = a.coerceIn(0f, 1f)
                }
                .shadow(6.dp, CircleShape)
                .clip(CircleShape)
                .background(Brush.radialGradient(badge ?: look.badge ?: simbaBadgeColors()))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { react() }
                .semantics { contentDescription = description },
            contentAlignment = Alignment.Center,
        ) {
            val blinkNow = minOf(blink, eyes.value)
            val look2 = lookX + glance.value
            val earLNow = earL - perk.value * 10f
            val earRNow = earR + perk.value * 10f
            val img = look.image
            if (img != null) {
                // Авторський малюнок "оживає": вушка смикаються, вуса ворушаться, голова хитається й дихає
                val bitmap = androidx.compose.ui.graphics.ImageBitmap.imageResource(img)
                val blinkBitmap = look.blinkImage?.let { androidx.compose.ui.graphics.ImageBitmap.imageResource(it) }
                val warp = remember { CatWarp() }
                Canvas(
                    Modifier.fillMaxSize().padding(size * 0.07f).graphicsLayer {
                        rotationZ = tilt + glance.value * 0.9f
                        val s = 1f + whisk * 0.005f
                        scaleX = s
                        scaleY = s
                        translationX = look2 * size.toPx() * 0.004f
                    },
                ) {
                    drawIntoCanvas { c ->
                        warp.draw(
                            c.nativeCanvas, bitmap.asAndroidBitmap(), this.size.width, this.size.height,
                            earLeft = -earLNow * 0.85f, earRight = -earRNow * 0.85f,
                            whiskLeft = whisk * 1.4f, whiskRight = -whisk * 1.4f,
                            overlay = blinkBitmap?.asAndroidBitmap(),
                            // blink: 1 — очі відкриті, ~0.08 — заплющені
                            // Очі спершу стискаються (повіки опускаються), а заплющені проступають
                            // лише коли відкриті вже майже сховались — без різкого стрибка й без "подвійного" погляду
                            overlayAlpha = ((0.62f - blinkNow) / 0.24f).coerceIn(0f, 1f),
                            eyeSquash = ((1f - blinkNow) / 0.6f).coerceIn(0f, 1f),
                        )
                    }
                }
            } else {
                Canvas(Modifier.fillMaxSize().padding(size * 0.09f)) {
                    drawCat(look, blinkNow, look2, earLNow, earRNow, whisk, tilt)
                }
            }
        }
        // "Мяу!" — коротка бульбашка після дотику
        if (meow > 0) {
            key(meow) { MeowBubble(size, say, look.bubbleText) }
        }
    }
}

/** Хвиля мурчання: м'яке кільце розходиться від котика й тане. */
@Composable
private fun PurrRing(size: Dp, color: Color, onDone: () -> Unit) {
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        p.animateTo(1f, tween(1100, easing = LinearEasing))
        onDone()
    }
    Canvas(Modifier.size(size * 1.5f)) {
        val v = p.value
        val r = this.size.minDimension / 2f * (0.66f + 0.34f * FastOutSlowInEasing.transform(v))
        drawCircle(color.copy(alpha = 0.55f * (1f - v)), radius = r, style = Stroke(width = (1f - v) * 5.dp.toPx() + 1f))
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

/**
 * Малює котика в координатах 0..100: пласкі кольори й тонкий рівний контур, як у мальованій анімації;
 * спокійні мигдалеві очі з однією цяткою-відблиском.
 */
internal fun DrawScope.drawCat(c: CatLook, blink: Float, look: Float, earL: Float, earR: Float, whisk: Float, tilt: Float) {
    val k = size.minDimension / 100f
    val outline = Stroke(1.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    scale(k, k, pivot = Offset.Zero) {
        rotate(tilt, pivot = Offset(50f, 90f)) {
            rotate(earL, pivot = Offset(30f, 46f)) {
                drawPath(CatShape.earLeft, c.ear)
                drawPath(CatShape.earInnerLeft, c.earInner)
                drawPath(CatShape.fluffLeft, c.fluff)
                drawPath(CatShape.earLeft, c.ink, style = outline)
            }
            rotate(earR, pivot = Offset(70f, 46f)) {
                drawPath(CatShape.earRight, c.ear)
                drawPath(CatShape.earInnerRight, c.earInner)
                drawPath(CatShape.fluffRight, c.fluff)
                drawPath(CatShape.earRight, c.ink, style = outline)
            }
            c.ruff?.let {
                drawPath(CatShape.ruff, it)
                drawPath(CatShape.ruff, c.ink, style = outline)
            }
            drawPath(CatShape.head, c.fur)
            clipPath(CatShape.head) {
                c.mask?.let { drawPath(CatShape.mask, it) }
                c.blaze?.let { drawPath(CatShape.blaze, it) }
            }
            drawPath(CatShape.head, c.ink, style = outline)
            c.stripes?.let {
                drawPath(CatShape.stripes, it, style = Stroke(2.2f, cap = StrokeCap.Round))
                drawPath(CatShape.cheekStripes, it, style = Stroke(1.5f, cap = StrokeCap.Round))
            }
            c.muzzle?.let { drawPath(CatShape.muzzle, it) }

            // Очі кліпають (стискаються по вертикалі)
            for ((cx, eye, lid) in listOf(
                Triple(36f, CatShape.eyeLeft, CatShape.lidLeft),
                Triple(64f, CatShape.eyeRight, CatShape.lidRight),
            )) {
                scale(1f, blink, pivot = Offset(cx, 55.4f)) {
                    drawPath(eye, c.iris)
                    clipPath(eye) {
                        translate(left = look) {
                            val pw = c.pupilWidth
                            drawOval(c.pupil, topLeft = Offset(cx - pw / 2f, 50.4f), size = Size(pw, 10f))
                            drawCircle(Color.White, radius = 1.5f, center = Offset(cx + 2.4f, 53f))
                        }
                    }
                    drawPath(eye, c.ink, style = Stroke(1.0f, join = StrokeJoin.Round))
                    drawPath(lid, c.ink, style = Stroke(1.9f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }

            drawPath(CatShape.nose, c.nose)
            val mouthStroke = Stroke(1.1f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            if (c.smile) {
                drawPath(CatShape.catSmile, c.mouth, style = Stroke(1.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            } else {
                drawPath(CatShape.mouth, c.mouth, style = mouthStroke)
            }

            val ws = Stroke(0.8f, cap = StrokeCap.Round)
            rotate(whisk, pivot = Offset(37.5f, 71f)) { drawPath(CatShape.whiskersLeft, c.whiskers, style = ws) }
            rotate(-whisk, pivot = Offset(62.5f, 71f)) { drawPath(CatShape.whiskersRight, c.whiskers, style = ws) }
        }
    }
}