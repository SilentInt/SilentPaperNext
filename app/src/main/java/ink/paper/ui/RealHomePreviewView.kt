package ink.paper.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.widget.FrameLayout
import android.widget.LinearLayout
import ink.paper.LauncherController
import ink.paper.core.HomeLayout
import ink.paper.core.LayoutProfile
import ink.paper.core.pageCount
import ink.paper.util.Typography
import ink.paper.util.Ui
import kotlin.math.ceil

/**
 * A real home rendered off-screen at the device's pixel size, then uniformly
 * scaled into the preview card. It uses the same ClockHostView, PagedGridView,
 * TextHomePageView, PageBarView, BottomNavView and WallpaperView as the
 * launcher, so the preview cannot drift from the real proportions.
 */
class RealHomePreviewView(
    context: Context,
    private val controller: LauncherController
) : FrameLayout(context) {

    private val screen = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val wallpaper = WallpaperView(context)
    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Ui.HAIRLINE
        style = Paint.Style.STROKE
        strokeWidth = 1f
    }

    init {
        clipChildren = true
        clipToPadding = true
        isClickable = false
        val dm = resources.displayMetrics
        val statusId = resources.getIdentifier("status_bar_height", "dimen", "android")
        val status = if (statusId > 0) resources.getDimensionPixelSize(statusId) else Ui.dp(context, 24f)
        val appW = dm.widthPixels.coerceAtLeast(1)
        val appH = (dm.heightPixels - status).coerceAtLeast(1)
        val landscape = NavLayout.isLandscape(context)
        val sideW = NavLayout.sideWidthPx(context)
        val navH = NavLayout.bottomHeightPx(context)
        val contentW = (if (landscape) appW - sideW else appW).coerceAtLeast(1)
        val homeH = (if (landscape) appH else appH - navH).coerceAtLeast(1)
        val config = controller.config()
        val scale = controller.fonts.textScale(config)

        val home = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val pageH = Ui.dp(context, 24f)
        val sloganH = if (config.sloganOn && config.slogan.isNotBlank()) Ui.dp(context, 18f) else 0
        val clockProfile = LayoutProfile.compute(context, contentW, homeH, config, scale)
        val fontScale = resources.configuration.fontScale.takeIf { it > 0f } ?: 1f
        val minClockDp = (clockProfile.clock.timeSizeSp * fontScale +
            clockProfile.clock.dateSizeSp * 2f + 64f).coerceAtLeast(160f)
        val minClock = Ui.dp(context, minClockDp)
        val budget = (homeH - minClock - pageH - sloganH).coerceAtLeast(Ui.dp(context, 80f))
        val percent = LayoutAnchor.effectivePercent(
            context, contentW, ink.paper.core.Align.CENTER, config.clockPositionPercent
        )
        val textPercent = LayoutAnchor.effectivePercent(
            context, contentW, config.textAlign, config.textPositionPercent
        )
        val (textLeft, textRight) = LayoutAnchor.insets(context, contentW, config.textAlign, textPercent)

        val clock = ClockHostView(context).apply {
            setPadding(Ui.dp(context, 16f), Ui.dp(context, 32f), Ui.dp(context, 16f), Ui.dp(context, 16f))
            setAnchorPercent(percent)
            apply(config, clockProfile.clock, contentW - Ui.dp(context, 32f),
                controller.fonts.displayTypeface(config), scale)
            setTime("09", "41", "12月11日 周四")
            updateStatus(controller.battery(), controller.network(), controller.bluetoothAvailable())
        }
        clock.minimumHeight = minClock
        home.addView(clock, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        val visible = controller.visibleApps()
        if (config.homeLayout == HomeLayout.ICON) {
            val gm = LayoutProfile.homeGrid(
                context, (contentW - Ui.dp(context, 32f)).coerceAtLeast(1), budget, config, scale
            )
            val pageSize = gm.columns * gm.rows
            val pages = pageCount(visible.size, pageSize)
            val slice = visible.take(pageSize)
            val usedRows = if (slice.isEmpty()) 1 else ceil(slice.size.toDouble() / gm.columns).toInt()
            val grid = PagedGridView(context, controller.icons).apply {
                labelTypeface = controller.fonts.displayTypeface(config)
                labelWeight = config.fontWeight
                showDividers = config.gridLines
                setPadding(Ui.dp(context, 16f), 0, Ui.dp(context, 16f), 0)
                setMetrics(gm)
                configure(gm.columns, usedRows)
                setApps(slice)
            }
            home.addView(grid, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, usedRows * gm.cellHeightPx
            ))
            val pageBar = PageBarView(context).apply { setPages(pages, 0) }
            home.addView(pageBar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, pageH))
        } else {
            val tm = LayoutProfile.homeText(context, budget, config, scale)
            val rows = tm.rowsPerPage
            val pages = pageCount(visible.size, rows)
            val slice = visible.take(rows)
            val text = TextHomePageView(context).apply {
                setPadding(textLeft, Ui.dp(context, 4f), textRight, 0)
                setEntries(
                    slice,
                    tm.lineHeightPx,
                    tm.textSizeSp,
                    controller.fonts.displayTypeface(config),
                    config.textAlign,
                    config.fontWeight,
                    config.gridLines,
                    { },
                    { }
                )
            }
            home.addView(text, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, slice.size * tm.lineHeightPx
            ))
            val pageBar = PageBarView(context).apply { setPages(pages, 0) }
            home.addView(pageBar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, pageH))
        }
        if (sloganH > 0) {
            val slogan = Ui.label(context, config.slogan, 9f * scale, Ui.MUTED,
                controller.fonts.displayTypeface(config), android.view.Gravity.CENTER)
            home.addView(slogan, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, sloganH
            ))
        }
        val nav = BottomNavView(context).apply {
            setTypeface(Typography.globalTypeface ?: android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL))
            setScale(scale)
            setSideMode(landscape)
            setActive(0)
        }
        if (landscape) {
            screen.orientation = LinearLayout.HORIZONTAL
            screen.addView(nav, LinearLayout.LayoutParams(sideW, LinearLayout.LayoutParams.MATCH_PARENT))
            screen.addView(home, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        } else {
            screen.orientation = LinearLayout.VERTICAL
            screen.addView(home, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, homeH))
            screen.addView(nav, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, navH))
        }
        wallpaper.apply(controller.config())
        addView(wallpaper, LayoutParams(appW, appH))
        addView(screen, LayoutParams(appW, appH))
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        val sw = screen.layoutParams.width.coerceAtLeast(1)
        val sh = screen.layoutParams.height.coerceAtLeast(1)
        val scale = minOf(w.toFloat() / sw, h.toFloat() / sh)
        screen.scaleX = scale
        screen.scaleY = scale
        screen.pivotX = 0f
        screen.pivotY = 0f
        screen.translationX = (w - sw * scale) / 2f
        screen.translationY = (h - sh * scale) / 2f
        wallpaper.scaleX = scale
        wallpaper.scaleY = scale
        wallpaper.pivotX = 0f
        wallpaper.pivotY = 0f
        wallpaper.translationX = screen.translationX
        wallpaper.translationY = screen.translationY
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        canvas.drawRect(0.5f, 0.5f, width - 0.5f, height - 0.5f, border)
    }

    companion object {
        fun screenAspect(context: Context): Float {
            val dm = context.resources.displayMetrics
            val id = context.resources.getIdentifier("status_bar_height", "dimen", "android")
            val status = if (id > 0) context.resources.getDimensionPixelSize(id) else Ui.dp(context, 24f)
            val h = (dm.heightPixels - status).coerceAtLeast(1)
            return h.toFloat() / dm.widthPixels.coerceAtLeast(1)
        }
    }
}
