import vn.jarvis.agent.*
import org.junit.*
import org.junit.Assert.*
class PlannerTest {
    @Test fun youtube() {
        val p=plan("Mở YouTube và tìm video hướng dẫn sửa điện thoại.\ntính 4 * 8")
        assertEquals(Tool.YOUTUBE,p.first().tool)
        assertEquals("hướng dẫn sửa điện thoại.",p.first().arg)
        assertEquals(32.0,calculate(p.last().arg),0.0)
    }
    @Test fun rejectUnknown() { assertThrows(IllegalStateException::class.java) { plan("shell id") } }
    @Test fun bounds() { assertThrows(IllegalArgumentException::class.java) { plan("báo thức 25:75") } }
    @Test fun noScriptUri() { assertThrows(IllegalArgumentException::class.java) { plan("web javascript:abc") } }
    @Test fun noSideEffectsInArgs() { assertEquals(1, plan("ghi chú mở ứng dụng Foo").size) }
}
