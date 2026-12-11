package ink.paper.core

/** A wallpaper value for one orientation. */
data class WallpaperSlot(val kind: WallpaperKind, val path: String)

/**
 * Portrait and landscape wallpapers are independent slots. A slot that is
 * still paper is not "set", so it borrows the other slot's wallpaper; this is
 * what makes "one paper, one picture" use the picture in both orientations.
 */
object WallpaperSlots {

    fun raw(config: LauncherConfig, landscape: Boolean): WallpaperSlot =
        if (landscape) WallpaperSlot(config.landscapeWallpaper, config.landscapeWallpaperPath)
        else WallpaperSlot(config.wallpaper, config.wallpaperPath)

    fun isSet(slot: WallpaperSlot): Boolean =
        slot.kind != WallpaperKind.PAPER &&
            (slot.kind != WallpaperKind.IMAGE || slot.path.isNotBlank())

    fun effective(config: LauncherConfig, landscape: Boolean): WallpaperSlot {
        val own = raw(config, landscape)
        val other = raw(config, !landscape)
        if (isSet(own)) return own
        if (isSet(other)) return other
        return WallpaperSlot(WallpaperKind.PAPER, "")
    }

    fun withKind(config: LauncherConfig, landscape: Boolean, kind: WallpaperKind): LauncherConfig =
        if (landscape) config.copy(landscapeWallpaper = kind)
        else config.copy(wallpaper = kind)

    fun withImage(config: LauncherConfig, landscape: Boolean, path: String): LauncherConfig =
        if (landscape) config.copy(landscapeWallpaper = WallpaperKind.IMAGE, landscapeWallpaperPath = path)
        else config.copy(wallpaper = WallpaperKind.IMAGE, wallpaperPath = path)
}
