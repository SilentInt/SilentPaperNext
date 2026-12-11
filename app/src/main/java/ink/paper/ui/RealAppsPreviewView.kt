package ink.paper.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import ink.paper.LauncherController
import ink.paper.core.LayoutProfile
import ink.paper.core.pageCount
import ink.paper.util.Typography
import ink.paper.util.Ui

/** Real apps page miniature: header, grid, page bar and bottom nav with Apps active. */
class RealAppsPreviewView(
    context: Context,
    private val controller: LauncherController
) : FrameLayout(context) {

    private val screen = LinearLayout(context)
    private val appsColumn = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Ui.HAIRLINE
        style = Paint.Style.STROKE
        strokeWidth = 1f
    }

    init {
        clipChildren = true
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
        val contentH = (if (landscape) appH else appH - navH).coerceAtLeast(1)
        val headerH = Ui.dp(context, 48f)
        val pageH = Ui.dp(context, 24f)
        val config = controller.config()
        val scale = controller.fonts.textScale(config)

        screen.setBackgroundColor(Ui.PAPER)
        appsColumn.setBackgroundColor(Ui.PAPER)
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(context, 16f), 0, Ui.dp(context, 16f), 0)
        }
        header.addView(Ui.label(context, "全部应用", 18f * scale, Ui.INK,
            Typeface.create("serif", Typeface.BOLD)))
        header.addView(Ui.label(context, "${controller.visibleApps().size} 个", 10f * scale, Ui.MUTED).apply {
            setPadding(Ui.dp(context, 6f), 0, 0, 0)
        })
        header.addView(LinearLayout(context), LinearLayout.LayoutParams(0, 1, 1f))
        val manage = Ui.label(context, "管理", 11f * scale, Ui.INK, gravity = Gravity.CENTER)
        manage.background = Ui.capsule(context, selected = false)
        manage.setPadding(Ui.dp(context, 12f), 0, Ui.dp(context, 12f), 0)
        manage.minimumHeight = Ui.dp(context, 28f)
        header.addView(manage, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, Ui.dp(context, 28f)
        ))
        appsColumn.addView(header, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, headerH
        ))
        appsColumn.addView(android.view.View(context).apply { setBackgroundColor(Ui.HAIRLINE) },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1))

        val gridH = (contentH - headerH - pageH - 1).coerceAtLeast(1)
        val profile = LayoutProfile.compute(
            context, (contentW - Ui.dp(context, 32f)).coerceAtLeast(1), gridH, config, scale
        )
        val apps = controller.visibleApps()
        val pageSize = profile.grid.pageSize
        val pages = pageCount(apps.size, pageSize)
        val grid = PagedGridView(context, controller.icons).apply {
            labelTypeface = controller.fonts.displayTypeface(config)
            labelWeight = config.fontWeight
            showDividers = config.gridLines
            setPadding(Ui.dp(context, 16f), 0, Ui.dp(context, 16f), 0)
            setMetrics(profile.grid)
            configure(profile.grid.columns, profile.grid.rows)
            setApps(apps.take(pageSize))
        }
        appsColumn.addView(grid, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        val pageBar = PageBarView(context).apply { setPages(pages, 0) }
        appsColumn.addView(pageBar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, pageH
        ))

        val nav = BottomNavView(context).apply {
            setTypeface(Typography.globalTypeface ?: Typeface.create("sans-serif", Typeface.NORMAL))
            setScale(scale)
            setSideMode(landscape)
            setActive(1)
        }
        if (landscape) {
            screen.orientation = LinearLayout.HORIZONTAL
            screen.addView(nav, LinearLayout.LayoutParams(sideW, LinearLayout.LayoutParams.MATCH_PARENT))
            screen.addView(appsColumn, LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.MATCH_PARENT, 1f
            ))
        } else {
            screen.orientation = LinearLayout.VERTICAL
            screen.addView(appsColumn, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            ))
            screen.addView(nav, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, navH
            ))
        }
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
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        canvas.drawRect(0.5f, 0.5f, width - 0.5f, height - 0.5f, border)
    }
}
