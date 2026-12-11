package ink.paper.ui

import android.content.Context
import android.content.res.Configuration
import ink.paper.util.Ui

/** Shared geometry for the responsive navigation rail. */
object NavLayout {
    const val SIDE_WIDTH_DP = 48f
    const val BOTTOM_HEIGHT_DP = 52f

    fun isLandscape(context: Context): Boolean =
        context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    fun sideWidthPx(context: Context): Int = Ui.dp(context, SIDE_WIDTH_DP)
    fun bottomHeightPx(context: Context): Int = Ui.dp(context, BOTTOM_HEIGHT_DP)

    fun contentWidthPx(context: Context): Int {
        val dm = context.resources.displayMetrics
        return (dm.widthPixels - if (isLandscape(context)) sideWidthPx(context) else 0)
            .coerceAtLeast(1)
    }

    fun contentHeightPx(context: Context): Int {
        val dm = context.resources.displayMetrics
        return (dm.heightPixels - if (isLandscape(context)) 0 else bottomHeightPx(context))
            .coerceAtLeast(1)
    }

    fun statusBarHeightPx(context: Context): Int {
        val id = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) context.resources.getDimensionPixelSize(id) else Ui.dp(context, 24f)
    }
}
