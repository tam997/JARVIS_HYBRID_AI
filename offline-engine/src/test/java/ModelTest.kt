package vn.jarvis.offlineengine
import org.junit.*
import org.junit.Assert.*
import java.io.*
import kotlinx.coroutines.*

class ModelTest {
    @Test fun bytesAcrossTokens() {
        var s = ""
        val sink = Local.Sink(Job()) { s += it }
        "đẹp 🇻🇳".toByteArray().forEach { sink.piece(byteArrayOf(it)) }
        assertEquals("đẹp 🇻🇳",s)
    }
    @Test fun interruptedInstall() {
        val dir = java.nio.file.Files.createTempDirectory("model").toFile()
        val models = Models(dir)
        assertThrows(IOException::class.java) { runBlocking {
            models.install(object : InputStream() { override fun read(): Int = throw IOException() }, "a", null) {}
        } }
        assertTrue(dir.listFiles()!!.isEmpty())
        assertThrows(IllegalStateException::class.java) { runBlocking {
            models.install("GGUF".byteInputStream(), "a", DIGEST) {}
        } }
        assertTrue(dir.listFiles()!!.isEmpty())
    }
}
