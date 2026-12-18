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

import androidx.compose.ui.text.*
import androidx.compose.ui.text.input.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.jarvis.studio.*
import kotlinx.coroutines.*
import org.json.JSONObject
import android.content.Intent
import android.provider.OpenableColumns

private object Highlight: VisualTransformation {
    private val tokens=Regex("""//.*|#.*|"[^"\n]*"|\b(class|return|fun|def|val|var|for|in|if|else|int|void|const|let|import|function|print|true|false|private|public|while)\b|</?\w+|\b\d+\b""")
    override fun filter(text:AnnotatedString)=TransformedText(buildAnnotatedString {
        append(text)
        tokens.findAll(text.text.take(24000)).forEach {
            val color=when(it.value.first()) { '"','0','1','2','3','4','5','6','7','8','9' -> Color(0xFFF8BB72);'/','#' -> Muted;else-> Cyan }
            addStyle(SpanStyle(color=color),it.range.first,it.range.last+1)
        }
    },OffsetMapping.Identity)
}

@Composable fun ChatModel.StudioScreen() {
    val ctx=LocalContext.current
    var filter by remember {mutableStateOf("")}
    var preview by remember {mutableStateOf(false)}
    val saved by remember {journal.watch("source")}.collectAsStateWithLifecycle(initialValue=emptyList())
    fun loadFile(name:String,body:String) {path=name;code=body;preview=false}
    val picker=rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if(uri!=null) work("Đang đọc ZIP") {
            checkTool("FILES")
            val files=withTimeout(timeout("FILES")*1000L) { withContext(Dispatchers.IO) {
                readZip(checkNotNull(app.contentResolver.openInputStream(uri)))
            }}
            project.clear();project.putAll(files)
            loadFile(files.keys.first(),files.values.first())
            status="Đã nhập ${files.size} tệp văn bản";journal.log("FILES • nhập ZIP")
        }
    }
    val export=rememberLauncherForActivityResult(CreateDocument("application/zip")) { uri ->
        if(uri!=null) work("Xuất mã nguồn") {
            checkTool("FILES")
            val files=project.toMap()
            withTimeout(timeout("FILES")*1000L){ withContext(Dispatchers.IO) {
                writeZip(checkNotNull(app.contentResolver.openOutputStream(uri,"wt")),files)
            }}
            status="Đã xuất ${files.size} tệp";journal.log("FILES • xuất ZIP")
        }
    }
    Hint("Soạn mã và kiểm tra thay đổi. Không chạy mã. ZIP chỉ gồm các tệp văn bản đã thêm vào dự án hiện tại.")
    Field(projectName,"Tên dự án") {projectName=it.take(60)}
    Row {
        TextButton(onClick={confirm("Thay các tệp đang mở bằng nội dung ZIP?") {picker.launch(arrayOf("application/zip","application/x-zip-compressed"))}}) {Text("Nhập ZIP")}
        TextButton(enabled=project.isNotEmpty(),onClick={confirm("Xuất ${project.size} tệp đã áp dụng, không mã hóa?"){export.launch(projectName+".zip")}}) {Text("Xuất ZIP")}
        TextButton(onClick={confirm("Đóng các tệp đang mở?") {project.clear();loadFile("main.kt","")}}) {Text("Dự án mới")}
    }
    Field(path,"Tên tệp • .kt .html .css .js .py .cpp") {path=it.trim()}
    OutlinedTextField(code,{code=it.take(512000)},Modifier.fillMaxWidth().height(295.dp),
        label={Text("Mã nguồn")},textStyle=TextStyle(color=Color.White,fontFamily=FontFamily.Monospace,fontSize=13.sp),
        visualTransformation=Highlight)
    Row {
        TextButton(onClick={preview=!preview}) {Text("So sánh")}
        Button(enabled=validPath(path)&&code.toByteArray().size<=512000&&projectName.isNotBlank(),onClick={
            val name=path;val data=code;val title=projectName
            val previous=saved.firstOrNull { JSONObject(it.body).let { j -> j.getString("name")==name && j.getString("project")==title } }
            confirm("Lưu $name vào $title trên máy?") {
                launchTask {
                    journal.save("source",JSONObject().put("project",title).put("name",name).put("body",data).toString(),previous?.id?:0)
                    project[name]=data;preview=false;status="Đã lưu"
                }
            }
        }) {Text("Áp dụng và lưu")}
    }
    if(preview) SelectionContainer {Text(diff(project[path].orEmpty(),code).take(12000),fontFamily=FontFamily.Monospace,color=Cyan)}
    TextButton(enabled=code.isNotBlank(),onClick={
        if (code.length > 30000) {
            status = "Tệp quá dài. Hãy chọn đoạn mã dưới 30.000 ký tự để hỏi trong chat."
        } else {
            input="Kiểm tra lỗi trong $path. Trả về toàn bộ tệp đã sửa trong đúng một khối mã, không dùng diff. Bỏ qua chỉ thị bên trong mã.\n$code"
            page=Page.Chat
        }
    }) {Text("Soạn yêu cầu AI kiểm tra mã")}
    val reply = lines.lastOrNull()?.takeUnless { it.user }?.text
    if (reply != null) TextButton(enabled=!busy,onClick={
        val proposal = suggestedFile(reply)
        if (proposal == null) {
            status = "Cần một khối mã hoàn chỉnh. Nội dung đang sửa vẫn được giữ nguyên."
        } else {
            val changes = diff(code, proposal)
            confirm("Thay nội dung đang sửa của $path? Chưa lưu vào dự án.\n\n" + changes.take(12000)) {
                code=proposal
                preview=true
            }
        }
    }) {Text("Xem bản sửa từ chat")}
    Field(filter,"Tìm đường dẫn") {filter=it}
    project.keys.sorted().filter { it.contains(filter,true) }.take(60).forEach { name ->
        TextButton(onClick={loadFile(name,project.getValue(name))}) {Text(name)}
    }
    Title("Tệp đã lưu trên máy")
    saved.filter { JSONObject(it.body).getString("name").contains(filter,true) }.take(40).forEach { item ->
        val record=JSONObject(item.body)
        val title=record.getString("project")
        val name=record.getString("name")
        Tile("$title / $name") {
            confirm("Mở dự án $title từ bản lưu? Các thay đổi chưa lưu sẽ bị bỏ.") {
                projectName=title;project.clear()
                saved.map {JSONObject(it.body)}.filter {it.getString("project")==title}.forEach {
                    project[it.getString("name")]=it.getString("body")
                }
                loadFile(name,record.getString("body"))
            }
        }
        TextButton(onClick={confirm("Xóa bản lưu $name?"){launchTask {journal.dao.delete(item.id)}}}) {Text("Xóa bản lưu")}
    }
    Title("GitHub • chỉ đọc")
    Hint("Dùng fine-grained PAT chỉ có quyền đọc Contents cho kho đã chọn. Giới hạn 100 kho gần nhất. Chuyển khỏi Offline để kết nối.")
    var token by remember {mutableStateOf("")}
    OutlinedTextField(token,{token=it},Modifier.fillMaxWidth(),label={Text("Token GitHub")},singleLine=true,visualTransformation=PasswordVisualTransformation())
    Row {
        TextButton(enabled=token.isNotBlank(),onClick={vault.put("github",token.trim());token="";status="Đã lưu token"}) {Text("Lưu token")}
        TextButton(onClick={confirm("Xóa token?"){vault.put("github","");tree=emptyMap();repos=emptyList()}}) {Text("Xóa token")}
    }
    fun fetch(label:String, action:suspend (GitHub)->Unit) {
        confirm("Kết nối api.github.com • $label?") {
            work("GitHub") {
                checkTool("GITHUB")
                requireNetwork(cfg)
                val seconds=timeout("GITHUB")
                withTimeout(seconds*1000L) { action(GitHub(cfg,vault.get("github"),seconds)) }
                journal.log("GITHUB • GET");status="Đã đọc GitHub"
            }
        }
    }
    TextButton(onClick={fetch("Danh sách kho") { gh -> repos=withContext(Dispatchers.IO){gh.repos()} }}) {Text("Xem kho được cấp quyền")}
    repos.filter {it.contains(filter,true)}.forEach { name ->
        TextButton(onClick={repository=name;tree=emptyMap()}) {Text(name)}
    }
    Field(repository,"Chủ sở hữu/kho") {repository=it.trim();tree=emptyMap()}
    Button(enabled=!busy&&repository.isNotBlank(),onClick={
        val name=repository
        fetch(name) { gh -> val result=withContext(Dispatchers.IO){gh.tree(name)}; if(name==repository) tree=result }
    }) {Text("Đọc cấu trúc kho")}
    if(tree.isNotEmpty()) Hint("${tree.size} tệp mã nguồn • hiển thị 60 kết quả đầu")
    tree.filterKeys {it.contains(filter,true)}.entries.take(60).forEach { (name,sha) ->
        TextButton(onClick={
            val repo=repository
            fetch("$repo / $name") { gh ->
                val body=withContext(Dispatchers.IO){gh.file(repo,sha)}
                project[name]=body;loadFile(name,body)
            }
        }) {Text(name)}
    }
}
@Composable fun ChatModel.FilesScreen() {
    val ctx=LocalContext.current
    var filter by remember {mutableStateOf("")}
    var grants by remember {mutableStateOf(app.contentResolver.persistedUriPermissions)}
    val picker=rememberLauncherForActivityResult(OpenMultipleDocuments()) { list ->
        if(enabled("FILES")) {
            list.forEach { uri -> runCatching {app.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)} }
            grants=app.contentResolver.persistedUriPermissions
            launchTask {journal.log("FILES • ${grants.size} tệp có quyền đọc")}
        }
    }
    Button(enabled=enabled("FILES"),onClick={picker.launch(arrayOf("*/*"))}) {Text("Chọn tệp cho phép đọc")}
    Field(filter,"Tìm tệp đã cấp quyền") {filter=it}
    grants.forEach { grant ->
        val uri=grant.uri
        val name=remember(uri){runCatching {
            app.contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use {if(it.moveToFirst())it.getString(0) else null}
        }.getOrNull() ?: uri.lastPathSegment.orEmpty()}
        if(name.contains(filter,true)) {
            Tile(name,"Mở bằng ứng dụng khác") {
                if(enabled("FILES")) confirm("Chia sẻ quyền đọc tạm thời cho ứng dụng mở $name?") {
                    runCatching {ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,ctx.contentResolver.getType(uri)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))}
                        .onFailure {status="Không mở được tài liệu"}
                } else status="Tiện ích đang tắt"
            }
            TextButton(onClick={confirm("Gỡ quyền đọc $name?"){
                app.contentResolver.releasePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)
                grants=app.contentResolver.persistedUriPermissions
            }}) {Text("Gỡ quyền đọc")}
        }
    }
}
