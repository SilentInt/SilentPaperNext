package ink.paper.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.Gravity
import android.widget.LinearLayout
import ink.paper.core.WallpaperKind
import ink.paper.util.Ui

/** A visible thumbnail for one built-in wallpaper choice. */
class WallpaperSwatchView(context: Context) : android.view.View(context) {

    private companion object {
        val THUMB_EXECUTOR = java.util.concurrent.Executors.newFixedThreadPool(2) { r ->
            Thread(r, "wallpaper-thumb")
        }
        val THUMB_CACHE = android.util.LruCache<String, Bitmap>(32)
    }

    var kind: WallpaperKind = WallpaperKind.PAPER
        set(value) { field = value; invalidate() }
    var chosen: Boolean = false
        set(value) { field = value; invalidate() }
    var imagePath: String = ""
        set(value) {
            if (field == value) return
            field = value
            loadThumb(value)
        }
    private var thumb: Bitmap? = null
    private var thumbGen = 0

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ui.INK }
    private val line = Paint().apply {
        color = Ui.HAIRLINE
        style = Paint.Style.STROKE
        strokeWidth = 1f
        isAntiAlias = false
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        canvas.drawColor(Ui.PAPER)
        when (kind) {
            WallpaperKind.PAPER -> {}
            WallpaperKind.IMAGE -> {
                val b = thumb
                if (b != null && !b.isRecycled) {
                    val scale = maxOf(w / b.width, h / b.height)
                    val dw = b.width * scale
                    val dh = b.height * scale
                    val dst = RectF((w - dw) / 2f, (h - dh) / 2f, (w + dw) / 2f, (h + dh) / 2f)
                    canvas.drawBitmap(b, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
                } else {
                    val cx = w / 2f
                    val cy = h / 2f
                    line.color = Ui.INK
                    line.strokeWidth = Ui.dp(context, 1.2f).toFloat()
                    canvas.drawRect(cx - w * 0.22f, cy - h * 0.16f, cx + w * 0.22f, cy + h * 0.18f, line)
                    canvas.drawCircle(cx - w * 0.10f, cy - h * 0.06f, h * 0.04f, line)
                    canvas.drawLine(cx - w * 0.20f, cy + h * 0.14f, cx, cy - h * 0.02f, line)
                    canvas.drawLine(cx, cy - h * 0.02f, cx + w * 0.20f, cy + h * 0.14f, line)
                }
            }
            else -> WallpaperPatterns.draw(
                canvas, context, kind, w, h, paint, WallpaperPatterns.SWATCH
            )
        }
        line.color = if (chosen) Ui.INK else Ui.HAIRLINE
        line.strokeWidth = Ui.dp(context, if (chosen) 2f else 1f).toFloat()
        canvas.drawRect(0.5f, 0.5f, w - 0.5f, h - 0.5f, line)
    }

    private fun loadThumb(path: String) {
        val gen = ++thumbGen
        if (path.isBlank()) {
            thumb = null
            invalidate()
            return
        }
        val file = java.io.File(path)
        val key = "$path|${file.lastModified()}|${file.length()}"
        THUMB_CACHE.get(key)?.let {
            thumb = it
            invalidate()
            return
        }
        THUMB_EXECUTOR.execute {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= 160 && bounds.outHeight / (sample * 2) >= 160) sample *= 2
            val bmp = BitmapFactory.decodeFile(path,
                BitmapFactory.Options().apply { inSampleSize = sample })
            if (bmp != null) THUMB_CACHE.put(key, bmp)
            post {
                if (gen != thumbGen) return@post
                thumb = bmp
                invalidate()
            }
        }
    }
}

class WallpaperOptionView(context: Context) : LinearLayout(context) {
    private val thumb = WallpaperSwatchView(context)
    private val label = Ui.label(context, "", 10f, Ui.INK, gravity = Gravity.CENTER)

    init {
        orientation = VERTICAL
        addView(thumb, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        addView(label, LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(context, 20f)))
    }

    fun bind(kind: WallpaperKind, text: String, selected: Boolean, imagePath: String = "", onClick: () -> Unit) {
        thumb.kind = kind
        thumb.chosen = selected
        thumb.imagePath = imagePath
        label.text = text
        label.maxLines = 1
        label.ellipsize = android.text.TextUtils.TruncateAt.END
        label.setTextColor(if (selected) Ui.INK else Ui.MUTED)
        label.typeface = Typeface.create("sans-serif", if (selected) Typeface.BOLD else Typeface.NORMAL)
        isClickable = true
        setOnClickListener { onClick() }
    }
}
