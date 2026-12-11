package ink.paper.util

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.widget.TextView

object Ui {
    const val PAPER = 0xFFFFFFFF.toInt()
    const val INK = 0xFF111111.toInt()
    const val MUTED = 0xFF5A5A55.toInt()
    const val HAIRLINE = 0xFFD7D6D1.toInt()

    fun dp(context: Context, value: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, context.resources.displayMetrics).toInt()

    fun dp(context: Context, value: Int): Int = dp(context, value.toFloat())

    fun sp(context: Context, value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, context.resources.displayMetrics)

    fun outline(
        fill: Int = PAPER,
        strokeWidthDp: Float = 1f,
        strokeColor: Int = HAIRLINE,
        radiusDp: Float = 10f,
        context: Context
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        setColor(fill)
        setStroke(dp(context, strokeWidthDp), strokeColor)
        cornerRadius = dp(context, radiusDp).toFloat()
    }

    fun capsule(
        context: Context,
        selected: Boolean,
        filled: Boolean = false
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(context, 999f).toFloat()
        if (filled) {
            setColor(INK)
            setStroke(dp(context, 1f), INK)
        } else {
            setColor(PAPER)
            setStroke(dp(context, if (selected) 2f else 1f), if (selected) INK else HAIRLINE)
        }
    }

    fun label(
        context: Context,
        text: String,
        sizeSp: Float,
        color: Int = INK,
        typeface: Typeface? = null,
        gravity: Int = Gravity.CENTER_VERTICAL or Gravity.START
    ): TextView = TextView(context).apply {
        this.text = text
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        setTextColor(color)
        this.gravity = gravity
        includeFontPadding = false
        val global = ink.paper.util.Typography.globalTypeface
        this.typeface = when {
            global != null && typeface != null -> Typeface.create(global, typeface.style)
            global != null -> global
            else -> typeface
        }
    }
}
