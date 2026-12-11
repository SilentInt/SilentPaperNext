package ink.paper.util

import android.content.Context
import android.graphics.Paint
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import ink.paper.core.FontWeight

object Typography {

    @Volatile
    var globalTypeface: android.graphics.Typeface? = null

    fun strokePx(context: Context, weight: FontWeight): Float {
        val density = context.resources.displayMetrics.density.coerceAtLeast(1f)
        return when (weight) {
            FontWeight.NORMAL -> 0f
            FontWeight.BOLD -> 0.35f * density
            FontWeight.HEAVY -> 0.8f * density
        }
    }

    fun apply(textView: TextView, context: Context, weight: FontWeight) {
        val paint = textView.paint
        val stroke = strokePx(context, weight)
        val style = if (stroke > 0f) Paint.Style.FILL_AND_STROKE else Paint.Style.FILL
        if (paint.style == style && paint.strokeWidth == stroke) return
        paint.style = style
        paint.strokeWidth = stroke
        textView.invalidate()
    }

    fun applyToTree(view: View, context: Context, weight: FontWeight) {
        if (view is TextView) {
            apply(view, context, weight)
        } else if (view is ViewGroup) {
            for (i in 0 until view.childCount) applyToTree(view.getChildAt(i), context, weight)
        }
    }

    /** Applies weight and an optional custom typeface in a single traversal. */
    fun applyToTree(
        view: View,
        context: Context,
        weight: FontWeight,
        typeface: android.graphics.Typeface?
    ) {
        if (view is TextView) {
            apply(view, context, weight)
            if (typeface != null) {
                val style = view.typeface?.style ?: android.graphics.Typeface.NORMAL
                view.setTypeface(typeface, style)
            }
        } else if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                applyToTree(view.getChildAt(i), context, weight, typeface)
            }
        }
    }
}
