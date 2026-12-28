package com.thiya.imageai

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import kotlin.math.hypot
import kotlin.math.max

/**
 * Static, zero-allocation-per-frame Nothing OS inspired dot-matrix backdrop.
 * Fades gracefully to pure #000000 AMOLED black toward screen edges.
 */
class DotMatrixBackdropView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density
    private val spacingPx = 22f * density
    private val dotRadiusPx = 1.1f * density
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF282828.toInt()
        style = Paint.Style.FILL
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val cx = w * 0.5f
        val cy = h * 0.45f
        val maxDist = max(1f, hypot(cx, cy) * 0.85f)

        val cols = (w / spacingPx).toInt()
        val rows = (h / spacingPx).toInt()
        val offsetX = (w - cols * spacingPx) * 0.5f
        val offsetY = (h - rows * spacingPx) * 0.5f

        for (r in 0..rows) {
            val y = offsetY + r * spacingPx
            for (c in 0..cols) {
                val x = offsetX + c * spacingPx
                val distRatio = hypot(x - cx, y - cy) / maxDist
                if (distRatio >= 1f) continue
                val fade = (1f - distRatio) * (1f - distRatio)
                val alpha = (fade * 140f).toInt()
                if (alpha <= 6) continue
                dotPaint.alpha = alpha
                canvas.drawCircle(x, y, dotRadiusPx, dotPaint)
            }
        }
    }
}
