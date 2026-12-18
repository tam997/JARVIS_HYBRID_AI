import vn.jarvis.voice.wake
import org.junit.*
class VoiceTest {
    @Test fun wakeWord() {
        Assert.assertNull(wake("mở YouTube",true))
        Assert.assertEquals("đọc lịch",wake("Hey Jarvis, đọc lịch",true))
    }
}
