package ink.paper.ui

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import ink.paper.LauncherController
import ink.paper.core.ClockSize
import ink.paper.core.ClockStyle
import ink.paper.core.Density
import ink.paper.core.HomeLayout
import ink.paper.core.Screen
import ink.paper.core.TextScale
import ink.paper.core.WallpaperKind
import ink.paper.util.QrCodes
import ink.paper.util.Ui

class HelpScreenView(context: Context, private val controller: LauncherController) :
    SwipeLayout(context), ScreenView {

    private val scale = controller.fonts.textScale(controller.config())
    private val pageBar = PageBarView(context)
    private val column = PagedColumnView(context)
    private var pageCount = 1

    init {
        orientation = VERTICAL
        setBackgroundColor(Ui.PAPER)
        addView(header("使用说明"), LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(context, 48f)))
        addView(android.view.View(context).apply { setBackgroundColor(Ui.HAIRLINE) },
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
        column.setRows(paragraphs())
        column.page = controller.state.settingsPage
        pageBar.setPages(1, 0)
    }

    private fun header(text: String): LinearLayout {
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
        header.addView(Ui.label(context, text, 18f * scale, Ui.INK, Typeface.create("serif", Typeface.BOLD)))
        return header
    }

    private fun paragraphs(): List<android.view.View> {
        val rows = ArrayList<android.view.View>()
        rows.add(SettingsRows.textLine(context, "主页", scale, 16f))
        rows.add(SettingsRows.textLine(context,
            "主页是分页网格或文字页，底部短横线表示当前页；点左右滑动翻页或点页码条。点应用打开；长按应用可固定、隐藏或查看应用信息。主页不会覆盖时钟，放不下的应用自动进入下一页。",
            scale))
        rows.add(SettingsRows.textLine(context, "应用页", scale, 16f))
        rows.add(SettingsRows.textLine(context,
            "应用页显示未隐藏的应用，与主页共用密度、分割线和排序。右上角「管理」进入批量选择，底部可隐藏、显示或卸载；管理页会临时显示全部应用（含已隐藏项），选中后点「显示」即可恢复。隐藏应用会同时从主页和正常应用列表消失。",
            scale))
        rows.add(SettingsRows.textLine(context, "主页样式", scale, 16f))
        rows.add(SettingsRows.textLine(context,
            "图标模式和文字模式共用密度、紧凑程度与分割线设置。文字模式可另调文字大小、对齐方式和文字位置；文字位置指文字对齐线在屏幕宽度上的百分比，左右加减或拖动滑块调整。",
            scale))
        rows.add(SettingsRows.textLine(context, "时钟", scale, 16f))
        rows.add(SettingsRows.textLine(context,
            "十二种时钟样式：分栏、冒号、堆叠、数码管、胶囊、翻页、圆环、竖线、横排、线框、表盘、点阵。大小分小/标准/大；上下位置分上/中/下；对齐只控制时钟内部元素的左中右。位置滑块移动的是时钟块中线在屏幕上的横向百分比，不会改变字号。日期可关闭。点主页时钟可打开 WiFi传输。",
            scale))
        rows.add(SettingsRows.textLine(context, "外观", scale, 16f))
        rows.add(SettingsRows.textLine(context,
            "壁纸有纸白、点阵和图片，并分竖屏/横屏两个槽位；在外观或壁纸页用「竖屏壁纸 / 横屏壁纸」胶囊切换当前编辑方向。一个方向仍为纸白、另一个方向已设置壁纸时，两个方向都会使用已设置的那张。图片页顶部「从设备选择」调用系统文件选择器，下面列出 /sdcard 常见目录（含 wifi_transfer）的图片缩略图，点选即应用；图片按屏幕比例铺满并做纸色淡化。字体同样支持从设备选择；字体文件可从 /sdcard/Fonts、Download、Downloads、wifi_transfer 扫描。字体设置影响整个应用，界面字号另有小/标准/大/特大四档。",
            scale))
        rows.add(SettingsRows.textLine(context, "横屏", scale, 16f))
        rows.add(SettingsRows.textLine(context,
            "横屏时底部导航自动变为左侧 48dp 竖栏，主页、应用页、设置页和预览都使用侧栏之外的剩余宽度；转回竖屏后恢复底栏。",
            scale))
        rows.add(SettingsRows.textLine(context, "备份与恢复", scale, 16f))
        rows.add(SettingsRows.textLine(context,
            "设置 → 系统 → 备份设置 会导出 .ipbk 备份包，可选择是否把横竖屏壁纸图片和字体文件一起打包；包内同时保存配置与应用数据。恢复时若包内缺少某个方向的壁纸或字体，会自动回退纸白和系统默认字体。.ipbk 已注册为可打开文件，也可以从恢复设置里手动选择。",
            scale))
        rows.add(SettingsRows.textLine(context, "系统", scale, 16f))
        rows.add(SettingsRows.textLine(context,
            "WiFi传输打开页面即自动启动，电脑浏览器访问页面显示的地址即可上传；文件保存到 /sdcard/wifi_transfer，文件列表可打开或删除。锁屏使用设备管理器，首次点击右下角锁图标会引导激活。",
            scale))
        rows.add(SettingsRows.textLine(context, "返回与默认", scale, 16f))
        rows.add(SettingsRows.textLine(context,
            "返回键优先关闭操作面板，再回到上一级。设置分类和长内容会自动分页，不出现滚动列表。系统 → 恢复默认只恢复设置，不删除应用数据。",
            scale))
        return rows
    }

    override fun onTick() {}
}

class AboutScreenView(context: Context, private val controller: LauncherController) :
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
        val back = Ui.label(context, "‹ 返回", 11f * scale, Ui.INK)
        back.isClickable = true
        back.setPadding(0, Ui.dp(context, 8f), Ui.dp(context, 16f), Ui.dp(context, 8f))
        back.setOnClickListener { controller.back() }
        header.addView(back)
        header.addView(Ui.label(context, "关于", 18f, Ui.INK, Typeface.create("serif", Typeface.BOLD)))
        addView(header, LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(context, 48f)))
        addView(android.view.View(context).apply { setBackgroundColor(Ui.HAIRLINE) },
            LayoutParams(LayoutParams.MATCH_PARENT, 1))

        val body = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(Ui.dp(context, 20f), Ui.dp(context, 18f), Ui.dp(context, 20f), Ui.dp(context, 12f))
        }
        body.addView(Ui.label(context, "纸面", 30f * scale, Ui.INK, Typeface.create("serif", Typeface.BOLD)))
        val version = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "1.0"
        body.addView(Ui.label(context, "SilentPaper rewrite · v$version\nminSdk 21 · no AndroidX · single Activity",
            9f * scale, Ui.MUTED, Typeface.MONOSPACE).apply {
            setPadding(0, Ui.dp(context, 8f), 0, Ui.dp(context, 14f))
        })
        body.addView(android.view.View(context).apply { setBackgroundColor(Ui.HAIRLINE) },
            LayoutParams(LayoutParams.MATCH_PARENT, 1))
        body.addView(Ui.label(context,
            "一个把启动器当作一页纸来排版的桌面。没有滚动列表，没有下拉框，没有需要按像素微调的参数。",
            12f * scale, Ui.INK).apply {
            setPadding(0, Ui.dp(context, 14f), 0, Ui.dp(context, 12f))
            setLineSpacing(Ui.dp(context, 3f).toFloat(), 1.15f)
        })
        body.addView(android.view.View(context).apply { setBackgroundColor(Ui.HAIRLINE) },
            LayoutParams(LayoutParams.MATCH_PARENT, 1))
        val principles = listOf(
            "形状表达状态，颜色只做辅助",
            "一屏一页，页码始终可见",
            "胶囊选项，一次点击完成",
            "网格优先，文字分页"
        )
        for (p in principles) {
            body.addView(Ui.label(context, "· $p", 11f * scale, Ui.MUTED).apply {
                setPadding(0, Ui.dp(context, 7f), 0, 0)
            })
        }
        body.addView(Ui.label(context, "来源与许可", 13f * scale, Ui.INK,
            Typeface.create("sans-serif", Typeface.BOLD)).apply {
            setPadding(0, Ui.dp(context, 16f), 0, Ui.dp(context, 4f))
        })
        body.addView(Ui.label(context,
            "源自 SilentInt/YotaPaper，遵循 GNU AGPL-3.0。\n时钟样式参考 gezimos/inkOS（GPLv3），按几何参数重绘。\n二维码：ZXing Core 3.5.1（Apache-2.0）。",
            10f * scale, Ui.MUTED).apply {
            setLineSpacing(Ui.dp(context, 2f).toFloat(), 1.15f)
        })
        body.addView(android.view.View(context).apply { setBackgroundColor(Ui.HAIRLINE) },
            LayoutParams(LayoutParams.MATCH_PARENT, 1).apply { topMargin = Ui.dp(context, 14f) })
        body.addView(Ui.label(context, "赞赏", 13f * scale, Ui.INK,
            Typeface.create("sans-serif", Typeface.BOLD)).apply {
            setPadding(0, Ui.dp(context, 12f), 0, Ui.dp(context, 2f))
        })
        body.addView(Ui.label(context, "微信投喂编程猫猫一根猫条", 10f * scale, Ui.MUTED))
        val qrSize = Ui.dp(context, 150f)
        val qr = ImageView(context).apply {
            setPadding(Ui.dp(context, 6f), Ui.dp(context, 6f), Ui.dp(context, 6f), Ui.dp(context, 6f))
            setBackgroundColor(android.graphics.Color.WHITE)
            visibility = if (QrCodes.isSupported()) ImageView.INVISIBLE else ImageView.GONE
        }
        body.addView(qr, LayoutParams(qrSize, qrSize).apply {
            topMargin = Ui.dp(context, 8f)
        })
        if (QrCodes.isSupported()) {
            Thread {
                val bitmap = runCatching {
                    QrCodes.generate("wxp://f2f0KzDXCZc0SriqXOoY8fWKxxyFbxz9xhImNUL1VgMLLaQ", qrSize)
                }.getOrNull()
                post {
                    if (bitmap != null) {
                        qr.setImageBitmap(bitmap)
                        qr.visibility = ImageView.VISIBLE
                    } else {
                        qr.visibility = ImageView.GONE
                    }
                }
            }.start()
        }
        addView(body, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
    }

    override fun onTick() {}
}

class SetupScreenView(context: Context, private val controller: LauncherController) :
    LinearLayout(context), ScreenView {

    private val scale = controller.fonts.textScale(controller.config())
    private val pageBar = PageBarView(context)
    private val content = LinearLayout(context)
    private val next = Ui.label(context, "下一步", 12f * scale, Ui.INK, gravity = Gravity.CENTER)

    init {
        orientation = VERTICAL
        setBackgroundColor(Ui.PAPER)
        val header = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(Ui.dp(context, 20f), Ui.dp(context, 18f), Ui.dp(context, 20f), Ui.dp(context, 8f))
        }
        header.addView(Ui.label(context, "欢迎使用纸面", 24f * scale, Ui.INK, Typeface.create("serif", Typeface.BOLD)))
        header.addView(Ui.label(context, "先用三页把主页定下来，之后可在设置里随时修改。",
            11f * scale, Ui.MUTED).apply { setPadding(0, Ui.dp(context, 6f), 0, 0) })
        addView(header)
        content.orientation = VERTICAL
        content.setPadding(Ui.dp(context, 20f), Ui.dp(context, 8f), Ui.dp(context, 20f), 0)
        addView(content, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        pageBar.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(context, 24f))
        pageBar.onPage = { controller.setSetupPage(it) }
        addView(pageBar)
        next.background = Ui.capsule(context, selected = false)
        next.setPadding(Ui.dp(context, 20f), 0, Ui.dp(context, 20f), 0)
        next.minimumHeight = Ui.dp(context, 34f)
        next.setOnClickListener {
            if (controller.state.setupPage >= 2) controller.finishSetup()
            else controller.setSetupPage(controller.state.setupPage + 1)
        }
        addView(next, LayoutParams(LayoutParams.WRAP_CONTENT, Ui.dp(context, 34f)).apply {
            leftMargin = Ui.dp(context, 20f)
            bottomMargin = Ui.dp(context, 12f)
        })
        buildPage()
    }

    private fun buildPage() {
        content.removeAllViews()
        content.addView(android.widget.Space(context), LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        val config = controller.config()
        val page = controller.state.setupPage.coerceIn(0, 2)
        when (page) {
            0 -> {
                content.addView(Ui.label(context, "主页样式", 15f * scale, Ui.INK,
                    Typeface.create("sans-serif", Typeface.BOLD)).apply { setPadding(0, Ui.dp(context, 8f), 0, Ui.dp(context, 6f)) })
                content.addView(choice("图标 / 文字", listOf("图标", "文字"),
                    if (config.homeLayout == HomeLayout.ICON) 0 else 1) { index ->
                    controller.updateConfig { it.copy(homeLayout = if (index == 0) HomeLayout.ICON else HomeLayout.TEXT) }
                })
                content.addView(Ui.label(context, "密度", 15f * scale, Ui.INK,
                    Typeface.create("sans-serif", Typeface.BOLD)).apply { setPadding(0, Ui.dp(context, 14f), 0, Ui.dp(context, 6f)) })
                content.addView(choice("舒适 / 标准 / 紧凑", listOf("舒适", "标准", "紧凑"),
                    when (config.density) {
                        Density.COMFORT -> 0
                        Density.STANDARD -> 1
                        Density.COMPACT -> 2
                    }) { index ->
                    controller.updateConfig {
                        it.copy(density = when (index) {
                            0 -> Density.COMFORT
                            1 -> Density.STANDARD
                            else -> Density.COMPACT
                        })
                    }
                })
                val dm = resources.displayMetrics
                val maxW = minOf((dm.widthPixels * 0.90f).toInt(), Ui.dp(context, 520f))
                content.addView(SettingsRows.preview(context, controller),
                    LayoutParams(maxW, LayoutParams.WRAP_CONTENT).apply {
                        gravity = Gravity.CENTER_HORIZONTAL
                        topMargin = Ui.dp(context, 16f)
                    })
            }
            1 -> {
                content.addView(Ui.label(context, "时钟样式", 15f * scale, Ui.INK,
                    Typeface.create("sans-serif", Typeface.BOLD)).apply { setPadding(0, Ui.dp(context, 8f), 0, Ui.dp(context, 6f)) })
                val rows = ArrayList<LinearLayout>()
                ClockStyles.all.forEachIndexed { index, item ->
                    if (index % 3 == 0) {
                        rows.add(LinearLayout(context).apply { orientation = HORIZONTAL })
                    }
                    val chip = Ui.label(context, item.label, 10f * scale, Ui.INK, gravity = Gravity.CENTER)
                    chip.background = Ui.capsule(context, selected = config.clockStyle == item.style)
                    chip.minimumHeight = Ui.dp(context, 30f)
                    chip.setOnClickListener { controller.updateConfig { it.copy(clockStyle = item.style) } }
                    rows.last().addView(chip, LayoutParams(0, Ui.dp(context, 30f), 1f).apply {
                        leftMargin = Ui.dp(context, 3f)
                        rightMargin = Ui.dp(context, 3f)
                    })
                }
                rows.forEach { row ->
                    content.addView(row, LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(context, 34f)))
                }
                val dm = resources.displayMetrics
                val maxW = minOf((dm.widthPixels * 0.90f).toInt(), Ui.dp(context, 520f))
                content.addView(SettingsRows.preview(context, controller),
                    LayoutParams(maxW, LayoutParams.WRAP_CONTENT).apply {
                        gravity = Gravity.CENTER_HORIZONTAL
                        topMargin = Ui.dp(context, 16f)
                    })
            }
            else -> {
                content.addView(Ui.label(context, "外观", 15f * scale, Ui.INK,
                    Typeface.create("sans-serif", Typeface.BOLD)).apply { setPadding(0, Ui.dp(context, 8f), 0, Ui.dp(context, 6f)) })
                content.addView(choice("壁纸", listOf("纸白", "点阵", "图片"),
                    when (config.wallpaper) {
                        WallpaperKind.DOTS -> 1
                        WallpaperKind.IMAGE -> 2
                        else -> 0
                    }) { index ->
                    if (index == 2) {
                        if (config.wallpaper == WallpaperKind.IMAGE || config.wallpaperPath.isBlank()) {
                            controller.setWallpaperOrientation(false)
                            controller.openWallpaperPicker(Screen.Setup)
                        } else {
                            controller.updateConfig { it.copy(wallpaper = WallpaperKind.IMAGE) }
                        }
                    } else {
                        controller.updateConfig {
                            it.copy(wallpaper = if (index == 1) WallpaperKind.DOTS else WallpaperKind.PAPER)
                        }
                    }
                })
                content.addView(choice("字号", listOf("小", "标准", "大", "特大"),
                    when (config.textScale) {
                        TextScale.S -> 0
                        TextScale.M -> 1
                        TextScale.L -> 2
                        TextScale.XL -> 3
                    }) { index ->
                    controller.updateConfig {
                        it.copy(textScale = when (index) {
                            0 -> TextScale.S
                            1 -> TextScale.M
                            2 -> TextScale.L
                            else -> TextScale.XL
                        })
                    }
                })
                content.addView(Ui.label(context, "完成后可随时在设置里调整。",
                    10f * scale, Ui.MUTED).apply { setPadding(0, Ui.dp(context, 12f), 0, 0) })
            }
        }
        content.addView(android.widget.Space(context), LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        pageBar.setPages(3, page)
        next.text = if (page >= 2) "开始使用" else "下一步"
        next.background = Ui.capsule(context, selected = false)
    }

    private fun choice(title: String, labels: List<String>, selected: Int, onSelect: (Int) -> Unit): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(0, 0, 0, Ui.dp(context, 6f))
        }
        row.addView(Ui.label(context, title, 9f * scale, Ui.MUTED))
        val chips = ChipRowView(context).apply {
            textSizeSp = 11f * scale
            setOptions(labels, selected)
            this.onSelect = onSelect
        }
        row.addView(chips, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = Ui.dp(context, 5f)
        })
        return row
    }

    override fun onTick() {}
}
