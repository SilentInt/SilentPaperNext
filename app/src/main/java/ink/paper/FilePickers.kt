package ink.paper

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

/**
 * Builds and launches document/image pickers. Android 4.2 has no Storage
 * Access Framework, so every picker falls back to ACTION_GET_CONTENT.
 */
class FilePickers(private val activity: Activity) {

    fun pickImage(requestCode: Int): Boolean {
        val get = Intent(Intent.ACTION_GET_CONTENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
        }
        val open = if (Build.VERSION.SDK_INT >= 19) {
            Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "image/*"
            }
        } else null
        val candidates = listOfNotNull(open, get, Intent.createChooser(get, null))
        return start(requestCode, *candidates.toTypedArray())
    }

    fun pickFont(requestCode: Int): Boolean {
        val get = Intent(Intent.ACTION_GET_CONTENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        val open = if (Build.VERSION.SDK_INT >= 19) {
            Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
                putExtra(Intent.EXTRA_MIME_TYPES, arrayOf(
                    "font/ttf", "font/otf", "application/octet-stream", "application/x-font-ttf"
                ))
            }
        } else null
        return start(requestCode, *listOfNotNull(open, get).toTypedArray())
    }

    fun openBackup(requestCode: Int): Boolean {
        val get = Intent(Intent.ACTION_GET_CONTENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        val open = if (Build.VERSION.SDK_INT >= 19) {
            Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
                putExtra(Intent.EXTRA_MIME_TYPES, arrayOf(
                    "application/zip", "application/x-ipbk", "application/json",
                    "application/octet-stream"
                ))
            }
        } else null
        return start(requestCode, *listOfNotNull(open, get).toTypedArray())
    }

    fun createDocument(requestCode: Int, mime: String, title: String): Boolean {
        if (Build.VERSION.SDK_INT < 19) return false
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = mime
            putExtra(Intent.EXTRA_TITLE, title)
        }
        return start(requestCode, intent)
    }

    fun allFilesAccess(requestCode: Int): Boolean {
        if (Build.VERSION.SDK_INT < 30) return false
        val app = Intent(
            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.parse("package:" + activity.packageName)
        )
        val all = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
        return start(requestCode, app, all)
    }

    private fun start(requestCode: Int, vararg intents: Intent): Boolean =
        intents.any {
            runCatching { activity.startActivityForResult(it, requestCode) }.isSuccess
        }
}
