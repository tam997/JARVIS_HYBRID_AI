import org.junit.*
import org.junit.Assert.*
import vn.jarvis.studio.*
import java.io.*
class ZipTest {
    @Test fun zipRoundTrip() {
        val data=mapOf("src/app.kt" to "val a=1","web/index.html" to "Xin chào")
        val out=ByteArrayOutputStream()
        writeZip(out,data)
        assertEquals(data,readZip(out.toByteArray().inputStream()))
    }
    @Test fun rejectsTraversal() {
        listOf("../src.kt","/main.kt","x/../../test.js","a\\b.kt",".env","a.exe").forEach { assertFalse(validPath(it)) }
    }
    @Test fun limit() { assertThrows(IllegalStateException::class.java) { ByteArray(1024).inputStream().limited(256) } }
    @Test fun patch() { assertTrue(diff("a\nb","a\nc").contains("- b\n+ c")) }
}

class SuggestionTest {
    @Test fun singleBlock() {
        assertEquals("val a=1\n", suggestedFile("Sửa như sau\n```kt\r\nval a=1\r\n```"))
    }
    @Test fun rejectAmbiguousReply() {
        val block = "```kt\nval a=1\n```"
        listOf("chỉ giải thích", block+block, "```diff\n+ new\n```", "```kt\nabc").forEach {
            assertNull(suggestedFile(it))
        }
    }
}
