package ink.paper

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import ink.paper.data.TransferStorage
import ink.paper.data.WifiTransferServer
import ink.paper.util.QrCodes
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface

/** Owns the WiFi transfer server, its URL and the storage permission flow. */
class TransferController(
    private val activity: MainActivity,
    private val pickers: FilePickers
) {
    var server: WifiTransferServer? = null
        private set
    var url: String = ""
        private set
    var directory: File? = null
        private set
    private var fallback = false

    fun open() {
        if (server != null) return
        if (!fallback && Build.VERSION.SDK_INT in 23..28 &&
            activity.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            activity.requestPermissions(
                arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE),
                LauncherController.REQ_TRANSFER_STORAGE
            )
            return
        }
        val dir = TransferStorage.resolve(activity)
        directory = dir
        var port = 0
        for (candidate in 20000..30000 step 7) {
            val candidateServer = WifiTransferServer(candidate, dir)
            if (candidateServer.start()) {
                server = candidateServer
                port = candidate
                break
            }
        }
        if (server == null) {
            url = ""
            activity.showFlash("无法启动 WiFi 传输服务")
            return
        }
        url = "http://${wifiIp() ?: "127.0.0.1"}:$port"
    }

    fun onStorageResult(granted: Boolean) {
        if (!granted) {
            fallback = true
            activity.showFlash("未授予存储权限，文件将保存到应用目录")
        }
        open()
        activity.render()
    }

    fun needsAllFilesAccess(): Boolean =
        Build.VERSION.SDK_INT >= 30 && !android.os.Environment.isExternalStorageManager()

    fun requestAllFilesAccess() {
        pickers.allFilesAccess(LauncherController.REQ_ALL_FILES)
    }

    fun onAllFilesResult() {
        if (Build.VERSION.SDK_INT >= 30 && android.os.Environment.isExternalStorageManager()) {
            close()
            fallback = false
            open()
        }
        activity.render()
    }

    fun close() {
        server?.stop()
        server = null
        url = ""
        directory = null
    }

    fun qr(sizePx: Int): Bitmap? {
        if (!QrCodes.isSupported() || url.isBlank()) return null
        return runCatching { QrCodes.generate(url, sizePx) }.getOrNull()
    }

    private fun wifiIp(): String? = runCatching {
        val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
        while (interfaces.hasMoreElements()) {
            val addresses = interfaces.nextElement().inetAddresses
            while (addresses.hasMoreElements()) {
                val a = addresses.nextElement()
                if (a is Inet4Address && !a.isLoopbackAddress && a.isSiteLocalAddress) return a.hostAddress
            }
        }
        null
    }.getOrNull()
}
