package ink.paper.ui

import android.content.Context
import android.view.MotionEvent
import android.widget.LinearLayout
import ink.paper.util.Ui
import kotlin.math.abs
import kotlin.math.min

/** A non-scrolling page container: taps go to children, swipes turn pages. */
open class SwipeLayout(context: Context) : LinearLayout(context) {

    var onNextPage: (() -> Unit)? = null
    var onPrevPage: (() -> Unit)? = null

    private var downX = 0f
    private var downY = 0f
    private var swiping = false
    private var threshold = 48f

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        threshold = min(min(width, height) / 10f, Ui.dp(context, 64f).toFloat())
            .coerceAtLeast(Ui.dp(context, 32f).toFloat())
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
                if (dx > threshold || dy > threshold) {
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
                        if (dx < 0) onNextPage?.invoke() else onPrevPage?.invoke()
                    } else {
                        if (dy < 0) onNextPage?.invoke() else onPrevPage?.invoke()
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
