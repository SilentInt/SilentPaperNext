package ink.paper.ui

import android.content.Context
import ink.paper.core.Align
import ink.paper.util.Ui
import kotlin.math.min

/** Horizontal alignment line shared by the clock and the text home list. */
object LayoutAnchor {

    fun effectivePercent(
        context: Context,
        widthPx: Int,
        align: Align,
        explicitPercent: Int
    ): Int {
        if (explicitPercent in 0..100) return explicitPercent
        val marginPct = if (widthPx > 0) {
            (Ui.dp(context, 16f).toFloat() / widthPx * 100f).toInt()
        } else 3
        return when (align) {
            Align.START -> marginPct.coerceIn(0, 30)
            Align.CENTER -> 50
            Align.END -> (100 - marginPct).coerceIn(70, 100)
        }
    }

    /** Returns (leftPadding, rightPadding) for the aligned content area. */
    fun insets(context: Context, widthPx: Int, align: Align, percent: Int): Pair<Int, Int> {
        val w = widthPx.coerceAtLeast(1)
        val margin = Ui.dp(context, 16f)
        val anchor = (w * percent.coerceIn(0, 100) / 100f)
        return when (align) {
            Align.START -> {
                val left = maxOf(anchor, margin.toFloat()).toInt().coerceAtMost(w - margin)
                left to margin
            }
            Align.END -> {
                val right = (w - minOf(anchor, (w - margin).toFloat())).toInt().coerceAtLeast(margin)
                margin to right
            }
            Align.CENTER -> {
                val half = min(anchor - margin, w - margin - anchor).coerceAtLeast(0f)
                val left = (anchor - half).toInt().coerceIn(0, w)
                val right = (w - anchor - half).toInt().coerceIn(0, w)
                left to right
            }
        }
    }
}
