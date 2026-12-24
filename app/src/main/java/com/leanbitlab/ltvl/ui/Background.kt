package com.leanbitlab.ltvl.ui

import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.GradientDrawable.Orientation
import android.util.DisplayMetrics

/** A background of the Flutter app, same ids. [angle] is in degrees clockwise; null means radial. */
class Backdrop(val name: String, val id: String, val angle: Int?, vararg val colors: Long) {
    fun drawable(screen: DisplayMetrics) = GradientDrawable().apply {
        colors = IntArray(this@Backdrop.colors.size) { this@Backdrop.colors[it].toInt() }
        if (angle == null) {
            gradientType = GradientDrawable.RADIAL_GRADIENT
            gradientRadius = minOf(screen.widthPixels, screen.heightPixels) / 2f
        } else {
            // Orientation only has 45 degree steps, listed here clockwise from 0.
            orientation = arrayOf(
                Orientation.LEFT_RIGHT, Orientation.TL_BR, Orientation.TOP_BOTTOM, Orientation.TR_BL,
                Orientation.RIGHT_LEFT, Orientation.BR_TL, Orientation.BOTTOM_TOP, Orientation.BL_TR,
            )[(angle + 22) / 45 % 8]
        }
    }
}

/** The first one is the default. */
val BACKDROPS = listOf(
    Backdrop("Pitch Black", "00000000-0000-0000-0000-000000000000", 0, 0xFF000000, 0xFF000000),
    Backdrop("Burning Spring", "57801094-a300-4626-8512-ec366d7d9c59", null, 0xFF71DDA6, 0xFF70B2BC),
    Backdrop("Great Whale", "8bbdc190-ff6c-496e-8033-3c217e78da36", 321, 0xFF6991C7, 0xFFA3BDED),
    Backdrop("Vicious Stance", "e89f29f3-a0a3-4ee6-a363-5e9df2a124fd", 92, 0xFF29323C, 0xFF485563),
    Backdrop("Teen Notebook", "027e7848-104c-42eb-94ce-d25762d426c1", 90, 0xFF9795F0, 0xFFFBC8D4),
    Backdrop("Old Hat", "8458ae14-7a5a-461d-bb14-154a04a9f6d2", null, 0xFFFCB69F, 0xFFFFECD2),
    Backdrop("Desert Hump", "34acee0a-788f-41ea-8d3c-3b7c02ea7b52", 90, 0xFFC79081, 0xFFDFA579),
    Backdrop("Faraway River", "7d34faa2-104a-49b7-bea5-ad48f4ccbd9c", 70, 0xFF6E45E2, 0xFF88D3CE),
    Backdrop("Saint Petersburg", "1312c885-af8a-4904-a2cb-f3afa05cdd20", 41, 0xFFF5F7FA, 0xFFC3CFE2),
    Backdrop("African Field", "7e1c12aa-3769-4474-957a-e08ef98a93c2", 132, 0xFFFF6B95, 0xFFFFC796),
    Backdrop("Grass Shampoo", "b9041b0b-22e3-43a1-a323-3d851f20464d", 315, 0xFF39F3BB, 0xFF90F9C4, 0xFFDFFFCD),
)
