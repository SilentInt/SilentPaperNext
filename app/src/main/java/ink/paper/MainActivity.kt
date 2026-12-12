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
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import ink.paper.core.AppDataStore
import ink.paper.core.ConfigRepository
import ink.paper.core.LauncherConfig
import ink.paper.core.Align
import ink.paper.core.AppSort
import ink.paper.core.ClockPosition
import ink.paper.core.ClockSize
import ink.paper.core.ClockStyle
import ink.paper.core.Density
import ink.paper.core.FontWeight
import ink.paper.core.HomeLayout
import ink.paper.core.IconStyle
import ink.paper.core.TextScale
import ink.paper.core.Screen
import ink.paper.core.SettingsCategory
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
import ink.paper.ui.SheetViews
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
    private lateinit var sheetViews: SheetViews
    private var currentScreen: View? = null
    private var homeCache: HomeScreenView? = null
    private var homeKey: HomeContentKey? = null
    private var appsCache: AppsScreenView? = null
    private var appsKey: AppsContentKey? = null

    /** Only the config fields HomeScreenView actually reads. */
    private data class HomeContentKey(
        val layout: HomeLayout,
        val density: Density,
        val gridLines: Boolean,
        val sort: AppSort,
        val slogan: String,
        val sloganOn: Boolean,
        val hideBars: Boolean,
        val clockStyle: ClockStyle,
        val clockSize: ClockSize,
        val clockPosition: ClockPosition,
        val clockAlign: Align,
        val showDate: Boolean,
        val clockPositionPercent: Int,
        val fontPath: String,
        val textScale: TextScale,
        val fontWeight: FontWeight,
        val textHomeSize: TextScale,
        val textAlign: Align,
        val textPositionPercent: Int,
        val iconStyle: IconStyle,
        val iconPack: String,
        val revision: Long
    )

    /** Only the config fields AppsScreenView actually reads. */
    private data class AppsContentKey(
        val density: Density,
        val gridLines: Boolean,
        val sort: AppSort,
        val fontPath: String,
        val textScale: TextScale,
        val fontWeight: FontWeight,
        val iconStyle: IconStyle,
        val iconPack: String,
        val manage: Boolean,
        val revision: Long
    )

    private fun LauncherConfig.homeContentKey(revision: Long) = HomeContentKey(
        layout = homeLayout,
        density = density,
        gridLines = gridLines,
        sort = sort,
        slogan = slogan,
        sloganOn = sloganOn,
        hideBars = hideBars,
        clockStyle = clockStyle,
        clockSize = clockSize,
        clockPosition = clockPosition,
        clockAlign = clockAlign,
        showDate = showDate,
        clockPositionPercent = clockPositionPercent,
        fontPath = fontPath,
        textScale = textScale,
        fontWeight = fontWeight,
        textHomeSize = textHomeSize,
        textAlign = textAlign,
        textPositionPercent = textPositionPercent,
        iconStyle = iconStyle,
        iconPack = iconPack,
        revision = revision
    )

    private fun LauncherConfig.appsContentKey(revision: Long, manage: Boolean) = AppsContentKey(
        density = density,
        gridLines = gridLines,
        sort = sort,
        fontPath = fontPath,
        textScale = textScale,
        fontWeight = fontWeight,
        iconStyle = iconStyle,
        iconPack = iconPack,
        manage = manage,
        revision = revision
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
        sheetViews = SheetViews(this, controller, appData)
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
                val key = config.homeContentKey(controller.homeRevision())
                homeCache?.takeIf { homeKey == key }
                    ?: HomeScreenView(this, controller).also {
                        homeCache = it
                        homeKey = key
                    }
            }
            Screen.Apps -> {
                val key = config.appsContentKey(
                    controller.homeRevision(), controller.state.manageMode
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
        sheetViews.build(panel, sheet)
        overlayHost.addView(panel, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM
        ))
    }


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
        controller.ensureStatusPermissions()
        tick()
    }

    override fun onStop() {
        super.onStop()
        controller.flushPendingWrites()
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
            LauncherController.REQ_ALL_FILES -> controller.transfer.onAllFilesResult()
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
        controller.flushPendingWrites()
        controller.destroy()
    }

    private fun match(): ViewGroup.LayoutParams =
        ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
}
