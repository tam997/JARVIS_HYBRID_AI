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
