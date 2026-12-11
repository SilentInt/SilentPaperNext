package ink.paper.ui

import android.content.Context
import android.graphics.Typeface
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.Space
import android.widget.TextView
import ink.paper.core.AppEntry
import ink.paper.util.Ui

/** Single-column, paginated app-name page. Never scrolls. */
class TextHomePageView(context: Context) : LinearLayout(context) {

    init {
        orientation = VERTICAL
        setPadding(Ui.dp(context, 16f), Ui.dp(context, 4f), Ui.dp(context, 16f), 0)
    }

    fun setEntries(
        entries: List<AppEntry>,
        lineHeightPx: Int,
        textSizeSp: Float,
        typeface: Typeface,
        alignment: ink.paper.core.Align,
        weight: ink.paper.core.FontWeight,
        showDividers: Boolean,
        onClick: (AppEntry) -> Unit,
        onLongClick: (AppEntry) -> Unit
    ) {
        removeAllViews()
        val gravity = when (alignment) {
            ink.paper.core.Align.START -> Gravity.CENTER_VERTICAL or Gravity.START
            ink.paper.core.Align.CENTER -> Gravity.CENTER
            ink.paper.core.Align.END -> Gravity.CENTER_VERTICAL or Gravity.END
        }
        for (entry in entries) {
            val tv = TextView(context).apply {
                text = entry.label
                this.gravity = gravity
                includeFontPadding = false
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(Ui.INK)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp)
                this.typeface = typeface
                ink.paper.util.Typography.apply(this, context, weight)
                isClickable = true
                setOnClickListener { onClick(entry) }
                setOnLongClickListener {
                    onLongClick(entry)
                    true
                }
            }
            addView(tv, LayoutParams(LayoutParams.MATCH_PARENT, lineHeightPx))
            if (showDividers) {
                addView(View(context).apply { setBackgroundColor(Ui.HAIRLINE) },
                    LayoutParams(LayoutParams.MATCH_PARENT, 1))
            }
        }
        addView(Space(context), LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
    }
}
