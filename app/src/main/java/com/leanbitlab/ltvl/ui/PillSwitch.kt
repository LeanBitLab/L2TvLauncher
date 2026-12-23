package com.leanbitlab.ltvl.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import androidx.core.graphics.ColorUtils

/** A rounded on/off switch in the Material 3 look: outlined with a small thumb when off, filled with a ticked thumb when on. Drawn, so it works on every API level. */
class PillSwitch(context: Context, private val on: Boolean, private val accent: Int) : View(context) {
    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    override fun onMeasure(widthSpec: Int, heightSpec: Int) = setMeasuredDimension((52 * d).toInt(), (32 * d).toInt())

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (on) {
            paint.style = Paint.Style.FILL
            paint.color = accent
            rect.set(0f, 0f, w, h)
            canvas.drawRoundRect(rect, h / 2, h / 2, paint)
        } else {
            val stroke = 2 * d
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = stroke
            paint.color = OUTLINE
            rect.set(stroke / 2, stroke / 2, w - stroke / 2, h - stroke / 2)
            canvas.drawRoundRect(rect, h / 2, h / 2, paint)
        }
        val cx = if (on != (layoutDirection == LAYOUT_DIRECTION_RTL)) w - h / 2 else h / 2
        paint.style = Paint.Style.FILL
        // A white thumb would vanish on a light accent.
        paint.color = if (!on) OUTLINE else if (ColorUtils.calculateLuminance(accent) > 0.6) Color.BLACK else Color.WHITE
        canvas.drawCircle(cx, h / 2, (if (on) 12 else 8) * d, paint)
        if (on) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2 * d
            paint.strokeCap = Paint.Cap.ROUND
            paint.strokeJoin = Paint.Join.ROUND
            paint.color = accent
            canvas.drawPath(Path().apply {
                moveTo(cx - 5 * d, h / 2)
                lineTo(cx - 1.5f * d, h / 2 + 3.5f * d)
                lineTo(cx + 5 * d, h / 2 - 3.5f * d)
            }, paint)
        }
    }

    private companion object {
        const val OUTLINE = 0xFF938F99.toInt()
    }
}
