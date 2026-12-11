package ink.paper.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Typeface
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.webkit.MimeTypeMap
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import ink.paper.LauncherController
import ink.paper.TransferFileProvider
import ink.paper.data.TransferStorage
import ink.paper.util.Ui
import java.io.File
import kotlin.math.ceil

class TransferScreenView(context: Context, private val controller: LauncherController) :
    LinearLayout(context), ScreenView {

    private val scale = controller.fonts.textScale(controller.config())
    private val qr = ImageView(context).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
    private val urlText = Ui.label(context, "", 13f, Ui.INK, Typeface.MONOSPACE, Gravity.CENTER)
    private val pathText = Ui.label(context, "", 9f * scale, Ui.MUTED, gravity = Gravity.CENTER)
    private val hint = Ui.label(context, "", 9f * scale, Ui.MUTED, gravity = Gravity.CENTER)
    private val fileBox = LinearLayout(context)
    private val filePageBar = PageBarView(context)
    private val emptyText = Ui.label(context, "暂无文件", 10f * scale, Ui.MUTED, gravity = Gravity.CENTER)
    private val handler = Handler(Looper.getMainLooper())
    private var filePage = 0
    private var pages = 1
    private var files: List<File> = emptyList()

    private val refreshTask = object : Runnable {
        override fun run() {
            refreshFiles()
            handler.postDelayed(this, 2500L)
        }
    }

    init {
        orientation = VERTICAL
        setBackgroundColor(Ui.PAPER)
        addView(buildHeader(), LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(context, 48f)))
        addView(android.view.View(context).apply { setBackgroundColor(Ui.HAIRLINE) },
            LayoutParams(LayoutParams.MATCH_PARENT, 1))

        val body = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(Ui.dp(context, 16f), Ui.dp(context, 10f), Ui.dp(context, 16f), Ui.dp(context, 6f))
        }
        qr.layoutParams = LayoutParams(Ui.dp(context, 170f), Ui.dp(context, 170f)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        }
        body.addView(qr)
        urlText.setPadding(0, Ui.dp(context, 8f), 0, 0)
        body.addView(urlText, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        pathText.setPadding(0, Ui.dp(context, 4f), 0, 0)
        body.addView(pathText, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        hint.setPadding(0, Ui.dp(context, 6f), 0, 0)
        body.addView(hint, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        if (controller.needsAllFilesAccess()) {
            val grant = Ui.label(context, "授权写入 /sdcard/wifi_transfer", 10f * scale, Ui.INK, gravity = Gravity.CENTER)
            grant.background = Ui.capsule(context, selected = false)
            grant.setPadding(Ui.dp(context, 12f), 0, Ui.dp(context, 12f), 0)
            grant.minimumHeight = Ui.dp(context, 28f)
            grant.setOnClickListener { controller.requestAllFilesAccess() }
            body.addView(grant, LayoutParams(LayoutParams.WRAP_CONTENT, Ui.dp(context, 28f)).apply {
                topMargin = Ui.dp(context, 8f)
            })
        }
        body.addView(Ui.label(context, "传输文件夹", 10f * scale, Ui.MUTED).apply {
            setPadding(0, Ui.dp(context, 10f), 0, Ui.dp(context, 2f))
        }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        fileBox.orientation = VERTICAL
        body.addView(fileBox, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        filePageBar.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(context, 24f))
        filePageBar.onPage = { page ->
            filePage = page
            buildFileRows()
        }
        body.addView(filePageBar)
        addView(body, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))

        controller.openTransfer()
        updateHeader()
        refreshFiles()
        if (controller.transferUrl.isNotBlank()) generateQr()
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
        header.addView(Ui.label(context, "WiFi传输", 18f * scale, Ui.INK, Typeface.create("serif", Typeface.BOLD)))
        return header
    }

    private fun updateHeader() {
        val running = controller.transferServer != null
        urlText.text = controller.transferUrl.ifBlank { "正在准备传输服务…" }
        pathText.text = controller.transferDir()?.absolutePath ?: TransferStorage.resolve(context).absolutePath
        hint.text = if (running) {
            if (controller.transferUrl.contains("127.0.0.1")) {
                "未连接 WiFi，请连接同一网络后返回此页。"
            } else {
                "浏览器打开地址上传文件。离开此页即停止服务。"
            }
        } else {
            "正在准备目录；若长时间未启动，请检查存储权限。"
        }
    }

    private fun generateQr() {
        Thread {
            val bmp: Bitmap? = controller.transferQr(Ui.dp(context, 160f))
            post { if (bmp != null) qr.setImageBitmap(bmp) }
        }.start()
    }

    private fun refreshFiles() {
        val dir = controller.transferDir() ?: TransferStorage.resolve(context)
        files = (dir.listFiles { f -> f.isFile } ?: emptyArray())
            .sortedByDescending { it.lastModified() }
        pages = ceil(files.size / PER_PAGE.toDouble()).toInt().coerceAtLeast(1)
        if (filePage >= pages) filePage = pages - 1
        filePageBar.setPages(pages, filePage)
        buildFileRows()
        updateHeader()
    }

    private fun buildFileRows() {
        fileBox.removeAllViews()
        if (files.isEmpty()) {
            emptyText.visibility = android.view.View.VISIBLE
            fileBox.addView(emptyText, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
            return
        }
        val start = filePage * PER_PAGE
        val page = files.drop(start).take(PER_PAGE)
        for ((index, file) in page.withIndex()) {
            val row = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = Ui.dp(context, 34f)
            }
            val name = Ui.label(context, file.name, 10f * scale, Ui.INK).apply {
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
                isClickable = true
                setOnClickListener { openFile(file) }
            }
            row.addView(name, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
            val size = Ui.label(context, formatSize(file.length()), 8f * scale, Ui.MUTED,
                gravity = Gravity.CENTER_VERTICAL or Gravity.END)
            row.addView(size, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                rightMargin = Ui.dp(context, 8f)
            })
            val delete = Ui.label(context, "删除", 9f * scale, Ui.INK, gravity = Gravity.CENTER)
            delete.background = Ui.capsule(context, selected = false)
            delete.setPadding(Ui.dp(context, 8f), 0, Ui.dp(context, 8f), 0)
            delete.minimumHeight = Ui.dp(context, 24f)
            delete.setOnClickListener {
                if (file.delete()) controller.flash("已删除 ${file.name}") else controller.flash("删除失败")
                refreshFiles()
            }
            row.addView(delete, LayoutParams(LayoutParams.WRAP_CONTENT, Ui.dp(context, 24f)))
            fileBox.addView(row, LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(context, 34f)).apply {
                if (index < page.size - 1) bottomMargin = Ui.dp(context, 3f)
            })
        }
        val spacer = android.view.View(context)
        fileBox.addView(spacer, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
    }

    private fun openFile(file: File) {
        val uri = TransferFileProvider.uriFor(file.name)
        val ext = file.name.substringAfterLast('.', "").lowercase()
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { context.startActivity(intent) }
            .onFailure { controller.flash("没有可打开此文件的应用") }
    }

    private fun formatSize(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        else -> String.format(java.util.Locale.US, "%.1f MB", bytes / 1024.0 / 1024.0)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        handler.removeCallbacks(refreshTask)
        handler.post(refreshTask)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        handler.removeCallbacks(refreshTask)
    }

    override fun onTick() {}

    private companion object {
        const val PER_PAGE = 4
    }
}
