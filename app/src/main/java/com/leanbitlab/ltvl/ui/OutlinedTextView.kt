package com.leanbitlab.ltvl.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.widget.TextView

/** Text with a dark edge, readable on any picture. */
class OutlinedTextView(context: Context, attrs: AttributeSet?) : TextView(context, attrs) {
    override fun onDraw(canvas: Canvas) {
        val text = layout
        if (text != null) {
            // Straight on the paint: setTextColor would ask for another draw, without end.
            paint.style = Paint.Style.STROKE
            paint.strokeJoin = Paint.Join.ROUND
            paint.strokeWidth = 2.5f * resources.displayMetrics.density
            paint.color = 0xCC000000.toInt()
            canvas.save()
            canvas.translate(totalPaddingLeft.toFloat(), totalPaddingTop.toFloat())
            text.draw(canvas)
            canvas.restore()
            paint.style = Paint.Style.FILL
        }
        super.onDraw(canvas)
    }
}
