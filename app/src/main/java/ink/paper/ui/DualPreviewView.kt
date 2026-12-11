package ink.paper.ui

import android.content.Context
import android.view.ViewGroup
import ink.paper.LauncherController
import ink.paper.util.Ui

/** Two real screen miniatures side by side: home and the app list. */
class DualPreviewView(
    context: Context,
    controller: LauncherController
) : ViewGroup(context) {

    private val home = RealHomePreviewView(context, controller)
    private val apps = RealAppsPreviewView(context, controller)
    private val gap = Ui.dp(context, 10f)
    private val screenAspect = RealHomePreviewView.screenAspect(context)

    init {
        addView(home)
        addView(apps)
        isClickable = false
    }

    override fun generateDefaultLayoutParams(): LayoutParams =
        LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val widthMode = MeasureSpec.getMode(widthMeasureSpec)
        val widthSize = if (widthMode == MeasureSpec.UNSPECIFIED) {
            Ui.dp(context, 520f)
        } else MeasureSpec.getSize(widthMeasureSpec)
        val heightMode = MeasureSpec.getMode(heightMeasureSpec)
        val heightSize = MeasureSpec.getSize(heightMeasureSpec)
        var childW = ((widthSize - gap) / 2).coerceAtLeast(1)
        var childH = (childW * screenAspect).toInt().coerceAtLeast(1)
        if (heightMode != MeasureSpec.UNSPECIFIED && childH > heightSize) {
            childH = heightSize.coerceAtLeast(1)
            childW = (childH / screenAspect).toInt().coerceAtLeast(1)
        }
        val specW = MeasureSpec.makeMeasureSpec(childW, MeasureSpec.EXACTLY)
        val specH = MeasureSpec.makeMeasureSpec(childH, MeasureSpec.EXACTLY)
        home.measure(specW, specH)
        apps.measure(specW, specH)
        setMeasuredDimension(widthSize, childH)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val childW = home.measuredWidth
        val childH = home.measuredHeight
        val total = childW * 2 + gap
        val x = (width - total) / 2
        home.layout(x, 0, x + childW, childH)
        apps.layout(x + childW + gap, 0, x + childW * 2 + gap, childH)
    }
}
