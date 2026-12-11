package ink.paper.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.widget.FrameLayout
import ink.paper.LauncherController
import ink.paper.core.Align
import ink.paper.core.ClockMetrics
import ink.paper.core.ClockStyle
import ink.paper.core.LayoutProfile
import ink.paper.util.Ui

/**
 * A real ClockHostView scaled to the card width. It keeps the current clock
 * size, alignment, alignment-line percentage and vertical position, and draws
 * the alignment line so the gallery shows the same geometry as the home.
 */
class ClockPreviewView(
    context: Context,
    private val controller: LauncherController,
    private val style: ClockStyle
) : FrameLayout(context) {

    private val clock = ClockHostView(context)
    private val config = controller.config()
    private val guide = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Ui.HAIRLINE
        style = Paint.Style.STROKE
        strokeWidth = 1f
        pathEffect = DashPathEffect(floatArrayOf(4f, 4f), 0f)
    }
    private val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Ui.INK
        style = Paint.Style.FILL
    }

    init {
        isClickable = false
        addView(clock, LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT
        ))
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        post { if (width > 0 && height > 0) applyPreview(width, height) }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        applyPreview(w, h)
    }

    private fun applyPreview(w: Int, h: Int) {
        val dm = resources.displayMetrics
        val appW = dm.widthPixels.coerceAtLeast(1)
        val appH = dm.heightPixels.coerceAtLeast(1)
        val scaleFactor = w.toFloat() / appW
        val scale = controller.fonts.textScale(config)
        val actual = LayoutProfile.compute(context, appW, appH, config.copy(clockStyle = style), scale)
        val percent = LayoutAnchor.effectivePercent(context, appW, Align.CENTER, config.clockPositionPercent)
        val side = (Ui.dp(context, 16f) * scaleFactor).toInt().coerceAtLeast(2)
        val top = (Ui.dp(context, 32f) * scaleFactor).toInt().coerceAtLeast(2)
        val bottom = (Ui.dp(context, 16f) * scaleFactor).toInt().coerceAtLeast(2)
        clock.setPadding(side, top, side, bottom)
        clock.setAnchorPercent(percent)
        val metrics = ClockMetrics(
            heightPx = h,
            timeSizeSp = actual.clock.timeSizeSp * scaleFactor,
            dateSizeSp = actual.clock.dateSizeSp * scaleFactor,
            statusSizeSp = actual.clock.statusSizeSp * scaleFactor
        )
        clock.apply(
            config.copy(clockStyle = style),
            metrics,
            (w - 2 * side).coerceAtLeast(1),
            controller.fonts.displayTypeface(config),
            scale
        )
        clock.setTime("09", "41", "12月11日 周四")
        clock.updateStatus(controller.battery(), controller.network(), controller.bluetoothAvailable())
        invalidate()
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        if (width <= 0) return
        val percent = LayoutAnchor.effectivePercent(context, resources.displayMetrics.widthPixels, Align.CENTER, config.clockPositionPercent)
        val x = width * percent.coerceIn(0, 100) / 100f
        canvas.drawLine(x, 0f, x, height.toFloat(), guide)
        canvas.drawRect(x - 3f, 0f, x + 3f, 6f, tick)
    }

    fun alignmentLabel(): String {
        val percent = LayoutAnchor.effectivePercent(context, resources.displayMetrics.widthPixels, Align.CENTER, config.clockPositionPercent)
        val align = when (config.clockAlign) {
            Align.START -> "左"
            Align.CENTER -> "中"
            Align.END -> "右"
        }
        return "$align $percent%"
    }
}
