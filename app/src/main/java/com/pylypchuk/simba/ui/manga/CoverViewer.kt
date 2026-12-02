package com.pylypchuk.simba.ui.manga

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.pylypchuk.simba.manga.MangaImages
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Обкладинка на (майже) весь екран: виростає з мініатюри, фон позаду — матове скло (розмиття робить екран
 * під ним), зображення — у високій якості; щипок і подвійний дотик збільшують, дотик поза ним закриває.
 */
@Composable
fun CoverViewer(url: String?, sourceId: Long, from: Rect, open: Boolean, onClose: () -> Unit, onClosed: () -> Unit) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(open) {
        if (open) {
            progress.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow))
        } else {
            progress.animateTo(0f, tween(260))
            onClosed()
        }
    }
    // Спершу — вже завантажена мініатюра, потім її підміняє якісна версія
    val small = remember(url) { url?.let { MangaImages.cached(it) } }
    val hq by produceState(small, url) {
        if (!url.isNullOrBlank()) MangaImages.cover(url, sourceId, targetW = 1440)?.let { value = it }
    }
    val img = hq
    val aspect = if (img != null && img.height > 0) img.width.toFloat() / img.height else 0.7f

    var zoom by remember { mutableStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    BoxWithConstraints(
        Modifier.fillMaxSize()
            .graphicsLayer { alpha = 1f }
            .background(Color.Black.copy(alpha = 0.32f * progress.value.coerceIn(0f, 1f)))
            .pointerInput(Unit) { detectTapGestures { onClose() } },
    ) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        // Кінцевий розмір: 88 % ширини або 80 % висоти — щоб довкола лишалась рамка з матовим склом
        var tw = w * 0.88f
        var th = tw / aspect
        if (th > h * 0.80f) {
            th = h * 0.80f
            tw = th * aspect
        }
        val target = Rect(Offset((w - tw) / 2f, (h - th) / 2f), androidx.compose.ui.geometry.Size(tw, th))
        if (img == null) return@BoxWithConstraints
        Box(
            Modifier
                .layout { m, _ ->
                    val p = progress.value
                    val l = lerp(from.left, target.left, p)
                    val t = lerp(from.top, target.top, p)
                    val rw = lerp(from.width, target.width, p).coerceAtLeast(1f)
                    val rh = lerp(from.height, target.height, p).coerceAtLeast(1f)
                    val placeable = m.measure(Constraints.fixed(rw.roundToInt(), rh.roundToInt()))
                    layout(placeable.width, placeable.height) { placeable.place(l.roundToInt(), t.roundToInt()) }
                }
                .graphicsLayer {
                    scaleX = zoom
                    scaleY = zoom
                    translationX = pan.x
                    translationY = pan.y
                }
                .shadow(with(density) { (16 * progress.value).dp }, RoundedCornerShape(lerp(10f, 18f, progress.value).dp))
                .clip(RoundedCornerShape(lerp(10f, 18f, progress.value).dp))
                .pointerInput(Unit) {
                    detectTransformGestures { _, p, z, _ ->
                        val nz = (zoom * z).coerceIn(1f, 5f)
                        zoom = nz
                        pan = if (nz <= 1.001f) Offset.Zero else pan + p
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = {
                            scope.launch {
                                if (zoom > 1.01f) {
                                    zoom = 1f
                                    pan = Offset.Zero
                                } else {
                                    zoom = 2.5f
                                }
                            }
                        },
                        onTap = { if (zoom <= 1.01f) onClose() },
                    )
                },
        ) {
            Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}
