package ink.paper.ui

import android.content.Context
import android.view.View
import android.view.ViewGroup
import ink.paper.util.Ui

/**
 * A vertical list that never scrolls: it measures its rows and splits them
 * into fixed pages that fit the available height.
 */
class PagedColumnView(context: Context) : ViewGroup(context) {

    private val rows = ArrayList<View>()
    private val pages = ArrayList<IntRange>()
    var onPagesChanged: ((Int) -> Unit)? = null
    var page: Int = 0
        set(value) {
            val next = value.coerceAtLeast(0)
            if (field == next) return
            field = next
            requestLayout()
        }
    private var measuredPage: Int = 0

    private var lastNotified = -1

    init {
        clipChildren = true
        setPadding(Ui.dp(context, 16f), Ui.dp(context, 10f), Ui.dp(context, 16f), 0)
    }

    override fun generateDefaultLayoutParams(): LayoutParams =
        LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)

    fun setRows(list: List<View>) {
        removeAllViews()
        rows.clear()
        for (row in list) {
            addView(row)
            rows.add(row)
        }
        pages.clear()
        lastNotified = -1
        requestLayout()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val widthSize = MeasureSpec.getSize(widthMeasureSpec)
        val heightSize = MeasureSpec.getSize(heightMeasureSpec)
        val w = (widthSize - paddingLeft - paddingRight).coerceAtLeast(1)
        val h = (heightSize - paddingTop - paddingBottom).coerceAtLeast(1)
        val rowWidth = MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY)
        val rowHeight = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        val heights = IntArray(rows.size)
        var i = 0
        while (i < rows.size) {
            val row = rows[i]
            row.measure(rowWidth, rowHeight)
            heights[i] = row.measuredHeight
            i++
        }
        pages.clear()
        var start = 0
        var used = 0
        for (index in rows.indices) {
            val rowH = heights[index]
            if (used > 0 && used + rowH > h) {
                pages.add(start until index)
                start = index
                used = 0
            }
            used += rowH
        }
        if (rows.isNotEmpty()) pages.add(start until rows.size)
        if (pages.isEmpty()) pages.add(0 until 0)
        measuredPage = page.coerceIn(0, pages.size - 1)
        if (pages.size != lastNotified) {
            lastNotified = pages.size
            post { onPagesChanged?.invoke(pages.size) }
        }
        setMeasuredDimension(widthSize, heightSize)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        for (row in rows) row.layout(0, 0, 0, 0)
        val range = pages.getOrNull(measuredPage) ?: return
        var y = paddingTop
        for (index in range) {
            val row = rows[index]
            row.layout(
                paddingLeft,
                y,
                width - paddingRight,
                y + row.measuredHeight
            )
            y += row.measuredHeight
        }
    }
}
