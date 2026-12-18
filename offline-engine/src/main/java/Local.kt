package vn.jarvis.offlineengine

import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import vn.jarvis.core.*
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.CharBuffer

class Local(private val file: File, private val cfg: Config) : Engine {
    companion object { private val mutex = Mutex() }
    class Sink(private val job: Job, private val emit: (String) -> Unit) {
        private val pending = ByteArrayOutputStream()
        private val decoder = Charsets.UTF_8.newDecoder().onMalformedInput(java.nio.charset.CodingErrorAction.REPLACE)
        fun active() = job.isActive
        fun piece(bytes: ByteArray) {
            pending.write(bytes)
            val input = ByteBuffer.wrap(pending.toByteArray())
            val output = CharBuffer.allocate(input.remaining()+1)
            decoder.decode(input, output, false)
            pending.reset()
            pending.write(input.array(), input.position(), input.remaining())
            output.flip()
            if (output.hasRemaining()) emit(output.toString())
        }
    }
    private external fun run(path: String, prompt: ByteArray, window: Int, threads: Int,
                             temp: Float, topP: Float, sink: Sink): Int
    override suspend fun generate(prompt: String, emit: (String) -> Unit) = withContext(Dispatchers.IO) {
        mutex.withLock {
            check(file.isFile) { "Hãy nhập mô hình GGUF trước" }
            System.loadLibrary("jarvis")
            val n = run(file.path, prompt.toByteArray(), cfg.window, cfg.threads, cfg.temperature, cfg.topP,
                Sink(currentCoroutineContext().job, emit))
            ensureActive()
            check(n > 0) { when (n) {
                -1 -> "Không đọc được GGUF hoặc kiến trúc chưa hỗ trợ"
                -2 -> "Mẫu hội thoại chưa hỗ trợ"
                -3 -> "Vượt cửa sổ ngữ cảnh. Hãy rút ngắn câu hỏi hoặc tăng context"
                -4 -> "Không cấp phát được bộ nhớ"
                else -> "Không sinh được câu trả lời"
            } }
            ResultInfo(n)
        }
    }
}
