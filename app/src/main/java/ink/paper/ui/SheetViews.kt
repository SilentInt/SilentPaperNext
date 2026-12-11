package ink.paper.ui

import android.content.Context
import android.graphics.Typeface
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import ink.paper.LauncherController
import ink.paper.core.AppDataStore
import ink.paper.core.Sheet
import ink.paper.util.Ui

/** Builds the bottom sheet contents shown by [MainActivity]. */
class SheetViews(
    private val context: Context,
    private val controller: LauncherController,
    private val appData: AppDataStore
) {

    fun build(panel: LinearLayout, sheet: Sheet) {
        when (sheet) {
            is Sheet.AppActions -> buildAppSheet(panel, sheet)
            is Sheet.ConfirmReset -> buildConfirmSheet(panel)
            is Sheet.TextInput -> buildTextSheet(panel, sheet)
            is Sheet.AdminGuide -> buildAdminSheet(panel)
            is Sheet.BackupOptions -> buildBackupSheet(panel, sheet)
        }
    }

    private fun buildAppSheet(panel: LinearLayout, sheet: Sheet.AppActions) {
        val entry = sheet.app
        sheetTitle(panel, entry.label)
        panel.addView(divider())
        sheetRow(panel, "打开") {
            closeSheet()
            controller.launch(entry)
        }
        sheetRow(panel, if (appData.isPinned(entry.packageName)) "取消固定" else "固定到主页") {
            closeSheet()
            controller.togglePin(entry)
        }
        sheetRow(panel, if (appData.isHidden(entry.packageName)) "显示应用" else "隐藏应用") {
            closeSheet()
            controller.toggleHidden(entry)
        }
        sheetRow(panel, "应用信息") {
            closeSheet()
            controller.showAppInfo(entry)
        }
        sheetRow(panel, "卸载应用") {
            closeSheet()
            controller.uninstall(entry)
        }
        panel.addView(divider())
        sheetRow(panel, "关闭") { closeSheet() }
    }

    private fun buildConfirmSheet(panel: LinearLayout) {
        sheetTitle(panel, "恢复默认设置？", bottomDp = 6f)
        panel.addView(Ui.label(context, "主页、时钟、外观和图标设置都会恢复默认。应用数据保持不变。",
            12f, Ui.MUTED).apply {
            setPadding(Ui.dp(context, 20f), 0, Ui.dp(context, 20f), Ui.dp(context, 12f))
        })
        panel.addView(divider())
        sheetRow(panel, "取消") { closeSheet() }
        sheetRow(panel, "恢复默认") {
            closeSheet()
            controller.resetConfig()
        }
    }

    private fun buildAdminSheet(panel: LinearLayout) {
        sheetTitle(panel, "启用设备管理器锁屏", bottomDp = 6f)
        panel.addView(Ui.label(context,
            "锁屏需要系统设备管理器权限。点击“去激活”后，在系统页面勾选“纸面锁屏”，返回后即可使用右下角锁图标立即锁屏。",
            12f, Ui.MUTED).apply {
            setPadding(Ui.dp(context, 20f), 0, Ui.dp(context, 20f), Ui.dp(context, 12f))
            setLineSpacing(Ui.dp(context, 2f).toFloat(), 1.15f)
        })
        panel.addView(divider())
        sheetRow(panel, "取消") { closeSheet() }
        sheetRow(panel, "去激活") {
            closeSheet()
            controller.startDeviceAdminSetup()
        }
    }

    private fun buildBackupSheet(panel: LinearLayout, sheet: Sheet.BackupOptions) {
        sheetTitle(panel, "备份设置", bottomDp = 6f)
        panel.addView(Ui.label(context,
            "导出为 .ipbk 备份包。可一并打包壁纸图片和字体；恢复时若文件缺失会自动回退默认。",
            12f, Ui.MUTED).apply {
            setPadding(Ui.dp(context, 20f), 0, Ui.dp(context, 20f), Ui.dp(context, 10f))
            setLineSpacing(Ui.dp(context, 2f).toFloat(), 1.15f)
        })
        panel.addView(divider())
        sheetToggleRow(panel, "包含横竖屏壁纸", sheet.includeWallpaper) {
            controller.updateBackupOptions(sheet.copy(includeWallpaper = !sheet.includeWallpaper))
        }
        sheetToggleRow(panel, "包含字体文件", sheet.includeFont) {
            controller.updateBackupOptions(sheet.copy(includeFont = !sheet.includeFont))
        }
        panel.addView(divider())
        sheetRow(panel, "取消") { closeSheet() }
        sheetRow(panel, "导出 .ipbk") {
            closeSheet()
            controller.exportBackup(sheet.includeWallpaper, sheet.includeFont)
        }
    }

    private fun sheetToggleRow(
        panel: LinearLayout,
        title: String,
        checked: Boolean,
        onToggle: () -> Unit
    ) {
        val uiScale = controller.fonts.textScale(controller.config())
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(context, 20f), 0, Ui.dp(context, 20f), 0)
            minimumHeight = Ui.dp(context, 44f)
            isClickable = true
            setOnClickListener { onToggle() }
        }
        row.addView(Ui.label(context, title, 13f * uiScale, Ui.INK),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(Ui.label(context, if (checked) "开" else "关", 11f * uiScale, Ui.MUTED,
            gravity = Gravity.CENTER_VERTICAL or Gravity.END))
        panel.addView(row, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(context, 44f)
        ))
    }

    private fun buildTextSheet(panel: LinearLayout, sheet: Sheet.TextInput) {
        sheetTitle(panel, sheet.title)
        val input = EditText(context).apply {
            setText(sheet.initial)
            setSelection(text.length)
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(Ui.INK)
            setHintTextColor(Ui.MUTED)
            setPadding(Ui.dp(context, 12f), Ui.dp(context, 8f),
                Ui.dp(context, 12f), Ui.dp(context, 8f))
            background = Ui.outline(context = context, radiusDp = 6f)
        }
        panel.addView(input, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            leftMargin = Ui.dp(context, 20f)
            rightMargin = Ui.dp(context, 20f)
            bottomMargin = Ui.dp(context, 10f)
        })
        panel.addView(divider())
        sheetRow(panel, "取消") { closeSheet() }
        sheetRow(panel, "保存") {
            val value = input.text.toString().trim()
            closeSheet()
            sheet.onSave(value)
        }
    }

    private fun sheetTitle(panel: LinearLayout, text: String, bottomDp: Float = 10f) {
        val uiScale = controller.fonts.textScale(controller.config())
        panel.addView(Ui.label(context, text, 17f * uiScale, Ui.INK,
            Typeface.create("serif", Typeface.BOLD)).apply {
            setPadding(Ui.dp(context, 20f), Ui.dp(context, 12f),
                Ui.dp(context, 20f), Ui.dp(context, bottomDp))
        })
    }

    private fun sheetRow(panel: LinearLayout, text: String, click: () -> Unit) {
        val uiScale = controller.fonts.textScale(controller.config())
        panel.addView(Ui.label(context, text, 13f * uiScale, Ui.INK).apply {
            setPadding(Ui.dp(context, 20f), 0, Ui.dp(context, 20f), 0)
            minimumHeight = Ui.dp(context, 44f)
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            setOnClickListener { click() }
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(context, 44f)
        ))
    }

    private fun divider(): View = View(context).apply {
        setBackgroundColor(Ui.HAIRLINE)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1)
    }

    private fun closeSheet() = controller.showSheet(null)
}
