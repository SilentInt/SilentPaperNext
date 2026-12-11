package ink.paper.ui

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import ink.paper.LauncherController
import ink.paper.core.LayoutProfile
import ink.paper.core.pageCount
import ink.paper.util.Typography
import ink.paper.util.Ui

class AppsScreenView(context: Context, private val controller: LauncherController) :
    LinearLayout(context), ScreenView {

    private val config = controller.config()
    private val scale = controller.fonts.textScale(config)
    private val grid = PagedGridView(context, controller.icons)
    private val pageBar = PageBarView(context)
    private val header = LinearLayout(context)
    private val manageBar = LinearLayout(context)
    private val manageContainer = LinearLayout(context)
    private val count = Ui.label(context, "", 10f, Ui.MUTED)
    private var manageCount: TextView? = null
    private var currentPages = 1
    private var currentPage = 0
    private var lastRevision: Long = controller.homeRevision()
    private var lastBuildW = 0
    private var lastBuildH = 0

    init {
        orientation = VERTICAL
        setBackgroundColor(Ui.PAPER)

        header.orientation = HORIZONTAL
        header.gravity = Gravity.CENTER_VERTICAL
        header.setPadding(Ui.dp(context, 16f), 0, Ui.dp(context, 16f), 0)
        val title = Ui.label(context, "全部应用", 18f, Ui.INK, Typeface.create("serif", Typeface.BOLD))
        header.addView(title)
        header.addView(count, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            leftMargin = Ui.dp(context, 6f)
        })
        header.addView(LinearLayout(context).apply {
            layoutParams = LayoutParams(0, 1, 1f)
        })
        val manage = Ui.label(context, "管理", 11f, Ui.INK, gravity = Gravity.CENTER)
        manage.background = Ui.capsule(context, selected = false)
        manage.setPadding(Ui.dp(context, 12f), 0, Ui.dp(context, 12f), 0)
        manage.minimumHeight = Ui.dp(context, 28f)
        manage.setOnClickListener { controller.beginManage() }
        header.addView(manage, LayoutParams(LayoutParams.WRAP_CONTENT, Ui.dp(context, 28f)))
        addView(header, LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(context, 48f)))

        grid.labelTypeface = controller.fonts.displayTypeface(config)
        grid.labelWeight = config.fontWeight
        grid.showDividers = config.gridLines
        grid.setPadding(Ui.dp(context, 16f), 0, Ui.dp(context, 16f), 0)
        grid.listener = object : PagedGridView.Listener {
            override fun onClick(entry: ink.paper.core.AppEntry) {
                if (controller.state.manageMode) {
                    controller.toggleSelected(entry)
                    grid.updateSelection(controller.state.selected)
                    updateManageCount()
                } else {
                    controller.launch(entry)
                }
            }

            override fun onLongClick(entry: ink.paper.core.AppEntry) {
                if (!controller.state.manageMode) controller.showSheet(ink.paper.core.Sheet.AppActions(entry))
            }

            override fun onNextPage() {
                if (currentPage < currentPages - 1) goToPage(currentPage + 1)
            }

            override fun onPrevPage() {
                if (currentPage > 0) goToPage(currentPage - 1)
            }
        }
        addView(grid, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))

        pageBar.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(context, 24f))
        pageBar.onPage = { goToPage(it) }
        addView(pageBar)

        manageBar.orientation = HORIZONTAL
        manageBar.gravity = Gravity.CENTER_VERTICAL
        manageBar.setPadding(Ui.dp(context, 12f), 0, Ui.dp(context, 12f), 0)
        manageBar.setBackgroundColor(Ui.PAPER)
        manageContainer.orientation = VERTICAL
        manageContainer.addView(android.view.View(context).apply { setBackgroundColor(Ui.HAIRLINE) },
            LayoutParams(LayoutParams.MATCH_PARENT, 1))
        manageContainer.addView(manageBar, LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(context, 51f)))
        addView(manageContainer, LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(context, 52f)))
        buildManageBar()
        manageContainer.visibility = if (controller.state.manageMode) VISIBLE else GONE
        header.visibility = if (controller.state.manageMode) GONE else VISIBLE
        // Build the first frame with the real header/grid geometry so the
        // title, count and grid appear in one refresh.
        val contentW = NavLayout.contentWidthPx(context)
        val contentH = NavLayout.contentHeightPx(context)
        val reserved = if (controller.state.manageMode) Ui.dp(context, 52f) else Ui.dp(context, 48f)
        val initialH = (contentH - reserved - Ui.dp(context, 24f)).coerceAtLeast(1)
        rebuildWith(contentW, initialH)
    }

    private fun goToPage(page: Int) {
        val target = page.coerceIn(0, (currentPages - 1).coerceAtLeast(0))
        if (target == currentPage && target == controller.state.appsPage) return
        controller.setAppsPageQuiet(target)
        rebuild()
    }

    private fun buildManageBar() {
        manageBar.removeAllViews()
        val countLabel = Ui.label(context, "已选 ${controller.state.selected.size} 个", 10f, Ui.MUTED)
        manageCount = countLabel
        manageBar.addView(countLabel, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        actionChip("隐藏") { controller.batchHide(true) }
        actionChip("显示") { controller.batchHide(false) }
        actionChip("卸载") { controller.uninstallSelected() }
        actionChip("完成") { controller.exitManage() }
        // Rebuilt from scratch on tick/quiet rebuilds, which do not pass
        // through MainActivity.render(); restore the configured weight.
        Typography.applyToTree(manageBar, context, controller.config().fontWeight)
    }

    private fun actionChip(text: String, click: () -> Unit) {
        val tv = Ui.label(context, text, 10f, Ui.INK, gravity = Gravity.CENTER)
        tv.background = Ui.capsule(context, selected = false)
        tv.setPadding(Ui.dp(context, 10f), 0, Ui.dp(context, 10f), 0)
        tv.minimumHeight = Ui.dp(context, 26f)
        tv.setOnClickListener { click() }
        manageBar.addView(tv, LayoutParams(LayoutParams.WRAP_CONTENT, Ui.dp(context, 26f)).apply {
            leftMargin = Ui.dp(context, 5f)
        })
    }

    private fun updateManageCount() {
        val label = manageCount ?: return
        val text = "已选 ${controller.state.selected.size} 个"
        if (label.text.toString() != text) label.text = text
    }

    private fun rebuild() {
        if (grid.width > 0 && grid.height > 0) rebuildWith(grid.width, grid.height)
    }

    private fun rebuildWith(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        lastBuildW = w
        lastBuildH = h
        val config = controller.config()
        val scale = controller.fonts.textScale(config)
        val p = LayoutProfile.compute(context, w, h, config, scale)
        grid.setMetrics(p.grid)
        grid.configure(p.grid.columns, p.grid.rows)
        grid.labelTypeface = controller.fonts.displayTypeface(config)
        grid.labelWeight = config.fontWeight
        grid.showDividers = config.gridLines
        // Hidden apps leave the normal app list and the home screen. Manage
        // mode deliberately shows everything so a hidden app can be restored.
        val apps = if (controller.state.manageMode) {
            controller.allAppsSorted()
        } else {
            controller.visibleApps()
        }
        val pageSize = p.grid.pageSize
        val pages = pageCount(apps.size, pageSize)
        val page = controller.state.appsPage.coerceIn(0, pages - 1)
        // Hiding apps can shrink the page count under the saved index; keep
        // the clamped page so the next longer list does not jump elsewhere.
        if (page != controller.state.appsPage) controller.setAppsPageQuiet(page)
        currentPages = pages
        currentPage = page
        val slice = apps.drop(page * pageSize).take(pageSize)
        val cells = ArrayList<ink.paper.core.AppEntry?>(pageSize)
        cells.addAll(slice)
        while (cells.size < pageSize) cells.add(null)
        grid.setApps(cells, controller.state.manageMode, controller.state.selected, controller.appData.hidden())
        pageBar.setPages(pages, page)
        // Quiet page flips bypass MainActivity.render(), so re-apply the
        // configured weight to the labels setPages() just recreated.
        Typography.applyToTree(pageBar, context, config.fontWeight)
        if (!controller.state.manageMode) count.text = "${apps.size} 个"
        if (controller.state.manageMode) buildManageBar()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w != lastBuildW || h != lastBuildH) post { rebuild() }
    }

    override fun onTick() {
        // The bar's actions are static; only the selected count can change
        // between ticks. Rebuilding it here recreated five views every minute.
        if (controller.state.manageMode) updateManageCount()
        val revision = controller.homeRevision()
        if (revision != lastRevision) {
            lastRevision = revision
            rebuild()
        }
    }
}
