package com.pylypchuk.simba.ui.components

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pylypchuk.simba.Graph
import com.pylypchuk.simba.R
import com.pylypchuk.simba.ui.theme.simbaBadgeColors
import com.pylypchuk.simba.data.BookEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Мордочка котика Simba. [alpha] застосовується прямо при малюванні (а не через Modifier.alpha),
 * тож напівпрозорий "водяний знак" не потребує окремого проміжного шару на GPU.
 */
@Composable
fun CatLogo(modifier: Modifier = Modifier, pulse: Boolean = false, alpha: Float = 1f) {
    val painter = painterResource(R.drawable.simba_cat)
    if (pulse) {
        val t = rememberInfiniteTransition(label = "pulse")
        val v by t.animateFloat(
            0.92f, 1.06f,
            infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "scale",
        )
        Image(painter, contentDescription = "Simba", alpha = alpha, modifier = modifier.graphicsLayer { scaleX = v; scaleY = v })
    } else {
        Image(painter, contentDescription = "Simba", alpha = alpha, modifier = modifier)
    }
}

/** Логотип на тлі вибраної палітри. */
@Composable
fun CatBadge(size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(CircleShape).background(
            Brush.radialGradient(simbaBadgeColors())
        ),
        contentAlignment = Alignment.Center,
    ) {
        CatLogo(Modifier.size(size * 0.82f))
    }
}

private object CoverCache {
    val cache = object : LruCache<String, ImageBitmap>(48) {}
}

internal fun releaseBookCovers() = CoverCache.cache.evictAll()

private val COVER_GRADIENTS = listOf(
    listOf(Color(0xFFB71C1C), Color(0xFF4A0A10)),
    listOf(Color(0xFFD84315), Color(0xFF6D1B0F)),
    listOf(Color(0xFF8E2433), Color(0xFF2B0A12)),
    listOf(Color(0xFFC2185B), Color(0xFF4A0D2A)),
    listOf(Color(0xFF6D4C41), Color(0xFF2A1A15)),
    listOf(Color(0xFF5D1F2B), Color(0xFF1A0A0E)),
)

/** Обкладинка книги або згенерована "стильна" обкладинка, якщо в книзі її немає. */
@Composable
fun BookCover(entry: BookEntry, modifier: Modifier = Modifier, compact: Boolean = false) {
    // key: якщо на цьому місці опинилась інша книга (сортування, стопка обкладинок),
    // стан обкладинки створюється заново, а не показує картинку попередньої книги.
    key(entry.id) {
        val bitmap by produceState<ImageBitmap?>(CoverCache.cache.get(entry.id), entry.hasCover) {
            if (value == null && entry.hasCover) {
                value = withContext(Dispatchers.IO) {
                    runCatching {
                        BitmapFactory.decodeFile(Graph.library.coverFile(entry.id).path)?.asImageBitmap()
                    }.getOrNull()
                }?.also { CoverCache.cache.put(entry.id, it) }
            }
        }
        Box(modifier) {
            val b = bitmap
            if (b != null) {
                Image(b, contentDescription = entry.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                GeneratedCover(entry, compact)
            }
        }
    }
}

@Composable
private fun GeneratedCover(entry: BookEntry, compact: Boolean) {
    val colors = remember(entry.id) { COVER_GRADIENTS[(entry.title.hashCode() and 0x7FFFFFFF) % COVER_GRADIENTS.size] }
    Box(
        Modifier.fillMaxSize().background(Brush.linearGradient(colors)),
    ) {
        Box(
            Modifier.padding(start = 8.dp).size(width = 3.dp, height = 1000.dp)
                .background(Color.White.copy(alpha = 0.12f))
        )
        // Зверху лишаємо місце під мітки формату й "НОВА", щоб вони не перекривали назву
        Column(
            Modifier.fillMaxSize().padding(
                start = if (compact) 6.dp else 12.dp,
                end = if (compact) 6.dp else 12.dp,
                top = if (compact) 6.dp else 32.dp,
                bottom = if (compact) 6.dp else 10.dp,
            )
        ) {
            Text(
                entry.title,
                color = Color.White,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = if (compact) 9.sp else 15.sp,
                lineHeight = if (compact) 11.sp else 19.sp,
                maxLines = if (compact) 4 else 5,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 6.dp),
            )
            if (!compact && entry.author.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    entry.author, color = Color.White.copy(alpha = 0.75f), fontSize = 11.sp, maxLines = 2,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 6.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            if (!compact) {
                CatLogo(Modifier.size(28.dp).align(Alignment.End), alpha = 0.55f)
            }
        }
    }
}

/** Маленька мітка формату на обкладинці. */
@Composable
fun FormatBadge(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier.clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = 0.55f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(text, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

@Composable
fun ProgressStrip(progress: Float, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(3.dp).background(Color.Black.copy(alpha = 0.35f))) {
        Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(3.dp).background(Color(0xFFFF5252)))
    }
}
