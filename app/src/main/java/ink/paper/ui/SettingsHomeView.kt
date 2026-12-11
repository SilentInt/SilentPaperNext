package ink.paper.ui

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import ink.paper.LauncherController
import ink.paper.core.ClockSize
import ink.paper.core.Density
import ink.paper.core.HomeLayout
import ink.paper.core.IconStyle
import ink.paper.core.Screen
import ink.paper.core.SettingsCategory
import ink.paper.core.TextScale
import ink.paper.core.WallpaperKind
import ink.paper.core.WallpaperSlots
import ink.paper.util.Ui

class SettingsHomeView(context: Context, private val controller: LauncherController) :
    LinearLayout(context), ScreenView {

    init {
        orientation = VERTICAL
        setBackgroundColor(Ui.PAPER)
        val scale = controller.fonts.textScale(controller.config())
        val header = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(context, 16f), 0, Ui.dp(context, 16f), 0)
        }
        header.addView(Ui.label(context, "设置", 18f * scale, Ui.INK, Typeface.create("serif", Typeface.BOLD)))
        addView(header, LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(context, 52f)))
        addView(android.view.View(context).apply { setBackgroundColor(Ui.HAIRLINE) },
            LayoutParams(LayoutParams.MATCH_PARENT, 1))

        val body = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(Ui.dp(context, 16f), Ui.dp(context, 14f), Ui.dp(context, 16f), Ui.dp(context, 10f))
        }
        val version = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "1.0"
        val tiles = listOf(
            Triple("主页", homeSummary(), SettingsCategory.HOME),
            Triple("时钟", clockSummary(), SettingsCategory.CLOCK),
            Triple("外观", appearanceSummary(), SettingsCategory.APPEARANCE),
            Triple("应用与图标", appsSummary(), SettingsCategory.APPS),
            Triple("系统", "传输 · 备份 · 重置", SettingsCategory.SYSTEM),
            Triple("关于", "版本 $version", null)
        )
        var index = 0
        while (index < tiles.size) {
            val row = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            for (col in 0..1) {
                if (index >= tiles.size) break
                val (title, value, cat) = tiles[index]
                val tile = buildTile(title, value, scale)
                tile.setOnClickListener {
                    if (cat == null) controller.navigate(Screen.About)
                    else controller.navigate(Screen.Settings(cat))
                }
                row.addView(tile, LayoutParams(0, Ui.dp(context, 92f), 1f).apply {
                    if (col == 0) rightMargin = Ui.dp(context, 10f)
                })
                index++
            }
            body.addView(row, LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(context, 92f)).apply {
                bottomMargin = Ui.dp(context, 10f)
            })
        }
        addView(body, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        onTick()
    }

    private fun buildTile(title: String, value: String, scale: Float): LinearLayout {
        val tile = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.TOP
            setPadding(Ui.dp(context, 12f), Ui.dp(context, 11f), Ui.dp(context, 12f), Ui.dp(context, 11f))
            background = Ui.outline(context = context, radiusDp = 10f)
            isClickable = true
        }
        tile.addView(Ui.label(context, title, 13f * scale, Ui.INK, Typeface.create("sans-serif", Typeface.BOLD)))
        tile.addView(Ui.label(context, value, 10f * scale, Ui.MUTED).apply {
            setPadding(0, Ui.dp(context, 7f), 0, 0)
            maxLines = 2
        })
        return tile
    }

    private fun homeSummary(): String {
        val c = controller.config()
        val layout = if (c.homeLayout == HomeLayout.ICON) "图标" else "文字"
        val density = when (c.density) {
            Density.COMFORT -> "舒适"
            Density.STANDARD -> "标准"
            Density.COMPACT -> "紧凑"
        }
        return "$layout · $density"
    }

    private fun clockSummary(): String {
        val c = controller.config()
        val style = ClockStyles.label(c.clockStyle)
        val size = when (c.clockSize) {
            ClockSize.S -> "小"
            ClockSize.M -> "标准"
            ClockSize.L -> "大"
        }
        return "$style · $size"
    }

    private fun appearanceSummary(): String {
        val c = controller.config()
        val landscape = resources.configuration.orientation ==
            android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val slot = WallpaperSlots.effective(c, landscape)
        val wallpaper = when (slot.kind) {
            WallpaperKind.PAPER -> "纸白"
            WallpaperKind.FIBER -> "纸纹"
            WallpaperKind.GRID -> "网格"
            WallpaperKind.DOTS -> "点阵"
            WallpaperKind.IMAGE -> "图片"
        }
        val scale = when (c.textScale) {
            TextScale.S -> "小"
            TextScale.M -> "标准"
            TextScale.L -> "大"
            TextScale.XL -> "特大"
        }
        return "$wallpaper · $scale 字"
    }

    private fun appsSummary(): String {
        val c = controller.config()
        val style = if (c.iconStyle == IconStyle.LINE) "线条" else "系统"
        val pack = if (c.iconPack.isBlank()) "默认包" else "自定义包"
        return "$style · $pack"
    }

    override fun onTick() {}
}
