package ink.paper.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import ink.paper.core.AppEntry
import ink.paper.core.GridMetrics
import ink.paper.data.IconRepository
import ink.paper.util.Ui
import kotlin.math.abs
import kotlin.math.min

/** Paginated, non-scrolling app grid with a fixed view-holder pool. */
class PagedGridView(context: Context, private val icons: IconRepository) : ViewGroup(context) {

    interface Listener {
        fun onClick(entry: AppEntry)
        fun onLongClick(entry: AppEntry)
        fun onNextPage()
        fun onPrevPage()
    }

    private class Holder(val root: FrameLayout, val icon: ImageView, val label: TextView, val marker: TextView) {
        var key: String? = null
        var entry: AppEntry? = null
        var decor: Int = -1
        var fitText: String? = null
        var fitWidth: Float = -1f
        var fitBaseSp: Float = -1f
        var fitTypeface: android.graphics.Typeface? = null
        var fitSp: Float = 0f
    }

    var listener: Listener? = null
    var showDividers = true
    var manageMode = false
    var alignBottom = false
    var labelTypeface: android.graphics.Typeface? = null
        set(value) {
            field = value
            for (holder in holders) holder.label.typeface = value
        }
    var labelWeight: ink.paper.core.FontWeight = ink.paper.core.FontWeight.NORMAL
        set(value) {
            field = value
            for (holder in holders) ink.paper.util.Typography.apply(holder.label, context, value)
        }
    private var selected: Set<String> = emptySet()
    private var hidden: Set<String> = emptySet()

    private var columns = 4
    private var rows = 5
    private var metrics: GridMetrics? = null
    private var appliedIconPx = -1
    private var appliedLabelSp = -1f
    private var entries: List<AppEntry?> = emptyList()
    private val holders = ArrayList<Holder>()

    private val linePaint = Paint().apply {
        color = 0xFFD7D6D1.toInt()
        strokeWidth = 1f
        isAntiAlias = false
    }
    private var downX = 0f
    private var downY = 0f
    private var swiping = false
    private var threshold = 48f

    init {
        setWillNotDraw(false)
        isClickable = true
    }

    fun configure(columns: Int, rows: Int) {
        val c = columns.coerceIn(2, 8)
        // A page can legitimately contain a single row; clamping to 2 would
        // halve the measured cell height and clip icons/labels. The upper
        // bound matches LayoutProfile (compute/homeGrid cap at 10 rows) so
        // callers' pageSize and the holder pool cannot disagree.
        val r = rows.coerceIn(1, 10)
        if (c == this.columns && r == this.rows && holders.size == c * r) return
        this.columns = c
        this.rows = r
        rebuild()
    }

    fun setMetrics(metrics: GridMetrics) {
        this.metrics = metrics
        applyMetrics()
    }

    fun setApps(
        list: List<AppEntry?>,
        manage: Boolean = false,
        selected: Set<String> = emptySet(),
        hidden: Set<String> = emptySet()
    ) {
        entries = list
        manageMode = manage
        this.selected = selected
        this.hidden = hidden
        applyMetrics()
        rebind()
    }

    fun updateSelection(selected: Set<String>) {
        this.selected = selected
        if (!manageMode) return
        for (holder in holders) {
            val entry = holder.entry ?: continue
            val isSelected = selected.contains(entry.packageName)
            val isHidden = hidden.contains(entry.packageName) || entry.hidden
            val decor = when {
                isSelected -> 1
                isHidden -> 2
                else -> 0
            }
            if (holder.decor != decor) {
                holder.decor = decor
                holder.root.background = when (decor) {
                    1 -> selectedBorder()
                    2 -> dashedBorder()
                    else -> null
                }
            }
            val text = when {
                isSelected -> "●"
                isHidden -> "隐"
                else -> "○"
            }
            if (holder.marker.text != text) holder.marker.text = text
            val color = if (isSelected) Ui.INK else Ui.MUTED
            if (holder.marker.currentTextColor != color) holder.marker.setTextColor(color)
        }
    }

    /** Scratch paint so fitting never mutates the visible label repeatedly. */
    private val measurePaint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** Long Chinese labels shrink before they are ellipsized. */
    private fun fitLabel(holder: Holder, text: String, baseSp: Float) {
        val m = metrics ?: return
        val available = (m.cellWidthPx - Ui.dp(context, 16f)).coerceAtLeast(1).toFloat()
        val typeface = holder.label.typeface
        if (text == holder.fitText && available == holder.fitWidth &&
            baseSp == holder.fitBaseSp && typeface === holder.fitTypeface
        ) {
            holder.label.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, holder.fitSp)
            return
        }
        val paint = measurePaint
        paint.typeface = typeface
        paint.textSize = Ui.sp(context, baseSp)
        val fitted: Float = if (paint.measureText(text) <= available) {
            baseSp
        } else {
            // Binary search the largest size that still fits instead of the
            // old decrement-and-remeasure loop.
            var lo = baseSp.coerceAtMost(6.5f)
            var hi = baseSp
            repeat(7) {
                val mid = (lo + hi) / 2f
                paint.textSize = Ui.sp(context, mid)
                if (paint.measureText(text) <= available) lo = mid else hi = mid
            }
            lo
        }
        holder.fitText = text
        holder.fitWidth = available
        holder.fitBaseSp = baseSp
        holder.fitTypeface = typeface
        holder.fitSp = fitted
        holder.label.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, fitted)
    }

    override fun generateDefaultLayoutParams(): LayoutParams =
        LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)

    private fun rebuild() {
        removeAllViews()
        holders.clear()
        for (i in 0 until columns * rows) {
            val frame = FrameLayout(context)
            val column = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
            }
            val icon = ImageView(context).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                isHapticFeedbackEnabled = false
            }
            val label = Ui.label(context, "", 11f, Ui.INK, gravity = Gravity.CENTER)
            label.maxLines = 1
            label.ellipsize = android.text.TextUtils.TruncateAt.END
            label.setPadding(Ui.dp(context, 4f), 0, Ui.dp(context, 4f), 0)
            label.background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Ui.PAPER)
                cornerRadius = Ui.dp(context, 4f).toFloat()
            }
            column.addView(icon)
            column.addView(label, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ))
            frame.addView(column, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            ))
            val marker = Ui.label(context, "", 9f, Ui.MUTED, gravity = Gravity.CENTER)
            frame.addView(marker, FrameLayout.LayoutParams(
                Ui.dp(context, 18f),
                Ui.dp(context, 16f),
                Gravity.TOP or Gravity.END
            ))
            val holder = Holder(frame, icon, label, marker)
            holders.add(holder)
            addView(frame)
        }
        appliedIconPx = -1
        appliedLabelSp = -1f
        applyMetrics()
        rebind()
    }

    private fun selectedBorder(): android.graphics.drawable.GradientDrawable =
        android.graphics.drawable.GradientDrawable().apply {
            setColor(android.graphics.Color.TRANSPARENT)
            setStroke(Ui.dp(context, 2f), Ui.INK)
        }

    private fun dashedBorder(): android.graphics.drawable.GradientDrawable =
        android.graphics.drawable.GradientDrawable().apply {
            setColor(android.graphics.Color.TRANSPARENT)
            setStroke(Ui.dp(context, 1f), Ui.INK, Ui.dp(context, 4f).toFloat(), Ui.dp(context, 3f).toFloat())
        }

    private fun applyMetrics() {
        val m = metrics ?: return
        if (m.iconPx == appliedIconPx && m.labelSp == appliedLabelSp) return
        appliedIconPx = m.iconPx
        appliedLabelSp = m.labelSp
        val pad = Ui.dp(context, 4f)
        for (holder in holders) {
            val iconLp = holder.icon.layoutParams
            if (iconLp.width != m.iconPx || iconLp.height != m.iconPx) {
                iconLp.width = m.iconPx
                iconLp.height = m.iconPx
                holder.icon.layoutParams = iconLp
            }
            holder.label.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, m.labelSp)
            holder.label.typeface = labelTypeface
            ink.paper.util.Typography.apply(holder.label, context, labelWeight)
            holder.entry?.let { fitLabel(holder, it.label, m.labelSp) }
            holder.root.setPadding(pad, pad, pad, pad)
        }
    }

    private fun rebind() {
        for (i in holders.indices) {
            bind(holders[i], entries.getOrNull(i))
        }
    }

    private fun bind(holder: Holder, entry: AppEntry?) {
        if (entry == null) {
            holder.entry = null
            holder.key = null
            holder.root.alpha = 0f
            holder.root.setOnClickListener(null)
            holder.root.setOnLongClickListener(null)
            holder.marker.visibility = View.GONE
            if (holder.decor != 0) {
                holder.decor = 0
                holder.root.background = null
            }
            if (holder.icon.drawable != null) holder.icon.setImageDrawable(null)
            if (holder.label.text.isNotEmpty()) holder.label.text = ""
            return
        }
        holder.root.alpha = 1f
        holder.entry = entry
        val key = "${entry.packageName}/${entry.activityName}"
        if (holder.key != key) {
            holder.key = key
            holder.icon.setImageDrawable(icons.cachedSystemIcon(entry))
            holder.label.text = entry.label
        } else if (holder.label.text != entry.label) {
            holder.label.text = entry.label
        }
        fitLabel(holder, entry.label, metrics?.labelSp ?: 11f)
        icons.loadAsync(entry) { drawable ->
            if (holder.key == key && drawable != null) holder.icon.setImageDrawable(drawable)
        }
        val isHidden = hidden.contains(entry.packageName) || entry.hidden
        val isSelected = selected.contains(entry.packageName)
        val decor = when {
            manageMode && isSelected -> 1
            isHidden -> 2
            else -> 0
        }
        if (holder.decor != decor) {
            holder.decor = decor
            holder.root.background = when (decor) {
                1 -> selectedBorder()
                2 -> dashedBorder()
                else -> null
            }
        }
        if (manageMode) {
            holder.marker.visibility = View.VISIBLE
            holder.marker.text = when {
                isSelected -> "●"
                isHidden -> "隐"
                else -> "○"
            }
            holder.marker.setTextColor(if (isSelected) Ui.INK else Ui.MUTED)
            holder.root.setOnClickListener { listener?.onClick(entry) }
            holder.root.setOnLongClickListener(null)
        } else {
            if (isHidden) {
                holder.marker.visibility = View.VISIBLE
                holder.marker.text = "隐"
                holder.marker.setTextColor(Ui.INK)
            } else {
                holder.marker.visibility = View.GONE
            }
            holder.root.setOnClickListener { listener?.onClick(entry) }
            holder.root.setOnLongClickListener {
                listener?.onLongClick(entry)
                true
            }
        }
        if (holder.root.isClickable != true) holder.root.isClickable = true
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val widthSize = MeasureSpec.getSize(widthMeasureSpec)
        val heightSize = MeasureSpec.getSize(heightMeasureSpec)
        val w = (widthSize - paddingLeft - paddingRight).coerceAtLeast(1)
        val h = (heightSize - paddingTop - paddingBottom).coerceAtLeast(1)
        val cellW = MeasureSpec.makeMeasureSpec(w / columns, MeasureSpec.EXACTLY)
        val cellH = MeasureSpec.makeMeasureSpec(h / rows, MeasureSpec.EXACTLY)
        for (holder in holders) holder.root.measure(cellW, cellH)
        setMeasuredDimension(widthSize, heightSize)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val w = (width - paddingLeft - paddingRight).coerceAtLeast(1)
        val h = (height - paddingTop - paddingBottom).coerceAtLeast(1)
        threshold = min(min(w, h) / 10f, Ui.dp(context, 64f).toFloat())
            .coerceAtLeast(Ui.dp(context, 32f).toFloat())
        val cellW = w / columns
        val cellH = h / rows
        val usedRows = if (alignBottom) {
            val used = entries.count { it != null }
            if (used == 0) 0 else (used + columns - 1) / columns
        } else rows
        val topOffset = if (alignBottom) (rows - usedRows).coerceAtLeast(0) * cellH else 0
        for (i in holders.indices) {
            val row = i / columns
            val col = i % columns
            val left = paddingLeft + col * cellW
            val top = paddingTop + topOffset + row * cellH
            holders[i].root.layout(left, top, left + cellW, top + cellH)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!showDividers) return
        val w = width - paddingLeft - paddingRight
        val h = height - paddingTop - paddingBottom
        if (w <= 0 || h <= 0) return
        val cellW = w / columns
        val cellH = h / rows
        val usedRows = if (alignBottom) {
            val used = entries.count { it != null }
            if (used == 0) 0 else (used + columns - 1) / columns
        } else rows
        if (usedRows <= 0) return
        val topOffset = if (alignBottom) (rows - usedRows) * cellH else 0
        val areaTop = paddingTop + topOffset
        val areaBottom = areaTop + usedRows * cellH
        for (col in 1 until columns) {
            val x = (paddingLeft + col * cellW).toFloat()
            canvas.drawLine(x, areaTop.toFloat(), x, areaBottom.toFloat(), linePaint)
        }
        for (row in 1 until usedRows) {
            val y = areaTop + row * cellH
            canvas.drawLine(paddingLeft.toFloat(), y.toFloat(), (paddingLeft + w).toFloat(), y.toFloat(), linePaint)
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                swiping = false
                return super.dispatchTouchEvent(ev)
            }
            MotionEvent.ACTION_MOVE -> {
                if (swiping) return true
                val dx = abs(ev.x - downX)
                val dy = abs(ev.y - downY)
                if (threshold > 0 && (dx > threshold || dy > threshold)) {
                    swiping = true
                    val cancel = MotionEvent.obtain(ev)
                    cancel.action = MotionEvent.ACTION_CANCEL
                    super.dispatchTouchEvent(cancel)
                    cancel.recycle()
                    return true
                }
                return super.dispatchTouchEvent(ev)
            }
            MotionEvent.ACTION_UP -> {
                if (swiping) {
                    swiping = false
                    val dx = ev.x - downX
                    val dy = ev.y - downY
                    if (abs(dx) >= abs(dy)) {
                        if (dx < 0) listener?.onNextPage() else listener?.onPrevPage()
                    } else {
                        if (dy < 0) listener?.onNextPage() else listener?.onPrevPage()
                    }
                    return true
                }
                return super.dispatchTouchEvent(ev)
            }
            MotionEvent.ACTION_CANCEL -> {
                swiping = false
                return super.dispatchTouchEvent(ev)
            }
        }
        return super.dispatchTouchEvent(ev)
    }
}
