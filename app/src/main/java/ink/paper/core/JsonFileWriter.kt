package ink.paper.core

import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Persists a JSON state file on a background thread. Repeated writes are
 * coalesced: only the newest snapshot reaches the disk, so bursts of state
 * changes never block the UI thread or queue up redundant I/O.
 */
class JsonFileWriter(
    private val file: File,
    threadName: String,
    private val pretty: Boolean = false
) {
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, threadName).apply { isDaemon = true }
    }
    private val pending = AtomicReference<JSONObject?>(null)
    private val scheduled = AtomicBoolean(false)
    private val writeLock = Any()

    fun write(snapshot: JSONObject) {
        pending.set(snapshot)
        schedule()
    }

    /** Writes the newest pending snapshot synchronously. */
    fun flushNow() {
        synchronized(writeLock) {
            pending.getAndSet(null)?.let { writeNow(it) }
        }
    }

    private fun schedule() {
        if (!scheduled.compareAndSet(false, true)) return
        executor.execute {
            // Clear the flag before taking the snapshot: a producer that
            // arrives afterwards will schedule another pass.
            scheduled.set(false)
            synchronized(writeLock) {
                pending.getAndSet(null)?.let { writeNow(it) }
            }
            if (pending.get() != null) schedule()
        }
    }

    private fun writeNow(snapshot: JSONObject) {
        val text = if (pretty) snapshot.toString(2) else snapshot.toString()
        val tmp = File(file.parentFile, file.name + ".tmp")
        runCatching {
            tmp.writeText(text, Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.delete()
                if (!tmp.renameTo(file)) {
                    file.writeText(text, Charsets.UTF_8)
                    tmp.delete()
                }
            }
        }.onFailure { tmp.delete() }
    }
}
