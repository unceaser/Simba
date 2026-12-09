@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.pylypchuk.simba.ui

import android.text.format.Formatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.EaseOutBack
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.delay
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pylypchuk.simba.L
import com.pylypchuk.simba.R
import com.pylypchuk.simba.data.BookEntry
import com.pylypchuk.simba.data.Fmt
import com.pylypchuk.simba.data.ReadList
import com.pylypchuk.simba.data.SortMode
import com.pylypchuk.simba.ui.components.BookCover
import com.pylypchuk.simba.ui.components.CatBadge
import com.pylypchuk.simba.ui.components.CatLogo
import com.pylypchuk.simba.ui.components.twoLineBarHeight
import com.pylypchuk.simba.ui.components.FormatBadge
import com.pylypchuk.simba.ui.components.ProgressStrip
import com.pylypchuk.simba.ui.theme.LogoTextStyle
import kotlin.math.roundToInt

enum class LibFilter(val label: Int) {
    ALL(R.string.filter_all), READING(R.string.filter_reading), NEW(R.string.filter_new), DONE(R.string.filter_done),
}

fun LibFilter.matches(b: BookEntry) = when (this) {
    LibFilter.ALL -> true
    LibFilter.READING -> !b.isNew && !b.isFinished
    LibFilter.NEW -> b.isNew
    LibFilter.DONE -> b.isFinished
}

/** Ті самі фільтри для манги: читаю — почато й є непрочитане, нові — ще не відкривали, прочитані — усе прочитано. */
fun LibFilter.matches(m: com.pylypchuk.simba.manga.MangaEntry) = when (this) {
    LibFilter.ALL -> true
    LibFilter.READING -> m.started && m.unread > 0
    LibFilter.NEW -> !m.started
    LibFilter.DONE -> m.chapters.isNotEmpty() && m.unread == 0
}

/**
 * Верхня панель бібліотеки. Пошук розгортається з лупи у "пігулку" на всю ширину
 * (пружна анімація), а клавіатура відкривається сама.
 */
@Composable
fun LibraryTopBar(
    count: Int,
    /** Полиця манги: підпис "Манга · N тайтлів" замість книг. */
    mangaShelf: Boolean = false,
    found: Int,
    searching: Boolean,
    query: String,
    scrolled: Boolean,
    grid: Boolean,
    sort: SortMode,
    overviewShown: Boolean,
    onQuery: (String) -> Unit,
    onSearch: (Boolean) -> Unit,
    onSort: (SortMode) -> Unit,
    onToggleGrid: () -> Unit,
    onToggleOverview: () -> Unit,
    onSettings: () -> Unit,
    /** Бібліотека на екрані: інакше пошук ховає клавіатуру, а після повернення відкриває її знову. */
    active: Boolean = true,
    /** Кнопка "Оновити розділи" (полиця манги); null — не показуємо. */
    onUpdate: (() -> Unit)? = null,
    updating: Boolean = false,
) {
    var sortMenu by remember { mutableStateOf(false) }
    // Обидва значення читаються лише під час малювання — панель не перескладається щокадру
    val container = animateColorAsState(
        if (scrolled) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.background,
        tween(250), label = "topBarColor",
    )
    val bar by animateFloatAsState(if (searching) 0f else 1f, tween(220), label = "topBarContent")
    Box(Modifier.fillMaxWidth().drawBehind { drawRect(container.value) }) {
        // Зі збільшеним системним шрифтом "Simba" і підпис під ним не влазять у 64 dp — шапка росте разом зі шрифтом
        val barHeight = twoLineBarHeight(LocalTextStyle.current.merge(LogoTextStyle))
        Box(Modifier.fillMaxWidth().statusBarsPadding().height(barHeight)) {
            Row(
                Modifier.fillMaxSize().padding(start = 16.dp, end = 4.dp).graphicsLayer {
                    alpha = bar
                    translationX = -28.dp.toPx() * (1f - bar)
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CatBadge(40.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Simba", style = LogoTextStyle, color = MaterialTheme.colorScheme.primary)
                    Text(
                        when {
                            mangaShelf -> stringResource(R.string.m_manga_count, pluralStringResource(R.plurals.m_titles, count, count))
                            count == 0 -> stringResource(R.string.library_yours)
                            else -> stringResource(R.string.library_count, pluralStringResource(R.plurals.books, count, count))
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = { onSearch(true) }, enabled = !searching) {
                    Icon(Icons.Filled.Search, stringResource(R.string.search))
                }
                if (onUpdate != null) {
                    IconButton(onClick = onUpdate, enabled = !searching && !updating) {
                        if (updating) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.Refresh, stringResource(R.string.m_update_library))
                        }
                    }
                }
                Box {
                    IconButton(onClick = { sortMenu = true }, enabled = !searching) {
                        Icon(Icons.AutoMirrored.Filled.Sort, stringResource(R.string.sorting))
                    }
                    DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                        SortMode.entries.forEach { m ->
                            DropdownMenuItem(
                                text = { Text(stringResource(m.label)) },
                                onClick = { onSort(m); sortMenu = false },
                                leadingIcon = {
                                    Icon(
                                        if (m == sort) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked, null,
                                        tint = if (m == sort) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    )
                                },
                            )
                        }
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text(stringResource(if (grid) R.string.view_list else R.string.view_grid)) },
                            onClick = { onToggleGrid(); sortMenu = false },
                            leadingIcon = { Icon(if (grid) Icons.Filled.ViewAgenda else Icons.Filled.GridView, null) },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(if (overviewShown) R.string.home_hide_overview else R.string.home_show_overview)) },
                            onClick = { onToggleOverview(); sortMenu = false },
                            leadingIcon = { Icon(if (overviewShown) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, null) },
                        )
                    }
                }
                IconButton(onClick = onSettings, enabled = !searching) {
                    // Ледь помітна крапка: є нова версія (оновитися — в кінці налаштувань)
                    val update by com.pylypchuk.simba.update.AppUpdater.state.collectAsState()
                    val hasUpdate = update is com.pylypchuk.simba.update.UpdateState.Available ||
                        update is com.pylypchuk.simba.update.UpdateState.Ready
                    androidx.compose.material3.BadgedBox(
                        badge = { if (hasUpdate) androidx.compose.material3.Badge(containerColor = MaterialTheme.colorScheme.primary) },
                    ) {
                        Icon(
                            Icons.Filled.Settings,
                            stringResource(R.string.settings_title) + if (hasUpdate) ". " + stringResource(R.string.upd_badge) else "",
                        )
                    }
                }
            }
            AnimatedVisibility(
                visible = searching,
                enter = expandHorizontally(
                    spring(dampingRatio = 0.8f, stiffness = 420f, visibilityThreshold = IntSize.VisibilityThreshold),
                    expandFrom = Alignment.End,
                ) + fadeIn(tween(140)),
                exit = shrinkHorizontally(tween(230, easing = FastOutSlowInEasing), shrinkTowards = Alignment.End) +
                    fadeOut(tween(150, delayMillis = 80)),
                modifier = Modifier.align(Alignment.CenterEnd).padding(horizontal = 10.dp),
            ) {
                SearchPill(query, found, active, onQuery, onClose = { onSearch(false) })
            }
        }
    }
}

/**
 * Поле пошуку-"пігулка": лупа обертається у стрілку "назад", праворуч — лічильник знайденого.
 * Коли поверх бібліотеки відкривають знайдене ([active] = false), клавіатура ховається, а пошук
 * лишається як був; після повернення поле знову чекає на введення.
 */
@Composable
private fun SearchPill(query: String, found: Int, active: Boolean, onQuery: (String) -> Unit, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    var arrived by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(active) {
        if (active) {
            // Повертаємося з відкритої манги чи книги — даємо екрану поверх від'їхати, тоді клавіатура
            delay(if (arrived) 200 else 30)
            runCatching { focus.requestFocus() }
            keyboard?.show()
            if (!arrived) {
                delay(90)
                arrived = true
            }
        } else if (focused) {
            // Лише якщо фокус досі в нас: екран поверх міг уже взяти його собі
            keyboard?.hide()
            focusManager.clearFocus(force = true)
        }
    }
    val turn by animateFloatAsState(if (arrived) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 300f), label = "searchIcon")
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth().height(50.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { keyboard?.hide(); onClose() }) {
                Box(Modifier.graphicsLayer { rotationZ = -180f * (1f - turn) }) {
                    Icon(
                        if (turn > 0.5f) Icons.AutoMirrored.Filled.ArrowBack else Icons.Filled.Search,
                        stringResource(R.string.back),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(
                        stringResource(R.string.search_title_author),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQuery,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus).onFocusChanged { focused = it.isFocused },
                )
            }
            AnimatedVisibility(
                visible = query.isNotEmpty(),
                enter = fadeIn(tween(150)) + scaleIn(tween(220, easing = EaseOutBack), initialScale = 0.5f),
                exit = fadeOut(tween(120)) + scaleOut(tween(150), targetScale = 0.5f),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primary) {
                        Text(
                            "$found",
                            color = MaterialTheme.colorScheme.onPrimary,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp),
                        )
                    }
                    IconButton(onClick = { onQuery("") }) { Icon(Icons.Filled.Close, stringResource(R.string.clear)) }
                }
            }
            if (query.isEmpty()) Spacer(Modifier.width(14.dp))
        }
    }
}

/**
 * Кнопка "Додати книги": по дотику "+" обертається в "×", кнопка стискається в кружечок,
 * а над нею з легкою пружиною виринають дві картки — файли й папка.
 */
@Composable
fun AddBooksSpeedDial(
    open: Boolean,
    onToggle: () -> Unit,
    onFiles: () -> Unit,
    onFolder: () -> Unit,
    onManga: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SpeedDialAction(
            visible = open, order = 2, icon = Icons.Filled.TravelExplore,
            title = stringResource(R.string.m_browse), subtitle = stringResource(R.string.m_browse_sub), onClick = onManga,
        )
        SpeedDialAction(
            visible = open, order = 1, icon = Icons.Filled.NoteAdd,
            title = stringResource(R.string.add_files), subtitle = stringResource(R.string.add_files_sub), onClick = onFiles,
        )
        SpeedDialAction(
            visible = open, order = 0, icon = Icons.Filled.CreateNewFolder,
            title = stringResource(R.string.add_folder), subtitle = stringResource(R.string.add_folder_sub), onClick = onFolder,
        )
        val rotation by animateFloatAsState(
            if (open) 135f else 0f, spring(dampingRatio = 0.55f, stiffness = 380f), label = "plusRotation",
        )
        ExtendedFloatingActionButton(
            onClick = onToggle,
            expanded = !open,
            icon = { Icon(Icons.Filled.Add, stringResource(R.string.add_books), modifier = Modifier.rotate(rotation)) },
            text = { Text(stringResource(R.string.add_books)) },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        )
    }
}

@Composable
private fun SpeedDialAction(
    visible: Boolean,
    order: Int,
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val delayMs = order * 60
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(170, delayMillis = delayMs)) +
            scaleIn(tween(320, delayMillis = delayMs, easing = EaseOutBack), initialScale = 0.55f, transformOrigin = TransformOrigin(1f, 1f)) +
            slideInVertically(tween(320, delayMillis = delayMs, easing = EaseOutBack)) { it / 2 },
        exit = fadeOut(tween(120)) + scaleOut(tween(150), targetScale = 0.75f, transformOrigin = TransformOrigin(1f, 1f)),
    ) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shadowElevation = 6.dp,
        ) {
            Row(
                Modifier.padding(start = 10.dp, end = 20.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape)
                        .background(Brush.linearGradient(listOf(Color(0xFFE5483D), Color(0xFF9E1A28)))),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        subtitle, style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
fun ShortcutCard(
    icon: ImageVector,
    title: String,
    value: String,
    caption: String,
    onClick: () -> Unit,
    modifier: Modifier,
    extra: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier,
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(6.dp))
            Text(value, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(caption, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            extra()
        }
    }
}

@Composable
fun ContinueCard(b: BookEntry, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(26.dp),
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp).shadow(4.dp, RoundedCornerShape(26.dp)),
    ) {
        Box(
            Modifier.background(Brush.linearGradient(listOf(Color(0xFFC62835), Color(0xFF8B1520), Color(0xFF4A0A10))))
        ) {
            CatLogo(Modifier.size(170.dp).align(Alignment.CenterEnd).offset(x = 48.dp), alpha = 0.13f)
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                BookCover(
                    b,
                    Modifier.width(80.dp).aspectRatio(0.66f).shadow(4.dp, RoundedCornerShape(8.dp)).clip(RoundedCornerShape(8.dp)),
                    compact = true,
                )
                Column(Modifier.padding(start = 16.dp).weight(1f)) {
                    Text(
                        stringResource(R.string.continue_reading).uppercase(L.locale), color = Color.White.copy(alpha = 0.75f),
                        style = MaterialTheme.typography.labelSmall, letterSpacing = 1.2.sp,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        b.title, color = Color.White, style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    if (b.author.isNotBlank()) {
                        Text(
                            b.author, color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { b.progress },
                        color = Color.White,
                        trackColor = Color.White.copy(alpha = 0.25f),
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.percent_read, (b.progress * 100).roundToInt(), b.format.label),
                        color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

@Composable
fun FilterRow(selected: LibFilter, count: (LibFilter) -> Int, onSelect: (LibFilter) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LibFilter.entries.forEach { f ->
            val n = count(f)
            FilterChip(
                selected = f == selected,
                onClick = { onSelect(f) },
                label = { Text("${stringResource(f.label)}  $n") },
                leadingIcon = if (f == selected) {
                    { Icon(Icons.Filled.Check, null, Modifier.size(18.dp)) }
                } else null,
                shape = RoundedCornerShape(20.dp),
            )
        }
    }
}

/** Ряд збірок у бібліотеці: картки з "стосиком" обкладинок + кнопка створення. */
@Composable
fun ReadListsRow(
    lists: List<ReadList>,
    books: List<BookEntry>,
    onOpen: (ReadList) -> Unit,
    onCreate: () -> Unit,
    onAll: () -> Unit,
) {
    val byId = remember(books) { books.associateBy { it.id } }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.readlists_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (lists.isNotEmpty()) TextButton(onClick = onAll) { Text(stringResource(R.string.see_all)) }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
            item(key = "new") {
                Surface(
                    onClick = onCreate,
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.width(132.dp).height(168.dp)
                        .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(20.dp)),
                ) {
                    Column(
                        Modifier.fillMaxSize().padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(Icons.AutoMirrored.Filled.PlaylistAdd, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
                        Spacer(Modifier.height(8.dp))
                        Text(
                            stringResource(R.string.readlist_new), style = MaterialTheme.typography.labelLarge,
                            textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            items(lists, key = { it.id }) { l ->
                ReadListCard(l, l.bookIds.mapNotNull { byId[it] }, Modifier.width(132.dp)) { onOpen(l) }
            }
        }
    }
}

/** Картка збірки: до трьох обкладинок "віялом", назва й кількість книг. */
@Composable
fun ReadListCard(list: ReadList, books: List<BookEntry>, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.height(168.dp),
    ) {
        Column(Modifier.padding(12.dp)) {
            CoverStack(books, Modifier.fillMaxWidth().height(96.dp))
            Spacer(Modifier.height(8.dp))
            Text(list.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                pluralStringResource(R.plurals.books, books.size, books.size),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun CoverStack(books: List<BookEntry>, modifier: Modifier, coverWidth: Dp = 58.dp) {
    Box(modifier, contentAlignment = Alignment.Center) {
        if (books.isEmpty()) {
            Box(
                Modifier.width(coverWidth).aspectRatio(0.66f).clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.AutoMirrored.Filled.MenuBook, null, tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)) }
        }
        val shown = books.take(3)
        shown.forEachIndexed { i, b ->
            val n = shown.size
            val shift = (i - (n - 1) / 2f)
            BookCover(
                b,
                Modifier
                    .offset(x = coverWidth * (shift * 0.38f))
                    .rotate(shift * 7f)
                    .width(coverWidth)
                    .aspectRatio(0.66f)
                    .shadow(3.dp, RoundedCornerShape(6.dp))
                    .clip(RoundedCornerShape(6.dp)),
                compact = true,
            )
        }
    }
}

@Composable
fun BookGridItem(b: BookEntry, modifier: Modifier, onClick: () -> Unit, onLongClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(0.66f)
                .shadow(3.dp, RoundedCornerShape(10.dp))
                .clip(RoundedCornerShape(10.dp)),
        ) {
            BookCover(b, Modifier.fillMaxSize())
            FormatBadge(b.format.label, Modifier.align(Alignment.TopStart).padding(6.dp))
            if (b.isFinished) {
                Icon(
                    Icons.Filled.CheckCircle, stringResource(R.string.finished), tint = Color.White,
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(20.dp)
                        .background(Color(0xFFC62828), CircleShape),
                )
            } else if (b.isNew) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(6.dp).clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.primary).padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        stringResource(R.string.badge_new).uppercase(L.locale),
                        color = MaterialTheme.colorScheme.onPrimary, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                    )
                }
            }
            if (b.progress > 0f && !b.isFinished) ProgressStrip(b.progress, Modifier.align(Alignment.BottomCenter))
        }
        Spacer(Modifier.height(8.dp))
        Text(
            b.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
        Text(
            b.author.ifBlank { if (b.progress > 0f) "${(b.progress * 100).roundToInt()}%" else b.format.label },
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp),
        )
    }
}

@Composable
fun BookListItem(
    b: BookEntry,
    modifier: Modifier,
    onClick: () -> Unit,
    onMore: () -> Unit,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            leading?.invoke()
            BookCover(b, Modifier.width(52.dp).aspectRatio(0.66f).clip(RoundedCornerShape(6.dp)), compact = true)
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(b.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (b.author.isNotBlank()) {
                    Text(
                        b.author, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LinearProgressIndicator(
                        progress = { b.progress },
                        modifier = Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)),
                    )
                    Text(
                        "  ${(b.progress * 100).roundToInt()}% · ${b.format.label}",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (trailing != null) trailing() else IconButton(onClick = onMore) { Icon(Icons.Filled.MoreVert, stringResource(R.string.actions)) }
        }
    }
}

@Composable
fun EmptyLibrary(modifier: Modifier, onFiles: () -> Unit, onFolder: () -> Unit, onManga: () -> Unit) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CatBadge(128.dp, Modifier.shadow(16.dp, CircleShape))
        Spacer(Modifier.height(28.dp))
        Text(stringResource(R.string.welcome_title), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(10.dp))
        Text(
            stringResource(R.string.welcome_text),
            style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onFiles, contentPadding = PaddingValues(horizontal = 28.dp, vertical = 14.dp)) {
            Icon(Icons.Filled.NoteAdd, null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.add_files))
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = onFolder, contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp)) {
            Icon(Icons.Filled.CreateNewFolder, null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.add_folder))
        }
        Spacer(Modifier.height(4.dp))
        TextButton(onClick = onManga) {
            Icon(Icons.Filled.TravelExplore, null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.m_browse))
        }
    }
}

@Composable
fun BookActionsSheet(
    b: BookEntry,
    readMs: Long,
    sessionsCount: Int,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onAddToList: () -> Unit,
    onToggleFinished: () -> Unit,
    onDelete: () -> Unit,
    onEditMeta: () -> Unit = {},
) {
    val ctx = LocalContext.current
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                BookCover(b, Modifier.width(64.dp).aspectRatio(0.66f).clip(RoundedCornerShape(8.dp)), compact = true)
                Column(Modifier.padding(start = 16.dp)) {
                    Text(b.title, style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    if (b.author.isNotBlank()) {
                        Text(b.author, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(6.dp))
                    val bookmarks = if (b.bookmarks.isNotEmpty()) " · " + pluralStringResource(R.plurals.bookmarks, b.bookmarks.size, b.bookmarks.size) else ""
                    Text(
                        "${b.format.label} · ${Formatter.formatShortFileSize(ctx, b.size)} · ${(b.progress * 100).roundToInt()}%$bookmarks",
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                    )
                    if (readMs > 0 || b.quotes.isNotEmpty()) {
                        Text(
                            listOfNotNull(
                                if (readMs > 0) stringResource(R.string.read_for, Fmt.duration(readMs), Fmt.sessionsWord(sessionsCount)) else null,
                                if (b.quotes.isNotEmpty()) pluralStringResource(R.plurals.quotes, b.quotes.size, b.quotes.size) else null,
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            val itemColors = ListItemDefaults.colors(containerColor = Color.Transparent)
            ListItem(
                headlineContent = { Text(stringResource(R.string.action_read)) },
                leadingContent = { Icon(Icons.AutoMirrored.Filled.MenuBook, null, tint = MaterialTheme.colorScheme.primary) },
                colors = itemColors,
                modifier = Modifier.clickable(onClick = onOpen),
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.action_add_to_list)) },
                leadingContent = { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, null) },
                colors = itemColors,
                modifier = Modifier.clickable(onClick = onAddToList),
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.meta_edit)) },
                supportingContent = {
                    val parts = listOfNotNull(
                        b.series.takeIf { it.isNotBlank() },
                        b.genres.takeIf { it.isNotEmpty() }?.joinToString(", ") { com.pylypchuk.simba.book.BookMeta.genreLabel(it) },
                    )
                    Text(
                        parts.joinToString(" · ").ifEmpty { stringResource(R.string.meta_none) },
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                },
                leadingContent = { Icon(Icons.Filled.Category, null) },
                colors = itemColors,
                modifier = Modifier.clickable(onClick = onEditMeta),
            )
            ListItem(
                headlineContent = { Text(stringResource(if (b.isFinished) R.string.action_mark_unread else R.string.action_mark_read)) },
                leadingContent = { Icon(if (b.isFinished) Icons.Filled.RadioButtonUnchecked else Icons.Filled.CheckCircle, null) },
                colors = itemColors,
                modifier = Modifier.clickable(onClick = onToggleFinished),
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.action_delete_book), color = MaterialTheme.colorScheme.error) },
                leadingContent = { Icon(Icons.Filled.DeleteOutline, null, tint = MaterialTheme.colorScheme.error) },
                colors = itemColors,
                modifier = Modifier.clickable(onClick = onDelete),
            )
        }
    }
}
