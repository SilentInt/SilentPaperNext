package ink.paper.core

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.nio.file.Files

class JsonFileWriterTest {

    @Test
    fun flushNowWritesQueuedSnapshot() {
        val dir = Files.createTempDirectory("paper-writer").toFile()
        try {
            val file = File(dir, "state.json")
            val writer = JsonFileWriter(file, "test-writer")
            writer.write(JSONObject().put("value", 1))

            writer.flushNow()

            assertEquals(1, JSONObject(file.readText()).getInt("value"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun flushNowWritesTheNewestSnapshot() {
        val dir = Files.createTempDirectory("paper-writer").toFile()
        try {
            val file = File(dir, "state.json")
            val writer = JsonFileWriter(file, "test-writer")
            writer.write(JSONObject().put("value", 1))
            writer.write(JSONObject().put("value", 2))

            writer.flushNow()

            assertEquals(2, JSONObject(file.readText()).getInt("value"))
        } finally {
            dir.deleteRecursively()
        }
    }
}
