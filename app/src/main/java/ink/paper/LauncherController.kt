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
import android.provider.Settings
import ink.paper.core.AppDataStore
import ink.paper.core.AppEntry
import ink.paper.core.AppSort
import ink.paper.core.ConfigRepository
import ink.paper.core.HomeLayout
import ink.paper.core.LauncherConfig
import ink.paper.core.LauncherState
import ink.paper.core.LayoutProfile
import ink.paper.core.Screen
import ink.paper.core.SettingsCategory
import ink.paper.core.Sheet
import ink.paper.core.WallpaperKind
import ink.paper.core.WallpaperSlot
import ink.paper.core.WallpaperSlots
import ink.paper.data.AppRepository
import ink.paper.data.FontRepository
import ink.paper.data.IconRepository
import ink.paper.ui.NavLayout
import ink.paper.util.BatteryState
import ink.paper.util.NetworkState
import ink.paper.util.SystemStatus
import org.json.JSONObject
import java.io.File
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

    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "app-load") }
    @Volatile private var loadedApps: List<AppEntry> = emptyList()
    @Volatile private var loadedVersion = 0L
    private var destroyed = false

    private data class VisibleKey(val apps: Long, val revision: Long, val sort: AppSort)
    private var visibleKey: VisibleKey? = null
    private var visibleCache: List<AppEntry> = emptyList()
    private var allKey: VisibleKey? = null
    private var allCache: List<AppEntry> = emptyList()

    private var pendingBluetooth = false
    private var pendingAdminLock = false
    private var wallpaperReturnScreen: Screen? = null
    var wallpaperEditingLandscape = false
        private set
    private var pendingBackupWallpaper = true
    private var pendingBackupFont = true
    private val backupArchive = BackupArchive(activity)
    private val pickers = FilePickers(activity)
    val transfer = TransferController(activity, pickers)
    private val statusPrefs by lazy {
        activity.getSharedPreferences("status", android.content.Context.MODE_PRIVATE)
    }
    private val uninstallQueue = ArrayDeque<String>()
    private var batchUninstall = false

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
        loadedApps = runCatching { appRepo.load() }.getOrDefault(emptyList())
        loadedVersion++
        // Only the first visible page needs icons before the first frame;
        // the full list is preloaded asynchronously afterwards.
        if (config().homeLayout == HomeLayout.ICON) {
            icons.preloadSystemIcons(visibleApps().take(firstPageIconCount()))
        }
        notifyNow()
        reloadApps()
    }

    fun reloadApps() {
        io.execute {
            val list = runCatching { appRepo.load() }.getOrDefault(emptyList())
            if (destroyed) return@execute
            icons.preloadSystemIcons(list)
            if (list == loadedApps) return@execute
            loadedApps = list
            loadedVersion++
            activity.runOnUiThread { notifyNow() }
        }
    }

    private fun firstPageIconCount(): Int = runCatching {
        val config = config()
        val profile = LayoutProfile.compute(
            activity,
            NavLayout.contentWidthPx(activity),
            NavLayout.contentHeightPx(activity),
            config,
            fonts.textScale(config)
        )
        profile.grid.pageSize.coerceIn(1, 80)
    }.getOrDefault(48)

    fun visibleApps(): List<AppEntry> {
        val sort = config().sort
        val key = VisibleKey(loadedVersion, appData.revision(), sort)
        if (key == visibleKey) return visibleCache
        // loadedApps is an async snapshot; its entry.hidden can lag behind
        // appData (e.g. right after a backup restore). The live set wins.
        val list = appRepo.sorted(
            loadedApps.filter { !appData.isHidden(it.packageName) },
            sort
        )
        visibleKey = key
        visibleCache = list
        return list
    }

    fun homeRevision(): Long = appData.revision()

    fun allAppsSorted(): List<AppEntry> {
        val sort = config().sort
        val key = VisibleKey(loadedVersion, appData.revision(), sort)
        if (key == allKey) return allCache
        val list = appRepo.sorted(loadedApps, sort)
        allKey = key
        allCache = list
        return list
    }

    fun battery(): BatteryState = SystemStatus.battery(activity)
    fun network(): NetworkState = SystemStatus.network(activity)
    fun bluetoothAvailable(): Boolean = SystemStatus.canUseBluetooth(activity)

    fun navigate(screen: Screen) {
        if (state.screen is Screen.Transfer && screen !is Screen.Transfer) transfer.close()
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
        if (current is Screen.Transfer) transfer.close()
        state = state.copy(
            screen = next,
            sheet = null,
            manageMode = false,
            selected = emptySet(),
            settingsPage = if (next !== current) 0 else state.settingsPage
        )
        notifyNow()
    }

    fun setHomePageQuiet(page: Int) {
        if (state.homePage != page) state = state.copy(homePage = page)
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
        batchUninstall = true
        state = state.copy(selected = emptySet())
        notifyNow()
        startNextUninstall()
    }

    /** Uninstalls one app from its long-press action sheet. */
    fun uninstall(entry: AppEntry) {
        uninstallQueue.clear()
        uninstallQueue.add(entry.packageName)
        batchUninstall = false
        startNextUninstall()
    }

    fun onUninstallResult() {
        startNextUninstall()
    }

    private fun startNextUninstall() {
        if (uninstallQueue.isEmpty()) {
            if (batchUninstall) {
                batchUninstall = false
                exitManage()
                flash("卸载流程结束")
                reloadApps()
                return
            }
            batchUninstall = false
            reloadApps()
            return
        }
        val pkg = uninstallQueue.removeFirst()
        runCatching {
            activity.startActivityForResult(appRepo.uninstallIntent(pkg), REQ_UNINSTALL)
        }.onFailure {
            if (!batchUninstall && uninstallQueue.isEmpty()) flash("无法启动卸载")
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
        installWallpaper { file.inputStream() }
    }

    private fun installWallpaper(open: () -> java.io.InputStream?) {
        val landscape = wallpaperEditingLandscape
        io.execute {
            val dest = wallpaperDestination(landscape)
            val copied = runCatching {
                open()?.use { input ->
                    dest.outputStream().use { out -> input.copyTo(out, 64 * 1024) }
                } != null && dest.length() > 0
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

    /** Tries each intent until one resolves; returns whether a picker opened. */
    fun pickWallpaper() {
        if (!pickers.pickImage(REQ_WALLPAPER)) flash("没有可用的图片选择器")
    }

    fun onWallpaperPicked(uri: Uri?) {
        if (uri == null) {
            flash("没有选择图片")
            return
        }
        installWallpaper { activity.contentResolver.openInputStream(uri) }
    }

    fun pickFont() {
        if (!pickers.pickFont(REQ_FONT)) flash("没有可用的文件选择器")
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
            transfer.requestAllFilesAccess()
        }
    }

    fun canScanStorage(): Boolean = fonts.canScan()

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
        if (pickers.createDocument(REQ_EXPORT, "application/x-ipbk", "paper-backup.ipbk")) return
        // API 17–18 has no document picker; write to shared storage instead.
        exportBackupToStorage()
    }

    fun onBackupExport(uri: Uri?) {
        if (uri == null) return
        val export = prepareBackupExport()
        io.execute {
            val ok = runCatching {
                activity.contentResolver.openOutputStream(uri)?.use { raw ->
                    backupArchive.write(raw, export)
                } != null
            }.getOrDefault(false)
            activity.runOnUiThread {
                flash(if (ok) "已导出备份 .ipbk" else "导出失败")
            }
        }
    }

    private fun prepareBackupExport(): BackupArchive.Assets {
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
        return BackupArchive.Assets(envelope, portraitSource, landscapeSource, fontSource)
    }

    private fun exportBackupToStorage() {
        val export = prepareBackupExport()
        io.execute {
            val dir = backupArchive.exportDirectory()
            val dest = File(dir, "paper-backup-${System.currentTimeMillis()}.ipbk")
            val ok = backupArchive.writeToFile(dest, export)
            if (!ok) dest.delete()
            activity.runOnUiThread {
                flash(if (ok) "已导出到 ${dest.absolutePath}" else "导出失败")
            }
        }
    }

    fun importBackup() {
        if (!pickers.openBackup(REQ_IMPORT)) flash("没有可用的文件选择器")
    }

    fun onBackupImport(uri: Uri?) {
        if (uri == null) return
        io.execute {
            val parsed = runCatching { backupArchive.read(uri) }.getOrNull()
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

    private fun applyBackup(contents: BackupArchive.Contents) {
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

    fun openWifiSettings() {
        SystemStatus.openWifiSettings(activity)
    }

    fun openBluetoothSettings() {
        SystemStatus.openBluetoothSettings(activity)
    }

    /**
     * Requests the location / nearby-device permissions needed to show the
     * connected SSID and Bluetooth device name. Asked once per install.
     */
    fun ensureStatusPermissions() {
        if (Build.VERSION.SDK_INT < 23) return
        if (statusPrefs.getBoolean("asked", false)) return
        val network = SystemStatus.network(activity)
        val missing = ArrayList<String>(3)
        if (Build.VERSION.SDK_INT >= 27 && network.wifiEnabled &&
            activity.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            missing.add(Manifest.permission.ACCESS_FINE_LOCATION)
            missing.add(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
        if (Build.VERSION.SDK_INT >= 31 && network.bluetooth &&
            activity.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            missing.add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        if (missing.isEmpty()) return
        statusPrefs.edit().putBoolean("asked", true).apply()
        activity.requestPermissions(missing.toTypedArray(), REQ_STATUS_PERMISSIONS)
    }

    fun onWifiClick() {
        SystemStatus.toggleWifi(activity)
        ensureStatusPermissions()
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
        ensureStatusPermissions()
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
            REQ_TRANSFER_STORAGE -> transfer.onStorageResult(granted)
            REQ_FONT_STORAGE -> activity.render()
            REQ_STATUS_PERMISSIONS -> activity.tick()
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

    fun flash(message: String) {
        activity.showFlash(message)
    }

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
        transfer.close()
        io.shutdownNow()
    }

    /** Flushes queued config/app-data writes synchronously. */
    fun flushPendingWrites() {
        configRepo.flushNow()
        appData.flushNow()
    }

    private fun notifyNow() {
        if (destroyed) return
        activity.render()
    }

    /** Sheet-only changes: repaint the overlay without rebuilding the page. */
    private fun notifyOverlay() {
        if (destroyed) return
        activity.renderOverlayOnly()
    }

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
        const val REQ_STATUS_PERMISSIONS = 1011
    }
}
