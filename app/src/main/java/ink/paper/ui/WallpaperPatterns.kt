package ink.paper.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import ink.paper.core.WallpaperKind
import ink.paper.util.Ui

/** Shared drawing for the built-in paper patterns. */
object WallpaperPatterns {

    /** Opacities and spacing differ between the full wallpaper and thumbnails. */
    data class Style(
        val fiberColor: Int,
        val gridColor: Int,
        val dotsColor: Int,
        val gridStepDp: Float,
        val dotsStepDp: Float
    )

    val FULL = Style(0x1A000000, 0x22000000, 0x36000000, 18f, 9f)
    val SWATCH = Style(0x1E000000, 0x24000000, 0x3A000000, 14f, 7f)

    fun draw(
        canvas: Canvas,
        context: Context,
        kind: WallpaperKind,
        width: Float,
        height: Float,
        paint: Paint,
        style: Style
    ) {
        when (kind) {
            WallpaperKind.FIBER -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1f
                paint.color = style.fiberColor
                var y = 0f
                while (y < height) {
                    canvas.drawLine(0f, y, width, y, paint)
                    y += Ui.dp(context, 4f)
                }
            }
            WallpaperKind.GRID -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1f
                paint.color = style.gridColor
                val step = Ui.dp(context, style.gridStepDp)
                var x = 0
                while (x < width) {
                    canvas.drawLine(x.toFloat(), 0f, x.toFloat(), height, paint)
                    x += step
                }
                var y = 0
                while (y < height) {
                    canvas.drawLine(0f, y.toFloat(), width, y.toFloat(), paint)
                    y += step
                }
            }
            WallpaperKind.DOTS -> {
                paint.style = Paint.Style.FILL
                paint.color = style.dotsColor
                val step = Ui.dp(context, style.dotsStepDp)
                var y = step / 2f
                while (y < height) {
                    var x = step / 2f
                    while (x < width) {
                        canvas.drawCircle(x, y, Ui.dp(context, 1.2f).toFloat(), paint)
                        x += step
                    }
                    y += step
                }
                paint.style = Paint.Style.STROKE
            }
            else -> Unit
        }
    }
}
