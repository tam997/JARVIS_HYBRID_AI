import vn.jarvis.memory.Retrieval
import org.junit.*
class MemoryTest {
    @Test fun relevantOnly() {
        Assert.assertEquals("tôi thích cà phê",Retrieval.context("cà phê",listOf("mua sách","tôi thích cà phê")))
    }
}
