package vn.jarvis.agent

enum class Tool(val example:String, val permission:String, val external:Boolean=false) {
    YOUTUBE("Mở YouTube và tìm video hướng dẫn sửa điện thoại","Mở YouTube hoặc web",true),
    WEB("web https://developer.android.com","Trình duyệt HTTPS",true),
    SEARCH("tìm web Kotlin cơ bản","Trình duyệt tìm kiếm",true),
    MAP("bản đồ Tokyo","Ứng dụng bản đồ",true),
    APP("mở ứng dụng YouTube","Ứng dụng có biểu tượng khởi chạy",true),
    ALARM("báo thức 07:30","Đồng hồ • đặt báo thức"),
    TIMER("hẹn giờ 10","Đồng hồ • số phút"),
    NOTE("ghi chú mua cà phê","Ghi vào bộ nhớ"),
    REMIND("nhắc 15 nghỉ mắt","Thông báo sau số phút"),
    EVENT("sự kiện Họp dự án","Soạn sự kiện lịch"),
    TODAY("đọc lịch","Quyền đọc lịch hôm nay"),
    VOLUME("âm lượng 30","Âm lượng đa phương tiện (%)"),
    SETTINGS("cài đặt","Cài đặt hệ thống"),
    MESSAGE("tin nhắn Xin chào","Soạn SMS, tự bấm gửi",true),
    EMAIL("email Báo cáo","Soạn email, tự bấm gửi",true),
    CALC("tính 24 * 7","Tính hai số trên máy"),
    WEATHER("thời tiết Hà Nội","Tra cứu thời tiết qua web",true)
}
data class Call(val tool:Tool,val arg:String) {
    fun validate() {
        require(arg.length<=1000 && arg.none { it.isISOControl() }) { "Tham số quá dài hoặc chứa ký tự điều khiển" }
        when(tool) {
            Tool.ALARM -> require(arg.matches(Regex("([01]?\\d|2[0-3]):[0-5]\\d")))
            Tool.TIMER,Tool.REMIND -> require(arg.substringBefore(" ").toIntOrNull() in 1..1440 &&
                (if(tool==Tool.REMIND) arg.substringAfter(" ","").isNotBlank() else ' ' !in arg))
            Tool.VOLUME -> require(arg.toIntOrNull() in 0..100)
            Tool.WEB -> require(java.net.URI(arg).run { scheme=="https" && host!=null && userInfo==null })
            Tool.TODAY,Tool.SETTINGS -> require(arg.isBlank())
            Tool.CALC -> calculate(arg)
            else -> require(arg.isNotBlank())
        }
    }
}
fun calculate(s:String):Double {
    val m=Regex("""(-?\d+(?:\.\d+)?)\s*([+*/-])\s*(-?\d+(?:\.\d+)?)""").matchEntire(s) ?: error("Nhập phép tính gồm hai số")
    val a=m.groupValues[1].toDouble()
    val b=m.groupValues[3].toDouble()
    return when(m.groupValues[2]) { "+" -> a+b; "-" -> a-b; "*" -> a*b; else -> a/b }.also { require(it.isFinite()) }
}
private val phrases = listOf(
    "mở youtube và tìm video" to Tool.YOUTUBE, "mở youtube và tìm" to Tool.YOUTUBE,
    "youtube" to Tool.YOUTUBE, "tìm web" to Tool.SEARCH, "web" to Tool.WEB, "bản đồ" to Tool.MAP,
    "mở ứng dụng" to Tool.APP, "báo thức" to Tool.ALARM, "hẹn giờ" to Tool.TIMER, "ghi chú" to Tool.NOTE,
    "nhắc" to Tool.REMIND, "sự kiện" to Tool.EVENT, "đọc lịch" to Tool.TODAY,"âm lượng" to Tool.VOLUME,
    "cài đặt" to Tool.SETTINGS, "tin nhắn" to Tool.MESSAGE, "email" to Tool.EMAIL, "tính" to Tool.CALC, "thời tiết" to Tool.WEATHER
)
fun plan(raw:String):List<Call> {
    val lines=raw.lines().map { it.trim() }.filter { it.isNotBlank() }
    require(lines.size in 1..12) { "Cần 1 đến 12 lệnh, mỗi dòng một lệnh" }
    return lines.map { text ->
        val (prefix,tool)=phrases.firstOrNull { (p,_) -> text.equals(p,true) || text.startsWith("$p ",true) }
            ?: error("Lệnh không thuộc danh sách cho phép")
        Call(tool,text.drop(prefix.length).trim()).also { it.validate() }
    }
}
