package ink.paper.core

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * Single source of truth for user configuration. Values are semantic: no
 * screen pixels, no row/column counts, no absolute offsets.
 */
class ConfigRepository(context: Context) {

    private val file = File(context.filesDir, "launcher.json")
    private var state: LauncherConfig = load()
    private val listeners = ArrayList<(LauncherConfig, Set<ConfigScope>) -> Unit>()

    fun current(): LauncherConfig = state

    fun addListener(listener: (LauncherConfig, Set<ConfigScope>) -> Unit) {
        listeners.add(listener)
    }

    fun update(transform: (LauncherConfig) -> LauncherConfig): LauncherConfig {
        val old = state
        val next = transform(old)
        if (next == old) return next
        state = next
        persist(next)
        val scopes = old.scopesOf(next)
        for (listener in listeners.toList()) listener(next, scopes)
        return next
    }

    fun setFirstRunDone() = update { it.copy(firstRunDone = true) }

    private fun load(): LauncherConfig {
        if (!file.exists()) return LauncherConfig()
        return runCatching {
            val o = JSONObject(file.readText(Charsets.UTF_8))
            val oldSchema = o.optInt("schema", 1)
            val parsed = LauncherConfig(
                schema = oldSchema,
                homeLayout = enumOf(o.optString("homeLayout"), HomeLayout.ICON),
                density = enumOf(o.optString("density"), Density.STANDARD),
                gridLines = o.optBoolean("gridLines", true),
                sort = enumOf(o.optString("sort"), AppSort.USAGE),
                slogan = o.optString("slogan", "好用的话，给猫猫打赏猫条哦~"),
                sloganOn = o.optBoolean("sloganOn", true),
                hideBars = o.optBoolean("hideBars", true),
                clockStyle = enumOf(o.optString("clockStyle"), ClockStyle.SIGNATURE),
                clockSize = enumOf(o.optString("clockSize"), ClockSize.M),
                clockPosition = enumOf(o.optString("clockPosition"), ClockPosition.MIDDLE),
                clockAlign = enumOf(o.optString("clockAlign"), Align.CENTER),
                showDate = o.optBoolean("showDate", true),
                wallpaper = enumOf(o.optString("wallpaper"), WallpaperKind.PAPER),
                dim = enumOf(o.optString("dim"), Dim.MEDIUM),
                wallpaperPath = o.optString("wallpaperPath", ""),
                landscapeWallpaper = enumOf(
                    o.optString("landscapeWallpaper"),
                    enumOf(o.optString("wallpaper"), WallpaperKind.PAPER)
                ),
                landscapeWallpaperPath = o.optString(
                    "landscapeWallpaperPath", o.optString("wallpaperPath", "")
                ),
                fontPath = o.optString("fontPath", ""),
                fontName = o.optString("fontName", ""),
                textScale = enumOf(o.optString("textScale"), TextScale.M),
                fontWeight = enumOf(o.optString("fontWeight"), FontWeight.NORMAL),
                textHomeSize = enumOf(o.optString("textHomeSize"), TextScale.M),
                textAlign = enumOf(o.optString("textAlign"), Align.START),
                textPositionPercent = o.optInt("textPositionPercent", -1),
                clockPositionPercent = o.optInt(
                    "clockPositionPercent", o.optInt("positionPercent", 50)
                ),
                iconStyle = enumOf(o.optString("iconStyle"), IconStyle.LINE),
                iconPack = o.optString("iconPack", ""),
                drawerShowsHidden = o.optBoolean("drawerShowsHidden", false),
                firstRunDone = o.optBoolean("firstRunDone", false)
            )
            var cfg = parsed
            if (oldSchema < 2) {
                cfg = cfg.copy(
                    schema = 2,
                    homeLayout = HomeLayout.ICON,
                    density = Density.STANDARD,
                    gridLines = true,
                    sort = AppSort.USAGE,
                    slogan = "好用的话，给猫猫打赏猫条哦~",
                    sloganOn = true,
                    hideBars = true,
                    clockSize = ClockSize.M,
                    clockPosition = ClockPosition.MIDDLE,
                    clockAlign = Align.CENTER,
                    clockPositionPercent = 50
                )
            }
            if (oldSchema < 3) {
                cfg = cfg.copy(
                    schema = 3,
                    landscapeWallpaper = cfg.wallpaper,
                    landscapeWallpaperPath = cfg.wallpaperPath
                )
                persist(cfg)
            }
            cfg
        }.getOrDefault(LauncherConfig())
    }

    private fun persist(config: LauncherConfig) {
        val o = JSONObject().apply {
            put("schema", config.schema)
            put("homeLayout", config.homeLayout.name)
            put("density", config.density.name)
            put("gridLines", config.gridLines)
            put("sort", config.sort.name)
            put("slogan", config.slogan)
            put("sloganOn", config.sloganOn)
            put("hideBars", config.hideBars)
            put("clockStyle", config.clockStyle.name)
            put("clockSize", config.clockSize.name)
            put("clockPosition", config.clockPosition.name)
            put("clockAlign", config.clockAlign.name)
            put("showDate", config.showDate)
            put("wallpaper", config.wallpaper.name)
            put("dim", config.dim.name)
            put("wallpaperPath", config.wallpaperPath)
            put("landscapeWallpaper", config.landscapeWallpaper.name)
            put("landscapeWallpaperPath", config.landscapeWallpaperPath)
            put("fontPath", config.fontPath)
            put("fontName", config.fontName)
            put("textScale", config.textScale.name)
            put("fontWeight", config.fontWeight.name)
            put("textHomeSize", config.textHomeSize.name)
            put("textAlign", config.textAlign.name)
            put("textPositionPercent", config.textPositionPercent)
            put("clockPositionPercent", config.clockPositionPercent)
            put("iconStyle", config.iconStyle.name)
            put("iconPack", config.iconPack)
            put("drawerShowsHidden", config.drawerShowsHidden)
            put("firstRunDone", config.firstRunDone)
        }
        val tmp = File(file.parentFile, file.name + ".tmp")
        runCatching {
            tmp.writeText(o.toString(2), Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.delete()
                if (!tmp.renameTo(file)) {
                    file.writeText(o.toString(2), Charsets.UTF_8)
                    tmp.delete()
                }
            }
        }.onFailure { tmp.delete() }
    }

    /** Export / import helpers for backup. */
    fun exportJson(): JSONObject = JSONObject().apply {
        put("schema", state.schema)
        put("homeLayout", state.homeLayout.name)
        put("density", state.density.name)
        put("gridLines", state.gridLines)
        put("sort", state.sort.name)
        put("slogan", state.slogan)
        put("sloganOn", state.sloganOn)
        put("hideBars", state.hideBars)
        put("clockStyle", state.clockStyle.name)
        put("clockSize", state.clockSize.name)
        put("clockPosition", state.clockPosition.name)
        put("clockAlign", state.clockAlign.name)
        put("showDate", state.showDate)
        put("wallpaper", state.wallpaper.name)
        put("dim", state.dim.name)
        put("wallpaperPath", state.wallpaperPath)
        put("landscapeWallpaper", state.landscapeWallpaper.name)
        put("landscapeWallpaperPath", state.landscapeWallpaperPath)
        put("fontPath", state.fontPath)
        put("fontName", state.fontName)
        put("textScale", state.textScale.name)
        put("fontWeight", state.fontWeight.name)
        put("textHomeSize", state.textHomeSize.name)
        put("textAlign", state.textAlign.name)
        put("textPositionPercent", state.textPositionPercent)
        put("clockPositionPercent", state.clockPositionPercent)
        put("iconStyle", state.iconStyle.name)
        put("iconPack", state.iconPack)
        put("drawerShowsHidden", state.drawerShowsHidden)
        put("firstRunDone", state.firstRunDone)
    }

    fun importJson(o: JSONObject) {
        val next = LauncherConfig(
            schema = 3,
            homeLayout = enumOf(o.optString("homeLayout"), HomeLayout.ICON),
            density = enumOf(o.optString("density"), Density.STANDARD),
            gridLines = o.optBoolean("gridLines", true),
            sort = enumOf(o.optString("sort"), AppSort.USAGE),
            slogan = o.optString("slogan", "好用的话，给猫猫打赏猫条哦~"),
            sloganOn = o.optBoolean("sloganOn", true),
            hideBars = o.optBoolean("hideBars", true),
            clockStyle = enumOf(o.optString("clockStyle"), ClockStyle.SIGNATURE),
            clockSize = enumOf(o.optString("clockSize"), ClockSize.M),
            clockPosition = enumOf(o.optString("clockPosition"), ClockPosition.MIDDLE),
            clockAlign = enumOf(o.optString("clockAlign"), Align.CENTER),
            showDate = o.optBoolean("showDate", true),
            wallpaper = enumOf(o.optString("wallpaper"), WallpaperKind.PAPER),
            dim = enumOf(o.optString("dim"), Dim.MEDIUM),
            wallpaperPath = o.optString("wallpaperPath", ""),
            landscapeWallpaper = enumOf(
                o.optString("landscapeWallpaper"),
                enumOf(o.optString("wallpaper"), WallpaperKind.PAPER)
            ),
            landscapeWallpaperPath = o.optString(
                "landscapeWallpaperPath", o.optString("wallpaperPath", "")
            ),
            fontPath = o.optString("fontPath", ""),
            fontName = o.optString("fontName", ""),
            textScale = enumOf(o.optString("textScale"), TextScale.M),
            fontWeight = enumOf(o.optString("fontWeight"), FontWeight.NORMAL),
            textHomeSize = enumOf(o.optString("textHomeSize"), TextScale.M),
            textAlign = enumOf(o.optString("textAlign"), Align.START),
            textPositionPercent = o.optInt("textPositionPercent", -1),
            clockPositionPercent = o.optInt("clockPositionPercent", 50),
            iconStyle = enumOf(o.optString("iconStyle"), IconStyle.LINE),
            iconPack = o.optString("iconPack", ""),
            drawerShowsHidden = o.optBoolean("drawerShowsHidden", false),
            firstRunDone = true
        )
        update { next }
    }

    private inline fun <reified T : Enum<T>> enumOf(name: String?, fallback: T): T {
        return runCatching { enumValueOf<T>(name ?: "") }.getOrDefault(fallback)
    }
}
