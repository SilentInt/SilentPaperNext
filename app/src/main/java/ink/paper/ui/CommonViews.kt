package ink.paper.ui

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.view.ViewGroup
import android.widget.TextView
import ink.paper.util.Ui

class PageBarView(context: Context) : LinearLayout(context) {

    private val segments = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }
    private val count = Ui.label(context, "", 9f, Ui.MUTED, gravity = Gravity.CENTER_VERTICAL or Gravity.END)

    var onPage: ((Int) -> Unit)? = null

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(Ui.dp(context, 16f), 0, Ui.dp(context, 16f), 0)
        addView(segments, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        addView(count, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
        minimumHeight = Ui.dp(context, 24f)
    }

    fun setPages(pages: Int, current: Int) {
        val total = pages.coerceAtLeast(1)
        val active = current.coerceIn(0, total - 1)
        count.text = "${active + 1} / $total"
        segments.removeAllViews()
        if (total <= 1) return
        if (total <= 8) {
            for (i in 0 until total) {
                val cell = android.widget.FrameLayout(context).apply {
                    layoutParams = LayoutParams(Ui.dp(context, 24f), LayoutParams.MATCH_PARENT)
                    isClickable = true
                    setOnClickListener { onPage?.invoke(i) }
                }
                cell.addView(View(context).apply {
                    setBackgroundColor(if (i == active) Ui.INK else Ui.HAIRLINE)
                }, android.widget.FrameLayout.LayoutParams(
                    Ui.dp(context, 16f), Ui.dp(context, 3f), Gravity.CENTER
                ))
                segments.addView(cell)
            }
        } else {
            val prev = arrow("‹") { onPage?.invoke((active - 1).coerceAtLeast(0)) }
            val next = arrow("›") { onPage?.invoke((active + 1).coerceAtMost(total - 1)) }
            segments.addView(prev)
            segments.addView(next)
        }
    }

    private fun arrow(text: String, click: () -> Unit): TextView =
        Ui.label(context, text, 16f, Ui.INK).apply {
            gravity = Gravity.CENTER
            setPadding(Ui.dp(context, 12f), 0, Ui.dp(context, 12f), 0)
            setOnClickListener { click() }
        }
}

class ChipRowView(context: Context) : ViewGroup(context) {

    var onSelect: ((Int) -> Unit)? = null
    var evenly = true
    var textSizeSp: Float = 11f
        set(value) {
            field = value
            for (i in 0 until childCount) {
                (getChildAt(i) as? TextView)?.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, value)
            }
        }

    private val gap = Ui.dp(context, 6f)

    fun setOptions(labels: List<String>, selected: Int, enabled: Boolean = true) {
        removeAllViews()
        for (i in labels.indices) {
            val tv = TextView(context).apply {
                text = labels[i]
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, textSizeSp)
                setTextColor(if (enabled) Ui.INK else Ui.MUTED)
                gravity = Gravity.CENTER
                includeFontPadding = false
                setPadding(Ui.dp(context, 11f), 0, Ui.dp(context, 11f), 0)
                background = Ui.capsule(context, selected = i == selected)
                minHeight = Ui.dp(context, 30f)
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                isEnabled = enabled
                setOnClickListener { if (enabled) onSelect?.invoke(i) }
            }
            addView(tv)
        }
        requestLayout()
    }

    override fun generateDefaultLayoutParams(): LayoutParams =
        LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val mode = MeasureSpec.getMode(widthMeasureSpec)
        val widthSize = if (mode == MeasureSpec.UNSPECIFIED) Int.MAX_VALUE else MeasureSpec.getSize(widthMeasureSpec)
        val childSpecW = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        val childSpecH = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        if (evenly && childCount in 1..4 && mode != MeasureSpec.UNSPECIFIED) {
            val cell = ((widthSize - gap * (childCount - 1)) / childCount).coerceAtLeast(1)
            var maxH = 0
            for (i in 0 until childCount) {
                val child = getChildAt(i)
                child.measure(MeasureSpec.makeMeasureSpec(cell, MeasureSpec.EXACTLY), childSpecH)
                maxH = maxOf(maxH, child.measuredHeight)
            }
            setMeasuredDimension(widthSize, maxH)
            return
        }
        var x = 0
        var rowH = 0
        var totalH = 0
        var maxW = 0
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            child.measure(childSpecW, childSpecH)
            val cw = child.measuredWidth
            val ch = child.measuredHeight
            if (x > 0 && x + cw > widthSize) {
                totalH += rowH + gap
                x = 0
                rowH = 0
            }
            x += cw + gap
            maxW = maxOf(maxW, x - gap)
            rowH = maxOf(rowH, ch)
        }
        totalH += rowH
        val finalW = if (mode == MeasureSpec.UNSPECIFIED) maxW else widthSize
        setMeasuredDimension(finalW, totalH)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val widthSize = width
        var x = 0
        var y = 0
        var rowH = 0
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            val cw = child.measuredWidth
            val ch = child.measuredHeight
            if (x > 0 && x + cw > widthSize) {
                y += rowH + gap
                x = 0
                rowH = 0
            }
            child.layout(x, y, x + cw, y + ch)
            x += cw + gap
            rowH = maxOf(rowH, ch)
        }
    }
}

class ActionRowView(context: Context) : LinearLayout(context) {
    private val title = Ui.label(context, "", 13f, Ui.INK)
    private val value = Ui.label(context, "›", 12f, Ui.MUTED, gravity = Gravity.CENTER_VERTICAL or Gravity.END)

    fun setTextSizeSp(sp: Float) {
        title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp)
        value.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp * 0.92f)
    }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, Ui.dp(context, 9f), 0, Ui.dp(context, 9f))
        minimumHeight = Ui.dp(context, 44f)
        addView(title, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(value)
    }

    fun bind(text: String, trailing: String = "›", danger: Boolean = false, onClick: () -> Unit) {
        title.text = text
        title.typeface = if (danger) Typeface.create("sans-serif", Typeface.BOLD) else null
        value.text = trailing
        setOnClickListener { onClick() }
        isClickable = true
    }
}
