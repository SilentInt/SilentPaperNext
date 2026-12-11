package ink.paper.ui

import android.content.Context
import android.view.Gravity
import android.widget.LinearLayout
import ink.paper.LauncherController
import ink.paper.core.Align
import ink.paper.core.HomeLayout
import ink.paper.core.LayoutProfile
import ink.paper.core.Screen
import ink.paper.core.pageCount
import ink.paper.util.Typography
import ink.paper.util.Ui
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

class HomeScreenView(context: Context, private val controller: LauncherController) :
    LinearLayout(context), ScreenView {

    private val config = controller.config()
    private val scale = controller.fonts.textScale(config)
    private val clock = ClockHostView(context)
    private var grid: PagedGridView? = null
    private var textPage: TextHomePageView? = null
    private val pageBar = PageBarView(context)
    private val slogan = Ui.label(context, "", 9f * scale, Ui.MUTED, gravity = Gravity.CENTER)
    private var profile: LayoutProfile
    private var currentPages: Int = 1
    private var currentPage: Int = 0
    private var lastRevision: Long = controller.homeRevision()
    private var lastBuildW: Int = 0
    private var lastBuildH: Int = 0

    private val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val dateFormat = SimpleDateFormat("M月d日 EEEE", Locale.CHINA)

    init {
        orientation = VERTICAL
        setBackgroundColor(0x00000000)
        val contentW = NavLayout.contentWidthPx(context)
        val contentH = NavLayout.contentHeightPx(context)
        profile = LayoutProfile.compute(
            context,
            (contentW - Ui.dp(context, 32f)).coerceAtLeast(1),
            contentH,
            config,
            scale
        )
        // The clock gets every pixel above the actual grid; top/middle/bottom
        // therefore have the whole blank area to move in.
        clock.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        clock.minimumHeight = Ui.dp(context, 150f)
        val initPercent = LayoutAnchor.effectivePercent(
            context, contentW, Align.CENTER, config.clockPositionPercent
        )
        clock.setPadding(Ui.dp(context, 16f), Ui.dp(context, 32f), Ui.dp(context, 16f), Ui.dp(context, 16f))
        clock.setAnchorPercent(initPercent)
        addView(clock)
        clock.apply(config, profile.clock,
            (contentW - Ui.dp(context, 32f)).coerceAtLeast(1),
            controller.fonts.displayTypeface(config), scale)
        clock.setOnClockClickListener {
            controller.navigate(Screen.Transfer)
        }
        clock.status.onWifiClick = { controller.onWifiClick() }
        clock.status.onBluetoothClick = { controller.onBluetoothClick() }

        if (config.homeLayout == HomeLayout.ICON) {
            val g = PagedGridView(context, controller.icons).apply {
                labelTypeface = controller.fonts.displayTypeface(config)
                labelWeight = config.fontWeight
                showDividers = config.gridLines
                setPadding(Ui.dp(context, 16f), 0, Ui.dp(context, 16f), 0)
                listener = object : PagedGridView.Listener {
                    override fun onClick(entry: ink.paper.core.AppEntry) = controller.launch(entry)
                    override fun onLongClick(entry: ink.paper.core.AppEntry) {
                        controller.showSheet(ink.paper.core.Sheet.AppActions(entry))
                    }
                    override fun onNextPage() {
                        if (currentPage < currentPages - 1) goToPage(currentPage + 1)
                    }
                    override fun onPrevPage() {
                        if (currentPage > 0) goToPage(currentPage - 1)
                    }
                }
            }
            grid = g
            addView(g, LayoutParams(LayoutParams.MATCH_PARENT, 0))
        } else {
            val t = TextHomePageView(context)
            textPage = t
            applyTextAnchorPadding(t, contentW)
            addView(t, LayoutParams(LayoutParams.MATCH_PARENT, 0))
        }
        slogan.maxLines = 1
        slogan.ellipsize = android.text.TextUtils.TruncateAt.END
        slogan.setPadding(Ui.dp(context, 16f), Ui.dp(context, 3f), Ui.dp(context, 16f), Ui.dp(context, 3f))
        addView(slogan, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        pageBar.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(context, 24f))
        pageBar.onPage = { goToPage(it) }
        addView(pageBar)
        updateSlogan()
        // Build the first frame with real dimensions instead of waiting for a
        // posted pass. The clock and list then appear together in one refresh.
        rebuildWith(contentW, contentH)
    }

    private fun goToPage(page: Int) {
        val target = page.coerceIn(0, (currentPages - 1).coerceAtLeast(0))
        if (target == currentPage && target == controller.state.homePage) return
        controller.setHomePageQuiet(target)
        rebuild()
    }

    private fun updateSlogan() {
        val cfg = controller.config()
        val show = cfg.sloganOn && cfg.slogan.isNotBlank()
        slogan.visibility = if (show) VISIBLE else GONE
        if (show && slogan.text.toString() != cfg.slogan) slogan.text = cfg.slogan
    }

    private fun applyAnchorPadding(screenWidthPx: Int) {
        val config = controller.config()
        val percent = LayoutAnchor.effectivePercent(
            context, screenWidthPx, Align.CENTER, config.clockPositionPercent
        )
        clock.setPadding(Ui.dp(context, 16f), Ui.dp(context, 32f), Ui.dp(context, 16f), Ui.dp(context, 16f))
        clock.setAnchorPercent(percent)
    }

    private fun applyTextAnchorPadding(text: TextHomePageView, screenWidthPx: Int) {
        val config = controller.config()
        val percent = LayoutAnchor.effectivePercent(
            context, screenWidthPx, config.textAlign, config.textPositionPercent
        )
        val (left, right) = LayoutAnchor.insets(context, screenWidthPx, config.textAlign, percent)
        text.setPadding(left, Ui.dp(context, 4f), right, 0)
    }

    private fun rebuild() {
        if (width > 0 && height > 0) rebuildWith(width, height)
    }

    private fun rebuildWith(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        lastBuildW = w
        lastBuildH = h
        val config = controller.config()
        val scale = controller.fonts.textScale(config)
        updateSlogan()
        applyAnchorPadding(w)
        textPage?.let { applyTextAnchorPadding(it, w) }
        val pageH = Ui.dp(context, 24f)
        val sloganH = if (slogan.visibility == VISIBLE) {
            slogan.height.takeIf { it > 0 } ?: Ui.dp(context, 18f)
        } else 0
        val fontScale = resources.configuration.fontScale.takeIf { it > 0f } ?: 1f
        val minClockDp = (profile.clock.timeSizeSp * fontScale +
            profile.clock.dateSizeSp * 2f + 64f).coerceAtLeast(160f)
        val minClock = Ui.dp(context, minClockDp)
        clock.minimumHeight = minClock
        val budget = (h - minClock - pageH - sloganH).coerceAtLeast(Ui.dp(context, 80f))
        val contentW = (w - Ui.dp(context, 32f)).coerceAtLeast(1)

        if (config.homeLayout == HomeLayout.ICON) {
            val g = grid ?: return
            val gm = LayoutProfile.homeGrid(context, contentW, budget, config, scale)
            val visible = controller.visibleApps()
            val pageSize = gm.columns * gm.rows
            val pages = pageCount(visible.size, pageSize)
            val page = controller.state.homePage.coerceIn(0, pages - 1)
            // Hiding apps can shrink the page count under the saved index.
            // Persist the clamped page, otherwise restoring the apps later
            // jumps to the old out-of-range page instead of the one shown.
            if (page != controller.state.homePage) controller.setHomePageQuiet(page)
            currentPages = pages
            currentPage = page
            val slice = visible.drop(page * pageSize).take(pageSize)
            val usedRows = if (slice.isEmpty()) 0 else ceil(slice.size.toDouble() / gm.columns).toInt()
            // Multiple pages keep the maximum grid height so the clock and
            // page bar do not move when a short last page is shown.
            val stableRows = if (pages <= 1) usedRows else gm.rows
            if (stableRows == 0) {
                g.visibility = GONE
                g.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0)
            } else {
                g.visibility = VISIBLE
                g.setMetrics(gm)
                g.configure(gm.columns, stableRows)
                g.labelTypeface = controller.fonts.displayTypeface(config)
                g.labelWeight = config.fontWeight
                g.showDividers = config.gridLines
                g.setApps(slice)
                g.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, stableRows * gm.cellHeightPx)
            }
            g.requestLayout()
            pageBar.setPages(pages, page)
        } else {
            val t = textPage ?: return
            val tm = LayoutProfile.homeText(context, budget, config, scale)
            val visible = controller.visibleApps()
            val rows = tm.rowsPerPage
            val pages = pageCount(visible.size, rows)
            val page = controller.state.homePage.coerceIn(0, pages - 1)
            if (page != controller.state.homePage) controller.setHomePageQuiet(page)
            currentPages = pages
            currentPage = page
            val slice = visible.drop(page * rows).take(rows)
            t.setEntries(
                slice,
                tm.lineHeightPx,
                tm.textSizeSp,
                controller.fonts.displayTypeface(config),
                config.textAlign,
                config.fontWeight,
                config.gridLines,
                { controller.launch(it) },
                { controller.showSheet(ink.paper.core.Sheet.AppActions(it)) }
            )
            val stableRows = if (pages <= 1) slice.size else rows
            t.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, stableRows * tm.lineHeightPx)
            t.requestLayout()
            pageBar.setPages(pages, page)
        }
        // Quiet page flips rebuild the page bar without going through
        // MainActivity.render(), so re-apply the configured weight here.
        Typography.applyToTree(pageBar, context, config.fontWeight)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w != lastBuildW || h != lastBuildH) post { rebuild() }
    }

    override fun onTick() {
        val now = Date()
        val hh = timeFormat.format(now).substring(0, 2)
        val mm = timeFormat.format(now).substring(3, 5)
        // Clock and list are refreshed in this same tick when app data (usage,
        // hidden/pinned, labels) changed while another app was in front.
        clock.update(hh, mm, dateFormat.format(now),
            controller.battery(), controller.network(), controller.bluetoothAvailable())
        val revision = controller.homeRevision()
        if (revision != lastRevision) {
            lastRevision = revision
            rebuild()
        }
    }
}
