package ink.paper.core

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

/** Hidden/pinned apps, usage counts, and the label cache. */
class AppDataStore(context: Context) {

    private val file = File(context.filesDir, "apps.json")
    private val lock = Any()
    private val localeTag: String = Locale.getDefault().toString()
    private var hidden: MutableSet<String> = LinkedHashSet()
    private var pinned: MutableSet<String> = LinkedHashSet()
    private var usage: MutableMap<String, Int> = LinkedHashMap()
    private var labels: MutableMap<String, String> = LinkedHashMap()
    private var dirty = false
    @Volatile private var revision = 0L

    init { load() }

    fun hidden(): Set<String> = synchronized(lock) { LinkedHashSet(hidden) }
    fun pinned(): Set<String> = synchronized(lock) { LinkedHashSet(pinned) }
    fun isHidden(pkg: String): Boolean = synchronized(lock) { hidden.contains(pkg) }
    fun isPinned(pkg: String): Boolean = synchronized(lock) { pinned.contains(pkg) }
    fun usageOf(pkg: String): Int = synchronized(lock) { usage[pkg] ?: 0 }

    /** Changes whenever list order, hidden/pinned state, labels, or usage can change. */
    fun revision(): Long = revision

    fun setHidden(pkg: String, value: Boolean) {
        synchronized(lock) {
            if (value) hidden.add(pkg) else hidden.remove(pkg)
            dirty = true
            revision++
        }
        flush()
    }

    fun setPinned(pkg: String, value: Boolean) {
        synchronized(lock) {
            if (value) pinned.add(pkg) else pinned.remove(pkg)
            dirty = true
            revision++
        }
        flush()
    }

    fun batchSetHidden(packages: Collection<String>, value: Boolean) {
        synchronized(lock) {
            if (value) hidden.addAll(packages) else hidden.removeAll(packages.toSet())
            dirty = true
            revision++
        }
        flush()
    }

    fun recordUsage(pkg: String) {
        synchronized(lock) {
            usage[pkg] = (usage[pkg] ?: 0) + 1
            dirty = true
            revision++
        }
        flush()
    }

    fun label(key: String, load: () -> String): String {
        synchronized(lock) { labels[key]?.let { return it } }
        val value = load()
        synchronized(lock) {
            labels[key] = value
            dirty = true
        }
        return value
    }

    fun flush() {
        val snapshot: JSONObject
        synchronized(lock) {
            if (!dirty) return
            dirty = false
            snapshot = JSONObject().apply {
                put("locale", localeTag)
                put("hidden", JSONArray(hidden.toList()))
                put("pinned", JSONArray(pinned.toList()))
                put("usage", JSONObject(usage as Map<*, *>))
                put("labels", JSONObject(labels as Map<*, *>))
            }
        }
        val tmp = File(file.parentFile, file.name + ".tmp")
        runCatching {
            tmp.writeText(snapshot.toString(), Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.delete()
                if (!tmp.renameTo(file)) file.writeText(snapshot.toString(), Charsets.UTF_8)
            }
        }.onFailure { tmp.delete() }
    }

    fun exportJson(): JSONObject = synchronized(lock) {
        JSONObject().apply {
            put("hidden", JSONArray(hidden.toList()))
            put("pinned", JSONArray(pinned.toList()))
            put("usage", JSONObject(usage as Map<*, *>))
        }
    }

    fun importJson(o: JSONObject) {
        synchronized(lock) {
            hidden.clear()
            pinned.clear()
            usage.clear()
            o.optJSONArray("hidden")?.let { for (i in 0 until it.length()) hidden.add(it.optString(i)) }
            o.optJSONArray("pinned")?.let { for (i in 0 until it.length()) pinned.add(it.optString(i)) }
            o.optJSONObject("usage")?.let { u ->
                for (key in u.keys()) usage[key] = u.optInt(key, 0)
            }
            dirty = true
            revision++
        }
        flush()
    }

    fun invalidatePackage(pkg: String) {
        synchronized(lock) {
            labels.keys.filter { it.startsWith("$pkg/") }.forEach { labels.remove(it) }
            dirty = true
            revision++
        }
        flush()
    }

    private fun load() {
        if (!file.exists()) return
        runCatching {
            val o = JSONObject(file.readText(Charsets.UTF_8))
            if (o.optString("locale", "") == localeTag) {
                o.optJSONObject("labels")?.let { l ->
                    for (key in l.keys()) labels[key] = l.optString(key)
                }
            }
            o.optJSONArray("hidden")?.let { for (i in 0 until it.length()) hidden.add(it.optString(i)) }
            o.optJSONArray("pinned")?.let { for (i in 0 until it.length()) pinned.add(it.optString(i)) }
            o.optJSONObject("usage")?.let { u ->
                for (key in u.keys()) usage[key] = u.optInt(key, 0)
            }
        }
    }
}
