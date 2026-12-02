package com.pylypchuk.simba.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * "Живий" малюнок котика: зображення натягнуте на гнучку сітку, і окремі частини (вушка, вуса)
 * повертаються навколо своєї основи з плавним згасанням — без розривів і без перемальовування.
 * Координати точок — у частках розміру малюнка (0..1).
 */
internal class CatWarp(
    private val earL: Part = Part(center = 0.20f, centerY = 0.23f, pivotX = 0.30f, pivotY = 0.37f, radius = 0.19f),
    private val earR: Part = Part(center = 0.80f, centerY = 0.23f, pivotX = 0.70f, pivotY = 0.37f, radius = 0.19f),
    private val whiskL: Part = Part(center = 0.11f, centerY = 0.70f, pivotX = 0.28f, pivotY = 0.68f, radius = 0.17f),
    private val whiskR: Part = Part(center = 0.89f, centerY = 0.70f, pivotX = 0.72f, pivotY = 0.68f, radius = 0.17f),
) {
    /** Частина, що рухається: центр області впливу, точка обертання й радіус впливу. */
    class Part(val center: Float, val centerY: Float, val pivotX: Float, val pivotY: Float, val radius: Float)

    private val n = 26
    private val verts = FloatArray((n + 1) * (n + 1) * 2)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    /** Кути в градусах: додатний — за годинниковою стрілкою. */
    fun draw(
        canvas: Canvas,
        bitmap: Bitmap,
        w: Float,
        h: Float,
        earLeft: Float,
        earRight: Float,
        whiskLeft: Float,
        whiskRight: Float,
        overlay: Bitmap? = null,
        overlayAlpha: Float = 0f,
        /** 0..1 — наскільки стиснуті очі (повіки опускаються). */
        eyeSquash: Float = 0f,
    ) {
        // Нерухомий котик — звичайне зображення: сітка потрібна лише, коли щось ворушиться
        if (earLeft == 0f && earRight == 0f && whiskLeft == 0f && whiskRight == 0f && eyeSquash == 0f) {
            dst.set(0f, 0f, w, h)
            canvas.drawBitmap(bitmap, null, dst, paint)
            if (overlay != null && overlayAlpha > 0.01f) {
                overlayPaint.alpha = (overlayAlpha * 255).toInt()
                canvas.drawBitmap(overlay, null, dst, overlayPaint)
            }
            return
        }
        var i = 0
        for (row in 0..n) {
            for (col in 0..n) {
                var u = col / n.toFloat()
                var v = row / n.toFloat()
                // Кожна частина зсуває точку відносно її початкового положення
                val u0 = u
                val v0 = v
                fun apply(p: Part, deg: Float) {
                    if (deg == 0f) return
                    val dx = u0 - p.center
                    val dy = v0 - p.centerY
                    val d = sqrt(dx * dx + dy * dy) / p.radius
                    if (d >= 1f) return
                    val t = 1f - d
                    val wgt = t * t * (3f - 2f * t)
                    val a = Math.toRadians((deg * wgt).toDouble())
                    val c = cos(a).toFloat()
                    val s = sin(a).toFloat()
                    val px = u - p.pivotX
                    val py = v - p.pivotY
                    u = p.pivotX + px * c - py * s
                    v = p.pivotY + px * s + py * c
                }
                apply(earL, earLeft)
                apply(earR, earRight)
                apply(whiskL, whiskLeft)
                apply(whiskR, whiskRight)
                // Повіки: точки біля очей підтягуються до горизонтальної середини ока
                if (eyeSquash > 0f) {
                    for (ex in EYE_X) {
                        val dx = (u0 - ex) / EYE_RX
                        val dy = (v0 - EYE_Y) / EYE_RY
                        val d = sqrt(dx * dx + dy * dy)
                        if (d < 1f) {
                            val t = 1f - d
                            val wgt = t * t * (3f - 2f * t)
                            v -= (v0 - EYE_Y) * 0.55f * eyeSquash * wgt
                        }
                    }
                }
                verts[i++] = u * w
                verts[i++] = v * h
            }
        }
        canvas.drawBitmapMesh(bitmap, n, n, verts, 0, null, 0, paint)
        // Заплющені очі накладаються на ту саму сітку, тож рухаються разом із мордочкою
        if (overlay != null && overlayAlpha > 0.01f) {
            overlayPaint.alpha = (overlayAlpha * 255).toInt()
            canvas.drawBitmapMesh(overlay, n, n, verts, 0, null, 0, overlayPaint)
        }
    }

    private val overlayPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val dst = android.graphics.RectF()

    private companion object {
        /** Очі на всіх трьох малюнках (частки розміру): центри й область впливу "повік". */
        val EYE_X = floatArrayOf(0.31f, 0.69f)
        const val EYE_Y = 0.52f
        const val EYE_RX = 0.15f
        const val EYE_RY = 0.13f
    }
}
