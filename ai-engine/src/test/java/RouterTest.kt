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

class BudgetTest {
    private val device=Health(false,23*GB,24*GB,0,90,false)
    @Test fun imageOverhead() {
        device.checkBudget(20,18*GB,true)
        assertThrows(IllegalStateException::class.java) { device.checkBudget(20,18*GB+1,true) }
        assertThrows(IllegalArgumentException::class.java) { device.checkBudget(21,19*GB,false) }
    }
    @Test fun physicalMemoryAndThermal() {
        assertThrows(IllegalStateException::class.java) { device.copy(available=5*GB).checkBudget(20,5*GB,false) }
        assertThrows(IllegalStateException::class.java) { device.copy(thermal=4).checkBudget(20,1*GB,true) }
    }
}
