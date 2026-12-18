package vn.jarvis.onlineengine
import org.junit.*
import org.junit.Assert.*
import vn.jarvis.core.*
class StreamTest {
    @Test fun offlineBlocksEvenWithKey() {
        assertThrows(IllegalStateException::class.java) { Cloud(Config(),"key").request("x") }
    }
    @Test fun invalidKey() { assertTrue(httpError(401).contains("khóa")) }
    @Test fun noHttp() {
        assertThrows(IllegalArgumentException::class.java) {
            Cloud(Config(Mode.ONLINE,Provider.CUSTOM,"http://example.com","m"),"key").request("x")
        }
    }
    @Test fun streams() {
        val parts = mutableListOf<String>()
        val stream = Stream { parts.add(it) }
        stream.accept("""data: {"choices":[{"delta":{"content":"Xin"}}]}""")
        stream.accept("""data: {"delta":{"text":" chào"},"usage":{"output_tokens":3}}""")
        stream.accept("data: [DONE]")
        assertTrue(stream.finished)
        assertEquals("Xin chào",parts.joinToString(""))
        assertEquals(3,stream.result.tokens)
    }
}
