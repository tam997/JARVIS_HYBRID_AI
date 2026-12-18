package vn.jarvis.app

import android.app.Application
import vn.jarvis.aiengine.*
import vn.jarvis.database.*
import vn.jarvis.memory.Retrieval
import kotlinx.coroutines.flow.*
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
    var budget by mutableIntStateOf(prefs.getInt("budget",20).coerceIn(1,20))
    var artPrompt by mutableStateOf("")
    var artInput by mutableStateOf<android.graphics.Bitmap?>(null)
    var artResult by mutableStateOf<android.graphics.Bitmap?>(null)
    val slots = mutableStateMapOf<String,String>().apply {
        artKeys.forEach { key -> prefs.getString("art.$key",null)?.let { put(key,it) } }
    }
    fun assign(key:String, name:String) {
        slots[key] = name
        prefs.edit().putString("art.$key",name).apply()
        if (cfg.local == name) save(cfg.copy(local=""))
    }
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

    val journal = Journal(app)
    val memories = journal.watch("memo").stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    var persona by mutableStateOf(vault.get("persona").ifBlank { "Bạn là Jarvis. Gọi tôi là bạn. Trả lời tiếng Việt ngắn gọn." })
    val project = mutableStateMapOf<String,String>()
    var projectName by mutableStateOf("Jarvis")
    var code by mutableStateOf("")
    var path by mutableStateOf("main.kt")
    var repository by mutableStateOf("")
    var repos by mutableStateOf(listOf<String>())
    var tree by mutableStateOf(mapOf<String,String>())
    val queue = mutableStateListOf<Step>()
    var visionText by mutableStateOf("")
    var voiceReply by mutableStateOf("")
    fun launchTask(action: suspend ()->Unit) {
        viewModelScope.launch {
            try { action() }
            catch (e:CancellationException) { throw e }
            catch (_:Exception) { status="Không lưu được dữ liệu" }
        }
    }
    init {
        launchTask {
            val history = journal.watch("chat").first().asReversed().map {
                Line(it.body.startsWith("1"),it.body.drop(1),"Jarvis")
            }
            lines.addAll(0,history)
        }
    }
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
    fun install(uri: Uri?, slot: String? = null) = work("Đang chuẩn bị…") {
        val name = withContext(Dispatchers.IO) {
            var last = -1L
            val progress: (Long) -> Unit = { bytes ->
                val mb = bytes shr 20
                if (mb != last) { status = when {
                    uri != null -> "Đang lưu • $mb MiB"
                    bytes == QWEN_BYTES -> "Đang kiểm tra SHA-256…"
                    else -> "Tải Qwen3 • ${100*bytes/QWEN_BYTES}% • $mb MiB"
                }; last = mb }
            }
            if (uri == null) {
                try {
                    models.download(progress)
                } catch (e: java.io.IOException) {
                    currentCoroutineContext().ensureActive()
                    throw IllegalStateException("Tải bị gián đoạn. Kiểm tra mạng và dung lượng, rồi nhấn Qwen3 để tiếp tục.", e)
                }
            } else {
                val resolver = app.contentResolver
                val title = resolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use {
                    if (it.moveToFirst()) it.getString(0) else null
                } ?: "model.gguf"
                checkNotNull(resolver.openInputStream(uri)).use { models.install(it,title,null,progress) }
            }
        }
        files = models.list()
        if (slot != null || artFile(name)) {
            val key = slot ?: if (name.contains("flux",true)) "FLUX.1" else "SD 1.5"
            slots[key] = name
            prefs.edit().putString("art.$key",name).apply()
            if (cfg.local == name) {
                cfg = cfg.copy(local="")
                prefs.edit().remove("local").apply()
            }
            if (slot == null) page = Page.Art
            status = "Đã nhập $key • $name"
            return@work
        }
        cfg = cfg.copy(local = name)
        prefs.edit().putString("local",name).apply()
        status = "Đã nhập $name"
    }
    fun send() {
        val q = input.trim()
        if (busy || q.isEmpty()) return
        when(route(cfg.mode,q,app.health(),files.firstOrNull { it.name==cfg.local }?.length()?:0)) {
            Route.ASK -> askCloud(q)
            Route.LOCAL -> answer(q,false)
            Route.BLOCK -> status="Mất mạng. Chọn Offline để tiếp tục."
        }
    }
    fun askCloud(q: String) {
        val c = cfg
        confirm("Gửi riêng nội dung sau đến ${c.provider.title} • ${c.endpoint} • ${c.model}?\n\n$q") {
            if (cfg == c) answer(q,true)
        }
    }
    suspend fun localPrompt(q: String):String {
        val recent = lines.takeLast(4)
        val mem = memories.value.map { it.body }
        return withContext(Dispatchers.Default) {
            val refs=Retrieval.context(q,mem)
            val history=recent.joinToString("\n") { (if(it.user) "Người dùng" else "Trợ lý")+": "+it.text.take(240) }
            localQuery(q, persona, refs, history, java.time.LocalDate.now())
        }
    }
    fun answer(q: String, remote: Boolean) {
        val c = cfg
        if (!remote && files.none { it.name == c.local }) {
            page = Page.Models; status = "Nhập GGUF để dùng ngoại tuyến"; return
        }
        val label = if (remote) c.provider.title + " / " + c.model else c.local
        work(label) {
            val engine: Engine = if (remote) Cloud(c,vault.get(keyId(c))) else {
                check(!artFile(c.local) && c.local !in slots.values) { "Hãy mở Vẽ ảnh để dùng bộ trọng số này" }
                val size = models.file(c.local).length()
                val health = app.health()
                health.checkBudget(budget, size, false)
                val tuned = health.tune(c,size)
                Engine { text, emit ->
                    ResultInfo(compute(android.os.Bundle().apply {
                        putStringArray("files",arrayOf(c.local))
                        putString("prompt",text)
                        putInt("threads",tuned.threads)
                        putInt("window",tuned.window)
                        putFloat("temp",c.temperature)
                        putFloat("topP",c.topP)
                        putInt("gb",budget)
                    },emit))
                }
            }
            val prompt = if (remote) q else localPrompt(q)
            val question = Line(true,q)
            lines.add(question)
            input = ""
            if(page!=Page.Voice) page = Page.Chat
            val start = System.nanoTime()
            var first = 0L
            val output = StringBuilder()
            val result = try {
                engine.generate(prompt) {
                    if (first == 0L) first = System.nanoTime()
                    output.append(it)
                    partial = if (remote) output.toString() else visibleAnswer(output.toString())
                }.also {
                    check(partial.isNotBlank()) { "Chưa có câu trả lời. Hãy rút ngắn câu hỏi hoặc tăng cửa sổ ngữ cảnh." }
                }
            } catch (e: Exception) {
                if (lines.lastOrNull() === question) lines.removeAt(lines.lastIndex)
                if (input.isEmpty()) input = q
                throw e
            }
            val reply = partial
            val end = System.nanoTime()
            stats = "Token đầu ${(first-start)/1000000} ms" +
                (result.tokens?.let { " • $it token • %.1f token/s".format(it*1e9/(end-start)) } ?: "") +
                (result.total?.let { " • Tổng $it" } ?: "")
            lines.add(Line(false,reply,label))
            status = stats
            if(page==Page.Voice) voiceReply=reply
            journal.save("chat","1"+q)
            journal.save("chat","0"+reply)
            journal.log("Chat • $label • $stats")
        }
    }
}
