package vn.jarvis.app

import android.app.Service
import android.content.*
import android.os.*
import kotlinx.coroutines.*
import vn.jarvis.core.Config
import vn.jarvis.offlineengine.Local
import vn.jarvis.offlineengine.Models
import java.io.File

private const val TEXT = 1
private const val DONE = 2
private const val ERROR = 3

// Native backends live in a private worker. Never load user-supplied weights in the UI process.
class ArtService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var running: Job? = null
    private external fun render(files: Array<String>, prompt: ByteArray, input: ByteArray?,
        side: Int, steps: Int, strength: Float, threads: Int): ByteArray?

    private fun stopWorker() {
        if (android.app.Application.getProcessName() == "$packageName:compute")
            android.os.Process.killProcess(android.os.Process.myPid())
    }

    private val worker by lazy {
        Messenger(Handler(mainLooper) { request ->
            val data = request.data
            val client = request.replyTo
            fun reply(code: Int, text: String = "", tokens: Int = 0) {
                client.send(Message.obtain().apply {
                    what = code
                    arg1 = tokens
                    this.data = Bundle().apply { putString("text", text) }
                })
            }
            if (running?.isActive == true) {
                runCatching { reply(ERROR, "Tác vụ trước đang dừng. Hãy thử lại.") }
                return@Handler true
            }
            running = scope.launch {
                val monitor = launch(Dispatchers.IO) {
                    val limit = data.getInt("gb").coerceIn(1,20) * 1_000_000_000L
                    while (isActive) {
                        val rss = runCatching {
                            File("/proc/self/status").useLines { rows ->
                                rows.first { it.startsWith("VmRSS:") }.substringAfter(':').trim().substringBefore(' ').toLong() * 1024
                            }
                        }.getOrNull()
                        if (rss == null || rss >= limit) {
                            runCatching { reply(ERROR, "Không thể duy trì giới hạn RAM. Chọn mô hình nhỏ hơn.") }
                            stopWorker()
                            break
                        }
                        delay(100)
                    }
                }
                try {
                    val models = Models(filesDir.resolve("gguf"))
                    val paths = data.getStringArray("files")!!.map { models.file(it) }
                    val prompt = data.getString("prompt")!!
                    val threads = data.getInt("threads")
                    if (data.getBoolean("art")) {
                        System.loadLibrary("jarvisart")
                        val rgb = if (data.getBoolean("edit")) cacheDir.resolve("input.rgb").readBytes() else null
                        val result = render(paths.map { it.path }.toTypedArray(), prompt.toByteArray(), rgb,
                            data.getInt("side"), data.getInt("steps"), data.getFloat("strength"), threads)
                        checkNotNull(result) { "Không tạo được ảnh. Kiểm tra bộ trọng số và định dạng." }
                        cacheDir.resolve("output.rgb").writeBytes(result)
                        reply(DONE)
                    } else {
                        val cfg = Config(window=data.getInt("window"), threads=threads,
                            temperature=data.getFloat("temp"), topP=data.getFloat("topP"))
                        val info = Local(paths.single(), cfg).generate(prompt) { reply(TEXT, it) }
                        reply(DONE, tokens=info.tokens ?: 0)
                    }
                } catch (e: Throwable) {
                    runCatching { reply(ERROR, e.message?.take(200) ?: "Không chạy được mô hình") }
                } finally { monitor.cancel() }
            }
            true
        })
    }
    override fun onBind(intent: Intent) = worker.binder
    override fun onUnbind(intent: Intent): Boolean {
        if (running?.isActive == true) stopWorker()
        return false
    }
    override fun onDestroy() { scope.cancel(); super.onDestroy() }
}

suspend fun ChatModel.compute(data: Bundle, emit: (String)->Unit = {}): Int {
    val done = CompletableDeferred<Int>()
    val callback = Messenger(Handler(Looper.getMainLooper()) { msg ->
        if (done.isActive) when (msg.what) {
            TEXT -> emit(msg.data.getString("text").orEmpty())
            DONE -> done.complete(msg.arg1)
            ERROR -> done.completeExceptionally(IllegalStateException(msg.data.getString("text")))
        }
        true
    })
    val connection = object: ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            if (!done.isActive) return
            try {
                Messenger(binder).send(Message.obtain().apply { this.data = data; replyTo = callback })
            } catch (e: RemoteException) { done.completeExceptionally(e) }
        }
        override fun onServiceDisconnected(name: ComponentName) {
            done.completeExceptionally(IllegalStateException("Tiến trình AI đã dừng. Kiểm tra RAM và mô hình."))
        }
        override fun onBindingDied(name: ComponentName) = onServiceDisconnected(name)
        override fun onNullBinding(name: ComponentName) = onServiceDisconnected(name)
    }
    check(app.bindService(Intent(app,ArtService::class.java), connection, Context.BIND_AUTO_CREATE)) {
        "Không mở được bộ xử lý AI"
    }
    try { return done.await() }
    finally { done.cancel(); app.unbindService(connection) }
}
