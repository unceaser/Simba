package com.pylypchuk.simba.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.OverscrollFactory
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

/**
 * Ефект краю прокрутки "гумкою": коли тягнеш за кінець списку, увесь вміст трохи від'їжджає за пальцем
 * (з наростаючим опором) і пружно повертається. На відміну від системного "розтягування", обкладинки
 * лишаються незмінними — вони просто рухаються.
 */
class RubberOverscrollFactory : OverscrollFactory {
    override fun createOverscrollEffect(): OverscrollEffect = RubberOverscroll()
    override fun equals(other: Any?) = other is RubberOverscrollFactory
    override fun hashCode() = 1
}

/** Фабрика, що віддає один і той самий ефект — щоб екран міг читати, наскільки натягнуто край. */
class SingleOverscrollFactory(private val effect: RubberOverscroll) : OverscrollFactory {
    override fun createOverscrollEffect(): OverscrollEffect = effect
    override fun equals(other: Any?) = other is SingleOverscrollFactory && other.effect === effect
    override fun hashCode() = effect.hashCode()
}

class RubberOverscroll : OverscrollEffect {
    /** Поточний зсув вмісту в пікселях (x і y). */
    private val offset = Animatable(Offset.Zero, Offset.VectorConverter)

    /** Наскільки вміст натягнуто вниз від верхнього краю (px). Читати лише в layout/draw — значення змінюється щокадру. */
    val pullDown: Float get() = offset.value.y.coerceAtLeast(0f)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var viewport = 1000f

    override val isInProgress: Boolean get() = offset.value != Offset.Zero || offset.isRunning

    /** Опір: що далі натягнуто, то менше вміст іде за пальцем (як гумка). */
    private fun resist(current: Float, delta: Float): Float {
        val limit = viewport * 0.22f
        val k = (1f - abs(current) / limit).coerceIn(0.05f, 1f)
        return delta * 0.5f * k
    }

    override fun applyToScroll(delta: Offset, source: NestedScrollSource, performScroll: (Offset) -> Offset): Offset {
        if (offset.isRunning) scope.launch { offset.stop() }
        var cur = offset.value
        var left = delta
        // Спершу повертаємо вже натягнуте, якщо палець рухається назад
        fun relax(c: Float, d: Float): Pair<Float, Float> {
            if (c == 0f || sign(c) == sign(d) || d == 0f) return c to d
            val n = c + d
            return if (sign(n) == sign(c)) n to 0f else 0f to n
        }
        relax(cur.x, left.x).let { (c, d) -> cur = cur.copy(x = c); left = left.copy(x = d) }
        relax(cur.y, left.y).let { (c, d) -> cur = cur.copy(y = c); left = left.copy(y = d) }
        val consumed = performScroll(left)
        val rest = left - consumed
        // Натягуємо лише від пальця; інерційну прокрутку край просто м'яко зупиняє
        if (source == NestedScrollSource.UserInput) {
            cur = Offset(cur.x + resist(cur.x, rest.x), cur.y + resist(cur.y, rest.y))
        }
        if (cur != offset.value) scope.launch { offset.snapTo(cur) }
        // Спожито: те, що пішло на повернення натягу, сама прокрутка й (від пальця) натяг за краєм
        val stretched = if (source == NestedScrollSource.UserInput) rest else Offset.Zero
        return (delta - left) + consumed + stretched
    }

    override suspend fun applyToFling(velocity: Velocity, performFling: suspend (Velocity) -> Velocity) {
        // performFling повертає СПОЖИТУ швидкість. Колись тут бралась вона замість залишку, і кожен
        // звичайний свайп у кінці "відбивав" увесь вміст на кілька пікселів (тремтіння сторінок манги)
        val left = velocity - performFling(velocity)
        // Відпустили — пружно повертаємось; залишок швидкості від удару об край трохи "відбиває" вміст
        val v = Offset(left.x, left.y) * 0.08f
        offset.animateTo(Offset.Zero, spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow), initialVelocity = v)
    }

    override val node: DelegatableNode = object : Modifier.Node(), LayoutModifierNode {
        override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
            val p = measurable.measure(constraints)
            viewport = maxOf(p.width, p.height).toFloat().coerceAtLeast(1f)
            return layout(p.width, p.height) {
                // Зсув читається лише при розміщенні — без перескладання
                p.placeWithLayer(0, 0) {
                    translationX = offset.value.x
                    translationY = offset.value.y
                }
            }
        }
    }
}
