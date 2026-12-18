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

import androidx.activity.viewModels
import androidx.fragment.app.FragmentActivity

val Cyan = Color(0xFF60EDFD)
val Muted = Color(0xFF9DADB8)
val Panel = Color(0xFF0C1218)
val Round = RoundedCornerShape(22.dp)
val gap = Arrangement.spacedBy(12.dp)
enum class Page(val title:String) {
    Home("Trang chủ"), Art("Vẽ và sửa ảnh"), Create("Code và game"), Chat("Trò chuyện"), Models("Mô hình"), Settings("Cài đặt"), More("Tiện ích"), Memory("Bộ nhớ"), Voice("Giọng nói"), Agent("AI Agent"), Vision("Camera AI"), Logs("Nhật ký"), Automation("Tự động hóa"), Plugins("Quản lý tiện ích"), Studio("Developer Studio"), Files("Tập tin")
}

class MainActivity : FragmentActivity() {
    private val vm by viewModels<ChatModel>()
    override fun onCreate(state: android.os.Bundle?) {
        super.onCreate(state)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        state?.getString("page")?.let { name -> Page.entries.find { it.name == name }?.let { vm.page=it } }
        setContent { Jarvis(vm) }
    }
    override fun onSaveInstanceState(outState: android.os.Bundle) {
        outState.putString("page", vm.page.name)
        super.onSaveInstanceState(outState)
    }
}

@Composable fun Jarvis(vm: ChatModel) = with(vm) {
    MaterialTheme(colorScheme = darkColorScheme(primary=Cyan,onPrimary=Color.Black,background=Color.Black,
        surface=Panel,onSurface=Color.White,outline=Color(0xFF33404B),secondaryContainer=Color(0xFF11353D))) {
        BackHandler(page != Page.Home) { page = Page.Home }
        Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding().imePadding(),
            horizontalAlignment=Alignment.CenterHorizontally) {
            Row(Modifier.widthIn(max=840.dp).fillMaxWidth().padding(horizontal=20.dp,vertical=10.dp),
                verticalAlignment=Alignment.CenterVertically) {
                Text(if(page==Page.Home) "J A R V I S" else page.title, color=Color.White, fontWeight=FontWeight.Bold,fontSize=21.sp,modifier=Modifier.weight(1f))
                Box(Modifier.clip(CircleShape).background(Color(0xFF0C2227)).clickable { page=Page.Settings }.padding(12.dp,7.dp)) {
                    Text("●  "+cfg.mode.name,color=Cyan,fontSize=12.sp,fontFamily=FontFamily.Monospace)
                }
            }
            Box(Modifier.weight(1f).widthIn(max=840.dp).fillMaxWidth().padding(horizontal=18.dp)) {
                if(page==Page.Chat) Conversation()
                else key(page) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical=10.dp),gap) {
                        when (page) {
                            Page.Home -> Home()
                            Page.Art -> ArtScreen()
                            Page.Create -> Creator()
                            Page.Models -> ModelScreen()
                            Page.Settings -> Settings()
                            Page.More -> Page.entries.filter { it!=Page.More }.forEach { dest ->
                                Tile(dest.title) { page=dest }
                            }
                            Page.Memory -> MemoryScreen()
                            Page.Voice -> VoiceScreen()
                            Page.Agent -> AgentScreen()
                            Page.Vision -> VisionScreen()
                            Page.Logs -> LogScreen()
                            Page.Automation -> AutomationScreen()
                            Page.Plugins -> PluginsScreen()
                            Page.Studio -> StudioScreen()
                            Page.Files -> FilesScreen()
                            Page.Chat -> Unit
                        }
                    }
                }
            }
            if(status.isNotEmpty() || busy) Row(Modifier.widthIn(max=840.dp).fillMaxWidth().padding(horizontal=18.dp),
                verticalAlignment=Alignment.CenterVertically) {
                Text(status,modifier=Modifier.weight(1f),color=Muted,fontSize=12.sp,maxLines=3)
                if(busy) TextButton(onClick=::cancel) { Text("Dừng", color=Color(0xFFFF9393)) }
                else IconButton(onClick={status=""}) { Icon(Icons.Default.Close,"Đóng",tint=Muted) }
            }
            if(page==Page.Home || page==Page.Chat) Row(Modifier.widthIn(max=840.dp).fillMaxWidth().padding(16.dp,6.dp),gap,
                verticalAlignment=Alignment.CenterVertically) {
                OutlinedTextField(input,{input=it.take(32000)},Modifier.weight(1f),maxLines=5,
                    shape=Round,placeholder={ Text("Hỏi Jarvis…") })
                FilledIconButton(onClick=::send,enabled=input.isNotBlank()&&!busy,modifier=Modifier.size(50.dp)) {
                    Icon(Icons.Default.Send,"Gửi")
                }
            }
            NavigationBar(containerColor=Color.Black,tonalElevation=0.dp) {
                val icons = listOf(Icons.Default.Home, Icons.Default.Email, Icons.Default.List, Icons.Default.Settings, Icons.Default.Menu)
                listOf(Page.Home,Page.Chat,Page.Models,Page.Settings,Page.More).forEachIndexed { i,d ->
                    NavigationBarItem(page==d,{page=d},icon={Icon(icons[i],null)},
                        label={Text(d.title,fontSize=10.sp,maxLines=1)})
                }
            }
        }
        pending?.let { (message,action) ->
            AlertDialog(onDismissRequest={pending=null}, title={Text("Xác nhận")},text={
                Text(message,Modifier.verticalScroll(rememberScrollState()))
            },confirmButton={TextButton(onClick={pending=null;action()}){Text("Đồng ý")}},
                dismissButton={TextButton(onClick={pending=null}){Text("Hủy")}})
        }
    }
}
@Composable fun Tile(title:String, note:String="", onClick:()->Unit) {
    Row(Modifier.fillMaxWidth().clip(Round).background(Panel).clickable(onClick=onClick).padding(18.dp),
        verticalAlignment=Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title,color=Color.White,fontWeight=FontWeight.Medium)
            if(note.isNotEmpty()) Hint(note)
        }
        Icon(Icons.Default.KeyboardArrowRight,null,tint=Cyan)
    }
}
@Composable fun Hint(s:String) { Text(s,color=Muted,fontSize=13.sp,lineHeight=19.sp) }
@Composable fun Title(s:String) { Text(s,color=Cyan,fontWeight=FontWeight.SemiBold,fontSize=17.sp) }
@Composable fun Field(s:String,label:String, change:(String)->Unit) {
    OutlinedTextField(s,change,Modifier.fillMaxWidth(),label={Text(label)},shape=RoundedCornerShape(16.dp))
}
@Composable fun Orb(active:Boolean, amplitude:Float=0f) {
    val transition=rememberInfiniteTransition(label="wave")
    val angle by transition.animateFloat(0f,2f*PI.toFloat(),infiniteRepeatable(tween(if(active) 1900 else 7500,easing=LinearEasing)),label="phase")
    Canvas(Modifier.fillMaxWidth().height(238.dp)) {
        val r = size.minDimension*(.32f+.012f*sin(angle)+amplitude.coerceIn(0f,1f)*.065f)
        drawCircle(Brush.radialGradient(listOf(Color(0x6636DAF5),Color(0x181584B4),Color.Transparent),center,r*1.72f),r*1.72f)
        repeat(34) { i ->
            val path=Path()
            val k=i/33f
            for(j in 0..128) {
                val t=j*PI.toFloat()/64
                val rad=r*(.90f+.08f*sin(3*t+angle+k*5))
                val x=cos(t)*rad
                val y=sin(t)*rad*cos(k*PI.toFloat())+sin(t*2+angle+k*4)*r*.14f
                if(j==0) path.moveTo(center.x+x,center.y+y) else path.lineTo(center.x+x,center.y+y)
            }
            drawPath(path,Color.hsv(183f+k*36,.7f,1f,.62f),style=androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
        }
        repeat(90) { i ->
            val t=i*PI.toFloat()/45
            val off=Offset(cos(t),sin(t))
            drawLine(Cyan.copy(alpha=if(i%5==0) .65f else .22f),center+off*r*1.22f,center+off*r*(if(i%5==0)1.28f else 1.24f),1.dp.toPx())
        }
    }
}
@Composable fun ChatModel.Home() {
    Orb(busy)
    Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally) {
        Text("Tôi có thể giúp gì?",color=Color.White,fontSize=25.sp,fontWeight=FontWeight.SemiBold)
        Hint(if(cfg.mode==Mode.ONLINE) cfg.model else cfg.local.ifEmpty { "Chưa chọn mô hình cục bộ" })
    }
    Row(horizontalArrangement=gap) {
        Box(Modifier.weight(1f)) { Tile("Camera AI","Ảnh · PDF") {page=Page.Vision} }
        Box(Modifier.weight(1f)) { Tile("AI Agent","Tác vụ") {page=Page.Agent} }
    }
    Tile("Vẽ và sửa ảnh","FLUX.1 • SD 1.5 • PNG") { page=Page.Art }
    Tile("Code và game","Tạo mã • Game HTML • Chỉnh sửa") { page=Page.Create }
    Tile("Hội thoại giọng nói","Micro trên thiết bị") { page=Page.Voice }
    Tile("Kho mô hình","Nhập GGUF hoặc tải Qwen3") { page=Page.Models }
    Tile("Kết nối AI","Chọn nhà cung cấp và chế độ") { page=Page.Settings }
}
@Composable fun ChatModel.Conversation() {
    val list = rememberLazyListState()
    LaunchedEffect(lines.size,partial) { if(lines.isNotEmpty()) list.scrollToItem(lines.size) }
    LazyColumn(Modifier.fillMaxSize(),state=list,verticalArrangement=gap) {
        if(lines.isEmpty()) item { Hint("Bắt đầu cuộc trò chuyện mới.") }
        items(lines) { line ->
            Column(Modifier.fillMaxWidth().clip(Round).background(if(line.user) Color(0xFF0C292E) else Panel).padding(16.dp)) {
                Hint(if(line.user) "Bạn" else line.source)
                SelectionContainer { Text(line.text,color=Color.White,lineHeight=24.sp) }
                if (!line.user && line.text.contains("```")) {
                    TextButton(onClick={page=Page.Create}) { Text("Mở công cụ mã và game") }
                }
                if (line.user) TextButton(enabled=!busy, onClick={
                    if (input.isBlank()) input=line.text
                    else confirm("Thay nội dung đang nhập bằng câu hỏi này?") { input=line.text }
                }) { Text("Sửa và hỏi lại") }
            }
        }
        item { Text(partial,color=Cyan) }
    }
}
@Composable fun ChatModel.ModelScreen() {
    val picker = rememberLauncherForActivityResult(OpenDocument()) { if(it!=null) install(it) }
    Button(onClick={picker.launch(arrayOf("*/*"))},enabled=!busy) { Text("Nhập GGUF") }
    Hint("Chỉ nhập tệp tin cậy. Bản cục bộ được lưu trong ứng dụng.")
    Tile("Mô hình ảnh","Nhập FLUX.1, SD 1.5, CLIP-L, T5 và VAE") { page=Page.Art }
    Budget()
    val downloaded = models.partialBytes()
    if (!busy) Tile("Qwen3 1.7B • Q8_0", if (downloaded > 0)
        "Tiếp tục tải • ${downloaded shr 20} MiB đã lưu" else "Tải 1,83 GB • Apache 2.0 • Hugging Face") {
        confirm("Cho phép kết nối Hugging Face để tải Qwen3 (1,83 GB) và kiểm tra SHA-256? Nên dùng Wi-Fi. Chế độ trò chuyện không thay đổi.") { install(null) }
    }
    if (cfg.mode == Mode.ONLINE && cfg.local.isNotEmpty()) {
        Button(enabled=!busy, onClick={save(cfg.copy(mode=Mode.OFFLINE));page=Page.Chat}) { Text("Dùng mô hình ngoại tuyến") }
    }
    files.forEach { f ->
        Row(verticalAlignment=Alignment.CenterVertically) {
            val art = artFile(f.name) || f.name in slots.values
            Box(Modifier.weight(1f)) {
                val note = if(art) " • Ảnh" else if(f.name==cfg.local) " • Đang chọn" else " • Chat"
                Tile(f.name,"${f.length() shr 20} MiB"+note) {
                    if(art) page=Page.Art else save(cfg.copy(local=f.name))
                }
            }
            IconButton(enabled=!busy,onClick={confirm("Xóa ${f.name}?") {
                if(!busy && f.delete()) {
                    files=models.list()
                    slots.filterValues { it==f.name }.keys.forEach {
                        slots.remove(it)
                        prefs.edit().remove("art.$it").apply()
                    }
                    if(cfg.local==f.name) save(cfg.copy(local=""))
                } else status="Không xóa được"
            }}) { Icon(Icons.Default.Delete,"Xóa",tint=Muted) }
        }
    }
    Title("Suy luận cục bộ")
    Row { listOf(1024,2048,4096,8192).forEach { n -> FilterChip(cfg.window==n,{save(cfg.copy(window=n))},{Text(n.toString())}) } }
    Hint("Nhiệt độ %.2f".format(cfg.temperature))
    Slider(cfg.temperature,{save(cfg.copy(temperature=it))},valueRange=0f..1.5f)
    Hint("Top-p %.2f".format(cfg.topP))
    Slider(cfg.topP,{save(cfg.copy(topP=it))},valueRange=.05f..1f)
    Hint("Luồng CPU • ${cfg.threads}")
    Slider(cfg.threads.toFloat(),{save(cfg.copy(threads=it.roundToInt()))},valueRange=1f..8f,steps=6)
}
@Composable fun ChatModel.Settings() {
    Title("Chế độ")
    Row(horizontalArrangement=gap) {
        Mode.entries.forEach { m ->
            FilterChip(cfg.mode==m,{save(cfg.copy(mode=m))},{Text(m.name)})
        }
    }
    Hint("Auto ưu tiên máy, hỏi trước khi dùng mạng. Chuyển sang Offline để buộc chạy cục bộ.")
    Hint("Chỉ gửi câu hỏi hiện tại sau khi xác nhận từng lượt. Khóa được mã hóa trên máy.")
    var menu by remember { mutableStateOf(false) }
    Box {
        Tile(cfg.provider.title,"Nhà cung cấp") { menu=true }
        DropdownMenu(expanded=menu,onDismissRequest={menu=false}) {
            Provider.entries.forEach { p ->
                DropdownMenuItem(text={Text(p.title)},onClick={menu=false;save(cfg.copy(provider=p,model=p.model,endpoint=p.url))})
            }
        }
    }
    if(cfg.provider.url.isEmpty()) Field(cfg.endpoint,"URL HTTPS đầy đủ /v1/chat/completions") { save(cfg.copy(endpoint=it.trim())) }
    Field(cfg.model,"Mã mô hình") { save(cfg.copy(model=it.trim())) }
    var secret by remember(keyId(cfg)) { mutableStateOf("") }
    OutlinedTextField(secret,{secret=it},Modifier.fillMaxWidth(),label={Text("Khóa API mới")},singleLine=true,visualTransformation=PasswordVisualTransformation())
    Row(horizontalArrangement=gap) {
        Button(enabled=secret.isNotBlank() && cfg.endpoint.isNotBlank(),onClick={vault.put(keyId(cfg),secret.trim());secret="";status="Đã lưu khóa"}) { Text("Lưu khóa") }
        TextButton(onClick={val id=keyId(cfg);confirm("Xóa khóa cho nhà cung cấp này?") {vault.put(id,"");status="Đã xóa khóa"}}) { Text("Xóa khóa") }
    }
}
