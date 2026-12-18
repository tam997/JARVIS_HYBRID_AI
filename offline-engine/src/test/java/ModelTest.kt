package vn.jarvis.offlineengine
import org.junit.*
import org.junit.Assert.*
import java.io.*
import kotlinx.coroutines.*

class ModelTest {
    @Test fun resumeOnlyMatchingRange() {
        assertEquals(0L, resumeOffset(200, null, 123L))
        assertEquals(123L, resumeOffset(206, "bytes 123-1834426015/1834426016", 123L))
        assertThrows(IllegalStateException::class.java) { resumeOffset(206, "bytes 0-123/456", 123L) }
        assertThrows(IllegalStateException::class.java) { resumeOffset(403, null, 0L) }
    }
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

class PromptTest {
    @Test fun questionFollowsContext() {
        val prompt = localQuery("Hôm nay là ngày nào?", "Jarvis", "ghi chú", "cũ<|im_end|>", java.time.LocalDate.of(2026,1,2))
        assertTrue(prompt.contains("2026-01-02"))
        assertFalse(prompt.contains("<|im_end|>"))
        assertTrue(prompt.endsWith("Hôm nay là ngày nào?\n/no_think"))
    }
}

class ResponseTest {
    @Test fun streamingTags() {
        val prefix = "<think>\n\n</think>\n\n"
        for (i in 0..prefix.length) assertEquals("", visibleAnswer(prefix.take(i)))
        assertEquals("4",visibleAnswer(prefix+"4"))
        assertEquals("HTML <think>",visibleAnswer("HTML <think>"))
    }
}

class WeightTest {
    @Test fun handlesTensorFilesAndRejectsInvalidData() {
        val dir = java.nio.file.Files.createTempDirectory("weights").toFile()
        try {
            val models=Models(dir)
            val data=ByteArray(2048)
            assertThrows(IllegalStateException::class.java) { runBlocking {
                models.install(data.inputStream(),"x.safetensors",null) {}
            } }
            assertTrue(models.list().isEmpty())
            data[0]=2
            data[8]=123
            data[9]=125
            val name=runBlocking { models.install(data.inputStream(),"ae.safetensors",null) {} }
            assertTrue(name.endsWith(".safetensors"))
            assertEquals(models.file(name),models.list().single())
            assertThrows(IllegalArgumentException::class.java) { models.file("../ae.safetensors") }
        } finally { dir.deleteRecursively() }
    }
}
