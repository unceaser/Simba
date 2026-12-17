package com.pylypchuk.simba.ui.manga

import androidx.compose.animation.core.FloatAnimationSpec
import kotlin.math.abs
import kotlin.math.sign

/**
 * Доводка сторінки до місця: кубічна крива Ерміта від поточної точки й швидкості пальця до цілі
 * з нульовою швидкістю. На стику немає ривка (швидкість підхоплюється), а в кінці — відскоку:
 * крива монотонна, поки v0·T ≤ 3·d, тож тривалість за потреби коротшає.
 */
class SmoothSnapSpec(
    private val maxSeconds: Float = 0.30f,
    private val minSeconds: Float = 0.08f,
) : FloatAnimationSpec {

    /** Тривалість (с) і швидкість (px/с), з якою справді стартуємо. */
    internal fun plan(distance: Float, velocity: Float): Pair<Float, Float> {
        if (distance == 0f) return minSeconds to 0f
        // Швидкість від цілі (рідко, на зустрічному русі) не беремо: інакше сторінку б занесло назад
        val v = if (sign(velocity) == sign(distance)) velocity else 0f
        if (v == 0f) return maxSeconds to 0f
        val fit = 3f * abs(distance) / abs(v)
        return when {
            fit >= maxSeconds -> maxSeconds to v
            fit >= minSeconds -> fit to v
            else -> minSeconds to 3f * distance / minSeconds
        }
    }

    private fun at(t: Float, d: Float, v: Float, total: Float): Pair<Float, Float> {
        val s = (t / total).coerceIn(0f, 1f)
        val s2 = s * s
        val s3 = s2 * s
        val x = (s3 - 2 * s2 + s) * total * v + (-2 * s3 + 3 * s2) * d
        val dx = ((3 * s2 - 4 * s + 1) * total * v + (-6 * s2 + 6 * s) * d) / total
        return x to dx
    }

    override fun getValueFromNanos(playTimeNanos: Long, initialValue: Float, targetValue: Float, initialVelocity: Float): Float {
        val d = targetValue - initialValue
        val (total, v) = plan(d, initialVelocity)
        if (playTimeNanos >= (total * 1e9f).toLong()) return targetValue
        return initialValue + at(playTimeNanos / 1e9f, d, v, total).first
    }

    override fun getVelocityFromNanos(playTimeNanos: Long, initialValue: Float, targetValue: Float, initialVelocity: Float): Float {
        val d = targetValue - initialValue
        val (total, v) = plan(d, initialVelocity)
        if (playTimeNanos >= (total * 1e9f).toLong()) return 0f
        return at(playTimeNanos / 1e9f, d, v, total).second
    }

    override fun getEndVelocity(initialValue: Float, targetValue: Float, initialVelocity: Float) = 0f

    override fun getDurationNanos(initialValue: Float, targetValue: Float, initialVelocity: Float): Long =
        (plan(targetValue - initialValue, initialVelocity).first * 1e9f).toLong()
}
