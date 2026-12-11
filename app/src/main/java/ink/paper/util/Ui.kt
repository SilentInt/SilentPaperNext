package ink.paper.util

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.TextView
import ink.paper.R
import ink.paper.core.LauncherConfig
import ink.paper.data.FontRepository

object Ui {
    const val PAPER = 0xFFFFFFFF.toInt()
    const val INK = 0xFF111111.toInt()
    const val MUTED = 0xFF5A5A55.toInt()
    const val HAIRLINE = 0xFFD7D6D1.toInt()
    const val HAIRLINE_STRONG = 0xFF8C897F.toInt()

    fun dp(context: Context, value: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, context.resources.displayMetrics).toInt()

    fun dp(context: Context, value: Int): Int = dp(context, value.toFloat())

    fun sp(context: Context, value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, context.resources.displayMetrics)

    @Suppress("DEPRECATION")
    fun color(context: Context, res: Int): Int = context.resources.getColor(res)

    fun inkColor() = INK
    fun paperColor() = PAPER
    fun mutedColor() = MUTED
    fun lineColor() = HAIRLINE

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

    fun divider(context: Context, vertical: Boolean = false): View = View(context).apply {
        setBackgroundColor(HAIRLINE)
        layoutParams = if (vertical) {
            android.widget.LinearLayout.LayoutParams(dp(context, 1f), android.widget.LinearLayout.LayoutParams.MATCH_PARENT)
        } else {
            android.widget.LinearLayout.LayoutParams(android.widget.LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 1f))
        }
    }

    fun textScale(fonts: FontRepository, config: LauncherConfig): Float = fonts.textScale(config)

    fun spScaled(context: Context, base: Float, scale: Float): Float = base * scale
}
