package ink.paper.core

import android.graphics.Typeface

enum class HomeLayout { ICON, TEXT }
enum class Density { COMFORT, STANDARD, COMPACT }
enum class AppSort { PINNED, USAGE, NAME }
enum class ClockStyle {
    SIGNATURE, COLON, STACKED, SEGMENT, PILL, FLIP,
    ROUND, VSPLIT, HORIZONTAL, OUTLINE, ANALOG, MATRIX
}
enum class ClockSize { S, M, L }
enum class ClockPosition { TOP, MIDDLE, BOTTOM }
enum class Align { START, CENTER, END }
enum class WallpaperKind { PAPER, FIBER, GRID, DOTS, IMAGE }
enum class Dim { NONE, LIGHT, MEDIUM, STRONG }
enum class TextScale { S, M, L, XL }
enum class FontWeight { NORMAL, BOLD, HEAVY }
enum class IconStyle { SYSTEM, LINE }
enum class SettingsCategory {
    HOME, CLOCK, APPEARANCE, APPS, SYSTEM
}

enum class ConfigScope {
    HOME, CLOCK, APPEARANCE, APPS, SYSTEM
}

data class LauncherConfig(
    val schema: Int = 3,
    val homeLayout: HomeLayout = HomeLayout.ICON,
    val density: Density = Density.STANDARD,
    val gridLines: Boolean = true,
    val sort: AppSort = AppSort.USAGE,
    val slogan: String = "好用的话，给猫猫打赏猫条哦~",
    val sloganOn: Boolean = true,
    val hideBars: Boolean = true,

    val clockStyle: ClockStyle = ClockStyle.SIGNATURE,
    val clockSize: ClockSize = ClockSize.M,
    val clockPosition: ClockPosition = ClockPosition.MIDDLE,
    val clockAlign: Align = Align.CENTER,
    val showDate: Boolean = true,

    val wallpaper: WallpaperKind = WallpaperKind.PAPER,
    val dim: Dim = Dim.MEDIUM,
    val wallpaperPath: String = "",
    val landscapeWallpaper: WallpaperKind = WallpaperKind.PAPER,
    val landscapeWallpaperPath: String = "",
    val fontPath: String = "",
    val fontName: String = "",
    val textScale: TextScale = TextScale.M,
    val fontWeight: FontWeight = FontWeight.NORMAL,
    val textHomeSize: TextScale = TextScale.M,
    val textAlign: Align = Align.START,
    val textPositionPercent: Int = -1,
    val clockPositionPercent: Int = 50,

    val iconStyle: IconStyle = IconStyle.LINE,
    val iconPack: String = "",
    val drawerShowsHidden: Boolean = false,

    val firstRunDone: Boolean = false
) {
    fun scopesOf(other: LauncherConfig): Set<ConfigScope> {
        if (this == other) return emptySet()
        val out = LinkedHashSet<ConfigScope>()
        if (homeLayout != other.homeLayout || density != other.density || gridLines != other.gridLines ||
            slogan != other.slogan || sloganOn != other.sloganOn || sort != other.sort ||
            textHomeSize != other.textHomeSize || textAlign != other.textAlign ||
            textPositionPercent != other.textPositionPercent
        ) out.add(ConfigScope.HOME)
        if (clockStyle != other.clockStyle || clockSize != other.clockSize ||
            clockPosition != other.clockPosition || clockAlign != other.clockAlign ||
            clockPositionPercent != other.clockPositionPercent || showDate != other.showDate
        ) out.add(ConfigScope.CLOCK)
        if (wallpaper != other.wallpaper || dim != other.dim || wallpaperPath != other.wallpaperPath ||
            landscapeWallpaper != other.landscapeWallpaper ||
            landscapeWallpaperPath != other.landscapeWallpaperPath ||
            fontPath != other.fontPath || fontName != other.fontName || textScale != other.textScale ||
            fontWeight != other.fontWeight || hideBars != other.hideBars
        ) out.add(ConfigScope.APPEARANCE)
        if (iconStyle != other.iconStyle || iconPack != other.iconPack ||
            drawerShowsHidden != other.drawerShowsHidden
        ) out.add(ConfigScope.APPS)
        if (firstRunDone != other.firstRunDone) out.add(ConfigScope.SYSTEM)
        if (out.isEmpty()) out.add(ConfigScope.HOME)
        return out
    }
}

data class AppEntry(
    val packageName: String,
    val activityName: String,
    val label: String,
    val resolveInfo: android.content.pm.ResolveInfo,
    val hidden: Boolean = false,
    val pinned: Boolean = false
)

sealed class Screen {
    data object Home : Screen()
    data object Apps : Screen()
    data object SettingsHome : Screen()
    data class Settings(val category: SettingsCategory) : Screen()
    data object ClockGallery : Screen()
    data object FontPicker : Screen()
    data object WallpaperPicker : Screen()
    data object Transfer : Screen()
    data object Help : Screen()
    data object About : Screen()
    data object Setup : Screen()
}

sealed class Sheet {
    data class AppActions(val app: AppEntry) : Sheet()
    data object ConfirmReset : Sheet()
    data class TextInput(val title: String, val initial: String, val onSave: (String) -> Unit) : Sheet()
    data object AdminGuide : Sheet()
    data class BackupOptions(
        val includeWallpaper: Boolean = true,
        val includeFont: Boolean = true
    ) : Sheet()
}

data class LauncherState(
    val screen: Screen = Screen.Home,
    val homePage: Int = 0,
    val appsPage: Int = 0,
    val settingsPage: Int = 0,
    val manageMode: Boolean = false,
    val selected: Set<String> = emptySet(),
    val sheet: Sheet? = null,
    val setupPage: Int = 0
)

class UiFonts(
    val display: Typeface,
    val ui: Typeface
)
