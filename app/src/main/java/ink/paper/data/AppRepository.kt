package ink.paper.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import ink.paper.core.AppDataStore
import ink.paper.core.AppEntry
import ink.paper.core.AppSort
import java.util.Locale

class AppRepository(
    private val context: Context,
    private val data: AppDataStore
) {
    @Volatile private var cached: List<AppEntry>? = null

    fun load(includeHidden: Boolean): List<AppEntry> {
        val all = cached ?: loadAll().also { cached = it }
        return if (includeHidden) all else all.filter { !it.hidden }
    }

    fun sorted(entries: List<AppEntry>, sort: AppSort, limit: Int = Int.MAX_VALUE): List<AppEntry> {
        val sorted = when (sort) {
            AppSort.NAME -> entries.sortedBy { it.label.lowercase(Locale.getDefault()) }
            AppSort.USAGE -> entries.sortedWith(
                compareByDescending<AppEntry> { data.usageOf(it.packageName) }
                    .thenBy { it.label.lowercase(Locale.getDefault()) }
            )
            AppSort.PINNED -> entries.sortedWith(
                compareByDescending<AppEntry> { it.pinned }
                    .thenByDescending { data.usageOf(it.packageName) }
                    .thenBy { it.label.lowercase(Locale.getDefault()) }
            )
        }
        return if (limit == Int.MAX_VALUE) sorted else sorted.take(limit)
    }

    fun invalidate() { cached = null }

    fun invalidatePackage(pkg: String) {
        cached = null
        data.invalidatePackage(pkg)
    }

    fun launch(entry: AppEntry) {
        data.recordUsage(entry.packageName)
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setClassName(entry.packageName, entry.activityName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    private fun loadAll(): List<AppEntry> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        val resolved = pm.queryIntentActivities(intent, 0)
        val self = context.packageName
        val hidden = data.hidden()
        val pinned = data.pinned()
        val entries = ArrayList<AppEntry>(resolved.size)
        for (info in resolved) {
            val pkg = info.activityInfo.packageName
            if (pkg == self) continue
            val key = "$pkg/${info.activityInfo.name}"
            val label = data.label(key) { info.loadLabel(pm).toString() }
            entries.add(
                AppEntry(
                    packageName = pkg,
                    activityName = info.activityInfo.name,
                    label = label,
                    resolveInfo = info,
                    hidden = hidden.contains(pkg),
                    pinned = pinned.contains(pkg)
                )
            )
        }
        data.flush()
        return entries.sortedBy { it.label.lowercase(Locale.getDefault()) }
    }

    fun installIntent(pkg: String): Intent? =
        context.packageManager.getLaunchIntentForPackage(pkg)

    fun appInfoIntent(pkg: String): Intent =
        Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            .setData(android.net.Uri.parse("package:$pkg"))

    fun uninstallIntent(pkg: String): Intent =
        Intent(Intent.ACTION_DELETE, android.net.Uri.parse("package:$pkg"))
}
