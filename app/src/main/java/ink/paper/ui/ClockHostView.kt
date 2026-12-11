package ink.paper.ui

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import ink.paper.core.Align
import ink.paper.core.ClockMetrics
import ink.paper.core.ClockPosition
import ink.paper.core.ClockStyle
import ink.paper.core.LauncherConfig
import ink.paper.util.BatteryState
import ink.paper.util.NetworkState
import ink.paper.util.Ui
import kotlin.math.min

/** Clock + date + status strip. Only the active style is laid out and updated. */
class ClockHostView(context: Context) : LinearLayout(context) {

    private val styleHost = FrameLayout(context)
    private val block = LinearLayout(context).apply {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
    }

    private val signature = LinearLayout(context)
    private val signatureBox = LinearLayout(context)
    private val signatureDate = Ui.label(context, "", 10f, Ui.MUTED, gravity = Gravity.CENTER)
    private val signatureHour = Ui.label(context, "09", 46f, Ui.INK)
    private val signatureMinute = Ui.label(context, "41", 46f, Ui.INK)
    private val signatureSep = View(context).apply { setBackgroundColor(Ui.INK) }

    private val colonRow = LinearLayout(context)
    private val colonHour = Ui.label(context, "09", 46f, Ui.INK)
    private val colonMinute = Ui.label(context, "41", 46f, Ui.INK)
    private val colonSep = Ui.label(context, ":", 46f, Ui.INK, gravity = Gravity.CENTER)

    private val stacked = LinearLayout(context)
    private val stackedHour = Ui.label(context, "09", 34f, Ui.INK)
    private val stackedMinute = Ui.label(context, "41", 34f, Ui.INK)

    private val segment = SevenSegmentClockView(context)
    private val pill = LinearLayout(context)
    private val pillHour = Ui.label(context, "09", 46f, Ui.PAPER)
    private val pillMinute = Ui.label(context, "41", 46f, Ui.PAPER)
    private val pillSep = Ui.label(context, ":", 46f, Ui.PAPER, gravity = Gravity.CENTER)
    private val flip = FlipClockView(context)
    private val round = RoundClockView(context)

    private val vsplit = LinearLayout(context)
    private val vsplitHour = Ui.label(context, "09", 46f, Ui.INK, gravity = Gravity.END)
    private val vsplitMinute = Ui.label(context, "41", 46f, Ui.INK)
    private val vsplitDate = Ui.label(context, "", 12f, Ui.INK, gravity = Gravity.END)
    private val vsplitBatt = Ui.label(context, "", 12f, Ui.INK)
    private val vsplitSep = View(context).apply { setBackgroundColor(Ui.INK) }

    private val horizontal = LinearLayout(context)
    private val horizontalTime = Ui.label(context, "09:41", 30f, Ui.INK)
    private val horizontalDate = Ui.label(context, "", 10f, Ui.MUTED)

    private val outline = LinearLayout(context)
    private val outlineHour = Ui.label(context, "09", 46f, Ui.INK)
    private val outlineMinute = Ui.label(context, "41", 46f, Ui.INK)
    private val outlineSep = Ui.label(context, ":", 46f, Ui.INK, gravity = Gravity.CENTER)

    private val analog = AnalogClockView(context)
    private val matrix = MatrixClockView(context)
    private val dateBelow = Ui.label(context, "", 10f, Ui.MUTED, gravity = Gravity.CENTER)
    val status = StatusStripView(context)

    private var anchorPercent = 50

    private var hh = "09"
    private var mm = "41"
    private var date = ""
    private var batteryPercent = -1
    private var onClockClick: (() -> Unit)? = null

    private val allStyles: List<View> = listOf(
        signatureBox, colonRow, stacked, segment, pill, flip, round,
        vsplit, horizontal, outline, analog, matrix
    )

    init {
        orientation = VERTICAL

        signature.orientation = HORIZONTAL
        signature.gravity = Gravity.CENTER_VERTICAL
        signature.addView(signatureHour)
        signature.addView(signatureSep, LayoutParams(Ui.dp(context, 2f), Ui.dp(context, 34f)).apply {
            leftMargin = Ui.dp(context, 12f)
            rightMargin = Ui.dp(context, 12f)
        })
        signature.addView(signatureMinute)
        signatureBox.orientation = VERTICAL
        signatureBox.gravity = Gravity.CENTER_HORIZONTAL
        signatureBox.addView(signatureDate)
        signatureBox.addView(signature)

        colonRow.orientation = HORIZONTAL
        colonRow.gravity = Gravity.CENTER_VERTICAL
        colonRow.addView(colonHour)
        colonSep.setPadding(Ui.dp(context, 6f), 0, Ui.dp(context, 6f), 0)
        colonRow.addView(colonSep)
        colonRow.addView(colonMinute)

        stacked.orientation = VERTICAL
        stacked.addView(stackedHour)
        stacked.addView(stackedMinute)

        pill.orientation = HORIZONTAL
        pill.gravity = Gravity.CENTER_VERTICAL
        pill.addView(pillHour)
        pillSep.setPadding(Ui.dp(context, 6f), 0, Ui.dp(context, 6f), 0)
        pill.addView(pillSep)
        pill.addView(pillMinute)

        vsplit.orientation = HORIZONTAL
        vsplit.gravity = Gravity.CENTER_VERTICAL
        val left = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.END
            addView(vsplitHour)
            addView(vsplitDate)
        }
        val right = LinearLayout(context).apply {
            orientation = VERTICAL
            addView(vsplitMinute)
            addView(vsplitBatt)
        }
        vsplit.addView(left)
        vsplit.addView(vsplitSep, LayoutParams(Ui.dp(context, 2f), Ui.dp(context, 44f)).apply {
            leftMargin = Ui.dp(context, 12f)
            rightMargin = Ui.dp(context, 12f)
        })
        vsplit.addView(right)

        horizontal.orientation = HORIZONTAL
        horizontal.gravity = Gravity.CENTER_VERTICAL
        horizontal.addView(horizontalTime)
        horizontal.addView(horizontalDate, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            leftMargin = Ui.dp(context, 10f)
        })

        outline.orientation = HORIZONTAL
        outline.gravity = Gravity.CENTER_VERTICAL
        outline.addView(outlineHour)
        outlineSep.setPadding(Ui.dp(context, 6f), 0, Ui.dp(context, 6f), 0)
        outline.addView(outlineSep)
        outline.addView(outlineMinute)

        styleHost.addView(signatureBox)
        styleHost.addView(colonRow)
        styleHost.addView(stacked)
        styleHost.addView(segment)
        styleHost.addView(pill)
        styleHost.addView(flip)
        styleHost.addView(round)
        styleHost.addView(vsplit)
        styleHost.addView(horizontal)
        styleHost.addView(outline)
        styleHost.addView(analog)
        styleHost.addView(matrix)
        for (v in allStyles) v.visibility = View.GONE
        signatureBox.visibility = View.VISIBLE
        block.addView(styleHost)
        block.addView(dateBelow, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = Ui.dp(context, 5f)
        })
        block.addView(status, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = Ui.dp(context, 5f)
        })
        addView(block, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        styleHost.isClickable = false
    }

    fun setAnchorPercent(percent: Int) {
        anchorPercent = percent.coerceIn(0, 100)
        requestLayout()
        invalidate()
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        block.translationX = width * anchorPercent / 100f - width / 2f
    }

    fun setOnClockClickListener(listener: () -> Unit) {
        onClockClick = listener
        styleHost.setOnClickListener { listener() }
        for (v in allStyles) v.setOnClickListener { listener() }
    }

    fun apply(
        config: LauncherConfig,
        metrics: ClockMetrics,
        maxWidthPx: Int,
        typeface: Typeface,
        scale: Float
    ) {
        val style = config.clockStyle
        val density = resources.displayMetrics.density.coerceAtLeast(1f)
        val timePx = metrics.timeSizeSp * density
        val align = config.clockAlign
        val hAlign = when (align) {
            Align.START -> Gravity.START
            Align.CENTER -> Gravity.CENTER_HORIZONTAL
            Align.END -> Gravity.END
        }
        val vAlign = when (config.clockPosition) {
            ClockPosition.TOP -> Gravity.TOP
            ClockPosition.MIDDLE -> Gravity.CENTER_VERTICAL
            ClockPosition.BOTTOM -> Gravity.BOTTOM
        }
        // Position moves the whole clock block's centre line; align is internal.
        gravity = Gravity.CENTER_HORIZONTAL or vAlign
        block.gravity = hAlign
        status.setAlignment(align)
        status.applyScale(scale)

        for (v in allStyles) v.visibility = View.GONE
        val styleView: View = when (style) {
            ClockStyle.SIGNATURE -> signatureBox
            ClockStyle.COLON -> colonRow
            ClockStyle.STACKED -> stacked
            ClockStyle.SEGMENT -> segment
            ClockStyle.PILL -> pill
            ClockStyle.FLIP -> flip
            ClockStyle.ROUND -> round
            ClockStyle.VSPLIT -> vsplit
            ClockStyle.HORIZONTAL -> horizontal
            ClockStyle.OUTLINE -> outline
            ClockStyle.ANALOG -> analog
            ClockStyle.MATRIX -> matrix
        }
        styleView.visibility = View.VISIBLE

        val sizeSp = metrics.timeSizeSp
        configureTextMetrics(sizeSp, typeface, hAlign, metrics.dateSizeSp)
        configureSeparatorsAndBackgrounds(sizeSp, density, timePx)
        configureDatesAndLayouts(style, metrics.dateSizeSp, typeface, hAlign, config.showDate)
        configureCustomSizes(style, timePx, maxWidthPx)
        styleHost.layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            gravity = hAlign
        }
        renderTime()
        requestLayout()
        invalidate()
    }

    private fun configureTextMetrics(
        sizeSp: Float,
        typeface: Typeface,
        hAlign: Int,
        dateSizeSp: Float
    ) {
        setTimeSize(signatureHour, signatureMinute, sizeSp, typeface, Ui.INK)
        setTimeSize(colonHour, colonMinute, sizeSp, typeface, Ui.INK)
        colonSep.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        colonSep.typeface = typeface
        colonSep.setTextColor(Ui.INK)
        setTimeSize(stackedHour, stackedMinute, sizeSp * 0.78f, typeface, Ui.INK)
        stackedHour.gravity = hAlign
        stackedMinute.gravity = hAlign
        setTimeSize(pillHour, pillMinute, sizeSp, typeface, Ui.PAPER)
        pillSep.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        pillSep.typeface = typeface
        pillSep.setTextColor(Ui.PAPER)
        setTimeSize(outlineHour, outlineMinute, sizeSp, typeface, Ui.INK)
        outlineSep.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        outlineSep.typeface = typeface
        outlineSep.setTextColor(Ui.INK)
        setTimeSize(vsplitHour, vsplitMinute, sizeSp * 0.9f, typeface, Ui.INK)
        vsplitDate.setTextSize(TypedValue.COMPLEX_UNIT_SP, dateSizeSp)
        vsplitBatt.setTextSize(TypedValue.COMPLEX_UNIT_SP, dateSizeSp)
        vsplitHour.gravity = hAlign
        vsplitMinute.gravity = hAlign
        vsplitDate.gravity = hAlign
        vsplitBatt.gravity = hAlign
        (vsplit.getChildAt(0) as? LinearLayout)?.let { column ->
            column.gravity = hAlign
            column.layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
            for (i in 0 until column.childCount) {
                column.getChildAt(i).layoutParams =
                    LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { gravity = hAlign }
            }
        }
        (vsplit.getChildAt(2) as? LinearLayout)?.let { column ->
            column.gravity = hAlign
            column.layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
            for (i in 0 until column.childCount) {
                column.getChildAt(i).layoutParams =
                    LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { gravity = hAlign }
            }
        }
        vsplitDate.typeface = typeface
        vsplitBatt.typeface = typeface
        vsplitDate.setTextColor(Ui.INK)
        vsplitBatt.setTextColor(Ui.INK)
        horizontalTime.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp * 0.68f)
        horizontalDate.setTextSize(TypedValue.COMPLEX_UNIT_SP, dateSizeSp)
        horizontalTime.typeface = typeface
        horizontalDate.typeface = typeface
        horizontalTime.setTextColor(Ui.INK)
        horizontalDate.setTextColor(Ui.MUTED)
        flip.setTypeface(typeface)
        round.setTypeface(typeface)
    }

    private fun configureSeparatorsAndBackgrounds(sizeSp: Float, density: Float, timePx: Float) {
        val sepHeight = (sizeSp * density * 0.82f).toInt().coerceAtLeast(Ui.dp(context, 12f))
        signatureSep.layoutParams = LayoutParams(Ui.dp(context, 2f), sepHeight).apply {
            leftMargin = Ui.dp(context, 12f)
            rightMargin = Ui.dp(context, 12f)
        }
        vsplitSep.layoutParams = LayoutParams(Ui.dp(context, 2f), (sepHeight * 1.2f).toInt()).apply {
            leftMargin = Ui.dp(context, 12f)
            rightMargin = Ui.dp(context, 12f)
        }
        pill.background = GradientDrawable().apply {
            setColor(Ui.INK)
            cornerRadius = Ui.dp(context, 999f).toFloat()
        }
        val hp = (timePx * 0.22f).toInt().coerceAtLeast(Ui.dp(context, 10f))
        val vp = (timePx * 0.08f).toInt().coerceAtLeast(Ui.dp(context, 2f))
        pill.setPadding(hp, vp, hp, vp)
        outline.background = GradientDrawable().apply {
            setColor(Ui.PAPER)
            setStroke(Ui.dp(context, 2f), Ui.INK)
            cornerRadius = Ui.dp(context, 8f).toFloat()
        }
        outline.setPadding(Ui.dp(context, 16f), Ui.dp(context, 4f), Ui.dp(context, 16f), Ui.dp(context, 4f))
    }

    private fun configureDatesAndLayouts(
        style: ClockStyle,
        dateSizeSp: Float,
        typeface: Typeface,
        hAlign: Int,
        showDate: Boolean
    ) {
        signatureDate.visibility = if (showDate) View.VISIBLE else View.GONE
        signatureDate.setTextSize(TypedValue.COMPLEX_UNIT_SP, dateSizeSp)
        signatureDate.typeface = typeface
        horizontalDate.visibility = if (showDate) View.VISIBLE else View.GONE
        vsplitDate.visibility = if (showDate) View.VISIBLE else View.GONE
        val belowDate = showDate && style != ClockStyle.SIGNATURE &&
            style != ClockStyle.HORIZONTAL && style != ClockStyle.VSPLIT
        dateBelow.visibility = if (belowDate) View.VISIBLE else View.GONE
        dateBelow.setTextSize(TypedValue.COMPLEX_UNIT_SP, dateSizeSp)
        dateBelow.typeface = typeface
        dateBelow.setTextColor(Ui.MUTED)
        dateBelow.gravity = hAlign
        signatureDate.gravity = hAlign
        signatureDate.layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
        signature.layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
        signature.gravity = hAlign
        signatureBox.layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply { gravity = hAlign }
        colonRow.layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply { gravity = hAlign }
        colonRow.gravity = hAlign
        stacked.layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply { gravity = hAlign }
        stacked.gravity = hAlign
        stackedHour.layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            gravity = hAlign
        }
        stackedMinute.layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            gravity = hAlign
        }
        for (v in listOf(pill, outline, vsplit, horizontal, flip, round, analog, matrix, segment)) {
            val lp = v.layoutParams as? FrameLayout.LayoutParams
                ?: FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT)
            lp.width = FrameLayout.LayoutParams.WRAP_CONTENT
            lp.height = FrameLayout.LayoutParams.WRAP_CONTENT
            lp.gravity = hAlign
            v.layoutParams = lp
        }
    }

    private fun configureCustomSizes(style: ClockStyle, timePx: Float, maxWidthPx: Int) {
        when (style) {
            ClockStyle.FLIP -> flip.sizePx = min(timePx, maxWidthPx / 4.7f)
            ClockStyle.ROUND -> round.sizePx = min(timePx * 0.50f, maxWidthPx / 4.2f)
            ClockStyle.ANALOG -> analog.sizePx = min(timePx * 0.52f, maxWidthPx / 4.2f)
            ClockStyle.MATRIX -> matrix.sizePx = min(timePx * 0.55f, maxWidthPx / 7.4f)
            ClockStyle.SEGMENT -> segment.digitHeight = min(timePx, maxWidthPx / 2.85f)
            else -> {}
        }
    }

    private fun setTimeSize(a: TextView, b: TextView, sp: Float, tf: Typeface, color: Int) {
        a.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        a.typeface = tf
        b.typeface = tf
        a.setTextColor(color)
        b.setTextColor(color)
    }

    fun setTime(hh: String, mm: String, date: String) {
        this.hh = hh
        this.mm = mm
        this.date = date
        renderTime()
    }

    private fun renderTime() {
        if (signatureHour.text.toString() != hh) signatureHour.text = hh
        if (signatureMinute.text.toString() != mm) signatureMinute.text = mm
        if (signatureDate.text.toString() != date) signatureDate.text = date
        if (colonHour.text.toString() != hh) colonHour.text = hh
        if (colonMinute.text.toString() != mm) colonMinute.text = mm
        if (pillHour.text.toString() != hh) pillHour.text = hh
        if (pillMinute.text.toString() != mm) pillMinute.text = mm
        if (outlineHour.text.toString() != hh) outlineHour.text = hh
        if (outlineMinute.text.toString() != mm) outlineMinute.text = mm
        if (stackedHour.text.toString() != hh) stackedHour.text = hh
        if (stackedMinute.text.toString() != mm) stackedMinute.text = mm
        if (vsplitHour.text.toString() != hh) vsplitHour.text = hh
        if (vsplitMinute.text.toString() != mm) vsplitMinute.text = mm
        if (vsplitDate.text.toString() != date) vsplitDate.text = date
        if (horizontalTime.text.toString() != "$hh:$mm") horizontalTime.text = "$hh:$mm"
        if (horizontalDate.text.toString() != date) horizontalDate.text = date
        if (dateBelow.text.toString() != date) dateBelow.text = date
        if (flip.visibility == View.VISIBLE) flip.setTime(hh, mm)
        if (round.visibility == View.VISIBLE) round.setTime(hh, mm)
        if (analog.visibility == View.VISIBLE) analog.setTime(hh, mm)
        if (matrix.visibility == View.VISIBLE) matrix.setTime(hh, mm)
        if (segment.visibility == View.VISIBLE) segment.setTime(hh + mm)
        updateBatteryText()
    }

    private fun updateBatteryText() {
        val textValue = if (batteryPercent >= 0) "$batteryPercent%" else ""
        if (vsplitBatt.text.toString() != textValue) vsplitBatt.text = textValue
        matrix.setBattery(batteryPercent)
    }

    fun update(
        hh: String, mm: String, date: String,
        battery: BatteryState, network: NetworkState, btAvailable: Boolean
    ) {
        this.hh = hh
        this.mm = mm
        this.date = date
        batteryPercent = battery.percent
        renderTime()
        status.update(battery, network, btAvailable)
        requestLayout()
        invalidate()
    }

    fun updateStatus(battery: BatteryState, network: NetworkState, btAvailable: Boolean) {
        batteryPercent = battery.percent
        updateBatteryText()
        status.update(battery, network, btAvailable)
    }
}
