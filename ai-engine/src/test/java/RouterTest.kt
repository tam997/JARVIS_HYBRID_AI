import vn.jarvis.aiengine.*
import vn.jarvis.core.*
import org.junit.*
import org.junit.Assert.*
class RouterTest {
    val ok = Health(true,6L shl 30,12L shl 30,0,80,false)
    @Test fun offlineAlwaysLocal() = assertEquals(Route.LOCAL,route(Mode.OFFLINE,"phân tích",ok,0))
    @Test fun fallback() = assertEquals(Route.LOCAL,route(Mode.AUTO,"phân tích",ok.copy(online=false),500))
    @Test fun complex() = assertEquals(Route.ASK,route(Mode.AUTO,"phân tích",ok,500))
    @Test fun simple() = assertEquals(Route.LOCAL,route(Mode.AUTO,"Xin chào",ok,500))
    @Test fun onlineLost() = assertEquals(Route.BLOCK,route(Mode.ONLINE,"x",ok.copy(online=false),500))
    @Test fun memoryGuard() { assertThrows(IllegalStateException::class.java) { ok.tune(Config(),7L shl 30) } }
    @Test fun thermal() { assertTrue(ok.copy(thermal=3).tune(Config(),500).threads<=2) }
}
