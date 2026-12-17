package com.pylypchuk.simba.ui.manga

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmoothSnapTest {
    private val spec = SmoothSnapSpec()

    /** Позиції кривої через кожні 4 мс до кінця. */
    private fun path(d: Float, v: Float): List<Float> {
        val end = spec.getDurationNanos(0f, d, v)
        return (0..end step 4_000_000L).map { spec.getValueFromNanos(it, 0f, d, v) } + spec.getValueFromNanos(end, 0f, d, v)
    }

    @Test fun neverOvershootsAndEndsOnTarget() {
        for (d in listOf(40f, 300f, 900f, -40f, -900f)) {
            for (v in listOf(0f, 800f, 4000f, 15000f, 60000f, -3000f)) {
                val vv = if (d < 0) -v else v
                val p = path(d, vv)
                assertEquals("d=$d v=$vv", d, p.last(), 0.01f)
                p.zipWithNext().forEach { (a, b) ->
                    // Рух лише в бік цілі, без проскакування й повернення
                    assertTrue("d=$d v=$vv: $a -> $b", if (d > 0) b >= a - 0.01f else b <= a + 0.01f)
                }
                assertTrue(p.all { if (d > 0) it <= d + 0.01f else it >= d - 0.01f })
            }
        }
    }

    @Test fun keepsFingerVelocityAtStart() {
        assertEquals(2000f, spec.getVelocityFromNanos(0, 0f, 500f, 2000f), 0.5f)
        assertEquals(0f, spec.getVelocityFromNanos(spec.getDurationNanos(0f, 500f, 2000f), 0f, 500f, 2000f), 0.01f)
    }
}
