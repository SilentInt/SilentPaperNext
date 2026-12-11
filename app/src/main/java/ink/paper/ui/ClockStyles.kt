package ink.paper.ui

import ink.paper.core.ClockStyle

object ClockStyles {
    data class Item(val style: ClockStyle, val label: String)

    val all = listOf(
        Item(ClockStyle.SIGNATURE, "分栏"),
        Item(ClockStyle.COLON, "冒号"),
        Item(ClockStyle.STACKED, "堆叠"),
        Item(ClockStyle.SEGMENT, "数码管"),
        Item(ClockStyle.PILL, "胶囊"),
        Item(ClockStyle.FLIP, "翻页"),
        Item(ClockStyle.ROUND, "圆环"),
        Item(ClockStyle.VSPLIT, "竖线"),
        Item(ClockStyle.HORIZONTAL, "横排"),
        Item(ClockStyle.OUTLINE, "线框"),
        Item(ClockStyle.ANALOG, "表盘"),
        Item(ClockStyle.MATRIX, "点阵")
    )

    fun label(style: ClockStyle): String =
        all.firstOrNull { it.style == style }?.label ?: "分栏"
}
