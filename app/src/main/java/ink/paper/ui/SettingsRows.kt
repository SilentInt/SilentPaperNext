package ink.paper.ui

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import ink.paper.util.Ui

object SettingsRows {

    fun choice(
        context: Context,
        label: String,
        options: List<String>,
        selected: Int,
        scale: Float,
        onSelect: (Int) -> Unit
    ): View {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, Ui.dp(context, 7f), 0, Ui.dp(context, 7f))
        }
        row.addView(Ui.label(context, label, 10f * scale, Ui.MUTED))
        val chips = ChipRowView(context).apply {
            textSizeSp = 11f * scale
            setOptions(options, selected)
            this.onSelect = onSelect
        }
        row.addView(chips, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = Ui.dp(context, 6f) })
        row.addView(bottomLine(context), LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 1
        ).apply { topMargin = Ui.dp(context, 7f) })
        return row
    }

    fun toggle(
        context: Context,
        label: String,
        checked: Boolean,
        scale: Float,
        onChange: (Boolean) -> Unit
    ): View = choice(
        context, label, listOf("开", "关"), if (checked) 0 else 1, scale
    ) { index -> onChange(index == 0) }

    fun action(
        context: Context,
        label: String,
        trailing: String = "›",
        scale: Float,
        danger: Boolean = false,
        onClick: () -> Unit
    ): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true
            setOnClickListener { onClick() }
        }
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, Ui.dp(context, 9f), 0, Ui.dp(context, 9f))
            minimumHeight = Ui.dp(context, 44f)
        }
        val title = Ui.label(context, label, 13f * scale, Ui.INK)
        if (danger) title.typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
        row.addView(title, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(Ui.label(context, trailing, 12f * scale, Ui.MUTED,
            gravity = Gravity.CENTER_VERTICAL or Gravity.END))
        root.addView(row, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        root.addView(bottomLine(context), LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 1
        ))
        return root
    }


    fun position(
        context: Context,
        label: String,
        value: Int,
        scale: Float,
        onChange: (Int) -> Unit
    ): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, Ui.dp(context, 7f), 0, Ui.dp(context, 7f))
        }
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(Ui.label(context, label, 10f * scale, Ui.MUTED),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val valueText = Ui.label(context, "${value.coerceIn(0, 100)}%", 11f * scale, Ui.INK,
            gravity = Gravity.CENTER_VERTICAL or Gravity.END)
        header.addView(valueText)
        root.addView(header)

        val controls = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val minus = stepChip(context, "−", scale)
        val plus = stepChip(context, "+", scale)
        val seek = android.widget.SeekBar(context).apply {
            max = 100
            progress = value.coerceIn(0, 100)
            if (android.os.Build.VERSION.SDK_INT >= 21) {
                progressTintList = android.content.res.ColorStateList.valueOf(Ui.INK)
                thumbTintList = android.content.res.ColorStateList.valueOf(Ui.INK)
                progressBackgroundTintList = android.content.res.ColorStateList.valueOf(Ui.HAIRLINE)
            }
            setPadding(0, 0, 0, 0)
        }
        seek.setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: android.widget.SeekBar, progress: Int, fromUser: Boolean) {
                valueText.text = "$progress%"
            }
            override fun onStartTrackingTouch(bar: android.widget.SeekBar) {}
            override fun onStopTrackingTouch(bar: android.widget.SeekBar) {
                onChange(bar.progress)
            }
        })
        minus.setOnClickListener { onChange((seek.progress - 5).coerceIn(0, 100)) }
        plus.setOnClickListener { onChange((seek.progress + 5).coerceIn(0, 100)) }
        controls.addView(minus, LinearLayout.LayoutParams(Ui.dp(context, 36f), Ui.dp(context, 30f)))
        controls.addView(seek, LinearLayout.LayoutParams(0, Ui.dp(context, 40f), 1f).apply {
            leftMargin = Ui.dp(context, 10f)
            rightMargin = Ui.dp(context, 10f)
        })
        controls.addView(plus, LinearLayout.LayoutParams(Ui.dp(context, 36f), Ui.dp(context, 30f)))
        root.addView(controls, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(context, 44f)
        ).apply { topMargin = Ui.dp(context, 2f) })
        root.addView(View(context).apply { setBackgroundColor(Ui.HAIRLINE) },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1))
        return root
    }

    private fun stepChip(context: Context, text: String, scale: Float): TextView =
        Ui.label(context, text, 18f * scale, Ui.INK, gravity = Gravity.CENTER).apply {
            background = Ui.capsule(context, selected = false)
            minimumHeight = Ui.dp(context, 30f)
        }

    fun grid(vararg cells: View): View {
        val row = LinearLayout(cells.first().context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.TOP
        }
        cells.forEachIndexed { index, cell ->
            row.addView(cell, LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            ).apply {
                if (index > 0) leftMargin = Ui.dp(cell.context, 10f)
            })
        }
        return row
    }

    fun preview(context: Context, controller: ink.paper.LauncherController): View =
        DualPreviewView(context, controller)

    fun textLine(context: Context, text: String, scale: Float, sizeSp: Float = 13f): TextView =
        Ui.label(context, text, sizeSp * scale, Ui.INK).apply {
            setPadding(0, Ui.dp(context, 5f), 0, Ui.dp(context, 7f))
            setLineSpacing(Ui.dp(context, 3f).toFloat(), 1.15f)
        }

    private fun bottomLine(context: Context): View = View(context).apply {
        setBackgroundColor(Ui.HAIRLINE)
    }
}
