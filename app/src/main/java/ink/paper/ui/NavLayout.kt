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

    data class ContentSize(
        val appWidth: Int,
        val appHeight: Int,
        val contentWidth: Int,
        val contentHeight: Int,
        val landscape: Boolean,
        val sideWidth: Int,
        val navHeight: Int
    )

    /** Screen and content dimensions used by the real-size previews. */
    fun contentSize(context: Context): ContentSize {
        val dm = context.resources.displayMetrics
        val status = statusBarHeightPx(context)
        val appW = dm.widthPixels.coerceAtLeast(1)
        val appH = (dm.heightPixels - status).coerceAtLeast(1)
        val landscape = isLandscape(context)
        val sideW = sideWidthPx(context)
        val navH = bottomHeightPx(context)
        val contentW = (if (landscape) appW - sideW else appW).coerceAtLeast(1)
        val contentH = (if (landscape) appH else appH - navH).coerceAtLeast(1)
        return ContentSize(appW, appH, contentW, contentH, landscape, sideW, navH)
    }
}
