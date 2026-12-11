package ink.paper.ui

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import ink.paper.util.Ui

class BottomNavView(context: Context) : LinearLayout(context) {

    private val labels = ArrayList<TextView>()
    private val indicators = ArrayList<View>()
    private var baseTypeface: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    private val normal: Typeface get() = baseTypeface
    private val bold: Typeface get() = Typeface.create(baseTypeface, Typeface.BOLD)
    private var scale = 1f
    private var sideMode = false
    private var activeIndex = 0
    var onSelect: ((Int) -> Unit)? = null
    var onLock: (() -> Unit)? = null

    private val names = listOf("主页", "应用", "设置")

    init {
        setBackgroundColor(Ui.PAPER)
        build()
    }

    fun setSideMode(side: Boolean) {
        if (sideMode == side) return
        sideMode = side
        build()
    }

    private fun build() {
        removeAllViews()
        labels.clear()
        indicators.clear()
        if (sideMode) buildSide() else buildBottom()
        applyStyle()
    }

    private fun buildBottom() {
        orientation = VERTICAL
        setPadding(Ui.dp(context, 8f), 0, Ui.dp(context, 8f), 0)
        addView(View(context).apply { setBackgroundColor(Ui.HAIRLINE) },
            LayoutParams(LayoutParams.MATCH_PARENT, 1))
        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        addView(row, LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(context, 51f)))
        for (i in names.indices) {
            val tab = LinearLayout(context).apply {
                orientation = VERTICAL
                gravity = Gravity.CENTER
                isClickable = true
                setOnClickListener { onSelect?.invoke(i) }
            }
            val label = makeLabel(i)
            val indicator = makeIndicator(i)
            tab.addView(label)
            tab.addView(indicator, LayoutParams(Ui.dp(context, 22f), Ui.dp(context, 3f)).apply {
                topMargin = Ui.dp(context, 4f)
            })
            row.addView(tab, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
            labels.add(label)
            indicators.add(indicator)
        }
        val lock = LockGlyphView(context).apply {
            contentDescription = "锁屏"
            isClickable = true
            setOnClickListener { onLock?.invoke() }
        }
        row.addView(lock, LayoutParams(Ui.dp(context, 40f), LayoutParams.MATCH_PARENT))
    }

    private fun buildSide() {
        orientation = VERTICAL
        setPadding(0, 0, 0, 0)
        val root = LinearLayout(context).apply { orientation = HORIZONTAL }
        val content = LinearLayout(context).apply { orientation = VERTICAL }
        for (i in names.indices) {
            val tab = LinearLayout(context).apply {
                orientation = VERTICAL
                gravity = Gravity.CENTER
                isClickable = true
                setOnClickListener { onSelect?.invoke(i) }
            }
            val label = makeLabel(i)
            val indicator = makeIndicator(i)
            tab.addView(label)
            tab.addView(indicator, LayoutParams(Ui.dp(context, 22f), Ui.dp(context, 3f)).apply {
                topMargin = Ui.dp(context, 4f)
            })
            content.addView(tab, LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(context, 56f)))
            labels.add(label)
            indicators.add(indicator)
        }
        content.addView(View(context), LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        val lock = LockGlyphView(context).apply {
            contentDescription = "锁屏"
            isClickable = true
            setOnClickListener { onLock?.invoke() }
        }
        content.addView(lock, LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(context, 48f)))
        root.addView(content, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        root.addView(View(context).apply { setBackgroundColor(Ui.HAIRLINE) },
            LayoutParams(1, LayoutParams.MATCH_PARENT))
        addView(root, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private fun makeLabel(index: Int): TextView = TextView(context).apply {
        text = names[index]
        setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f * scale)
        setTextColor(Ui.INK)
        typeface = normal
        includeFontPadding = false
        gravity = Gravity.CENTER
    }

    private fun makeIndicator(index: Int): View = View(context).apply {
        setBackgroundColor(if (index == activeIndex) Ui.INK else android.graphics.Color.TRANSPARENT)
    }

    private fun applyStyle() {
        for (i in labels.indices) {
            labels[i].setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f * scale)
            labels[i].typeface = if (i == activeIndex) bold else normal
            indicators[i].setBackgroundColor(
                if (i == activeIndex) Ui.INK else android.graphics.Color.TRANSPARENT
            )
        }
    }

    fun setActive(index: Int) {
        activeIndex = index
        applyStyle()
    }

    fun setTypeface(typeface: Typeface) {
        baseTypeface = typeface
        applyStyle()
    }

    fun setScale(scale: Float) {
        this.scale = scale
        applyStyle()
    }
}

private class LockGlyphView(context: Context) : android.view.View(context) {
    private val stroke = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = Ui.INK
        style = android.graphics.Paint.Style.STROKE
        strokeWidth = Ui.dp(context, 1.6f).toFloat()
        strokeCap = android.graphics.Paint.Cap.ROUND
    }
    private val fill = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = Ui.INK
        style = android.graphics.Paint.Style.FILL
    }
    private val body = android.graphics.RectF()
    private val shackle = android.graphics.RectF()

    override fun onDraw(canvas: android.graphics.Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val w = Ui.dp(context, 16f).toFloat()
        val h = Ui.dp(context, 12f).toFloat()
        val bodyTop = cy - Ui.dp(context, 1f)
        body.set(cx - w / 2f, bodyTop, cx + w / 2f, bodyTop + h)
        canvas.drawRoundRect(body, Ui.dp(context, 2f).toFloat(), Ui.dp(context, 2f).toFloat(), stroke)
        shackle.set(cx - w * 0.30f, bodyTop - h * 0.95f, cx + w * 0.30f, bodyTop + h * 0.25f)
        canvas.drawArc(shackle, 180f, 180f, false, stroke)
        canvas.drawCircle(cx, bodyTop + h * 0.45f, Ui.dp(context, 1.3f).toFloat(), fill)
    }
}
