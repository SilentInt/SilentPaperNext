package ink.paper.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import ink.paper.core.Align
import ink.paper.util.BatteryState
import ink.paper.util.NetworkState
import ink.paper.util.Ui

/** Battery + WiFi + Bluetooth, one line, shape-coded. */
class StatusStripView(context: Context) : LinearLayout(context) {

    private val batteryIcon = BatteryIconView(context)
    private val batteryText = Ui.label(context, "", 10f, Ui.INK)
    private val wifiGlyph = StatusGlyphView(context, StatusGlyphView.WIFI)
    private val wifiText = Ui.label(context, "WiFi", 10f, Ui.INK).apply {
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
        maxWidth = Ui.dp(context, 150f)
    }
    private val btGlyph = StatusGlyphView(context, StatusGlyphView.BLUETOOTH)
    private val btText = Ui.label(context, "蓝牙", 10f, Ui.INK).apply {
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
        maxWidth = Ui.dp(context, 130f)
    }

    var onWifiClick: (() -> Unit)? = null
    var onBluetoothClick: (() -> Unit)? = null
    var onWifiLongClick: (() -> Unit)? = null
    var onBluetoothLongClick: (() -> Unit)? = null

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, Ui.dp(context, 2f), 0, 0)
        addView(batteryIcon, LayoutParams(Ui.dp(context, 24f), Ui.dp(context, 16f)).apply {
            rightMargin = Ui.dp(context, 5f)
        })
        addView(batteryText)
        addView(spacer(Ui.dp(context, 14f)))
        addView(wifiGlyph, LayoutParams(Ui.dp(context, 14f), Ui.dp(context, 14f)).apply {
            rightMargin = Ui.dp(context, 4f)
        })
        addView(wifiText)
        addView(spacer(Ui.dp(context, 14f)))
        addView(btGlyph, LayoutParams(Ui.dp(context, 14f), Ui.dp(context, 14f)).apply {
            rightMargin = Ui.dp(context, 4f)
        })
        addView(btText)
        setOnClickListener { }
        wifiGlyph.setOnClickListener { onWifiClick?.invoke() }
        wifiText.setOnClickListener { onWifiClick?.invoke() }
        btGlyph.setOnClickListener { onBluetoothClick?.invoke() }
        btText.setOnClickListener { onBluetoothClick?.invoke() }
        wifiGlyph.setOnLongClickListener { onWifiLongClick?.invoke(); onWifiLongClick != null }
        wifiText.setOnLongClickListener { onWifiLongClick?.invoke(); onWifiLongClick != null }
        btGlyph.setOnLongClickListener { onBluetoothLongClick?.invoke(); onBluetoothLongClick != null }
        btText.setOnLongClickListener { onBluetoothLongClick?.invoke(); onBluetoothLongClick != null }
        batteryIcon.setBlockStyle(false)
    }

    fun setAlignment(align: Align) {
        gravity = when (align) {
            Align.START -> Gravity.START or Gravity.CENTER_VERTICAL
            Align.CENTER -> Gravity.CENTER_HORIZONTAL or Gravity.CENTER_VERTICAL
            Align.END -> Gravity.END or Gravity.CENTER_VERTICAL
        }
    }

    fun applyScale(scale: Float) {
        val sp = 10f * scale
        batteryText.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        wifiText.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        btText.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
    }

    fun update(battery: BatteryState, network: NetworkState, btAvailable: Boolean) {
        batteryIcon.setPercent(battery.percent)
        batteryIcon.setCharging(battery.charging)
        batteryText.text = if (battery.percent >= 0) "${battery.percent}%" else ""
        val wifiOn = network.wifiEnabled
        val ssid = network.wifiSsid
        wifiText.text = when {
            !wifiOn -> "关"
            network.wifiConnected && !ssid.isNullOrBlank() -> ssid
            else -> "WiFi"
        }
        wifiText.setTextColor(if (wifiOn) Ui.INK else Ui.MUTED)
        wifiGlyph.setActive(wifiOn)
        if (!btAvailable) {
            btText.text = "设置"
            btText.setTextColor(Ui.MUTED)
            btGlyph.setActive(false)
        } else {
            val btName = network.bluetoothName
            btText.text = when {
                !network.bluetooth -> "关"
                !btName.isNullOrBlank() -> btName
                else -> "开"
            }
            btText.setTextColor(if (network.bluetooth) Ui.INK else Ui.MUTED)
            btGlyph.setActive(network.bluetooth)
        }
    }

    private fun spacer(width: Int): View = View(context).apply {
        layoutParams = LayoutParams(width, 1)
    }

    class StatusGlyphView(context: Context, private val mode: Int) : View(context) {
        companion object {
            const val WIFI = 0
            const val BLUETOOTH = 1
        }

        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = Ui.dp(context, 1.4f).toFloat()
            strokeCap = Paint.Cap.ROUND
            color = Ui.INK
        }
        private val path = Path()
        private val rect = RectF()
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Ui.INK
        }
        private var active = true

        fun setActive(value: Boolean) {
            if (active == value) return
            active = value
            paint.color = if (value) Ui.INK else Ui.MUTED
            fillPaint.color = if (value) Ui.INK else Ui.MUTED
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            val cx = w / 2f
            if (mode == WIFI) {
                val baseY = h * 0.74f
                val r1 = h * 0.18f
                val r2 = h * 0.36f
                val r3 = h * 0.54f
                rect.set(cx - r1, baseY - r1, cx + r1, baseY + r1)
                canvas.drawArc(rect, 225f, 90f, false, paint)
                rect.set(cx - r2, baseY - r2, cx + r2, baseY + r2)
                canvas.drawArc(rect, 225f, 90f, false, paint)
                rect.set(cx - r3, baseY - r3, cx + r3, baseY + r3)
                canvas.drawArc(rect, 225f, 90f, false, paint)
                canvas.drawCircle(cx, baseY, paint.strokeWidth, paint)
            } else {
                // Material Bluetooth rune, filled so it stays legible at 14dp.
                val scale = minOf(w, h) / 24f
                canvas.save()
                canvas.translate((w - 24f * scale) / 2f, (h - 24f * scale) / 2f)
                canvas.scale(scale, scale)
                path.reset()
                path.moveTo(10f, 2f)
                path.lineTo(9f, 2f)
                path.lineTo(9f, 9.59f)
                path.lineTo(4.41f, 5f)
                path.lineTo(3f, 6.41f)
                path.lineTo(8.59f, 12f)
                path.lineTo(3f, 17.59f)
                path.lineTo(4.41f, 19f)
                path.lineTo(9f, 14.41f)
                path.lineTo(9f, 22f)
                path.lineTo(10f, 22f)
                path.lineTo(15.71f, 16.29f)
                path.lineTo(11.41f, 12f)
                path.lineTo(15.71f, 7.71f)
                path.close()
                canvas.drawPath(path, fillPaint)
                canvas.restore()
            }
        }
    }
}
