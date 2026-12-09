@file:OptIn(ExperimentalMaterial3Api::class)

package com.pylypchuk.simba.ui.manga

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pylypchuk.simba.L
import com.pylypchuk.simba.R
import com.pylypchuk.simba.manga.MangaEntry
import com.pylypchuk.simba.manga.MangaMode
import com.pylypchuk.simba.ui.components.CatLogo
import com.pylypchuk.simba.ui.components.twoLineBarHeight
import com.pylypchuk.simba.manga.RemoteImage
import eu.kanade.tachiyomi.source.model.SManga
import java.util.Locale

/** Назва мови джерела мовою інтерфейсу. */
fun langName(code: String): String = when (code) {
    "all" -> L.s(R.string.m_lang_multi)
    "", "other" -> L.s(R.string.m_lang_other)
    else -> {
        val loc = Locale.forLanguageTag(code)
        loc.getDisplayName(L.locale).replaceFirstChar { it.titlecase(L.locale) }.ifBlank { code }
    }
}

fun statusLabel(status: Int): Int = when (status) {
    SManga.ONGOING -> R.string.m_status_ongoing
    SManga.COMPLETED -> R.string.m_status_completed
    SManga.LICENSED -> R.string.m_status_licensed
    SManga.PUBLISHING_FINISHED -> R.string.m_status_finished
    SManga.CANCELLED -> R.string.m_status_cancelled
    SManga.ON_HIATUS -> R.string.m_status_hiatus
    else -> R.string.m_status_unknown
}

fun MangaMode.label(): Int = when (this) {
    MangaMode.LTR -> R.string.m_mode_ltr
    MangaMode.RTL -> R.string.m_mode_rtl
    MangaMode.VERTICAL -> R.string.m_mode_vertical
    MangaMode.WEBTOON -> R.string.m_mode_webtoon
}

@Composable
fun MangaTopBar(
    title: String,
    onBack: () -> Unit,
    subtitle: String? = null,
    container: Color? = null,
    titleAlpha: () -> Float = { 1f },
    actions: @Composable () -> Unit = {},
) {
    TopAppBar(
        title = {
            Column(Modifier.graphicsLayer { alpha = titleAlpha() }) {
                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) {
                    Text(
                        subtitle, style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                    )
                }
            }
        },
        navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
        actions = { actions() },
        expandedHeight = if (subtitle != null) twoLineBarHeight() else TopAppBarDefaults.TopAppBarExpandedHeight,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = container ?: MaterialTheme.colorScheme.background),
    )
}

/** Картка манги в сітці: обкладинка з назвою поверх легкого затемнення, як у каталогах. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MangaCard(
    title: String,
    thumbnail: String?,
    sourceId: Long?,
    modifier: Modifier = Modifier,
    badge: String? = null,
    inLibrary: Boolean = false,
    downloaded: Boolean = false,
    progress: Float = 0f,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).combinedClickable(onClick = onClick, onLongClick = onLongClick)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(0.7f)
                .shadow(3.dp, RoundedCornerShape(10.dp))
                .clip(RoundedCornerShape(10.dp)),
        ) {
            RemoteImage(thumbnail, sourceId, Modifier.fillMaxSize())
            if (inLibrary) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
            }
            if (badge != null) {
                Box(
                    Modifier.align(Alignment.TopStart).padding(6.dp).clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.primary).padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(badge, color = MaterialTheme.colorScheme.onPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            } else if (inLibrary) {
                Box(
                    Modifier.align(Alignment.TopStart).padding(6.dp).clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.primary).padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        stringResource(R.string.m_in_library), color = MaterialTheme.colorScheme.onPrimary,
                        fontSize = 9.sp, fontWeight = FontWeight.Bold,
                    )
                }
            }
            if (downloaded) {
                Icon(
                    Icons.Filled.DownloadDone, null, tint = Color.White,
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                        .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(6.dp)).padding(2.dp),
                )
            }
            if (progress > 0f) {
                Box(
                    Modifier.align(Alignment.BottomStart).fillMaxWidth(progress).height(3.dp)
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}

/** Мітка "18+". */
@Composable
fun NsfwBadge(modifier: Modifier = Modifier) {
    Box(
        modifier.clip(RoundedCornerShape(5.dp))
            .background(Brush.linearGradient(listOf(Color(0xFFE5483D), Color(0xFF9E1A28))))
            .padding(horizontal = 5.dp, vertical = 1.dp),
    ) {
        Text("18+", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
    }
}

/** Рядок манги в бібліотеці (режим "список"). */
@Composable
fun MangaListItem(m: MangaEntry, modifier: Modifier, onClick: () -> Unit, onMore: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            RemoteImage(m.thumbnail, m.sourceId, Modifier.width(52.dp).aspectRatio(0.7f).clip(RoundedCornerShape(6.dp)), targetW = 160)
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(m.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                m.author?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LinearProgressIndicator(progress = { m.progress }, modifier = Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)))
                    Text(
                        "  ${m.chapters.size - m.unread}/${m.chapters.size}",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(onClick = onMore) { Icon(Icons.Filled.MoreVert, stringResource(R.string.actions)) }
        }
    }
}

/** Плашка "Знайти мангу" над полицею манги. */
@Composable
fun MangaBrowseBanner(empty: Boolean, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(24.dp), color = Color.Transparent, modifier = Modifier.fillMaxWidth()) {
        Box(Modifier.background(Brush.linearGradient(listOf(Color(0xFFC62835), Color(0xFF8B1520), Color(0xFF4A0A10))))) {
            CatLogo(Modifier.size(140.dp).align(Alignment.CenterEnd).offset(x = 40.dp), alpha = 0.13f)
            Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.TravelExplore, null, tint = Color.White, modifier = Modifier.size(34.dp))
                Column(Modifier.padding(start = 14.dp).weight(1f)) {
                    Text(stringResource(R.string.m_browse), color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        stringResource(if (empty) R.string.m_library_empty_manga else R.string.m_browse_sub),
                        color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

fun formatBytes(b: Long): String = when {
    b >= 1L shl 30 -> String.format(L.locale, "%.1f GB", b / (1L shl 30).toDouble())
    b >= 1L shl 20 -> String.format(L.locale, "%.0f MB", b / (1L shl 20).toDouble())
    else -> String.format(L.locale, "%.0f KB", b / 1024.0)
}

/** Зрозумілий текст помилки: окремо пояснюємо відсутність мережі. */
fun errorText(e: Throwable): String {
    val root = generateSequence(e) { it.cause }.last()
    if (root is java.net.UnknownHostException || e is java.net.UnknownHostException) {
        val host = Regex("\"([^\"]+)\"").find(root.message.orEmpty())?.groupValues?.get(1) ?: "server"
        return L.s(R.string.m_no_network, host)
    }
    return e.message ?: root.message ?: e.javaClass.simpleName
}
