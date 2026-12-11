package ink.paper.data

import android.content.Context
import android.os.Build
import android.os.Environment
import java.io.File

/** Shared storage for the WiFi transfer folder and its file list. */
object TransferStorage {

    fun publicDir(): File = File(Environment.getExternalStorageDirectory(), "wifi_transfer")

    fun fallbackDir(context: Context): File {
        val base = context.getExternalFilesDir(null) ?: context.filesDir
        return File(base, "wifi_transfer").apply { mkdirs() }
    }

    /**
     * Prefer /sdcard/wifi_transfer (the user asked for this exact path).
     * If the platform cannot write there yet, the app-specific external
     * directory is used so transfer never breaks; the screen shows the path.
     */
    fun resolve(context: Context): File {
        val pub = publicDir()
        if (ensureWritable(pub)) return pub
        val fallback = fallbackDir(context)
        ensureWritable(fallback)
        return fallback
    }

    fun ensureWritable(dir: File): Boolean {
        if (!dir.exists() && !dir.mkdirs()) return false
        return dir.isDirectory && dir.canWrite()
    }

    fun needsLegacyWritePermission(): Boolean =
        Build.VERSION.SDK_INT in 23..28

    fun needsAllFilesPermission(): Boolean =
        Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager()

    fun canWritePublic(): Boolean {
        val dir = publicDir()
        return ensureWritable(dir)
    }
}
