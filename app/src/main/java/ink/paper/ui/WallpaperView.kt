package ink.paper.ui

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.view.View
import ink.paper.core.Dim
import ink.paper.core.LauncherConfig
import ink.paper.core.WallpaperKind
import ink.paper.core.WallpaperSlots
import ink.paper.util.Ui
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * Full-window wallpaper. Built-in patterns are drawn directly (no bitmap);
 * imported images are decoded, cover-cropped, greyscaled and mixed with paper
 * on a background thread, then swapped in atomically.
 */
class WallpaperView(context: Context) : View(context) {

    private val executor = Executors.newSingleThreadExecutor { r -> Thread(r, "wallpaper") }
    private val generation = AtomicInteger(0)
    private var bitmap: Bitmap? = null
    private var kind = WallpaperKind.PAPER
    private var dim = Dim.MEDIUM
    private var path = ""
    private var lastKey = ""

    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val patternPaint = Paint().apply {
        color = Ui.INK
        style = Paint.Style.STROKE
        strokeWidth = 1f
        isAntiAlias = false
    }

    fun apply(config: LauncherConfig): Boolean {
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val active = WallpaperSlots.effective(config, landscape)
        val newKind = active.kind
        val newDim = config.dim
        val newPath = active.path
        val key = "$landscape|$newKind|$newDim|$newPath|${width}|${height}|" +
            (if (newPath.isNotEmpty()) File(newPath).let { "${it.lastModified()}|${it.length()}" } else "")
        if (key == lastKey) return false
        lastKey = key
        kind = newKind
        dim = newDim
        path = newPath
        if (newKind == WallpaperKind.IMAGE && path.isNotBlank()) {
            renderImage(path, newDim)
        } else {
            bitmap?.let { if (!it.isRecycled) it.recycle() }
            bitmap = null
            invalidate()
        }
        return true
    }

    private fun renderImage(path: String, dim: Dim) {
        val file = File(path)
        if (!file.exists()) {
            kind = WallpaperKind.PAPER
            bitmap?.let { if (!it.isRecycled) it.recycle() }
            bitmap = null
            invalidate()
            return
        }
        val gen = generation.incrementAndGet()
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        executor.execute {
            val rendered = decodeAndRender(file, w, h, dim)
            if (generation.get() != gen) {
                rendered?.recycle()
                return@execute
            }
            post {
                if (generation.get() != gen) {
                    rendered?.recycle()
                    return@post
                }
                val old = bitmap
                bitmap = rendered
                if (old != null && old !== rendered && !old.isRecycled) old.recycle()
                invalidate()
            }
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (kind == WallpaperKind.IMAGE && path.isNotBlank()) {
            lastKey = ""
            renderImage(path, dim)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        when (kind) {
            WallpaperKind.PAPER -> canvas.drawColor(Color.WHITE)
            WallpaperKind.IMAGE -> {
                val b = bitmap
                if (b != null && !b.isRecycled) {
                    val scale = maxOf(width.toFloat() / b.width, height.toFloat() / b.height)
                    val dx = (width - b.width * scale) * 0.5f
                    val dy = (height - b.height * scale) * 0.5f
                    val m = Matrix().apply {
                        setScale(scale, scale)
                        postTranslate(dx, dy)
                    }
                    canvas.drawBitmap(b, m, bitmapPaint)
                } else {
                    canvas.drawColor(Color.WHITE)
                }
            }
            WallpaperKind.FIBER -> {
                canvas.drawColor(Color.WHITE)
                patternPaint.strokeWidth = 1f
                patternPaint.color = 0x1A000000
                var y = 0
                while (y < height) {
                    canvas.drawLine(0f, y.toFloat(), width.toFloat(), y.toFloat(), patternPaint)
                    y += 4
                }
            }
            WallpaperKind.GRID -> {
                canvas.drawColor(Color.WHITE)
                patternPaint.strokeWidth = 1f
                patternPaint.color = 0x22000000
                val step = Ui.dp(context, 18f)
                var x = 0
                while (x < width) {
                    canvas.drawLine(x.toFloat(), 0f, x.toFloat(), height.toFloat(), patternPaint)
                    x += step
                }
                var y = 0
                while (y < height) {
                    canvas.drawLine(0f, y.toFloat(), width.toFloat(), y.toFloat(), patternPaint)
                    y += step
                }
            }
            WallpaperKind.DOTS -> {
                canvas.drawColor(Color.WHITE)
                patternPaint.style = Paint.Style.FILL
                patternPaint.color = 0x36000000
                val step = Ui.dp(context, 9f)
                var y = step / 2
                while (y < height) {
                    var x = step / 2
                    while (x < width) {
                        canvas.drawCircle(x.toFloat(), y.toFloat(), Ui.dp(context, 1.2f).toFloat(), patternPaint)
                        x += step
                    }
                    y += step
                }
                patternPaint.style = Paint.Style.STROKE
            }
        }
    }

    private fun decodeAndRender(file: File, w: Int, h: Int, dim: Dim): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= w && bounds.outHeight / (sample * 2) >= h) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = BitmapFactory.decodeFile(file.absolutePath, opts) ?: run {
            return null
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val scale = maxOf(w.toFloat() / raw.width, h.toFloat() / raw.height)
        val dx = (w - raw.width * scale) * 0.5f
        val dy = (h - raw.height * scale) * 0.5f
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate(dx, dy)
        }
        val t = when (dim) {
            Dim.NONE -> 0f
            Dim.LIGHT -> 0.30f
            Dim.MEDIUM -> 0.55f
            Dim.STRONG -> 0.75f
        }
        val keep = 1f - t
        val gray = floatArrayOf(0.213f, 0.715f, 0.072f)
        val cm = ColorMatrix(
            floatArrayOf(
                keep * gray[0], keep * gray[1], keep * gray[2], 0f, t * 255f,
                keep * gray[0], keep * gray[1], keep * gray[2], 0f, t * 255f,
                keep * gray[0], keep * gray[1], keep * gray[2], 0f, t * 255f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(cm)
        }
        canvas.drawBitmap(raw, matrix, paint)
        if (raw !== out) raw.recycle()
        return out
    }
}
