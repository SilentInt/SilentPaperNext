package ink.paper.ui

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import ink.paper.LauncherController
import ink.paper.core.Screen
import ink.paper.core.SettingsCategory
import ink.paper.util.Ui
import java.io.File

/**
 * Font picker with the old behaviour restored: scan /sdcard/Fonts,
 * Download and Downloads, preview each font in place, and also import a
 * single font through SAF. The list is paginated, never scrolled.
 */
class FontPickerView(context: Context, private val controller: LauncherController) :
    SwipeLayout(context), ScreenView {

    private val scale = controller.fonts.textScale(controller.config())
    private val pageBar = PageBarView(context)
    private val column = PagedColumnView(context)
    private var pageCount = 1

    init {
        orientation = VERTICAL
        setBackgroundColor(Ui.PAPER)
        addView(header(), LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(context, 48f)))
        addView(View(context).apply { setBackgroundColor(Ui.HAIRLINE) },
            LayoutParams(LayoutParams.MATCH_PARENT, 1))

        onNextPage = {
            if (controller.state.settingsPage < pageCount - 1) {
                controller.setSettingsPage(controller.state.settingsPage + 1)
            }
        }
        onPrevPage = {
            if (controller.state.settingsPage > 0) {
                controller.setSettingsPage(controller.state.settingsPage - 1)
            }
        }
        column.onPagesChanged = { pages ->
            pageCount = pages
            val page = controller.state.settingsPage.coerceIn(0, (pages - 1).coerceAtLeast(0))
            column.page = page
            pageBar.setPages(pages, page)
        }
        addView(column, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        pageBar.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(context, 24f))
        pageBar.onPage = { controller.setSettingsPage(it) }
        addView(pageBar)
        column.setRows(buildRows())
        column.page = controller.state.settingsPage
        pageBar.setPages(1, 0)
    }

    private fun header(): LinearLayout {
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
        header.addView(Ui.label(context, "字体", 18f * scale, Ui.INK, Typeface.create("serif", Typeface.BOLD)))
        return header
    }

    private fun buildRows(): List<View> {
        val config = controller.config()
        val rows = ArrayList<View>()
        rows.add(actionRow("从设备选择", "") { controller.pickFont() })
        val canScan = controller.fonts.canScan()
        if (!canScan) {
            val label = if (android.os.Build.VERSION.SDK_INT >= 30) {
                "授权所有文件访问以扫描字体"
            } else {
                "允许存储权限以扫描字体"
            }
            rows.add(actionRow(label, "") { controller.requestFontScanPermission() })
            rows.add(noteRow("扫描目录：/sdcard/Fonts、Download、Downloads、wifi_transfer"))
        } else {
            rows.add(noteRow("扫描目录：/sdcard/Fonts、Download、Downloads、wifi_transfer"))
        }

        rows.add(fontRow(
            "系统默认",
            if (config.fontName.isBlank()) "● " else "○ ",
            controller.fonts.uiTypeface(),
            selected = config.fontName.isBlank()
        ) {
            controller.clearFont()
        })

        if (config.fontName.isNotBlank()) {
            rows.add(fontRow(
                "当前字体：${config.fontName}",
                "● ",
                controller.fonts.displayTypeface(config),
                selected = true
            ) { })
        }

        val fonts = if (canScan) controller.fonts.scanFonts() else emptyList()
        for (file in fonts) {
            val name = file.nameWithoutExtension
            val selected = config.fontName == name
            rows.add(fontRow(
                name,
                if (selected) "● " else "○ ",
                controller.fonts.previewTypeface(file),
                selected = selected
            ) {
                controller.applyScannedFont(file, name)
            })
        }
        if (canScan && fonts.isEmpty() && config.fontName.isBlank()) {
            rows.add(noteRow("扫描目录里还没有字体文件"))
        }

        return rows
    }

    private fun fontRow(
        label: String,
        prefix: String,
        typeface: Typeface,
        selected: Boolean,
        onClick: () -> Unit
    ): View {
        val tv = TextView(context).apply {
            text = "$prefix$label    纸面 Aa 字体预览"
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14f * scale)
            setTextColor(if (selected) Ui.INK else Ui.MUTED)
            this.typeface = typeface
            gravity = Gravity.CENTER_VERTICAL
            includeFontPadding = false
            setPadding(0, Ui.dp(context, 7f), 0, Ui.dp(context, 7f))
            minHeight = Ui.dp(context, 46f)
            isClickable = true
            setOnClickListener { onClick() }
        }
        val row = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        row.addView(tv, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        row.addView(View(context).apply { setBackgroundColor(Ui.HAIRLINE) },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1))
        return row
    }

    private fun actionRow(label: String, trailing: String, onClick: () -> Unit): View {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, Ui.dp(context, 8f), 0, Ui.dp(context, 8f))
            minimumHeight = Ui.dp(context, 44f)
            isClickable = true
            setOnClickListener { onClick() }
        }
        row.addView(Ui.label(context, label, 13f * scale, Ui.INK),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(Ui.label(context, trailing, 10f * scale, Ui.MUTED,
            gravity = Gravity.CENTER_VERTICAL or Gravity.END))
        row.addView(View(context).apply { setBackgroundColor(Ui.HAIRLINE) },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1))
        return row
    }

    private fun noteRow(text: String): View {
        val row = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        row.addView(Ui.label(context, text, 9f * scale, Ui.MUTED).apply {
            setPadding(0, Ui.dp(context, 6f), 0, Ui.dp(context, 6f))
        })
        row.addView(View(context).apply { setBackgroundColor(Ui.HAIRLINE) },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1))
        return row
    }

    override fun onTick() {}
}
