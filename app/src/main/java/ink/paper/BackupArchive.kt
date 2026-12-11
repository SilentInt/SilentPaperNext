package ink.paper

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.net.Uri
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Encodes and decodes .ipbk backup archives; holds no launcher state. */
class BackupArchive(private val context: Context) {

    data class Contents(
        val config: JSONObject,
        val apps: JSONObject?,
        val wallpaper: File?,
        val landscapeWallpaper: File?,
        val font: File?
    )

    data class Assets(
        val envelope: JSONObject,
        val portrait: File?,
        val landscape: File?,
        val font: File?
    )

    fun read(uri: Uri): Contents? {
        val input = context.contentResolver.openInputStream(uri) ?: return null
        BufferedInputStream(input).use { buffered ->
            buffered.mark(4)
            val magic = ByteArray(4)
            val count = buffered.read(magic)
            buffered.reset()
            val isZip = count == 4 && magic[0] == 0x50.toByte() && magic[1] == 0x4B.toByte()
            return if (isZip) readZip(buffered) else readJson(buffered)
        }
    }

    fun write(output: OutputStream, assets: Assets) {
        ZipOutputStream(BufferedOutputStream(output)).use { zip ->
            writeText(zip, "backup.json", assets.envelope.toString(2))
            assets.portrait?.let { copyToZip(zip, "wallpaper.img", it) }
            assets.landscape?.let { copyToZip(zip, "wallpaper-landscape.img", it) }
            assets.font?.let { copyToZip(zip, "font.bin", it) }
        }
    }

    fun writeToFile(dest: File, assets: Assets): Boolean = runCatching {
        dest.outputStream().use { write(it, assets) }
        dest.length() > 0
    }.getOrDefault(false)

    /** Downloads when writable, then app-private storage as a fallback. */
    fun exportDirectory(): File {
        @Suppress("DEPRECATION")
        val downloads = android.os.Environment.getExternalStoragePublicDirectory(
            android.os.Environment.DIRECTORY_DOWNLOADS
        )
        val candidates = ArrayList<File>()
        candidates.add(downloads)
        context.getExternalFilesDir(null)?.let { candidates.add(it) }
        candidates.add(context.filesDir)
        return candidates.firstOrNull { (it.exists() || it.mkdirs()) && it.canWrite() }
            ?: context.filesDir
    }

    private fun readJson(input: InputStream): Contents? {
        val text = runCatching { input.readBytesLimited(8 * 1024 * 1024).toString(Charsets.UTF_8) }
            .getOrNull() ?: return null
        val root = runCatching { JSONObject(text) }.getOrNull() ?: return null
        val config = root.optJSONObject("config")
            ?: root.takeIf { it.has("homeLayout") || it.has("clockStyle") }
            ?: return null
        return Contents(config, root.optJSONObject("apps"), null, null, null)
    }

    private fun readZip(input: InputStream): Contents? {
        var config: JSONObject? = null
        var apps: JSONObject? = null
        var wallpaper: File? = null
        var landscapeWallpaper: File? = null
        var font: File? = null
        val tmpWallpaper = File(context.cacheDir, "backup-wallpaper.tmp")
        val tmpLandscapeWallpaper = File(context.cacheDir, "backup-wallpaper-landscape.tmp")
        val tmpFont = File(context.cacheDir, "backup-font.tmp")
        tmpWallpaper.delete()
        tmpLandscapeWallpaper.delete()
        tmpFont.delete()
        try {
            ZipInputStream(input).use { zip ->
                var entries = 0
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (++entries > 32) break
                    val name = entry.name.substringAfterLast('/')
                    when (name) {
                        "backup.json", "config.json" -> {
                            val text = zip.readBytesLimited(8 * 1024 * 1024).toString(Charsets.UTF_8)
                            val root = runCatching { JSONObject(text) }.getOrNull()
                            if (root != null) {
                                root.optJSONObject("config")?.let { config = it }
                                    ?: run { if (root.has("homeLayout") || root.has("clockStyle")) config = root }
                                root.optJSONObject("apps")?.let { apps = it }
                            }
                        }
                        "apps.json" -> {
                            val text = zip.readBytesLimited(4 * 1024 * 1024).toString(Charsets.UTF_8)
                            runCatching { JSONObject(text) }.getOrNull()?.let { apps = it }
                        }
                        "wallpaper.img" -> {
                            if (copyZipEntry(zip, tmpWallpaper, 48 * 1024 * 1024)) wallpaper = tmpWallpaper
                        }
                        "wallpaper-landscape.img" -> {
                            if (copyZipEntry(zip, tmpLandscapeWallpaper, 48 * 1024 * 1024)) {
                                landscapeWallpaper = tmpLandscapeWallpaper
                            }
                        }
                        "font.bin", "font.ttf", "font.otf" -> {
                            if (font == null && copyZipEntry(zip, tmpFont, 48 * 1024 * 1024)) font = tmpFont
                        }
                    }
                    zip.closeEntry()
                }
            }
        } catch (_: Throwable) {
            tmpWallpaper.delete()
            tmpLandscapeWallpaper.delete()
            tmpFont.delete()
            return null
        }
        if (config == null) {
            tmpWallpaper.delete()
            tmpLandscapeWallpaper.delete()
            tmpFont.delete()
            return null
        }
        // Validate assets now, so the UI thread only moves valid files.
        fun validateImage(file: File?): File? {
            if (file == null) return null
            val valid = runCatching {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, opts)
                opts.outWidth > 0 && opts.outHeight > 0
            }.getOrDefault(false)
            if (!valid) file.delete()
            return if (valid) file else null
        }
        wallpaper = validateImage(wallpaper)
        landscapeWallpaper = validateImage(landscapeWallpaper)
        if (font != null) {
            val valid = runCatching { Typeface.createFromFile(font) != null }.getOrDefault(false)
            if (!valid) {
                font.delete()
                font = null
            }
        }
        return Contents(config, apps, wallpaper, landscapeWallpaper, font)
    }

    private fun InputStream.readBytesLimited(limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val n = read(buffer)
            if (n <= 0) break
            total += n
            if (total > limit) throw java.io.IOException("entry too large")
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }

    private fun copyZipEntry(zip: ZipInputStream, dest: File, limit: Int): Boolean {
        return runCatching {
            dest.outputStream().use { out ->
                val buffer = ByteArray(64 * 1024)
                var total = 0
                while (true) {
                    val n = zip.read(buffer)
                    if (n <= 0) break
                    total += n
                    if (total > limit) throw java.io.IOException("entry too large")
                    out.write(buffer, 0, n)
                }
            }
            dest.length() > 0
        }.getOrDefault(false).also { if (!it) dest.delete() }
    }

    private fun writeText(zip: ZipOutputStream, name: String, text: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(text.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun copyToZip(zip: ZipOutputStream, name: String, source: File) {
        zip.putNextEntry(ZipEntry(name))
        source.inputStream().use { input -> input.copyTo(zip, 64 * 1024) }
        zip.closeEntry()
    }
}
