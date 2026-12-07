package com.pylypchuk.simba.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pylypchuk.simba.L
import com.pylypchuk.simba.R
import com.pylypchuk.simba.manga.MangaEntry
import com.pylypchuk.simba.manga.RemoteImage
import com.pylypchuk.simba.ui.components.CatBadge
import com.pylypchuk.simba.ui.components.CatLogo
import kotlin.math.roundToInt

/**
 * Перемикач полиць "Книги | Манга": червона "пігулка" пружно перекочується під обраною половиною.
 * Лічильники необов'язкові: без них перемикач служить і статистиці.
 */
@Composable
fun ShelfSwitch(manga: Boolean, books: Int?, mangas: Int?, onChange: (Boolean) -> Unit) {
    val pos by animateFloatAsState(if (manga) 1f else 0f, spring(dampingRatio = 0.75f, stiffness = 420f), label = "shelf")
    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth().height(56.dp)) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(5.dp)) {
            val half = constraints.maxWidth / 2
            Box(
                Modifier.fillMaxHeight().width(maxWidth / 2)
                    // Зсув читається лише під час розміщення — без перескладання щокадру
                    .offset { IntOffset((half * pos).roundToInt(), 0) }
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFFD7343F), Color(0xFF9E1A28)))),
            )
            Row(Modifier.fillMaxSize()) {
                ShelfHalf(Icons.AutoMirrored.Filled.MenuBook, stringResource(R.string.lib_shelf_books), books, selected = !manga) { onChange(false) }
                ShelfHalf(Icons.Filled.AutoStories, stringResource(R.string.lib_shelf_manga), mangas, selected = manga) { onChange(true) }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.ShelfHalf(
    icon: ImageVector,
    label: String,
    count: Int?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(24.dp))
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, color = color, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        if (count == null) return@Row
        Spacer(Modifier.width(6.dp))
        Text(
            "$count", color = color.copy(alpha = 0.75f), style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.clip(RoundedCornerShape(50))
                .background(if (selected) Color.White.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerHighest)
                .padding(horizontal = 7.dp, vertical = 1.dp),
        )
    }
}

private fun GroupBy.icon(): ImageVector = when (this) {
    GroupBy.ALL -> Icons.Filled.GridView
    GroupBy.AUTHORS -> Icons.Filled.Person
    GroupBy.GENRES -> Icons.Filled.Category
    GroupBy.SERIES -> Icons.Filled.CollectionsBookmark
    GroupBy.FORMATS -> Icons.Filled.Description
    GroupBy.SOURCES -> Icons.Filled.Extension
    GroupBy.STATUS -> Icons.Filled.Flag
}

/** "Переглядати за": усе, автори, жанри, серії… — як розділи медіатеки в музичних сервісах. */
@Composable
fun GroupByRow(selected: GroupBy, manga: Boolean, onSelect: (GroupBy) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        GroupBy.entries.filter { if (manga) it.manga else it.books }.forEach { g ->
            val sel = g == selected
            Surface(
                onClick = { onSelect(g) },
                shape = RoundedCornerShape(14.dp),
                color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            ) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(g.icon(), null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(g.label), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/** "Продовжити читання" для манги — у тому ж стилі, що й картка книги. */
@Composable
fun MangaContinueCard(m: MangaEntry, onClick: () -> Unit) {
    val next = m.nextChapter
    val readCount = m.chapters.size - m.unread
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(26.dp),
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp).shadow(4.dp, RoundedCornerShape(26.dp)),
    ) {
        Box(Modifier.background(Brush.linearGradient(listOf(Color(0xFFC62835), Color(0xFF8B1520), Color(0xFF4A0A10))))) {
            CatLogo(Modifier.size(170.dp).align(Alignment.CenterEnd).offset(x = 48.dp), alpha = 0.13f)
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                RemoteImage(
                    m.thumbnail, m.sourceId,
                    Modifier.width(80.dp).aspectRatio(0.7f).shadow(4.dp, RoundedCornerShape(8.dp)).clip(RoundedCornerShape(8.dp)),
                    targetW = 240,
                )
                Column(Modifier.padding(start = 16.dp).weight(1f)) {
                    Text(
                        stringResource(R.string.continue_reading).uppercase(L.locale), color = Color.White.copy(alpha = 0.75f),
                        style = MaterialTheme.typography.labelSmall, letterSpacing = 1.2.sp,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        m.title, color = Color.White, style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    if (next != null) {
                        Text(
                            next.name, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { m.progress },
                        color = Color.White,
                        trackColor = Color.White.copy(alpha = 0.25f),
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.m_chapters_read, readCount, m.chapters.size),
                        color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

/** Порожня полиця або нічого не знайдено. */
@Composable
fun ShelfEmpty(text: String, action: String, onAction: () -> Unit, showAction: Boolean) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        CatBadge(72.dp)
        Spacer(Modifier.height(14.dp))
        Text(
            text, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (showAction) {
            Spacer(Modifier.height(16.dp))
            Button(onClick = onAction) { Text(action) }
        }
    }
}
