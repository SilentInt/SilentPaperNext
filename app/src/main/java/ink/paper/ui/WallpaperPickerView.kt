package ink.paper.ui

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import ink.paper.LauncherController
import ink.paper.core.WallpaperKind
import ink.paper.core.WallpaperSlots
import ink.paper.util.Ui
import java.io.File
import kotlin.math.min

/**
 * Wallpaper selection, mirroring the font picker: a system file picker at the
 * top, built-in paper options, the current image, and scanned images from
 * common /sdcard folders (including wifi_transfer), each with a live thumbnail.
 */
class WallpaperPickerView(context: Context, private val controller: LauncherController) :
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
        val title = if (controller.wallpaperEditingLandscape) "壁纸 · 横屏" else "壁纸 · 竖屏"
        header.addView(Ui.label(context, title, 18f * scale, Ui.INK, Typeface.create("serif", Typeface.BOLD)))
        return header
    }

    private fun buildRows(): List<View> {
        val config = controller.config()
        val landscape = controller.wallpaperEditingLandscape
        val active = controller.activeWallpaperSlot()
        val other = WallpaperSlots.raw(config, !landscape)
        val rows = ArrayList<View>()
        rows.add(SettingsRows.choice(
            context, "壁纸方向", listOf("竖屏壁纸", "横屏壁纸"),
            if (landscape) 1 else 0, scale
        ) { index ->
            controller.setWallpaperOrientation(index == 1)
        })
        rows.add(actionRow("从设备选择", "") { controller.pickWallpaper() })
        if (!controller.canScanStorage()) {
            rows.add(actionRow(
                if (android.os.Build.VERSION.SDK_INT >= 30) "授权所有文件访问以浏览图片"
                else "允许存储权限以浏览图片", ""
            ) { controller.requestStorageScanPermission() })
        }
        rows.add(note("扫描目录：/sdcard/Pictures、DCIM、Download、wifi_transfer"))
        if (!WallpaperSlots.isSet(active) && WallpaperSlots.isSet(other)) {
            rows.add(note("此方向为纸白，会自动沿用另一方向已设置的壁纸。"))
        }

        // Built-in paper choices for the active orientation.
        val builtIns = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        addOption(builtIns, WallpaperKind.PAPER, "纸白", active.kind == WallpaperKind.PAPER, "")
        addOption(builtIns, WallpaperKind.DOTS, "点阵", active.kind == WallpaperKind.DOTS, "")
        addOption(
            builtIns, WallpaperKind.IMAGE, "图片",
            active.kind == WallpaperKind.IMAGE, active.path
        )
        rows.add(builtIns)

        // Current image is always available as its own card, even if the scan
        // directory is not readable.
        if (active.path.isNotBlank() && File(active.path).exists()) {
            val current = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            addOption(
                current, WallpaperKind.IMAGE, "当前图片",
                active.kind == WallpaperKind.IMAGE, active.path
            )
            rows.add(current)
        }

        val images = if (controller.canScanStorage()) scanImages() else emptyList()
        if (images.isEmpty()) {
            rows.add(note("没有找到本地图片。可授权存储后重试，或使用“从设备选择”。"))
            return rows
        }
        var index = 0
        while (index < images.size) {
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            for (col in 0 until 3) {
                val file = images.getOrNull(index) ?: continue
                addOption(
                    row, WallpaperKind.IMAGE, file.name, false, file.absolutePath
                ) { controller.applyWallpaperFile(file) }
                index++
            }
            rows.add(row)
        }
        return rows
    }

    private fun addOption(
        parent: LinearLayout,
        kind: WallpaperKind,
        label: String,
        selected: Boolean,
        imagePath: String,
        onClick: () -> Unit = {
            if (kind == WallpaperKind.IMAGE && imagePath.isBlank()) {
                controller.pickWallpaper()
            } else {
                controller.applyWallpaperKind(kind)
            }
        }
    ) {
        val option = WallpaperOptionView(context)
        option.bind(kind, label, selected, imagePath, onClick)
        parent.addView(option, LinearLayout.LayoutParams(0, Ui.dp(context, 112f), 1f).apply {
            rightMargin = Ui.dp(context, 6f)
        })
    }

    private fun actionRow(label: String, trailing: String, onClick: () -> Unit): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            setOnClickListener { onClick() }
        }
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, Ui.dp(context, 8f), 0, Ui.dp(context, 8f))
            minimumHeight = Ui.dp(context, 44f)
        }
        row.addView(Ui.label(context, label, 13f * scale, Ui.INK),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(Ui.label(context, trailing, 10f * scale, Ui.MUTED,
            gravity = Gravity.CENTER_VERTICAL or Gravity.END))
        root.addView(row)
        root.addView(View(context).apply { setBackgroundColor(Ui.HAIRLINE) },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1))
        return root
    }

    private fun note(text: String): View {
        val root = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        root.addView(Ui.label(context, text, 9f * scale, Ui.MUTED).apply {
            setPadding(0, Ui.dp(context, 6f), 0, Ui.dp(context, 6f))
        })
        root.addView(View(context).apply { setBackgroundColor(Ui.HAIRLINE) },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1))
        return root
    }

    private fun scanImages(): List<File> {
        val exts = setOf("jpg", "jpeg", "png", "webp", "bmp", "gif")
        val dirs = listOf(
            "/sdcard/Pictures", "/sdcard/DCIM", "/sdcard/Download",
            "/sdcard/Downloads", "/sdcard/wifi_transfer"
        )
        val found = ArrayList<File>()
        fun scan(dir: File, depth: Int) {
            if (found.size >= 120 || depth > 2) return
            val children = runCatching { dir.listFiles() }.getOrNull() ?: return
            for (f in children) {
                if (found.size >= 120) return
                if (f.isDirectory) {
                    if (!f.name.startsWith(".")) scan(f, depth + 1)
                } else if (f.extension.lowercase() in exts) {
                    found.add(f)
                }
            }
        }
        for (dir in dirs) scan(File(dir), 0)
        return found.sortedByDescending { it.lastModified() }
    }

    override fun onTick() {}
}
