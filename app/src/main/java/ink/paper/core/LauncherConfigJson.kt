package ink.paper.core

import org.json.JSONObject

/**
 * The single JSON codec for [LauncherConfig]. Persistence and backup
 * export/import all go through here so the field list is maintained once.
 */
fun LauncherConfig.toJson(): JSONObject = JSONObject().apply {
    put("schema", schema)
    put("homeLayout", homeLayout.name)
    put("density", density.name)
    put("gridLines", gridLines)
    put("sort", sort.name)
    put("slogan", slogan)
    put("sloganOn", sloganOn)
    put("hideBars", hideBars)
    put("clockStyle", clockStyle.name)
    put("clockSize", clockSize.name)
    put("clockPosition", clockPosition.name)
    put("clockAlign", clockAlign.name)
    put("showDate", showDate)
    put("wallpaper", wallpaper.name)
    put("dim", dim.name)
    put("wallpaperPath", wallpaperPath)
    put("landscapeWallpaper", landscapeWallpaper.name)
    put("landscapeWallpaperPath", landscapeWallpaperPath)
    put("fontPath", fontPath)
    put("fontName", fontName)
    put("textScale", textScale.name)
    put("fontWeight", fontWeight.name)
    put("textHomeSize", textHomeSize.name)
    put("textAlign", textAlign.name)
    put("textPositionPercent", textPositionPercent)
    put("clockPositionPercent", clockPositionPercent)
    put("iconStyle", iconStyle.name)
    put("iconPack", iconPack)
    put("firstRunDone", firstRunDone)
}

fun launcherConfigFromJson(
    o: JSONObject,
    schema: Int = o.optInt("schema", 1),
    firstRunDone: Boolean = o.optBoolean("firstRunDone", false)
): LauncherConfig = LauncherConfig(
    schema = schema,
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
    firstRunDone = firstRunDone
)

private inline fun <reified T : Enum<T>> enumOf(name: String?, fallback: T): T =
    runCatching { enumValueOf<T>(name ?: "") }.getOrDefault(fallback)
