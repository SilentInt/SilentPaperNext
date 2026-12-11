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
    // Must be initialized before `state`: load() can persist a schema upgrade.
    private val writer = JsonFileWriter(file, "config-writer", pretty = true)
    private var state: LauncherConfig = load()
    private val listeners = ArrayList<(LauncherConfig) -> Unit>()

    fun current(): LauncherConfig = state

    fun addListener(listener: (LauncherConfig) -> Unit) {
        listeners.add(listener)
    }

    fun update(transform: (LauncherConfig) -> LauncherConfig): LauncherConfig {
        val old = state
        val next = transform(old)
        if (next == old) return next
        state = next
        persist(next)
        for (listener in listeners.toList()) listener(next)
        return next
    }

    fun setFirstRunDone() = update { it.copy(firstRunDone = true) }

    private fun load(): LauncherConfig {
        if (!file.exists()) return LauncherConfig()
        return runCatching {
            val o = JSONObject(file.readText(Charsets.UTF_8))
            val oldSchema = o.optInt("schema", 1)
            var cfg = launcherConfigFromJson(o, schema = oldSchema)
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
        // Disk I/O stays off the UI thread; the newest snapshot wins.
        writer.write(config.toJson())
    }

    /** Synchronously writes any queued snapshot (used when the app stops). */
    fun flushNow() = writer.flushNow()

    /** Export / import helpers for backup. */
    fun exportJson(): JSONObject = state.toJson()

    fun importJson(o: JSONObject) {
        update { launcherConfigFromJson(o, schema = 3, firstRunDone = true) }
    }
}
