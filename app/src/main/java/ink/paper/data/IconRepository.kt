package ink.paper.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import ink.paper.core.AppEntry
import ink.paper.core.IconStyle
import ink.paper.core.LauncherConfig
import ink.paper.ui.LineIconRenderer
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors

class IconRepository(context: Context) {

    data class IconPack(val packageName: String, val label: String)

    private val appContext = context.applicationContext
    private val cache = LruCache<String, Drawable>(192)
    private val systemCache = LruCache<String, Drawable>(256)
    private val cacheLock = Any()
    private val main = Handler(Looper.getMainLooper())
    private val executor = Executors.newFixedThreadPool(2) { r -> Thread(r, "icon-loader") }

    @Volatile private var iconStyle = IconStyle.LINE
    @Volatile private var iconPack = ""
    private var loadedPack: String? = null
    private var packResources: Resources? = null
    private var packMap: Map<String, String> = emptyMap()

    fun configure(config: LauncherConfig) {
        val changed = config.iconStyle != iconStyle || config.iconPack != iconPack
        iconStyle = config.iconStyle
        iconPack = config.iconPack
        if (changed) {
            synchronized(cacheLock) { cache.evictAll() }
            if (config.iconStyle == IconStyle.LINE && iconPack.isEmpty()) {
                // Re-generating is cheap enough; keep the disk cache across style switches.
            }
        }
    }

    /** Fill the system-icon cache on the IO thread so grids never start blank. */
    fun preloadSystemIcons(entries: List<AppEntry>) {
        val pm = appContext.packageManager
        for (entry in entries) {
            val key = "${entry.packageName}/${entry.activityName}"
            synchronized(cacheLock) { if (systemCache.get(key) != null) continue }
            val drawable = runCatching { entry.resolveInfo.loadIcon(pm) }.getOrNull()
            if (drawable != null) synchronized(cacheLock) { systemCache.put(key, drawable) }
        }
    }

    fun cachedSystemIcon(entry: AppEntry): Drawable? {
        val key = "${entry.packageName}/${entry.activityName}"
        return synchronized(cacheLock) { systemCache.get(key) }
    }

    fun loadAsync(entry: AppEntry, callback: (Drawable?) -> Unit) {
        val key = key(entry)
        synchronized(cacheLock) { cache.get(key) }?.let { callback(it); return }
        executor.execute {
            val drawable = load(entry)
            main.post { callback(drawable) }
        }
    }

    fun load(entry: AppEntry): Drawable? {
        val key = key(entry)
        synchronized(cacheLock) { cache.get(key) }?.let { return it }
        var drawable: Drawable? = null
        if (iconPack.isNotEmpty()) {
            drawable = loadFromPack(entry.packageName, entry.activityName, iconPack)
        }
        if (drawable == null && iconStyle == IconStyle.LINE) {
            drawable = loadLine(entry)
        }
        if (drawable == null) {
            drawable = runCatching { entry.resolveInfo.loadIcon(appContext.packageManager) }.getOrNull()
        }
        if (drawable != null) synchronized(cacheLock) { cache.put(key, drawable) }
        return drawable
    }

    fun invalidatePackage(pkg: String) {
        // Only this package's icons are stale; evicting everything makes a
        // single app update regenerate the whole grid.
        val prefix = "$pkg/"
        synchronized(cacheLock) {
            cache.snapshot().keys.filter { it.startsWith(prefix) }.forEach { cache.remove(it) }
            systemCache.snapshot().keys.filter { it.startsWith(prefix) }.forEach { systemCache.remove(it) }
        }
        runCatching {
            File(appContext.cacheDir, "line_icons").listFiles()
                ?.filter { it.name.startsWith(safe(pkg) + "_") }
                ?.forEach { it.delete() }
        }
    }

    fun findIconPacks(pm: PackageManager): List<IconPack> {
        val found = LinkedHashMap<String, String>()
        fun collect(intent: Intent) {
            val resolved = runCatching { pm.queryIntentActivities(intent, 0) }.getOrNull() ?: return
            for (ri in resolved) {
                val pkg = ri.activityInfo.packageName
                val label = runCatching {
                    pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString()
                }.getOrDefault(pkg)
                if (!found.containsKey(pkg)) found[pkg] = label
            }
        }
        collect(Intent("org.adw.launcher.icons.ACTION_PICK_ICON"))
        collect(Intent(Intent.ACTION_MAIN).addCategory("com.anddoes.launcher.THEME"))
        collect(Intent(Intent.ACTION_MAIN).addCategory("com.novalauncher.THEME"))
        collect(Intent(Intent.ACTION_MAIN).addCategory("com.teslacoilsw.launcher.THEME"))
        collect(Intent(Intent.ACTION_MAIN).addCategory("com.fede.launcher.THEME"))
        return found.map { IconPack(it.key, it.value) }
    }

    private fun key(entry: AppEntry): String =
        "${entry.packageName}/${entry.activityName}|$iconStyle|$iconPack"

    private fun safe(value: String): String =
        value.replace(Regex("[^a-zA-Z0-9_.]"), "_")

    private fun lineCacheFile(entry: AppEntry): File {
        val dir = File(appContext.cacheDir, "line_icons").apply { mkdirs() }
        return File(dir, safe("${entry.packageName}_${entry.activityName}") + ".png")
    }

    private fun loadLine(entry: AppEntry): Drawable? {
        val file = lineCacheFile(entry)
        if (file.exists()) {
            val bmp = runCatching { android.graphics.BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
            if (bmp != null) return BitmapDrawable(appContext.resources, bmp)
        }
        val original = runCatching { entry.resolveInfo.loadIcon(appContext.packageManager) }.getOrNull()
        val generated = if (original != null) {
            LineIconRenderer.fromDrawable(original, 128, appContext.resources)
        } else {
            LineIconRenderer.draw(entry.label, 128, appContext.resources)
        }
        if (generated is BitmapDrawable) {
            runCatching {
                FileOutputStream(file).use { out ->
                    generated.bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
            }
        }
        return generated
    }

    private fun loadFromPack(pkg: String, activityName: String, pack: String): Drawable? {
        val resources = ensurePack(pack) ?: return null
        val component = "ComponentInfo{$pkg/$activityName}"
        val simple = activityName.substringAfterLast('.')
        packMap[component]?.let { name ->
            val id = resources.getIdentifier(name, "drawable", pack)
            if (id != 0) return loadDrawable(resources, id)
        }
        val candidates = listOf(
            "$pkg/$activityName",
            "$pkg/$simple",
            "${pkg}_$activityName",
            "${pkg}_$simple",
            activityName,
            simple
        )
        for (candidate in candidates) {
            val id = resources.getIdentifier(candidate, "drawable", pack)
            if (id != 0) {
                loadDrawable(resources, id)?.let { return it }
            }
        }
        return null
    }

    @Suppress("DEPRECATION")
    private fun loadDrawable(resources: Resources, id: Int): Drawable? = runCatching {
        if (android.os.Build.VERSION.SDK_INT >= 21) resources.getDrawable(id, null)
        else resources.getDrawable(id)
    }.getOrNull()

    private fun ensurePack(pack: String): Resources? {
        if (loadedPack == pack && packResources != null) return packResources
        packResources = null
        packMap = emptyMap()
        loadedPack = null
        val resources = runCatching {
            appContext.packageManager.getResourcesForApplication(pack)
        }.getOrNull() ?: return null
        packResources = resources
        loadedPack = pack
        packMap = parseAppFilter(resources, pack)
        return resources
    }

    private fun parseAppFilter(resources: Resources, pack: String): Map<String, String> {
        val map = HashMap<String, String>()
        val id = resources.getIdentifier("appfilter", "xml", pack)
            .takeIf { it != 0 } ?: resources.getIdentifier("icon_pack", "xml", pack)
        if (id == 0) return map
        return runCatching {
            val parser = resources.getXml(id)
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name == "item") {
                    val component = parser.getAttributeValue(null, "component")
                    val drawable = parser.getAttributeValue(null, "drawable")
                    if (component != null && drawable != null) map[component] = drawable
                }
                event = parser.next()
            }
            map
        }.getOrDefault(map)
    }
}
