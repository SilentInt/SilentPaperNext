package ink.paper.ui

import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import ink.paper.LauncherController
import ink.paper.core.Align
import ink.paper.core.AppSort
import ink.paper.core.ClockPosition
import ink.paper.core.ClockSize
import ink.paper.core.ClockStyle
import ink.paper.core.Density
import ink.paper.core.Dim
import ink.paper.core.HomeLayout
import ink.paper.core.IconStyle
import ink.paper.core.Screen
import ink.paper.core.SettingsCategory
import ink.paper.core.Sheet
import ink.paper.core.TextScale
import ink.paper.core.WallpaperKind
import ink.paper.core.WallpaperSlots
import ink.paper.util.Ui

class SettingsCategoryView(
    context: Context,
    private val controller: LauncherController,
    private val category: SettingsCategory
) : SwipeLayout(context), ScreenView {

    private val pageBar = PageBarView(context)
    private val paged = PagedColumnView(context)
    private val scale = controller.fonts.textScale(controller.config())
    private var pageCount = 1

    init {
        orientation = VERTICAL
        setBackgroundColor(Ui.PAPER)
        addView(buildHeader(), LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(context, 48f)))
        addView(android.view.View(context).apply { setBackgroundColor(Ui.HAIRLINE) },
            LayoutParams(LayoutParams.MATCH_PARENT, 1))
        val config = controller.config()
        if (category == SettingsCategory.HOME ||
            category == SettingsCategory.CLOCK ||
            category == SettingsCategory.APPEARANCE
        ) {
            val preview = SettingsRows.preview(context, controller)
            val dm = resources.displayMetrics
            val maxW = minOf((dm.widthPixels * 0.90f).toInt(), Ui.dp(context, 520f))
            addView(preview, LayoutParams(maxW, LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = Ui.dp(context, 10f)
                bottomMargin = Ui.dp(context, 4f)
            })
        }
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
        paged.onPagesChanged = { pages ->
            pageCount = pages
            val page = controller.state.settingsPage.coerceIn(0, (pages - 1).coerceAtLeast(0))
            paged.page = page
            pageBar.setPages(pages, page)
        }
        addView(paged, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        pageBar.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(context, 24f))
        pageBar.onPage = { controller.setSettingsPage(it) }
        addView(pageBar)
        paged.setRows(buildRows())
        paged.page = controller.state.settingsPage
        pageBar.setPages(1, 0)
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
        header.addView(Ui.label(context, title(), 18f * scale, Ui.INK, Typeface.create("serif", Typeface.BOLD)))
        return header
    }

    private fun title(): String = when (category) {
        SettingsCategory.HOME -> "主页"
        SettingsCategory.CLOCK -> "时钟"
        SettingsCategory.APPEARANCE -> "外观"
        SettingsCategory.APPS -> "应用与图标"
        SettingsCategory.SYSTEM -> "系统"
    }

    private fun buildRows(): List<android.view.View> {
        val config = controller.config()
        val rows = ArrayList<android.view.View>()
        when (category) {
            SettingsCategory.HOME -> {
                val textMode = config.homeLayout == HomeLayout.TEXT
                rows.add(SettingsRows.grid(
                    SettingsRows.choice(
                        context, "主页样式",
                        listOf("图标", "文字"),
                        if (config.homeLayout == HomeLayout.ICON) 0 else 1,
                        scale
                    ) { index ->
                        controller.updateConfig {
                            it.copy(homeLayout = if (index == 0) HomeLayout.ICON else HomeLayout.TEXT)
                        }
                    },
                    SettingsRows.choice(
                        context, "密度",
                        listOf("舒适", "标准", "紧凑"),
                        when (config.density) {
                            Density.COMFORT -> 0
                            Density.STANDARD -> 1
                            Density.COMPACT -> 2
                        },
                        scale
                    ) { index ->
                        controller.updateConfig {
                            it.copy(
                                density = when (index) {
                                    0 -> Density.COMFORT
                                    1 -> Density.STANDARD
                                    else -> Density.COMPACT
                                }
                            )
                        }
                    }
                ))
                rows.add(SettingsRows.grid(
                    SettingsRows.toggle(context, "网格 / 分割线", config.gridLines, scale) { on ->
                        controller.updateConfig { it.copy(gridLines = on) }
                    },
                    SettingsRows.choice(
                        context, "排序",
                        listOf("固定优先", "使用频率", "名称"),
                        when (config.sort) {
                            AppSort.PINNED -> 0
                            AppSort.USAGE -> 1
                            AppSort.NAME -> 2
                        },
                        scale
                    ) { index ->
                        controller.updateConfig {
                            it.copy(
                                sort = when (index) {
                                    0 -> AppSort.PINNED
                                    1 -> AppSort.USAGE
                                    else -> AppSort.NAME
                                }
                            )
                        }
                    }
                ))
                if (textMode) {
                    rows.add(SettingsRows.grid(
                        SettingsRows.choice(
                            context, "文字大小",
                            listOf("小", "标准", "大", "特大"),
                            when (config.textHomeSize) {
                                TextScale.S -> 0
                                TextScale.M -> 1
                                TextScale.L -> 2
                                TextScale.XL -> 3
                            },
                            scale
                        ) { index ->
                            controller.updateConfig {
                                it.copy(textHomeSize = when (index) {
                                    0 -> TextScale.S
                                    1 -> TextScale.M
                                    2 -> TextScale.L
                                    else -> TextScale.XL
                                })
                            }
                        },
                        SettingsRows.choice(
                            context, "文字对齐",
                            listOf("左", "中", "右"),
                            when (config.textAlign) {
                                Align.START -> 0
                                Align.CENTER -> 1
                                Align.END -> 2
                            },
                            scale
                        ) { index ->
                            controller.updateConfig {
                                it.copy(textAlign = when (index) {
                                    0 -> Align.START
                                    1 -> Align.CENTER
                                    else -> Align.END
                                })
                            }
                        }
                    ))
                    val textPos = LayoutAnchor.effectivePercent(
                        context, resources.displayMetrics.widthPixels,
                        config.textAlign, config.textPositionPercent
                    )
                    rows.add(SettingsRows.position(context, "文字位置", textPos, scale) { value ->
                        controller.updateConfig { it.copy(textPositionPercent = value) }
                    })
                }
                rows.add(SettingsRows.grid(
                    SettingsRows.toggle(context, "底部标语", config.sloganOn, scale) { on ->
                        controller.updateConfig { it.copy(sloganOn = on) }
                    },
                    SettingsRows.action(context, "标语文字", "编辑", scale) {
                        controller.showTextInput("底部标语", config.slogan) { value ->
                            controller.updateConfig { it.copy(slogan = value) }
                        }
                    }
                ))
            }
            SettingsCategory.CLOCK -> {
                rows.add(SettingsRows.action(
                    context, "时钟样式", ClockStyles.label(config.clockStyle), scale
                ) {
                    controller.navigate(Screen.ClockGallery)
                })
                rows.add(SettingsRows.grid(
                    SettingsRows.choice(
                        context, "大小",
                        listOf("小", "标准", "大"),
                        when (config.clockSize) {
                            ClockSize.S -> 0
                            ClockSize.M -> 1
                            ClockSize.L -> 2
                        },
                        scale
                    ) { index ->
                        controller.updateConfig {
                            it.copy(clockSize = when (index) {
                                0 -> ClockSize.S
                                1 -> ClockSize.M
                                else -> ClockSize.L
                            })
                        }
                    },
                    SettingsRows.choice(
                        context, "上下位置",
                        listOf("上", "中", "下"),
                        when (config.clockPosition) {
                            ClockPosition.TOP -> 0
                            ClockPosition.MIDDLE -> 1
                            ClockPosition.BOTTOM -> 2
                        },
                        scale
                    ) { index ->
                        controller.updateConfig {
                            it.copy(clockPosition = when (index) {
                                0 -> ClockPosition.TOP
                                1 -> ClockPosition.MIDDLE
                                else -> ClockPosition.BOTTOM
                            })
                        }
                    }
                ))
                rows.add(SettingsRows.grid(
                    SettingsRows.choice(
                        context, "对齐",
                        listOf("左", "中", "右"),
                        when (config.clockAlign) {
                            Align.START -> 0
                            Align.CENTER -> 1
                            Align.END -> 2
                        },
                        scale
                    ) { index ->
                        controller.updateConfig {
                            it.copy(clockAlign = when (index) {
                                0 -> Align.START
                                1 -> Align.CENTER
                                else -> Align.END
                            })
                        }
                    },
                    SettingsRows.toggle(context, "显示日期", config.showDate, scale) { on ->
                        controller.updateConfig { it.copy(showDate = on) }
                    }
                ))
                val pos = LayoutAnchor.effectivePercent(
                    context, resources.displayMetrics.widthPixels,
                    config.clockAlign, config.clockPositionPercent
                )
                rows.add(SettingsRows.position(context, "位置", pos, scale) { value ->
                    controller.updateConfig { it.copy(clockPositionPercent = value) }
                })
            }
            SettingsCategory.APPEARANCE -> {
                val editingLandscape = controller.wallpaperEditingLandscape
                val active = controller.activeWallpaperSlot()
                val other = WallpaperSlots.raw(config, !editingLandscape)
                rows.add(SettingsRows.choice(
                    context, "壁纸方向", listOf("竖屏壁纸", "横屏壁纸"),
                    if (editingLandscape) 1 else 0, scale
                ) { index ->
                    controller.setWallpaperOrientation(index == 1)
                })
                val wallpaperRow = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(0, Ui.dp(context, 7f), 0, Ui.dp(context, 7f))
                }
                wallpaperRow.addView(Ui.label(
                    context, if (editingLandscape) "壁纸 · 横屏" else "壁纸 · 竖屏",
                    10f * scale, Ui.MUTED
                ))
                val optionRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
                val options = listOf(
                    WallpaperKind.PAPER to "纸白",
                    WallpaperKind.DOTS to "点阵",
                    WallpaperKind.IMAGE to "图片"
                )
                options.forEachIndexed { index, pair ->
                    val option = WallpaperOptionView(context)
                    option.bind(
                        pair.first, pair.second, active.kind == pair.first,
                        if (pair.first == WallpaperKind.IMAGE) active.path else ""
                    ) {
                        if (pair.first == WallpaperKind.IMAGE) {
                            if (active.kind == WallpaperKind.IMAGE || active.path.isBlank()) {
                                controller.openWallpaperPicker(Screen.Settings(SettingsCategory.APPEARANCE))
                            } else {
                                controller.setActiveWallpaperKind(WallpaperKind.IMAGE)
                            }
                        } else {
                            controller.setActiveWallpaperKind(pair.first)
                        }
                    }
                    optionRow.addView(option, LinearLayout.LayoutParams(0, Ui.dp(context, 88f), 1f).apply {
                        if (index > 0) leftMargin = Ui.dp(context, 6f)
                    })
                }
                wallpaperRow.addView(optionRow, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(context, 88f)
                ).apply { topMargin = Ui.dp(context, 5f) })
                if (!WallpaperSlots.isSet(active) && WallpaperSlots.isSet(other)) {
                    wallpaperRow.addView(Ui.label(context,
                        "另一方向已设置壁纸；此方向为纸白时会沿用该壁纸。",
                        9f * scale, Ui.MUTED).apply {
                        setPadding(0, Ui.dp(context, 5f), 0, 0)
                    })
                }
                wallpaperRow.addView(android.view.View(context).apply { setBackgroundColor(Ui.HAIRLINE) },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1).apply {
                        topMargin = Ui.dp(context, 7f)
                    })
                rows.add(wallpaperRow)

                rows.add(SettingsRows.grid(
                    SettingsRows.choice(
                        context, "淡化",
                        listOf("关", "轻", "中", "重"),
                        when (config.dim) {
                            Dim.NONE -> 0
                            Dim.LIGHT -> 1
                            Dim.MEDIUM -> 2
                            Dim.STRONG -> 3
                        },
                        scale
                    ) { index ->
                        controller.updateConfig {
                            it.copy(dim = when (index) {
                                0 -> Dim.NONE
                                1 -> Dim.LIGHT
                                2 -> Dim.MEDIUM
                                else -> Dim.STRONG
                            })
                        }
                    },
                    SettingsRows.choice(
                        context, "字体粗细",
                        listOf("原样", "加粗", "加重"),
                        when (config.fontWeight) {
                            ink.paper.core.FontWeight.NORMAL -> 0
                            ink.paper.core.FontWeight.BOLD -> 1
                            ink.paper.core.FontWeight.HEAVY -> 2
                        },
                        scale
                    ) { index ->
                        controller.updateConfig {
                            it.copy(fontWeight = when (index) {
                                0 -> ink.paper.core.FontWeight.NORMAL
                                1 -> ink.paper.core.FontWeight.BOLD
                                else -> ink.paper.core.FontWeight.HEAVY
                            })
                        }
                    }
                ))
                rows.add(SettingsRows.grid(
                    SettingsRows.choice(
                        context, "字号",
                        listOf("小", "标准", "大", "特大"),
                        when (config.textScale) {
                            TextScale.S -> 0
                            TextScale.M -> 1
                            TextScale.L -> 2
                            TextScale.XL -> 3
                        },
                        scale
                    ) { index ->
                        controller.updateConfig {
                            it.copy(textScale = when (index) {
                                0 -> TextScale.S
                                1 -> TextScale.M
                                2 -> TextScale.L
                                else -> TextScale.XL
                            })
                        }
                    },
                    SettingsRows.toggle(context, "隐藏状态栏与导航栏", config.hideBars, scale) { on ->
                        controller.updateConfig { it.copy(hideBars = on) }
                    }
                ))
                rows.add(SettingsRows.action(
                    context, "字体",
                    config.fontName.ifBlank { "系统" },
                    scale
                ) { controller.navigate(Screen.FontPicker) })
            }
            SettingsCategory.APPS -> {
                rows.add(SettingsRows.grid(
                    SettingsRows.choice(
                        context, "图标风格",
                        listOf("系统", "线条"),
                        if (config.iconStyle == IconStyle.LINE) 1 else 0,
                        scale
                    ) { index ->
                        controller.updateConfig {
                            it.copy(iconStyle = if (index == 1) IconStyle.LINE else IconStyle.SYSTEM)
                        }
                    },
                    SettingsRows.choice(
                        context, "排序",
                        listOf("固定优先", "使用频率", "名称"),
                        when (config.sort) {
                            AppSort.PINNED -> 0
                            AppSort.USAGE -> 1
                            AppSort.NAME -> 2
                        },
                        scale
                    ) { index ->
                        controller.updateConfig {
                            it.copy(
                                sort = when (index) {
                                    0 -> AppSort.PINNED
                                    1 -> AppSort.USAGE
                                    else -> AppSort.NAME
                                }
                            )
                        }
                    }
                ))
                val packs = controller.icons.findIconPacks(context.packageManager)
                val packLabels = ArrayList<String>()
                packLabels.add("默认")
                packs.forEach { packLabels.add(it.label) }
                val selectedPack = if (config.iconPack.isBlank()) 0
                else packs.indexOfFirst { it.packageName == config.iconPack }.let { if (it >= 0) it + 1 else 0 }
                rows.add(SettingsRows.choice(context, "图标包", packLabels, selectedPack, scale) { index ->
                    val chosen = if (index <= 0) "" else packs.getOrNull(index - 1)?.packageName ?: ""
                    controller.updateConfig { it.copy(iconPack = chosen) }
                })
                rows.add(SettingsRows.action(context, "隐藏应用", "${controller.appData.hidden().size} 个", scale) {
                    controller.navigate(Screen.Apps)
                    controller.beginManage()
                })
            }
            SettingsCategory.SYSTEM -> {
                rows.add(SettingsRows.action(context, "WiFi传输", "打开", scale) {
                    controller.navigate(Screen.Transfer)
                })
                rows.add(SettingsRows.action(context, "锁屏", "立即锁定", scale) {
                    controller.lockScreen()
                })
                rows.add(SettingsRows.action(context, "使用说明", "阅读", scale) {
                    controller.navigate(Screen.Help)
                })
                rows.add(SettingsRows.action(context, "关于", "版本与许可", scale) {
                    controller.navigate(Screen.About)
                })
                rows.add(SettingsRows.action(context, "备份设置", "导出 .ipbk", scale) {
                    controller.showBackupOptions()
                })
                rows.add(SettingsRows.action(context, "恢复设置", "导入 .ipbk", scale) {
                    controller.importBackup()
                })
                rows.add(SettingsRows.action(context, "恢复默认", "", scale, danger = true) {
                    controller.showSheet(Sheet.ConfirmReset)
                })
            }
        }
        return rows
    }

    override fun onTick() {}
}
