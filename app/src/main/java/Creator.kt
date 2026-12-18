package vn.jarvis.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import kotlinx.coroutines.*
import vn.jarvis.studio.suggestedFile

fun codeRequest(game:Boolean, idea:String) = (if (game)
    "Tạo một game HTML5 chơi được trên điện thoại. Gói CSS và JavaScript vào một tệp HTML, có điều khiển cảm ứng, chơi lại, không kết nối mạng hay dùng tài nguyên ngoài."
else "Viết mã hoàn chỉnh theo yêu cầu, có xử lý lỗi.") +
    " Chỉ trả về một khối mã Markdown duy nhất, ngắn gọn, tối đa 800 token.\nYêu cầu: $idea"

@Composable fun ChatModel.Creator() {
    var game by rememberSaveable { mutableStateOf(true) }
    var idea by rememberSaveable { mutableStateOf("") }
    val reply = lines.lastOrNull { !it.user }?.text
    val source = remember(reply) { reply?.let(::suggestedFile) }
    val html = source?.contains(Regex("<html\\b",RegexOption.IGNORE_CASE)) == true
    val export = rememberLauncherForActivityResult(CreateDocument("text/html")) { uri ->
        if (uri!=null && source!=null) work("Xuất HTML…") {
            withContext(Dispatchers.IO) {
                checkNotNull(app.contentResolver.openOutputStream(uri,"wt")).bufferedWriter().use { it.write(source) }
            }
            status="Đã xuất HTML. Kiểm tra mã trước khi mở bằng trình duyệt."
        }
    }
    Title("Tạo bằng AI")
    Row(horizontalArrangement=gap) {
        FilterChip(game,{game=true},{Text("Game HTML")})
        FilterChip(!game,{game=false},{Text("Viết mã")})
    }
    Field(idea,if(game) "Luật chơi, nhân vật và cách điều khiển" else "Ngôn ngữ và chức năng") { idea=it.take(2000) }
    Button(enabled=idea.isNotBlank()&&!busy,onClick={
        val ask = { input=codeRequest(game,idea); page=Page.Chat; send() }
        if (input.isBlank()) ask() else confirm("Thay câu hỏi đang soạn và tạo mã?",ask)
    },modifier=Modifier.fillMaxWidth()) { Text("Yêu cầu AI tạo") }
    Tile("Developer Studio","Mở tệp, chỉnh sửa, so sánh và xuất ZIP") { page=Page.Studio }
    Title("Phản hồi gần nhất")
    if (source == null) Hint("Cần một khối mã hoàn chỉnh. Nếu AI trả lời dở, hãy yêu cầu bản ngắn hơn.")
    else {
        Hint(source.take(500))
        OutlinedButton(enabled=!busy,onClick={
            confirm("Thay nội dung chưa lưu trong trình soạn thảo?") {
                code=source
                path=if(html) "game.html" else "snippet.txt"
                page=Page.Studio
            }
        }) { Text("Chỉnh sửa trong Studio") }
        if (html) Button(enabled=!busy,onClick={export.launch("game.html")}) { Text("Lưu game HTML") }
    }
}
