package ink.paper

import android.Manifest
import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import ink.paper.core.AppDataStore
import ink.paper.core.AppEntry
import ink.paper.core.ClockStyle
import ink.paper.core.ConfigRepository
import ink.paper.core.LauncherConfig
import ink.paper.core.LauncherState
import ink.paper.core.Screen
import ink.paper.core.SettingsCategory
import ink.paper.core.Sheet
import ink.paper.core.WallpaperKind
import ink.paper.core.WallpaperSlot
import ink.paper.core.WallpaperSlots
import ink.paper.data.AppRepository
import ink.paper.data.FontRepository
import ink.paper.data.IconRepository
import ink.paper.data.WifiTransferServer
import ink.paper.util.BatteryState
import ink.paper.util.NetworkState
import ink.paper.util.QrCodes
import ink.paper.util.SystemStatus
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.concurrent.Executors

class LauncherController(
    private val activity: MainActivity,
    val configRepo: ConfigRepository,
    val appData: AppDataStore,
    val appRepo: AppRepository,
    val icons: IconRepository,
    val fonts: FontRepository
) {
    var state = LauncherState()
        private set

    var onChanged: (() -> Unit)? = null

    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "app-load") }
    @Volatile private var loadedApps: List<AppEntry> = emptyList()
    private var destroyed = false

    var transferServer: WifiTransferServer? = null
        private set
    var transferUrl: String = ""
        private set
    var transferPath: String = ""
        private set
    private var transferDirectory: File? = null
    private var transferFallback = false
    private var pendingBluetooth = false
    private var pendingAdminLock = false
    private var wallpaperReturnScreen: Screen? = null
    var wallpaperEditingLandscape = false
        private set
    private var pendingBackupWallpaper = true
    private var pendingBackupFont = true
    private val uninstallQueue = ArrayDeque<String>()

    fun config(): LauncherConfig = configRepo.current()

    fun restore(screen: Screen, homePage: Int, appsPage: Int) {
        state = state.copy(screen = screen, homePage = homePage, appsPage = appsPage)
    }

    fun start() {
        if (!config().firstRunDone) {
            state = state.copy(screen = Screen.Setup)
        }
        // Load once synchronously so the very first frame contains both the
        // clock and the real app list, not an empty list that fills in later.
        loadedApps = runCatching { appRepo.load(includeHidden = true) }.getOrDefault(emptyList())
        icons.preloadSystemIcons(loadedApps)
        notifyNow()
        reloadApps()
    }

    fun reloadApps() {
        io.execute {
            val list = runCatching { appRepo.load(includeHidden = true) }.getOrDefault(emptyList())
            if (destroyed) return@execute
            icons.preloadSystemIcons(list)
            if (list == loadedApps) return@execute
            loadedApps = list
            activity.runOnUiThread { notifyNow() }
        }
    }

    fun allApps(): List<AppEntry> = loadedApps

    fun visibleApps(): List<AppEntry> = appRepo.sorted(
        // loadedApps is an async snapshot; its entry.hidden can lag behind
        // appData (e.g. right after a backup restore). The live set wins.
        loadedApps.filter { !appData.isHidden(it.packageName) },
        config().sort
    )

    fun homeRevision(): Long = appData.revision()

    fun allAppsSorted(): List<AppEntry> = appRepo.sorted(loadedApps, config().sort)

    fun battery(): BatteryState = SystemStatus.battery(activity)
    fun network(): NetworkState = SystemStatus.network(activity)
    fun bluetoothAvailable(): Boolean = SystemStatus.canUseBluetooth(activity)

    fun navigate(screen: Screen) {
        if (state.screen is Screen.Transfer && screen !is Screen.Transfer) closeTransfer()
        state = state.copy(
            screen = screen,
            sheet = null,
            manageMode = if (screen is Screen.Apps) state.manageMode else false,
            selected = emptySet(),
            settingsPage = if (screen !== state.screen) 0 else state.settingsPage
        )
        notifyNow()
    }

    fun back() {
        if (state.sheet != null) {
            state = state.copy(sheet = null)
            notifyOverlay()
            return
        }
        if (state.manageMode) {
            exitManage()
            return
        }
        val current = state.screen
        val next = when (current) {
            is Screen.Settings -> Screen.SettingsHome
            Screen.SettingsHome -> Screen.Home
            Screen.ClockGallery -> Screen.Settings(SettingsCategory.CLOCK)
            Screen.FontPicker -> Screen.Settings(SettingsCategory.APPEARANCE)
            Screen.Transfer, Screen.Help, Screen.About -> Screen.Settings(SettingsCategory.SYSTEM)
            Screen.Setup -> Screen.Setup
            else -> Screen.Home
        }
        if (current is Screen.Transfer) closeTransfer()
        state = state.copy(
            screen = next,
            sheet = null,
            manageMode = false,
            selected = emptySet(),
            settingsPage = if (next !== current) 0 else state.settingsPage
        )
        notifyNow()
    }

    fun setHomePage(page: Int) {
        setHomePageQuiet(page)
        notifyNow()
    }

    fun setHomePageQuiet(page: Int) {
        if (state.homePage != page) state = state.copy(homePage = page)
    }

    fun setAppsPage(page: Int) {
        setAppsPageQuiet(page)
        notifyNow()
    }

    fun setAppsPageQuiet(page: Int) {
        if (state.appsPage != page) state = state.copy(appsPage = page)
    }

    fun setSettingsPage(page: Int) {
        state = state.copy(settingsPage = page)
        notifyNow()
    }

    fun setSetupPage(page: Int) {
        state = state.copy(setupPage = page)
        notifyNow()
    }

    fun updateConfig(transform: (LauncherConfig) -> LauncherConfig) {
        configRepo.update(transform)
    }

    fun showSheet(sheet: Sheet?) {
        state = state.copy(sheet = sheet)
        notifyOverlay()
    }

    fun launch(entry: AppEntry) = appRepo.launch(entry)

    fun togglePin(entry: AppEntry) {
        appData.setPinned(entry.packageName, !appData.isPinned(entry.packageName))
        appRepo.invalidate()
        flash(if (appData.isPinned(entry.packageName)) "已固定 ${entry.label}" else "已取消固定 ${entry.label}")
        reloadApps()
    }

    fun toggleHidden(entry: AppEntry) {
        val next = !appData.isHidden(entry.packageName)
        appData.setHidden(entry.packageName, next)
        appRepo.invalidate()
        flash(if (next) "已隐藏 ${entry.label}" else "已显示 ${entry.label}")
        reloadApps()
    }

    fun showAppInfo(entry: AppEntry) {
        runCatching { activity.startActivity(appRepo.appInfoIntent(entry.packageName)) }
    }

    fun beginManage() {
        state = state.copy(manageMode = true, selected = emptySet())
        notifyNow()
    }

    fun exitManage() {
        state = state.copy(manageMode = false, selected = emptySet())
        notifyNow()
    }

    fun toggleSelected(entry: AppEntry) {
        val next = state.selected.toMutableSet()
        if (!next.add(entry.packageName)) next.remove(entry.packageName)
        // Selection only changes markers/borders; do not rebuild the page.
        state = state.copy(selected = next)
    }

    fun batchHide(hide: Boolean) {
        if (state.selected.isEmpty()) {
            flash("请先选择应用")
            return
        }
        appData.batchSetHidden(state.selected, hide)
        val count = state.selected.size
        appRepo.invalidate()
        state = state.copy(selected = emptySet())
        flash((if (hide) "已隐藏 " else "已显示 ") + count + " 个应用")
        reloadApps()
    }

    fun uninstallSelected() {
        if (state.selected.isEmpty()) {
            flash("请先选择应用")
            return
        }
        uninstallQueue.clear()
        uninstallQueue.addAll(state.selected)
        state = state.copy(selected = emptySet())
        notifyNow()
        startNextUninstall()
    }

    fun onUninstallResult() {
        startNextUninstall()
    }

    private fun startNextUninstall() {
        if (uninstallQueue.isEmpty()) {
            state = state.copy(manageMode = false)
            flash("卸载流程结束")
            reloadApps()
            return
        }
        val pkg = uninstallQueue.removeFirst()
        runCatching {
            activity.startActivityForResult(appRepo.uninstallIntent(pkg), REQ_UNINSTALL)
        }.onFailure {
            startNextUninstall()
        }
    }

    fun setWallpaperOrientation(landscape: Boolean) {
        if (wallpaperEditingLandscape == landscape) return
        wallpaperEditingLandscape = landscape
        notifyNow()
    }

    fun activeWallpaperSlot(): WallpaperSlot =
        WallpaperSlots.raw(config(), wallpaperEditingLandscape)

    /** Change the active orientation's kind without leaving the current page. */
    fun setActiveWallpaperKind(kind: WallpaperKind) {
        configRepo.update { WallpaperSlots.withKind(it, wallpaperEditingLandscape, kind) }
    }

    private fun wallpaperDestination(landscape: Boolean): File =
        if (landscape) File(activity.filesDir, "wallpaper-landscape.img")
        else File(activity.filesDir, "wallpaper.img")

    fun openWallpaperPicker(returnScreen: Screen) {
        wallpaperReturnScreen = returnScreen
        navigate(Screen.WallpaperPicker)
    }

    fun applyWallpaperKind(kind: WallpaperKind) {
        val landscape = wallpaperEditingLandscape
        configRepo.update { WallpaperSlots.withKind(it, landscape, kind) }
        state = state.copy(screen = wallpaperReturnScreen ?: Screen.Settings(SettingsCategory.APPEARANCE))
        notifyNow()
    }

    fun applyWallpaperFile(file: File) {
        if (!file.isFile || !file.canRead()) {
            flash("无法读取所选图片")
            return
        }
        val landscape = wallpaperEditingLandscape
        io.execute {
            val dest = wallpaperDestination(landscape)
            val copied = runCatching {
                file.inputStream().use { input ->
                    dest.outputStream().use { out -> input.copyTo(out, 64 * 1024) }
                }
                dest.length() > 0
            }.getOrDefault(false)
            val valid = copied && runCatching {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(dest.absolutePath, opts)
                opts.outWidth > 0 && opts.outHeight > 0
            }.getOrDefault(false)
            if (!valid) {
                dest.delete()
                activity.runOnUiThread { flash("无法读取所选图片") }
                return@execute
            }
            activity.runOnUiThread {
                configRepo.update {
                    WallpaperSlots.withImage(it, landscape, dest.absolutePath)
                }
                state = state.copy(
                    screen = wallpaperReturnScreen ?: Screen.Settings(SettingsCategory.APPEARANCE)
                )
                notifyNow()
                flash("已应用壁纸")
            }
        }
    }

    fun pickWallpaper() {
        // ACTION_OPEN_DOCUMENT is API 19+; GET_CONTENT still exists on 4.2.
        if (Build.VERSION.SDK_INT >= 19) {
            val open = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "image/*"
            }
            if (runCatching { activity.startActivityForResult(open, REQ_WALLPAPER) }.isSuccess) return
        }
        val get = Intent(Intent.ACTION_GET_CONTENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
        }
        if (runCatching { activity.startActivityForResult(get, REQ_WALLPAPER) }.isSuccess) return
        if (runCatching {
                activity.startActivityForResult(Intent.createChooser(get, null), REQ_WALLPAPER)
            }.isSuccess
        ) return
        flash("没有可用的图片选择器")
    }

    fun onWallpaperPicked(uri: Uri?) {
        if (uri == null) {
            flash("没有选择图片")
            return
        }
        val landscape = wallpaperEditingLandscape
        io.execute {
            val dest = wallpaperDestination(landscape)
            val ok = runCatching {
                activity.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { out -> input.copyTo(out, 64 * 1024) }
                } != null && dest.length() > 0
            }.getOrDefault(false)
            val valid = ok && runCatching {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(dest.absolutePath, opts)
                opts.outWidth > 0 && opts.outHeight > 0
            }.getOrDefault(false)
            if (!valid) {
                dest.delete()
                activity.runOnUiThread { flash("无法读取所选图片") }
                return@execute
            }
            activity.runOnUiThread {
                configRepo.update {
                    WallpaperSlots.withImage(it, landscape, dest.absolutePath)
                }
                state = state.copy(
                    screen = wallpaperReturnScreen ?: Screen.Settings(SettingsCategory.APPEARANCE)
                )
                notifyNow()
                flash("已应用壁纸")
            }
        }
    }

    fun pickFont() {
        val get = Intent(Intent.ACTION_GET_CONTENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        val primary = if (Build.VERSION.SDK_INT >= 19) {
            Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
                putExtra(Intent.EXTRA_MIME_TYPES, arrayOf(
                    "font/ttf", "font/otf", "application/octet-stream", "application/x-font-ttf"
                ))
            }
        } else null
        val started = (primary != null &&
            runCatching { activity.startActivityForResult(primary, REQ_FONT) }.isSuccess) ||
            runCatching { activity.startActivityForResult(get, REQ_FONT) }.isSuccess
        if (!started) flash("没有可用的文件选择器")
    }

    fun onFontPicked(uri: Uri?) {
        if (uri == null) return
        val result = fonts.import(uri)
        if (result == null) {
            flash("字体文件无法使用")
            return
        }
        configRepo.update { it.copy(fontPath = result.first, fontName = result.second) }
        if (state.screen is Screen.FontPicker) {
            state = state.copy(screen = Screen.Settings(SettingsCategory.APPEARANCE))
            notifyNow()
        }
        flash("已应用字体：${result.second}")
    }

    fun clearFont() {
        configRepo.update { it.copy(fontPath = "", fontName = "") }
        if (state.screen is Screen.FontPicker) {
            state = state.copy(screen = Screen.Settings(SettingsCategory.APPEARANCE))
            notifyNow()
        } else {
            flash("已恢复系统字体")
        }
    }

    fun applyScannedFont(file: File, displayName: String) {
        val result = fonts.importFile(file, displayName)
        if (result == null) {
            flash("字体文件无法使用")
            return
        }
        configRepo.update { it.copy(fontPath = result.first, fontName = result.second) }
        state = state.copy(screen = Screen.Settings(SettingsCategory.APPEARANCE))
        notifyNow()
        flash("已应用字体：${result.second}")
    }

    fun requestFontScanPermission() {
        if (Build.VERSION.SDK_INT in 23..32) {
            activity.requestPermissions(
                arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE),
                REQ_FONT_STORAGE
            )
        } else if (Build.VERSION.SDK_INT >= 30) {
            requestAllFilesAccess()
        }
    }

    fun fontScanReady(): Boolean = fonts.canScan()
    fun canScanStorage(): Boolean = fonts.canScan()
    fun requestStorageScanPermission() = requestFontScanPermission()

    fun showBackupOptions() {
        state = state.copy(sheet = Sheet.BackupOptions())
        notifyNow()
    }

    fun updateBackupOptions(options: Sheet.BackupOptions) {
        if (state.sheet is Sheet.BackupOptions) {
            state = state.copy(sheet = options)
            notifyOverlay()
        }
    }

    fun exportBackup(includeWallpaper: Boolean, includeFont: Boolean) {
        pendingBackupWallpaper = includeWallpaper
        pendingBackupFont = includeFont
        if (Build.VERSION.SDK_INT >= 19) {
            val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "application/x-ipbk"
                putExtra(Intent.EXTRA_TITLE, "paper-backup.ipbk")
            }
            if (runCatching { activity.startActivityForResult(intent, REQ_EXPORT) }.isSuccess) return
        }
        // API 17–18 has no document picker; write to shared storage instead.
        exportBackupToStorage()
    }

    fun onBackupExport(uri: Uri?) {
        if (uri == null) return
        val export = prepareBackupExport()
        io.execute {
            val ok = runCatching {
                activity.contentResolver.openOutputStream(uri)?.use { raw ->
                    writeBackupZip(raw, export)
                } != null
            }.getOrDefault(false)
            activity.runOnUiThread {
                flash(if (ok) "已导出备份 .ipbk" else "导出失败")
            }
        }
    }

    private class BackupExport(
        val envelope: JSONObject,
        val portrait: File?,
        val landscape: File?,
        val font: File?
    )

    private fun prepareBackupExport(): BackupExport {
        val includeWallpaper = pendingBackupWallpaper
        val includeFont = pendingBackupFont
        val config = configRepo.current()
        val portraitSource = if (includeWallpaper) findWallpaperSource(config, false) else null
        val landscapeSource = if (includeWallpaper) findWallpaperSource(config, true) else null
        val fontSource = if (includeFont) File(config.fontPath).takeIf { it.isFile && it.canRead() } else null
        val configJson = configRepo.exportJson().apply {
            // Paths from the old device are meaningless after restore. Assets
            // are restored from the package entries instead.
            put("wallpaperPath", "")
            put("landscapeWallpaperPath", "")
            put("fontPath", "")
        }
        val envelope = JSONObject().apply {
            put("version", 2)
            put("format", "ipbk")
            put("createdAt", System.currentTimeMillis())
            put("includesWallpaper", portraitSource != null || landscapeSource != null)
            put("includesFont", fontSource != null)
            put("config", configJson)
            put("apps", appData.exportJson())
        }
        return BackupExport(envelope, portraitSource, landscapeSource, fontSource)
    }

    private fun writeBackupZip(output: java.io.OutputStream, export: BackupExport) {
        ZipOutputStream(BufferedOutputStream(output)).use { zip ->
            writeZipText(zip, "backup.json", export.envelope.toString(2))
            export.portrait?.let { copyToZip(zip, "wallpaper.img", it) }
            export.landscape?.let { copyToZip(zip, "wallpaper-landscape.img", it) }
            export.font?.let { copyToZip(zip, "font.bin", it) }
        }
    }

    private fun exportBackupToStorage() {
        val export = prepareBackupExport()
        io.execute {
            val dir = directExportDir()
            val dest = File(dir, "paper-backup-${System.currentTimeMillis()}.ipbk")
            val ok = runCatching {
                dest.outputStream().use { out -> writeBackupZip(out, export) }
                dest.length() > 0
            }.getOrDefault(false)
            if (!ok) dest.delete()
            activity.runOnUiThread {
                flash(if (ok) "已导出到 ${dest.absolutePath}" else "导出失败")
            }
        }
    }

    private fun directExportDir(): File {
        @Suppress("DEPRECATION")
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val candidates = ArrayList<File>()
        candidates.add(downloads)
        activity.getExternalFilesDir(null)?.let { candidates.add(it) }
        candidates.add(activity.filesDir)
        return candidates.firstOrNull { (it.exists() || it.mkdirs()) && it.canWrite() }
            ?: activity.filesDir
    }

    fun importBackup() {
        val get = Intent(Intent.ACTION_GET_CONTENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        val primary = if (Build.VERSION.SDK_INT >= 19) {
            Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
                putExtra(Intent.EXTRA_MIME_TYPES, arrayOf(
                    "application/zip", "application/x-ipbk", "application/json",
                    "application/octet-stream"
                ))
            }
        } else null
        val started = (primary != null &&
            runCatching { activity.startActivityForResult(primary, REQ_IMPORT) }.isSuccess) ||
            runCatching { activity.startActivityForResult(get, REQ_IMPORT) }.isSuccess
        if (!started) flash("没有可用的文件选择器")
    }

    /** Called by an ACTION_VIEW intent (file manager opens a .ipbk). */
    fun importBackupFromUri(uri: Uri?) {
        onBackupImport(uri)
    }

    fun onBackupImport(uri: Uri?) {
        if (uri == null) return
        io.execute {
            val parsed = runCatching { readBackup(uri) }.getOrNull()
            if (parsed == null) {
                activity.runOnUiThread { flash("备份文件无效") }
                return@execute
            }
            activity.runOnUiThread { applyBackup(parsed) }
        }
    }

    private fun findWallpaperSource(config: LauncherConfig, landscape: Boolean): File? {
        val path = if (landscape) config.landscapeWallpaperPath else config.wallpaperPath
        val defaultName = if (landscape) "wallpaper-landscape.img" else "wallpaper.img"
        val candidates = ArrayList<File>()
        if (path.isNotBlank()) candidates.add(File(path))
        candidates.add(File(activity.filesDir, defaultName))
        return candidates.firstOrNull { it.isFile && it.canRead() && it.length() > 0 }
    }

    private fun writeZipText(zip: ZipOutputStream, name: String, text: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(text.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun copyToZip(zip: ZipOutputStream, name: String, source: File) {
        zip.putNextEntry(ZipEntry(name))
        source.inputStream().use { input -> input.copyTo(zip, 64 * 1024) }
        zip.closeEntry()
    }

    private data class BackupContents(
        val config: JSONObject,
        val apps: JSONObject?,
        val wallpaper: File?,
        val landscapeWallpaper: File?,
        val font: File?
    )

    private fun readBackup(uri: Uri): BackupContents? {
        val input = activity.contentResolver.openInputStream(uri) ?: return null
        BufferedInputStream(input).use { buffered ->
            buffered.mark(4)
            val magic = ByteArray(4)
            val count = buffered.read(magic)
            buffered.reset()
            val isZip = count == 4 && magic[0] == 0x50.toByte() && magic[1] == 0x4B.toByte()
            return if (isZip) readZipBackup(buffered) else readJsonBackup(buffered)
        }
    }

    private fun readJsonBackup(input: java.io.InputStream): BackupContents? {
        val text = runCatching { input.readBytesLimited(8 * 1024 * 1024).toString(Charsets.UTF_8) }
            .getOrNull() ?: return null
        val root = runCatching { JSONObject(text) }.getOrNull() ?: return null
        val config = root.optJSONObject("config")
            ?: root.takeIf { it.has("homeLayout") || it.has("clockStyle") }
            ?: return null
        return BackupContents(config, root.optJSONObject("apps"), null, null, null)
    }

    private fun readZipBackup(input: java.io.InputStream): BackupContents? {
        var config: JSONObject? = null
        var apps: JSONObject? = null
        var wallpaper: File? = null
        var landscapeWallpaper: File? = null
        var font: File? = null
        val tmpWallpaper = File(activity.cacheDir, "backup-wallpaper.tmp")
        val tmpLandscapeWallpaper = File(activity.cacheDir, "backup-wallpaper-landscape.tmp")
        val tmpFont = File(activity.cacheDir, "backup-font.tmp")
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
        return BackupContents(config, apps, wallpaper, landscapeWallpaper, font)
    }

    private fun java.io.InputStream.readBytesLimited(limit: Int): ByteArray {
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

    private fun applyBackup(contents: BackupContents) {
        configRepo.importJson(contents.config)
        val imported = configRepo.current()
        var fallback = false

        fun installWallpaper(file: File?, dest: File): String {
            if (file == null) return ""
            dest.delete()
            val moved = file.renameTo(dest)
            val ok = if (moved) {
                dest.length() > 0
            } else {
                runCatching {
                    file.inputStream().use { input ->
                        dest.outputStream().use { output -> input.copyTo(output, 64 * 1024) }
                    }
                    dest.length() > 0
                }.getOrDefault(false)
            }
            file.delete()
            if (ok) return dest.absolutePath
            fallback = true
            return ""
        }

        val portraitFile = contents.wallpaper
        val portraitPath = installWallpaper(
            portraitFile, File(activity.filesDir, "wallpaper.img")
        )
        if (portraitFile == null && imported.wallpaper == WallpaperKind.IMAGE) fallback = true
        val portraitKind = if (portraitPath.isBlank() && imported.wallpaper == WallpaperKind.IMAGE) {
            WallpaperKind.PAPER
        } else imported.wallpaper

        val landscapeFile = contents.landscapeWallpaper
        val landscapePath = installWallpaper(
            landscapeFile, File(activity.filesDir, "wallpaper-landscape.img")
        )
        if (landscapeFile == null && imported.landscapeWallpaper == WallpaperKind.IMAGE) fallback = true
        val landscapeKind = if (landscapePath.isBlank() &&
            imported.landscapeWallpaper == WallpaperKind.IMAGE
        ) WallpaperKind.PAPER else imported.landscapeWallpaper

        val fontDest = File(File(activity.filesDir, "fonts").apply { mkdirs() }, "restored.ttf")
        var fontPath = ""
        var fontName = ""
        val fontFile = contents.font
        if (fontFile != null) {
            fontDest.delete()
            val moved = fontFile.renameTo(fontDest)
            val ok = if (moved) {
                runCatching { Typeface.createFromFile(fontDest) != null }.getOrDefault(false)
            } else {
                runCatching {
                    fontFile.inputStream().use { input ->
                        fontDest.outputStream().use { output -> input.copyTo(output, 64 * 1024) }
                    }
                    Typeface.createFromFile(fontDest) != null
                }.getOrDefault(false)
            }
            if (ok) {
                fontPath = fontDest.absolutePath
                fontName = imported.fontName.ifBlank { "恢复的字体" }
            } else {
                fallback = true
            }
        } else {
            if (imported.fontPath.isNotBlank()) fallback = true
        }
        fontFile?.delete()

        configRepo.update { current ->
            current.copy(
                wallpaper = portraitKind,
                wallpaperPath = portraitPath,
                landscapeWallpaper = landscapeKind,
                landscapeWallpaperPath = landscapePath,
                fontPath = fontPath,
                fontName = fontName
            )
        }
        contents.apps?.let { appData.importJson(it) }
        appRepo.invalidate()
        reloadApps()
        state = state.copy(
            screen = Screen.Home, homePage = 0, appsPage = 0,
            settingsPage = 0, manageMode = false, selected = emptySet(), sheet = null
        )
        notifyNow()
        flash(if (fallback) "已恢复设置（缺失的壁纸/字体会回退默认）" else "已恢复设置")
    }

    fun resetConfig() {
        configRepo.update { LauncherConfig(firstRunDone = true) }
        flash("已恢复默认设置")
    }

    fun finishSetup() {
        configRepo.setFirstRunDone()
        state = state.copy(screen = Screen.Home)
        notifyNow()
    }

    fun showTextInput(title: String, initial: String, onSave: (String) -> Unit) {
        state = state.copy(sheet = Sheet.TextInput(title, initial, onSave))
        notifyOverlay()
    }

    fun onWifiClick() {
        SystemStatus.toggleWifi(activity)
        activity.tick()
    }

    fun onBluetoothClick() {
        if (Build.VERSION.SDK_INT >= 31 && !SystemStatus.canUseBluetooth(activity)) {
            pendingBluetooth = true
            activity.requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), REQ_BLUETOOTH)
            return
        }
        if (!SystemStatus.toggleBluetooth(activity)) {
            SystemStatus.openBluetoothSettings(activity)
        }
        activity.tick()
    }

    fun onRequestPermissionsResult(requestCode: Int, granted: Boolean) {
        when (requestCode) {
            REQ_BLUETOOTH -> {
                if (granted) SystemStatus.toggleBluetooth(activity)
                else SystemStatus.openBluetoothSettings(activity)
                pendingBluetooth = false
                activity.tick()
            }
            REQ_TRANSFER_STORAGE -> onTransferStorageResult(granted)
            REQ_FONT_STORAGE -> activity.render()
        }
    }

    private fun deviceAdmin(): ComponentName = ComponentName(activity, LockAdminReceiver::class.java)

    private fun adminActive(): Boolean {
        val dpm = activity.getSystemService(Activity.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        return runCatching { dpm.isAdminActive(deviceAdmin()) }.getOrDefault(false)
    }

    fun lockScreen() {
        val dpm = activity.getSystemService(Activity.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        if (adminActive()) {
            runCatching { dpm.lockNow() }.onFailure { flash("锁屏失败：${it.message}") }
            return
        }
        showSheet(Sheet.AdminGuide)
    }

    fun startDeviceAdminSetup() {
        pendingAdminLock = true
        val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, deviceAdmin())
            .putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                activity.getString(R.string.lock_admin_description)
            )
        val started = runCatching {
            activity.startActivityForResult(intent, REQ_DEVICE_ADMIN)
        }.isSuccess
        if (!started) {
            runCatching { activity.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) }
            flash("请在系统设置中启用设备管理器")
        }
    }

    fun onDeviceAdminResult() {
        if (adminActive()) {
            pendingAdminLock = false
            val dpm = activity.getSystemService(Activity.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            runCatching { dpm.lockNow() }
        } else {
            pendingAdminLock = false
            flash("设备管理器未激活，无法锁屏")
        }
    }

    fun checkPendingAdminLock() {
        if (pendingAdminLock && adminActive()) {
            pendingAdminLock = false
            val dpm = activity.getSystemService(Activity.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            runCatching { dpm.lockNow() }
        }
    }

    fun openTransfer() {
        if (transferServer != null) return
        if (!transferFallback && Build.VERSION.SDK_INT in 23..28 &&
            activity.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            activity.requestPermissions(
                arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE),
                REQ_TRANSFER_STORAGE
            )
            return
        }
        val dir = ink.paper.data.TransferStorage.resolve(activity)
        transferDirectory = dir
        transferPath = dir.absolutePath
        var started = false
        var port = 0
        for (candidate in 20000..30000 step 7) {
            val server = WifiTransferServer(candidate, dir)
            if (server.start()) {
                transferServer = server
                port = candidate
                started = true
                break
            }
        }
        if (!started) {
            transferUrl = ""
            flash("无法启动 WiFi 传输服务")
            return
        }
        val ip = wifiIp() ?: "127.0.0.1"
        transferUrl = "http://$ip:$port"
    }

    fun onTransferStorageResult(granted: Boolean) {
        if (!granted) {
            transferFallback = true
            flash("未授予存储权限，文件将保存到应用目录")
        }
        openTransfer()
        activity.render()
    }

    fun transferDir(): File? = transferDirectory

    fun needsAllFilesAccess(): Boolean =
        Build.VERSION.SDK_INT >= 30 && !android.os.Environment.isExternalStorageManager()

    fun requestAllFilesAccess() {
        if (Build.VERSION.SDK_INT < 30) return
        runCatching {
            activity.startActivityForResult(
                Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    android.net.Uri.parse("package:" + activity.packageName)
                ),
                REQ_ALL_FILES
            )
        }.onFailure {
            runCatching {
                activity.startActivityForResult(
                    Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
                    REQ_ALL_FILES
                )
            }
        }
    }

    fun onAllFilesResult() {
        if (Build.VERSION.SDK_INT >= 30 && android.os.Environment.isExternalStorageManager()) {
            closeTransfer()
            transferFallback = false
            openTransfer()
        }
        activity.render()
    }

    fun closeTransfer() {
        transferServer?.stop()
        transferServer = null
        transferUrl = ""
        transferDirectory = null
    }

    fun transferQr(sizePx: Int): android.graphics.Bitmap? {
        if (!QrCodes.isSupported() || transferUrl.isBlank()) return null
        return runCatching { QrCodes.generate(transferUrl, sizePx) }.getOrNull()
    }

    fun flash(message: String) {
        activity.showFlash(message)
    }

    fun onPackageChanged(pkg: String) = onPackagesChanged(listOf(pkg))

    fun onPackagesChanged(packages: Collection<String>) {
        if (packages.isEmpty()) return
        for (pkg in packages) {
            appRepo.invalidatePackage(pkg)
            icons.invalidatePackage(pkg)
        }
        reloadApps()
    }

    fun destroy() {
        destroyed = true
        closeTransfer()
        io.shutdownNow()
    }

    private fun notifyNow() {
        if (destroyed) return
        activity.render()
        onChanged?.invoke()
    }

    /** Sheet-only changes: repaint the overlay without rebuilding the page. */
    private fun notifyOverlay() {
        if (destroyed) return
        activity.renderOverlayOnly()
        onChanged?.invoke()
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

    companion object {
        const val REQ_UNINSTALL = 1001
        const val REQ_WALLPAPER = 1002
        const val REQ_FONT = 1003
        const val REQ_EXPORT = 1004
        const val REQ_IMPORT = 1005
        const val REQ_BLUETOOTH = 1006
        const val REQ_TRANSFER_STORAGE = 1007
        const val REQ_ALL_FILES = 1008
        const val REQ_FONT_STORAGE = 1009
        const val REQ_DEVICE_ADMIN = 1010
    }
}
