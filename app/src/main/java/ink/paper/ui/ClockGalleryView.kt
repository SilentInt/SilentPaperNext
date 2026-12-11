package ink.paper.ui

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.widget.LinearLayout
import ink.paper.LauncherController
import ink.paper.core.Align
import ink.paper.core.ClockMetrics
import ink.paper.core.ClockPosition
import ink.paper.core.ClockSize
import ink.paper.core.ClockStyle
import ink.paper.util.Ui

class ClockGalleryView(context: Context, private val controller: LauncherController) :
    SwipeLayout(context), ScreenView {

    private val scale = controller.fonts.textScale(controller.config())
    private val pageBar = PageBarView(context)
    private val pages = 2
    private val perPage = 6

    init {
        orientation = VERTICAL
        setBackgroundColor(Ui.PAPER)
        addView(buildHeader(), LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(context, 48f)))
        addView(android.view.View(context).apply { setBackgroundColor(Ui.HAIRLINE) },
            LayoutParams(LayoutParams.MATCH_PARENT, 1))
        val page = controller.state.settingsPage.coerceIn(0, pages - 1)
        onNextPage = {
            if (controller.state.settingsPage < pages - 1) {
                controller.setSettingsPage(controller.state.settingsPage + 1)
            }
        }
        onPrevPage = {
            if (controller.state.settingsPage > 0) {
                controller.setSettingsPage(controller.state.settingsPage - 1)
            }
        }
        val grid = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(Ui.dp(context, 16f), Ui.dp(context, 10f), Ui.dp(context, 16f), Ui.dp(context, 4f))
        }
        val cardW = (resources.displayMetrics.widthPixels - Ui.dp(context, 32f) - Ui.dp(context, 10f)) / 2
        val items = ClockStyles.all.drop(page * perPage).take(perPage)
        for (row in 0 until 3) {
            val rowView = LinearLayout(context).apply { orientation = HORIZONTAL }
            for (col in 0 until 2) {
                val index = row * 2 + col
                val item = items.getOrNull(index)
                if (item == null) {
                    rowView.addView(android.view.View(context), LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
                } else {
                    val card = buildCard(item.style, item.label, cardW)
                    rowView.addView(card, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply {
                        if (col == 0) rightMargin = Ui.dp(context, 10f)
                    })
                }
            }
            grid.addView(rowView, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f).apply {
                bottomMargin = Ui.dp(context, 10f)
            })
        }
        addView(grid, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        addView(Ui.label(context, "点选立即生效，共 ${ClockStyles.all.size} 种样式",
            9f * scale, Ui.MUTED, gravity = Gravity.CENTER), LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(context, 26f)))
        pageBar.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(context, 24f))
        pageBar.onPage = { controller.setSettingsPage(it) }
        pageBar.setPages(pages, page)
        addView(pageBar)
    }

    private fun buildHeader(): LinearLayout {
        val header = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(context, 16f), 0, Ui.dp(context, 16f), 0)
        }
        val back = Ui.label(context, "‹ 返回", 11f * scale, Ui.INK)
        back.isClickable = true
        back.setPadding(0, Ui.dp(context, 8f), Ui.dp(context, 16f), Ui.dp(context, 8f))
        back.setOnClickListener { controller.back() }
        header.addView(back)
        header.addView(Ui.label(context, "时钟样式", 18f * scale, Ui.INK, Typeface.create("serif", Typeface.BOLD)))
        return header
    }

    private fun buildCard(style: ClockStyle, name: String, widthPx: Int): LinearLayout {
        val config = controller.config()
        val selected = config.clockStyle == style
        val card = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Ui.PAPER)
            background = Ui.outline(
                context = context,
                strokeWidthDp = if (selected) 2f else 1f,
                strokeColor = if (selected) Ui.INK else Ui.HAIRLINE,
                radiusDp = 8f
            )
            isClickable = true
            setOnClickListener { controller.updateConfig { it.copy(clockStyle = style) } }
        }
        val previewConfig = config.copy(
            clockStyle = style,
            clockPosition = ClockPosition.TOP,
            clockAlign = Align.CENTER,
            clockSize = ClockSize.M,
            showDate = true
        )
        val preview = ClockPreviewView(context, controller, style)
        card.addView(preview, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        val labelText = "$name · ${preview.alignmentLabel()}"
        card.addView(Ui.label(context, labelText, 9f * scale, if (selected) Ui.INK else Ui.MUTED,
            gravity = Gravity.CENTER).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }, LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(context, 20f)))
        return card
    }

    override fun onTick() {}
}
