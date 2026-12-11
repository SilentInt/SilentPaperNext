package ink.paper

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import ink.paper.core.AppDataStore
import ink.paper.core.ConfigRepository
import ink.paper.core.LauncherConfig
import ink.paper.core.Screen
import ink.paper.core.SettingsCategory
import ink.paper.core.Sheet
import ink.paper.data.AppRepository
import ink.paper.data.FontRepository
import ink.paper.data.IconRepository
import ink.paper.ui.AboutScreenView
import ink.paper.ui.AppsScreenView
import ink.paper.ui.BottomNavView
import ink.paper.ui.ClockGalleryView
import ink.paper.ui.FontPickerView
import ink.paper.ui.WallpaperPickerView
import ink.paper.ui.HelpScreenView
import ink.paper.ui.HomeScreenView
import ink.paper.ui.NavLayout
import ink.paper.ui.ScreenView
import ink.paper.ui.SettingsCategoryView
import ink.paper.ui.SettingsHomeView
import ink.paper.ui.SetupScreenView
import ink.paper.ui.TransferScreenView
import ink.paper.ui.WallpaperView
import ink.paper.util.Typography
import ink.paper.util.Ui

class MainActivity : Activity() {

    private lateinit var configRepo: ConfigRepository
    private lateinit var appData: AppDataStore
    private lateinit var appRepo: AppRepository
    private lateinit var icons: IconRepository
    private lateinit var fonts: FontRepository
    private lateinit var controller: LauncherController

    private lateinit var wallpaperView: WallpaperView
    private lateinit var contentHost: FrameLayout
    private lateinit var navColumn: LinearLayout
    private lateinit var bottomNav: BottomNavView
    private var navLandscape: Boolean? = null
    private lateinit var overlayHost: FrameLayout
    private lateinit var flashText: TextView
    private var currentScreen: View? = null
    private var homeCache: HomeScreenView? = null
    private var homeKey: HomeCacheKey? = null
    private var appsCache: AppsScreenView? = null
    private var appsKey: AppsCacheKey? = null

    private data class HomeCacheKey(val config: LauncherConfig, val revision: Long)
    private data class AppsCacheKey(
        val config: LauncherConfig,
        val revision: Long,
        val manage: Boolean
    )

    private val main = Handler(Looper.getMainLooper())
    private val hideFlash = Runnable { flashText.visibility = View.GONE }

    private val systemReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) = tick()
    }

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            // Batch installs/updates emit many package broadcasts; coalesce
            // them so PackageManager and icon caches are refreshed once.
            val pkg = intent?.data?.schemeSpecificPart ?: return
            pendingPackages.add(pkg)
            main.removeCallbacks(applyPackageChanges)
            main.postDelayed(applyPackageChanges, 400L)
        }
    }

    private val pendingPackages = LinkedHashSet<String>()
    private val applyPackageChanges = Runnable {
        if (pendingPackages.isNotEmpty()) {
            val packages = pendingPackages.toList()
            pendingPackages.clear()
            controller.onPackagesChanged(packages)
        }
    }

    /**
     * Adaptive logical density: a phone keeps its native dp; a wide e-ink
     * panel (or a low-density tablet) is scaled so the logical width stays
     * comfortable and the UI fills the physical panel instead of shrinking
     * into a corner. The target is 360–600dp wide.
     */
    override fun attachBaseContext(newBase: Context) {
        val dm = newBase.resources.displayMetrics
        val widthDp = if (dm.density > 0f) dm.widthPixels / dm.density else 360f
        val target = widthDp.coerceIn(360f, 600f)
        val factor = (widthDp / target).coerceIn(1f, 2.2f)
        val ctx = if (factor > 1.02f) {
            val cfg = Configuration(newBase.resources.configuration)
            cfg.densityDpi = (dm.densityDpi * factor).toInt()
            newBase.createConfigurationContext(cfg)
        } else {
            newBase
        }
        super.attachBaseContext(ctx)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configRepo = ConfigRepository(this)
        appData = AppDataStore(this)
        appRepo = AppRepository(this, appData)
        icons = IconRepository(this)
        fonts = FontRepository(this)
        controller = LauncherController(this, configRepo, appData, appRepo, icons, fonts)
        ink.paper.util.Typography.globalTypeface = fonts.customTypeface(controller.config())

        if (savedInstanceState != null) {
            val name = savedInstanceState.getString("screen")
            val pageHome = savedInstanceState.getInt("homePage", 0)
            val pageApps = savedInstanceState.getInt("appsPage", 0)
            val screen = when (name) {
                "apps" -> Screen.Apps
                "settings" -> Screen.SettingsHome
                "clockGallery" -> Screen.ClockGallery
                "fontPicker" -> Screen.FontPicker
                "wallpaperPicker" -> Screen.WallpaperPicker
                "transfer" -> Screen.Transfer
                "about" -> Screen.About
                "help" -> Screen.Help
                "setup" -> Screen.Setup
                "category" -> Screen.Settings(
                    SettingsCategory.entries.getOrElse(savedInstanceState.getInt("category", 0)) { SettingsCategory.HOME }
                )
                else -> Screen.Home
            }
            controller.restore(screen, pageHome, pageApps)
        }

        buildUi()
        applyWindow()
        configRepo.addListener { render() }
        controller.start()
        registerReceivers()
        if (savedInstanceState == null) handleBackupIntent(intent)
    }

    private fun buildUi() {
        wallpaperView = WallpaperView(this)
        contentHost = FrameLayout(this)
        bottomNav = BottomNavView(this).apply {
            onLock = { controller.lockScreen() }
            onSelect = { index ->
                controller.navigate(
                    when (index) {
                        0 -> Screen.Home
                        1 -> Screen.Apps
                        else -> Screen.SettingsHome
                    }
                )
            }
        }
        overlayHost = FrameLayout(this).apply { visibility = View.GONE }
        flashText = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTextColor(Ui.INK)
            gravity = Gravity.CENTER
            includeFontPadding = false
            setPadding(Ui.dp(this@MainActivity, 12f), Ui.dp(this@MainActivity, 6f),
                Ui.dp(this@MainActivity, 12f), Ui.dp(this@MainActivity, 6f))
            background = Ui.outline(context = this@MainActivity, radiusDp = 0f)
            visibility = View.GONE
        }

        val root = FrameLayout(this)
        root.addView(wallpaperView, match())
        navColumn = LinearLayout(this)
        root.addView(navColumn, match())
        applyNavigationLayout(force = true)
        root.addView(overlayHost, match())
        root.addView(flashText, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM
        ).apply {
            leftMargin = Ui.dp(this@MainActivity, 24f)
            rightMargin = Ui.dp(this@MainActivity, 24f)
            bottomMargin = Ui.dp(this@MainActivity, 64f)
        })
        setContentView(root)
    }

    private fun applyWindow() {
        if (Build.VERSION.SDK_INT >= 21) {
            window.statusBarColor = Ui.PAPER
            window.navigationBarColor = Ui.PAPER
        }
        if (Build.VERSION.SDK_INT >= 23) {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility =
                window.decorView.systemUiVisibility or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        }
        if (Build.VERSION.SDK_INT >= 30) {
            window.insetsController?.setSystemBarsAppearance(
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS,
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
            )
        }
    }

    fun render() {
        applyNavigationLayout()
        val config = controller.config()
        icons.configure(config)
        wallpaperView.apply(config)
        applyBars(config)
        val screen = controller.state.screen
        bottomNav.visibility = if (screen is Screen.Setup || controller.state.manageMode) View.GONE else View.VISIBLE
        val uiScale = controller.fonts.textScale(config)
        val customTypeface = controller.fonts.customTypeface(config)
        ink.paper.util.Typography.globalTypeface = customTypeface
        bottomNav.setTypeface(customTypeface ?: Typeface.create("sans-serif", Typeface.NORMAL))
        bottomNav.setScale(uiScale)
        bottomNav.setActive(
            when (screen) {
                Screen.Home -> 0
                Screen.Apps -> 1
                else -> 2
            }
        )
        val view: View = when (screen) {
            // Reuse the paged screens while their inputs are unchanged; this
            // avoids rebinding every icon when navigating back and forth.
            Screen.Home -> {
                val key = HomeCacheKey(config, controller.homeRevision())
                homeCache?.takeIf { homeKey == key }
                    ?: HomeScreenView(this, controller).also {
                        homeCache = it
                        homeKey = key
                    }
            }
            Screen.Apps -> {
                val key = AppsCacheKey(
                    config, controller.homeRevision(), controller.state.manageMode
                )
                appsCache?.takeIf { appsKey == key }
                    ?: AppsScreenView(this, controller).also {
                        appsCache = it
                        appsKey = key
                    }
            }
            Screen.SettingsHome -> SettingsHomeView(this, controller)
            is Screen.Settings -> SettingsCategoryView(this, controller, screen.category)
            Screen.ClockGallery -> ClockGalleryView(this, controller)
            Screen.FontPicker -> FontPickerView(this, controller)
            Screen.WallpaperPicker -> WallpaperPickerView(this, controller)
            Screen.Transfer -> TransferScreenView(this, controller)
            Screen.Help -> HelpScreenView(this, controller)
            Screen.About -> AboutScreenView(this, controller)
            Screen.Setup -> SetupScreenView(this, controller)
        }
        val previous = currentScreen
        currentScreen = view
        // Both calls run before the next traversal, so no frame ever shows an
        // empty host either way; detach first so two full-screen pages are
        // never attached to the same host.
        if (view !== previous || view.parent !== contentHost) {
            if (previous != null && previous !== view && previous.parent === contentHost) {
                contentHost.removeView(previous)
            }
            contentHost.addView(view, match())
        }
        if (view is ScreenView) view.onTick()
        Typography.applyToTree(view, this, config.fontWeight, customTypeface)
        Typography.applyToTree(bottomNav, this, config.fontWeight)
        renderOverlay()
        styleOverlay(customTypeface)
    }

    /**
     * Repaint only the sheet/flash layer. Opening, closing or toggling a
     * sheet leaves the page content untouched, so the screen below keeps its
     * existing views instead of being rebuilt (and fully refreshed on e-ink).
     */
    fun renderOverlayOnly() {
        renderOverlay()
        styleOverlay(controller.fonts.customTypeface(controller.config()))
    }

    private fun styleOverlay(customTypeface: Typeface?) {
        val config = controller.config()
        Typography.applyToTree(overlayHost, this, config.fontWeight, customTypeface)
        Typography.apply(flashText, this, config.fontWeight)
        if (customTypeface != null) flashText.setTypeface(customTypeface)
    }

    private fun applyNavigationLayout(force: Boolean = false) {
        val landscape = NavLayout.isLandscape(this)
        bottomNav.setSideMode(landscape)
        if (!force && navLandscape == landscape) return
        navLandscape = landscape
        navColumn.removeAllViews()
        if (landscape) {
            navColumn.orientation = LinearLayout.HORIZONTAL
            navColumn.addView(bottomNav, LinearLayout.LayoutParams(
                NavLayout.sideWidthPx(this), LinearLayout.LayoutParams.MATCH_PARENT
            ))
            navColumn.addView(contentHost, LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.MATCH_PARENT, 1f
            ))
        } else {
            navColumn.orientation = LinearLayout.VERTICAL
            navColumn.addView(contentHost, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            ))
            navColumn.addView(bottomNav, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, NavLayout.bottomHeightPx(this)
            ))
        }
    }

    private fun renderOverlay() {
        overlayHost.removeAllViews()
        val sheet = controller.state.sheet
        if (sheet == null) {
            overlayHost.visibility = View.GONE
            return
        }
        overlayHost.visibility = View.VISIBLE
        val scrim = View(this).apply {
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            setOnClickListener { controller.showSheet(null) }
        }
        overlayHost.addView(scrim, match())

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.PAPER)
            isClickable = true
            setPadding(0, 0, 0, Ui.dp(this@MainActivity, 6f))
        }
        panel.addView(View(this).apply { setBackgroundColor(Ui.INK) },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 2f)))
        when (sheet) {
            is Sheet.AppActions -> buildAppSheet(panel, sheet)
            is Sheet.ConfirmReset -> buildConfirmSheet(panel)
            is Sheet.TextInput -> buildTextSheet(panel, sheet)
            is Sheet.AdminGuide -> buildAdminSheet(panel)
            is Sheet.BackupOptions -> buildBackupSheet(panel, sheet)
        }
        overlayHost.addView(panel, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM
        ))
    }

    private fun buildAppSheet(panel: LinearLayout, sheet: Sheet.AppActions) {
        val entry = sheet.app
        sheetTitle(panel, entry.label)
        panel.addView(divider())
        sheetRow(panel, "打开") {
            closeSheet()
            controller.launch(entry)
        }
        sheetRow(panel, if (appData.isPinned(entry.packageName)) "取消固定" else "固定到主页") {
            closeSheet()
            controller.togglePin(entry)
        }
        sheetRow(panel, if (appData.isHidden(entry.packageName)) "显示应用" else "隐藏应用") {
            closeSheet()
            controller.toggleHidden(entry)
        }
        sheetRow(panel, "应用信息") {
            closeSheet()
            controller.showAppInfo(entry)
        }
        panel.addView(divider())
        sheetRow(panel, "关闭") { closeSheet() }
    }

    private fun buildConfirmSheet(panel: LinearLayout) {
        sheetTitle(panel, "恢复默认设置？", bottomDp = 6f)
        panel.addView(Ui.label(this, "主页、时钟、外观和图标设置都会恢复默认。应用数据保持不变。",
            12f, Ui.MUTED).apply {
            setPadding(Ui.dp(this@MainActivity, 20f), 0, Ui.dp(this@MainActivity, 20f),
                Ui.dp(this@MainActivity, 12f))
        })
        panel.addView(divider())
        sheetRow(panel, "取消") { closeSheet() }
        sheetRow(panel, "恢复默认") {
            closeSheet()
            controller.resetConfig()
        }
    }

    private fun buildAdminSheet(panel: LinearLayout) {
        sheetTitle(panel, "启用设备管理器锁屏", bottomDp = 6f)
        panel.addView(Ui.label(this,
            "锁屏需要系统设备管理器权限。点击“去激活”后，在系统页面勾选“纸面锁屏”，返回后即可使用右下角锁图标立即锁屏。",
            12f, Ui.MUTED).apply {
            setPadding(Ui.dp(this@MainActivity, 20f), 0, Ui.dp(this@MainActivity, 20f),
                Ui.dp(this@MainActivity, 12f))
            setLineSpacing(Ui.dp(this@MainActivity, 2f).toFloat(), 1.15f)
        })
        panel.addView(divider())
        sheetRow(panel, "取消") { closeSheet() }
        sheetRow(panel, "去激活") {
            closeSheet()
            controller.startDeviceAdminSetup()
        }
    }

    private fun buildBackupSheet(panel: LinearLayout, sheet: Sheet.BackupOptions) {
        sheetTitle(panel, "备份设置", bottomDp = 6f)
        panel.addView(Ui.label(this,
            "导出为 .ipbk 备份包。可一并打包壁纸图片和字体；恢复时若文件缺失会自动回退默认。",
            12f, Ui.MUTED).apply {
            setPadding(Ui.dp(this@MainActivity, 20f), 0, Ui.dp(this@MainActivity, 20f),
                Ui.dp(this@MainActivity, 10f))
            setLineSpacing(Ui.dp(this@MainActivity, 2f).toFloat(), 1.15f)
        })
        panel.addView(divider())
        sheetToggleRow(panel, "包含横竖屏壁纸", sheet.includeWallpaper) {
            controller.updateBackupOptions(sheet.copy(includeWallpaper = !sheet.includeWallpaper))
        }
        sheetToggleRow(panel, "包含字体文件", sheet.includeFont) {
            controller.updateBackupOptions(sheet.copy(includeFont = !sheet.includeFont))
        }
        panel.addView(divider())
        sheetRow(panel, "取消") { closeSheet() }
        sheetRow(panel, "导出 .ipbk") {
            closeSheet()
            controller.exportBackup(sheet.includeWallpaper, sheet.includeFont)
        }
    }

    private fun sheetToggleRow(panel: LinearLayout, title: String, checked: Boolean, onToggle: () -> Unit) {
        val uiScale = controller.fonts.textScale(controller.config())
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(this@MainActivity, 20f), 0, Ui.dp(this@MainActivity, 20f), 0)
            minimumHeight = Ui.dp(this@MainActivity, 44f)
            isClickable = true
            setOnClickListener { onToggle() }
        }
        row.addView(Ui.label(this, title, 13f * uiScale, Ui.INK),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(Ui.label(this, if (checked) "开" else "关", 11f * uiScale, Ui.MUTED,
            gravity = Gravity.CENTER_VERTICAL or Gravity.END))
        panel.addView(row, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this@MainActivity, 44f)
        ))
    }

    private fun buildTextSheet(panel: LinearLayout, sheet: Sheet.TextInput) {
        sheetTitle(panel, sheet.title)
        val input = EditText(this).apply {
            setText(sheet.initial)
            setSelection(text.length)
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(Ui.INK)
            setHintTextColor(Ui.MUTED)
            setPadding(Ui.dp(this@MainActivity, 12f), Ui.dp(this@MainActivity, 8f),
                Ui.dp(this@MainActivity, 12f), Ui.dp(this@MainActivity, 8f))
            background = Ui.outline(context = this@MainActivity, radiusDp = 6f)
        }
        panel.addView(input, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            leftMargin = Ui.dp(this@MainActivity, 20f)
            rightMargin = Ui.dp(this@MainActivity, 20f)
            bottomMargin = Ui.dp(this@MainActivity, 10f)
        })
        panel.addView(divider())
        sheetRow(panel, "取消") { closeSheet() }
        sheetRow(panel, "保存") {
            val value = input.text.toString().trim()
            closeSheet()
            sheet.onSave(value)
        }
    }

    private fun sheetTitle(panel: LinearLayout, text: String, bottomDp: Float = 10f) {
        val uiScale = controller.fonts.textScale(controller.config())
        panel.addView(Ui.label(this, text, 17f * uiScale, Ui.INK,
            Typeface.create("serif", Typeface.BOLD)).apply {
            setPadding(Ui.dp(this@MainActivity, 20f), Ui.dp(this@MainActivity, 12f),
                Ui.dp(this@MainActivity, 20f), Ui.dp(this@MainActivity, bottomDp))
        })
    }

    private fun sheetRow(panel: LinearLayout, text: String, click: () -> Unit) {
        val uiScale = controller.fonts.textScale(controller.config())
        panel.addView(Ui.label(this, text, 13f * uiScale, Ui.INK).apply {
            setPadding(Ui.dp(this@MainActivity, 20f), 0, Ui.dp(this@MainActivity, 20f), 0)
            minimumHeight = Ui.dp(this@MainActivity, 44f)
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            setOnClickListener { click() }
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this@MainActivity, 44f)
        ))
    }

    private fun divider(): View = View(this).apply {
        setBackgroundColor(Ui.HAIRLINE)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1)
    }

    private fun closeSheet() = controller.showSheet(null)

    fun tick() {
        (currentScreen as? ScreenView)?.onTick()
    }

    fun showFlash(message: String) {
        flashText.text = message
        flashText.visibility = View.VISIBLE
        main.removeCallbacks(hideFlash)
        main.postDelayed(hideFlash, 1800L)
    }

    private fun applyBars(config: LauncherConfig) {
        val hide = config.hideBars
        if (Build.VERSION.SDK_INT >= 30) {
            val c = window.insetsController ?: return
            if (hide) {
                c.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                c.hide(WindowInsets.Type.systemBars())
            } else {
                c.show(WindowInsets.Type.systemBars())
            }
        } else {
            @Suppress("DEPRECATION")
            val immersiveSticky =
                if (Build.VERSION.SDK_INT >= 19) View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY else 0
            @Suppress("DEPRECATION")
            val immersive = immersiveSticky or
                View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            @Suppress("DEPRECATION")
            val light = if (Build.VERSION.SDK_INT >= 23) View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR else 0
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = if (hide) immersive else View.SYSTEM_UI_FLAG_LAYOUT_STABLE or light
        }
    }

    override fun onResume() {
        super.onResume()
        applyBars(controller.config())
        controller.checkPendingAdminLock()
        tick()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.categories?.contains(Intent.CATEGORY_HOME) == true &&
            controller.config().firstRunDone
        ) {
            controller.navigate(Screen.Home)
        }
        handleBackupIntent(intent)
    }

    private fun handleBackupIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val uri = intent.data ?: return
        controller.onBackupImport(uri)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            controller.back()
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Cached paged views captured the old orientation's geometry.
        homeCache = null
        homeKey = null
        appsCache = null
        appsKey = null
        render()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        when (requestCode) {
            LauncherController.REQ_UNINSTALL -> controller.onUninstallResult()
            LauncherController.REQ_WALLPAPER -> if (resultCode == RESULT_OK) controller.onWallpaperPicked(uri)
            LauncherController.REQ_FONT -> if (resultCode == RESULT_OK) controller.onFontPicked(uri)
            LauncherController.REQ_EXPORT -> if (resultCode == RESULT_OK) controller.onBackupExport(uri)
            LauncherController.REQ_IMPORT -> if (resultCode == RESULT_OK) controller.onBackupImport(uri)
            LauncherController.REQ_ALL_FILES -> controller.onAllFilesResult()
            LauncherController.REQ_DEVICE_ADMIN -> controller.onDeviceAdminResult()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        controller.onRequestPermissionsResult(
            requestCode,
            grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED
        )
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val state = controller.state
        val name = when (state.screen) {
            Screen.Home -> "home"
            Screen.Apps -> "apps"
            Screen.SettingsHome -> "settings"
            is Screen.Settings -> "category"
            Screen.ClockGallery -> "clockGallery"
            Screen.FontPicker -> "fontPicker"
            Screen.WallpaperPicker -> "wallpaperPicker"
            Screen.Transfer -> "transfer"
            Screen.Help -> "help"
            Screen.About -> "about"
            Screen.Setup -> "setup"
        }
        outState.putString("screen", name)
        (state.screen as? Screen.Settings)?.let { outState.putInt("category", it.category.ordinal) }
        outState.putInt("homePage", state.homePage)
        outState.putInt("appsPage", state.appsPage)
    }

    private fun registerReceivers() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(android.net.wifi.WifiManager.WIFI_STATE_CHANGED_ACTION)
            addAction(android.net.ConnectivityManager.CONNECTIVITY_ACTION)
            addAction(android.bluetooth.BluetoothAdapter.ACTION_STATE_CHANGED)
        }
        val pkgFilter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(systemReceiver, filter, Context.RECEIVER_EXPORTED)
            registerReceiver(packageReceiver, pkgFilter, Context.RECEIVER_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(systemReceiver, filter)
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(packageReceiver, pkgFilter)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        main.removeCallbacksAndMessages(null)
        runCatching { unregisterReceiver(systemReceiver) }
        runCatching { unregisterReceiver(packageReceiver) }
        controller.destroy()
    }

    private fun match(): ViewGroup.LayoutParams =
        ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
}
