package vn.jarvis.app

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.*
import androidx.lifecycle.*
import kotlinx.coroutines.*
import vn.jarvis.core.*
import vn.jarvis.offlineengine.*
import vn.jarvis.onlineengine.*
import vn.jarvis.security.Vault

data class Line(val user: Boolean, val text: String, val source: String = "")
class ChatModel(val app: Application) : AndroidViewModel(app) {
    val prefs = app.getSharedPreferences("jarvis",0)
    val vault = Vault(app)
    val models = Models(app.filesDir.resolve("gguf"))
    var files by mutableStateOf(models.list())
    var cfg by mutableStateOf(Config(
        mode = Mode.valueOf(prefs.getString("mode","OFFLINE")!!),
        provider = Provider.valueOf(prefs.getString("provider","OPENAI")!!),
        local = prefs.getString("local","")!!,
        window = prefs.getInt("window",2048),
        threads = prefs.getInt("threads",4),
        temperature = prefs.getFloat("temp",.6f), topP = prefs.getFloat("p",.9f)
    ).let { it.copy(endpoint = prefs.getString("endpoint",it.endpoint)!!, model = prefs.getString("model",it.model)!!) })
    var page by mutableStateOf(Page.Home)
    var input by mutableStateOf("")
    val lines = mutableStateListOf<Line>()
    var partial by mutableStateOf("")
    var busy by mutableStateOf(false)
    var status by mutableStateOf("")
    var stats by mutableStateOf("")
    var pending by mutableStateOf<Pair<String,()->Unit>?>(null)
    private var job: Job? = null

    fun save(c: Config) {
        if (busy) return
        cfg = c
        prefs.edit().putString("mode",c.mode.name).putString("provider",c.provider.name)
            .putString("endpoint",c.endpoint).putString("model",c.model).putString("local",c.local)
            .putInt("window",c.window).putInt("threads",c.threads)
            .putFloat("temp",c.temperature).putFloat("p",c.topP).apply()
    }
    fun confirm(message: String, action: () -> Unit) { pending = message to action }
    fun cancel() { job?.cancel(); status = "Đang dừng…" }
    fun work(label: String, action: suspend () -> Unit) {
        if (busy) return
        busy = true
        status = label
        job = viewModelScope.launch {
            try { action() }
            catch (_: CancellationException) { status = "Đã dừng" }
            catch (e: Exception) { status = when(e) {
                is java.io.IOException -> "Không thể đọc tệp hoặc kết nối. Kiểm tra mạng và dung lượng."
                is IllegalArgumentException, is IllegalStateException -> e.message ?: "Dữ liệu không hợp lệ"
                else -> "Không hoàn thành • ${e.javaClass.simpleName}"
            } }
            finally { busy = false; partial = "" }
        }
    }
    fun install(uri: Uri?) = work("Đang chuẩn bị…") {
        val name = withContext(Dispatchers.IO) {
            var last = -1L
            val progress: (Long) -> Unit = { bytes ->
                val mb = bytes shr 20
                if (mb != last) { status = "Đang lưu • $mb MiB"; last = mb }
            }
            if (uri == null) {
                requireNetwork(cfg)
                models.download(progress)
            } else {
                val resolver = app.contentResolver
                val title = resolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use {
                    if (it.moveToFirst()) it.getString(0) else null
                } ?: "model.gguf"
                checkNotNull(resolver.openInputStream(uri)).use { models.install(it,title,null,progress) }
            }
        }
        files = models.list()
        cfg = cfg.copy(local = name)
        prefs.edit().putString("local",name).apply()
        status = "Đã nhập $name"
    }
    fun send() {
        val q = input.trim()
        if (busy || q.isEmpty()) return
        if (cfg.mode == Mode.ONLINE) askCloud(q) else answer(q,false)
    }
    fun askCloud(q: String) {
        val c = cfg
        confirm("Gửi riêng nội dung sau đến ${c.provider.title} • ${c.endpoint} • ${c.model}?\n\n$q") {
            if (cfg == c) answer(q,true)
        }
    }
    fun localPrompt(q: String) = q + "\n/no_think"
    fun answer(q: String, remote: Boolean) {
        val c = cfg
        if (!remote && files.none { it.name == c.local }) {
            page = Page.Models; status = "Nhập GGUF để dùng ngoại tuyến"; return
        }
        val label = if (remote) c.provider.title + " / " + c.model else c.local
        work(label) {
            val engine: Engine = if (remote) Cloud(c,vault.get(keyId(c))) else Local(models.file(c.local),c)
            val prompt = if (remote) q else localPrompt(q)
            lines.add(Line(true,q))
            input = ""
            page = Page.Chat
            val start = System.nanoTime()
            var first = 0L
            val output = StringBuilder()
            val result = engine.generate(prompt) {
                if (first == 0L) first = System.nanoTime()
                output.append(it)
                partial = output.toString()
            }
            check(output.isNotBlank()) { "Phản hồi trống" }
            val end = System.nanoTime()
            stats = "Token đầu ${(first-start)/1000000} ms" +
                (result.tokens?.let { " • $it token • %.1f token/s".format(it*1e9/(end-start)) } ?: "") +
                (result.total?.let { " • Tổng $it" } ?: "")
            lines.add(Line(false,output.toString(),label))
            status = stats
        }
    }
}
