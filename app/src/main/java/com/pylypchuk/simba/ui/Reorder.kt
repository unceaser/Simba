package com.pylypchuk.simba.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Простий drag & drop для LazyColumn: тягнете за "ручку" — елемент їде за пальцем,
 * сусіди міняються місцями. [onMove] отримує ключі елементів (звідки → куди).
 * Елемент не виїжджає за межі списку, а після відпускання плавно "сідає" на місце.
 */
class ReorderState(
    val listState: LazyListState,
    private val scope: CoroutineScope,
    private val canMove: (Any) -> Boolean,
    private val onMove: (from: Any, to: Any) -> Unit,
) {
    var dragging by mutableStateOf<Any?>(null)
        private set
    var offset by mutableFloatStateOf(0f)
        private set
    private var settle: Job? = null

    fun start(key: Any) {
        settle?.cancel()
        dragging = key
        offset = 0f
    }

    fun drag(dy: Float) {
        val key = dragging ?: return
        val items = listState.layoutInfo.visibleItemsInfo
        val cur = items.firstOrNull { it.key == key } ?: return
        val movable = items.filter { canMove(it.key) }
        // Межі: від верху першого до низу останнього елемента, який можна пересувати
        val minOff = (movable.minOfOrNull { it.offset } ?: cur.offset) - cur.offset
        val maxOff = (movable.maxOfOrNull { it.offset + it.size } ?: (cur.offset + cur.size)) - (cur.offset + cur.size)
        offset = (offset + dy).coerceIn(minOff.toFloat(), maxOff.toFloat())
        val center = cur.offset + offset + cur.size / 2f
        val target = movable.firstOrNull {
            it.key != key && center >= it.offset && center <= it.offset + it.size
        } ?: return
        onMove(key, target.key)
        // Після обміну елемент стоїть на новому місці — компенсуємо, щоб він лишався під пальцем
        offset += cur.offset - target.offset
    }

    fun end() {
        val key = dragging ?: return
        val from = offset
        settle = scope.launch {
            animate(from, 0f, animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow)) { v, _ ->
                offset = v
            }
            if (dragging == key) dragging = null
        }
    }
}

@Composable
fun rememberReorderState(
    listState: LazyListState,
    canMove: (Any) -> Boolean,
    onMove: (from: Any, to: Any) -> Unit,
): ReorderState {
    val move by rememberUpdatedState(onMove)
    val can by rememberUpdatedState(canMove)
    val scope = rememberCoroutineScope()
    return remember(listState) { ReorderState(listState, scope, { can(it) }, { a, b -> move(a, b) }) }
}

/** Модифікатор елемента списку: піднімається й рухається за пальцем під час перетягування. */
fun Modifier.reorderItem(state: ReorderState, key: Any): Modifier {
    val active = state.dragging == key
    return this
        .zIndex(if (active) 1f else 0f)
        .graphicsLayer {
            translationY = if (active) state.offset else 0f
            shadowElevation = if (active) 16f else 0f
            scaleX = if (active) 1.02f else 1f
            scaleY = if (active) 1.02f else 1f
        }
}

/** Модифікатор "ручки" (≡), за яку тягнуть елемент. */
fun Modifier.dragHandle(state: ReorderState, key: Any): Modifier = pointerInput(key) {
    detectDragGestures(
        onDragStart = { state.start(key) },
        onDrag = { change, amount ->
            change.consume()
            state.drag(amount.y)
        },
        onDragEnd = { state.end() },
        onDragCancel = { state.end() },
    )
}
