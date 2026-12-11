package ink.paper.data

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import ink.paper.core.LauncherConfig
import ink.paper.core.TextScale
import java.io.File

/** Imported home/clock typeface, with a small path+mtime cache. */
class FontRepository(private val context: Context) {

    companion object {
        val SCAN_DIRS = arrayOf(
            "/sdcard/Fonts", "/sdcard/Download", "/sdcard/Downloads", "/sdcard/wifi_transfer"
        )
        val FONT_EXTENSIONS = setOf("ttf", "otf", "ttc")
    }

    private var cachedPath = ""
    private var cachedKey = ""
    private var cached: Typeface? = null
    private val previewCache = HashMap<String, Typeface>()

    fun canScan(): Boolean {
        if (android.os.Build.VERSION.SDK_INT < 23) return true
        if (android.os.Build.VERSION.SDK_INT <= 32) {
            return context.checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        }
        return android.os.Environment.isExternalStorageManager()
    }

    fun scanFonts(): List<File> {
        if (!canScan()) return emptyList()
        val found = LinkedHashSet<File>()
        for (dir in SCAN_DIRS) {
            val folder = File(dir)
            val list = runCatching {
                folder.listFiles { f -> f.isFile && f.extension.lowercase() in FONT_EXTENSIONS }
            }.getOrNull() ?: continue
            found.addAll(list)
            if (found.size >= 80) break
        }
        return found.sortedBy { it.name.lowercase() }
    }

    fun previewTypeface(file: File): Typeface {
        val key = "${file.absolutePath}|${file.lastModified()}|${file.length()}"
        previewCache[key]?.let { return it }
        val tf = runCatching { Typeface.createFromFile(file) }.getOrNull()
            ?: Typeface.create("sans-serif", Typeface.NORMAL)
        previewCache[key] = tf
        return tf
    }

    fun importFile(source: File, displayName: String): Pair<String, String>? {
        if (!source.isFile || !source.canRead()) return null
        val ext = source.extension.lowercase().takeIf { it in FONT_EXTENSIONS } ?: "ttf"
        val dir = File(context.filesDir, "fonts").apply { mkdirs() }
        val dest = File(dir, "display.$ext")
        val tmp = File(dir, "display.$ext.tmp")
        val copied = runCatching {
            source.inputStream().use { input ->
                tmp.outputStream().use { output -> input.copyTo(output, 64 * 1024) }
            }
            tmp.length() > 0
        }.getOrDefault(false)
        if (!copied) {
            tmp.delete()
            return null
        }
        val valid = runCatching { Typeface.createFromFile(tmp) }.getOrNull() != null
        if (!valid) {
            tmp.delete()
            return null
        }
        if (!tmp.renameTo(dest)) {
            dest.delete()
            if (!tmp.renameTo(dest)) {
                tmp.delete()
                return null
            }
        }
        cached = null
        cachedKey = ""
        return dest.absolutePath to displayName.substringBeforeLast('.')
    }

    fun displayTypeface(config: LauncherConfig): Typeface {
        val path = config.fontPath
        if (path.isBlank()) return Typeface.create("serif", Typeface.NORMAL)
        val file = File(path)
        if (!file.exists()) return Typeface.create("serif", Typeface.NORMAL)
        val key = "$path|${file.lastModified()}|${file.length()}"
        if (key == cachedKey && cached != null) return cached!!
        val tf = runCatching { Typeface.createFromFile(file) }.getOrNull()
            ?: Typeface.create("serif", Typeface.NORMAL)
        cached = tf
        cachedKey = key
        cachedPath = path
        return tf
    }

    fun uiTypeface(): Typeface = Typeface.create("sans-serif", Typeface.NORMAL)

    fun textScale(config: LauncherConfig): Float = when (config.textScale) {
        TextScale.S -> 0.80f
        TextScale.M -> 1.00f
        TextScale.L -> 1.30f
        TextScale.XL -> 1.60f
    }

    fun customTypeface(config: LauncherConfig): Typeface? {
        val path = config.fontPath
        if (path.isBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        return displayTypeface(config)
    }

    /** Copy a SAF font into private storage and return (path, displayName). */
    fun import(uri: Uri): Pair<String, String>? {
        val resolver = context.contentResolver
        val name = queryName(uri) ?: "自定义字体"
        val ext = name.substringAfterLast('.', "ttf").lowercase()
            .takeIf { it == "ttf" || it == "otf" || it == "ttc" } ?: "ttf"
        val dir = File(context.filesDir, "fonts").apply { mkdirs() }
        val dest = File(dir, "display.$ext")
        val tmp = File(dir, "display.$ext.tmp")
        val copied = runCatching {
            resolver.openInputStream(uri)?.use { input ->
                tmp.outputStream().use { output -> input.copyTo(output, 64 * 1024) }
            } != null && tmp.length() > 0L
        }.getOrDefault(false)
        if (!copied) {
            tmp.delete()
            return null
        }
        val valid = runCatching { Typeface.createFromFile(tmp) }.getOrNull() != null
        if (!valid) {
            tmp.delete()
            return null
        }
        if (!tmp.renameTo(dest)) {
            dest.delete()
            if (!tmp.renameTo(dest)) {
                tmp.delete()
                return null
            }
        }
        cached = null
        cachedKey = ""
        return dest.absolutePath to name.substringBeforeLast('.')
    }

    private fun queryName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
        }
    }.getOrNull()
}
