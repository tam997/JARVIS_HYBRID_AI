import vn.jarvis.automation.*
import org.junit.Test
import org.junit.Assert.*
import java.time.*
class RuleTest {
    @Test fun tomorrow() {
        val rule=Rule(Trigger.DAILY,"07:00","lịch\nnhắc Đi làm")
        rule.validate()
        assertEquals(23L*3600000,rule.delay(ZonedDateTime.parse("2026-01-10T08:00:00+07:00")))
        assertEquals(rule,Rule.parse(rule.encode()))
    }
    @Test fun noExternalAction() { assertThrows(IllegalArgumentException::class.java) {Rule(Trigger.DAILY,"07:00","email a").validate()} }
}
