package ink.paper.core

import android.content.Context
import ink.paper.util.Ui
import kotlin.math.min
import kotlin.math.roundToInt

data class GridMetrics(
    val columns: Int,
    val rows: Int,
    val cellWidthPx: Int,
    val cellHeightPx: Int,
    val iconPx: Int,
    val labelSp: Float
) {
    val pageSize: Int get() = columns * rows
}

data class TextMetrics(
    val rowsPerPage: Int,
    val textSizeSp: Float,
    val lineHeightPx: Int
)

data class ClockMetrics(
    val heightPx: Int,
    val timeSizeSp: Float,
    val dateSizeSp: Float,
    val statusSizeSp: Float
)

class LayoutProfile(
    val contentWidthPx: Int,
    val contentHeightPx: Int,
    val density: Float,
    val scale: Float,
    val grid: GridMetrics,
    val text: TextMetrics,
    val clock: ClockMetrics
) {
    companion object {

        fun homeGrid(
            context: Context,
            widthPx: Int,
            maxHeightPx: Int,
            config: LauncherConfig,
            scale: Float
        ): GridMetrics {
            val density = context.resources.displayMetrics.density.coerceAtLeast(1f)
            val widthDp = widthPx.coerceAtLeast(1) / density
            val targetW = when (config.density) {
                Density.COMFORT -> 110f
                Density.STANDARD -> 96f
                Density.COMPACT -> 80f
            }
            val cols = (widthDp / targetW).roundToInt().coerceIn(3, 7)
            val cellW = widthPx / cols
            val targetH = when (config.density) {
                Density.COMFORT -> 120f
                Density.STANDARD -> 108f
                Density.COMPACT -> 92f
            }
            val cellH = Ui.dp(context, targetH).coerceAtMost((cellW * 1.35f).toInt()).coerceAtLeast(1)
            val iconPx = (min(cellW, cellH) * 0.55f).roundToInt()
                .coerceIn(Ui.dp(context, 20f), Ui.dp(context, 64f))
            val labelSp = (cellW / density * 0.16f).coerceIn(9f, 14f) * scale
            val rows = (maxHeightPx.toFloat() / cellH).roundToInt().coerceIn(2, 10)
            return GridMetrics(cols, rows, cellW, cellH, iconPx, labelSp)
        }

        fun homeText(
            context: Context,
            maxHeightPx: Int,
            config: LauncherConfig,
            scale: Float
        ): TextMetrics {
            val density = context.resources.displayMetrics.density.coerceAtLeast(1f)
            val heightDp = context.resources.displayMetrics.heightPixels / density
            val base = (heightDp * 0.026f).coerceIn(15f, 26f)
            val sizeFactor = when (config.textHomeSize) {
                TextScale.S -> 0.85f
                TextScale.M -> 1f
                TextScale.L -> 1.15f
                TextScale.XL -> 1.3f
            }
            val spacingFactor = when (config.density) {
                Density.COMFORT -> 2.20f
                Density.STANDARD -> 1.90f
                Density.COMPACT -> 1.60f
            }
            val textSp = base * sizeFactor * scale
            val lineHeight = (Ui.sp(context, textSp) * spacingFactor).toInt().coerceAtLeast(1)
            val rows = (maxHeightPx / lineHeight).coerceIn(4, 16)
            return TextMetrics(rows, textSp, lineHeight)
        }

        fun compute(
            context: Context,
            widthPx: Int,
            heightPx: Int,
            config: LauncherConfig,
            scale: Float
        ): LayoutProfile {
            val w = widthPx.coerceAtLeast(1)
            val h = heightPx.coerceAtLeast(1)
            val density = context.resources.displayMetrics.density.coerceAtLeast(1f)
            val widthDp = w / density
            val heightDp = h / density

            val targetW = when (config.density) {
                Density.COMFORT -> 110f
                Density.STANDARD -> 96f
                Density.COMPACT -> 80f
            }
            val targetH = when (config.density) {
                Density.COMFORT -> 120f
                Density.STANDARD -> 108f
                Density.COMPACT -> 92f
            }
            val cols = (widthDp / targetW).roundToInt().coerceIn(3, 8)
            val rows = (heightDp / targetH).roundToInt().coerceIn(2, 10)
            val cellW = w / cols
            val cellH = h / rows
            val minCell = min(cellW, cellH)
            val iconPx = (minCell * 0.55f).roundToInt()
                .coerceIn(Ui.dp(context, 20f), Ui.dp(context, 64f))
            val labelSp = (cellW / density * 0.16f).coerceIn(9f, 14f) * scale
            val grid = GridMetrics(cols, rows, cellW, cellH, iconPx, labelSp)

            val clockHeightDp = when (config.clockSize) {
                ClockSize.S -> 126f
                ClockSize.M -> 150f
                ClockSize.L -> 176f
            }
            val clockHeight = min(Ui.dp(context, clockHeightDp), (h * 0.32f).toInt())
            val sizeRatio = when (config.clockSize) {
                ClockSize.S -> 0.16f
                ClockSize.M -> 0.20f
                ClockSize.L -> 0.24f
            }
            val timeSp = (widthDp * sizeRatio).coerceIn(40f, 160f)
            val dateSp = (widthDp * 0.026f).coerceIn(10f, 20f) * scale
            val statusSp = (widthDp * 0.024f).coerceIn(9f, 18f) * scale

            val baseTextSp = (heightDp * 0.026f).coerceIn(15f, 26f) * scale
            val lineHeight = (Ui.sp(context, baseTextSp) * 1.6f).toInt()
            val textRows = (h / lineHeight.coerceAtLeast(1)).coerceIn(6, 14)

            return LayoutProfile(
                contentWidthPx = w,
                contentHeightPx = h,
                density = density,
                scale = scale,
                grid = grid,
                text = TextMetrics(textRows, baseTextSp, lineHeight),
                clock = ClockMetrics(clockHeight, timeSp, dateSp, statusSp)
            )
        }
    }
}

fun pageCount(total: Int, pageSize: Int): Int =
    if (total <= 0) 1 else ((total + pageSize - 1) / pageSize).coerceAtLeast(1)
