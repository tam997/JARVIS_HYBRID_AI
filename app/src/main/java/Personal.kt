package vn.jarvis.app

import android.net.Uri
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.*
import vn.jarvis.core.*
import vn.jarvis.onlineengine.keyId
import kotlin.math.*

import androidx.lifecycle.compose.*
import vn.jarvis.voice.*
import vn.jarvis.memory.Retrieval
import org.json.JSONArray
import kotlinx.coroutines.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

@Composable fun ChatModel.VoiceScreen() {
    val ctx=LocalContext.current
    var tag by remember { mutableStateOf("vi-VN") }
    var loop by remember { mutableStateOf(false) }
    var wakeOnly by remember { mutableStateOf(false) }
    var auto by remember { mutableStateOf(false) }
    var mic by remember { mutableStateOf(false) }
    var reading by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(1f) }
    var level by remember { mutableFloatStateOf(.9f) }
    var rms by remember { mutableFloatStateOf(0f) }
    var again by remember { mutableStateOf(false) }
    val speech=remember {
        Speech(ctx,{rms=it},{ text ->
            mic=false
            val command=wake(text,wakeOnly)
            if(command!=null) { input=command; if(loop) send() }
            else { status="Chưa nghe thấy Hey Jarvis"; again=loop }
        }, {reading=false;again=loop}, {mic=false;reading=false;loop=false;status=it})
    }
    fun stopAll() { mic=false; reading=false; loop=false;again=false;speech.stop();voiceReply="" }
    val owner=LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer=LifecycleEventObserver { _,event -> if(event==Lifecycle.Event.ON_PAUSE) stopAll() }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer);stopAll();speech.close() }
    }
    val permission=rememberLauncherForActivityResult(RequestPermission()) { ok ->
        if(ok) { mic=true;speech.listen(tag,auto) } else status="Chưa cấp quyền micro"
    }
    LaunchedEffect(again) { if(again && loop) { delay(450);again=false;mic=true;speech.listen(tag,auto) } }
    LaunchedEffect(voiceReply) {
        if(voiceReply.isNotBlank()) { val reply=voiceReply;voiceReply="";reading=true;speech.say(reply,tag,speed,level) }
    }
    Orb(mic||reading||busy,if(mic) rms else 0f)
    Title(when { mic -> "● Micro đang bật"; reading -> "Đang đọc"; else -> "Micro tắt" })
    Row(horizontalArrangement=gap) {
        listOf("vi-VN","ja-JP","en-US").forEach { t -> FilterChip(tag==t,{tag=t},{Text(t)}) }
    }
    if(android.os.Build.VERSION.SDK_INT>=34) Toggle("Tự chuyển ngôn ngữ nếu hỗ trợ",auto) {auto=it}
    Toggle("Rảnh tay • tự hỏi và nghe tiếp",loop) {loop=it}
    Toggle("Yêu cầu đầu câu Hey Jarvis",wakeOnly) {wakeOnly=it}
    Hint("Chỉ nghe khi màn hình này mở. Chế độ rảnh tay tự gửi câu nói vào bộ định tuyến. Dùng Online vẫn cần xác nhận.")
    Row(horizontalArrangement=gap) {
        Button(onClick={permission.launch(android.Manifest.permission.RECORD_AUDIO)},enabled=!busy&&!mic&&!reading) { Text("Bắt đầu nghe") }
        OutlinedButton(onClick={stopAll();if(busy) cancel()}) {Text("Ngắt lời")}
    }
    Field(input,"Nội dung nhận dạng") {input=it}
    Button(onClick=::send,enabled=input.isNotBlank()&&!busy&&!mic&&!reading) {Text("Hỏi AI")}
    val last=lines.lastOrNull { !it.user }?.text
    if(last!=null) {
        Hint(last)
        TextButton(onClick={reading=true;speech.say(last,tag,speed,level)},enabled=!mic&&!busy) {Text("Đọc lại")}
    }
    Hint("Tốc độ %.1f×".format(speed))
    Slider(speed,{speed=it},valueRange=.5f..2f)
    Hint("Âm lượng ${(level*100).toInt()}%")
    Slider(level,{level=it})
}
@Composable fun Toggle(label:String,checked:Boolean,change:(Boolean)->Unit) {
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Text(label,Modifier.weight(1f),color=Color.White)
        Switch(checked,change)
    }
}
@Composable fun ChatModel.MemoryScreen() {
    val entries by memories.collectAsStateWithLifecycle()
    var note by remember { mutableStateOf("") }
    var edit by remember { mutableLongStateOf(0L) }
    var query by remember { mutableStateOf("") }
    val export=rememberLauncherForActivityResult(CreateDocument("application/json")) { uri ->
        if(uri!=null) work("Xuất ghi nhớ") {
            withContext(Dispatchers.IO) {
                checkNotNull(app.contentResolver.openOutputStream(uri,"wt")).bufferedWriter().use {
                    it.write(JSONArray(journal.dao.all("memo").map { row -> journal.decode(row).body }).toString())
                }
            }
            status="Đã xuất"
        }
    }
    val load=rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if(uri!=null) work("Nhập ghi nhớ") {
            val data=withContext(Dispatchers.IO) {
                val bytes=ByteArray(2_000_001)
                val n=checkNotNull(app.contentResolver.openInputStream(uri)).use { stream ->
                    var i=0
                    while(i<bytes.size) { val read=stream.read(bytes,i,bytes.size-i); if(read<0) break; i+=read }
                    i
                }
                require(n<bytes.size)
                val list=JSONArray(String(bytes,0,n,Charsets.UTF_8))
                require(list.length()<=500)
                List(list.length()) { list.getString(it).also { s -> require(s.length in 1..2000) } }
            }
            status=""
            confirm("Thêm ${data.size} ghi nhớ vào dữ liệu cá nhân?") {launchTask { data.forEach { journal.save("memo",it) } }}
        }
    }
    Field(persona,"Tên AI, tính cách, xưng hô và hồ sơ") {persona=it.take(800);vault.put("persona",persona)}
    Hint("Chỉ dùng hồ sơ và ghi nhớ khi suy luận cục bộ. Tối đa 500 mục gần nhất để tra cứu.")
    Field(note,"Ghi chú, sở thích hoặc dự án") {note=it.take(2000)}
    Row(horizontalArrangement=gap) {
        Button(enabled=note.isNotBlank(),onClick={
            val n=note;val id=edit
            launchTask {journal.save("memo",n,id);edit=0;note=""}
        }) {Text(if(edit==0L) "Ghi nhớ" else "Cập nhật")}
        TextButton(enabled=lines.isNotEmpty(),onClick={
            val source=lines.takeLast(30).map { it.text }
            work("Tóm tắt") {edit=0;note=withContext(Dispatchers.Default){Retrieval.summary(source)};status="Kiểm tra trước khi lưu"}
        }) {Text("Tóm tắt chat")}
    }
    Row {
        TextButton(onClick={load.launch(arrayOf("application/json","text/plain"))}) {Text("Nhập JSON")}
        TextButton(onClick={confirm("Tệp xuất không mã hóa. Tiếp tục?"){export.launch("jarvis-memory.json")}}) {Text("Xuất JSON")}
        TextButton(onClick={confirm("Xóa lịch sử trò chuyện?"){launchTask {journal.dao.clear("chat");lines.clear()}}},enabled=!busy) {Text("Xóa chat")}
    }
    Field(query,"Tìm ghi nhớ") { query=it }
    val matches by produceState(entries,entries,query) {
        value=if(query.isBlank()) entries else withContext(Dispatchers.Default) {
            entries.map { it to Retrieval.score(query,it.body) }.filter { it.second>.10 }.sortedByDescending { it.second }.map { it.first }
        }
    }
    matches.forEach { item ->
        Tile(item.body,"Chạm để sửa") {edit=item.id;note=item.body}
        TextButton(onClick={confirm("Xóa ghi nhớ này?"){ launchTask {journal.dao.delete(item.id); if(edit==item.id){edit=0;note=""}} }}) {Text("Xóa")}
    }
}
