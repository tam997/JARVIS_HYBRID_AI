package vn.jarvis.offlineengine

import java.io.*
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.*

const val QWEN = "Qwen3-1.7B-Q8_0.gguf"
const val DIGEST = "061b54daade076b5d3362dac252678d17da8c68f07560be70818cace6590cb1a"
const val QWEN_BYTES = 1834426016L

// Only append when the server confirms the exact offset and model size.
internal fun resumeOffset(code: Int, range: String?, offset: Long): Long {
    if (code == 200) return 0
    check(code == 206 && range == "bytes $offset-${QWEN_BYTES-1}/$QWEN_BYTES") {
        "Không thể tiếp tục tải (HTTP $code). Hãy thử lại hoặc nhập GGUF."
    }
    return offset
}

class Models(val dir: File) {
    init { dir.mkdirs() }
    fun partialBytes() = File(dir, "$QWEN.part").length()
    fun list() = dir.listFiles().orEmpty().filter { it.isFile && it.extension in setOf("gguf","safetensors") }.sortedBy { it.name }
    fun file(name: String): File {
        require((name.endsWith(".gguf") || name.endsWith(".safetensors")) && File(name).name == name)
        return File(dir, name)
    }
    suspend fun install(input: InputStream, name: String, expected: String?, progress: (Long) -> Unit): String {
        val tensor = name.endsWith(".safetensors", true)
        val safe = name.substringBeforeLast(".").replace(Regex("[^a-zA-Z0-9_.-]"), "_").take(90)
        val temp = File.createTempFile("copy", ".part", dir)
        try {
            val sha = MessageDigest.getInstance("SHA-256")
            var size = 0L
            temp.outputStream().use { out ->
                val buffer = ByteArray(256*1024)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val n = input.read(buffer)
                    if (n == -1) break
                    size += n
                    require(size <= 20_000_000_000L) { "Tệp lớn hơn 20 GB" }
                    sha.update(buffer,0,n)
                    out.write(buffer,0,n)
                    progress(size)
                }
            }
            val hash = sha.digest().joinToString("") { "%02x".format(it) }
            check(expected == null || hash == expected) { "SHA-256 không khớp" }
            check(size > 1024) { "Tệp quá nhỏ" }
            DataInputStream(temp.inputStream()).use {
                if (tensor) {
                    val header = java.lang.Long.reverseBytes(it.readLong())
                    check(header in 2..minOf(size-8, 100_000_000L) && it.read() == 123) { "Tệp Safetensors không hợp lệ" }
                } else check(it.readInt() == 0x47475546) { "Tệp GGUF không hợp lệ" }
            }
            val dest = file(safe + "-" + hash.take(12) + if (tensor) ".safetensors" else ".gguf")
            currentCoroutineContext().ensureActive()
            check(dest.exists() || temp.renameTo(dest)) { "Không lưu được tệp" }
            return dest.name
        } finally { temp.delete() }
    }
    suspend fun download(progress: (Long) -> Unit): String {
        val part = File(dir, "$QWEN.part")
        val dest = file(QWEN.removeSuffix(".gguf") + "-" + DIGEST.take(12) + ".gguf")
        if (part.length() > QWEN_BYTES) check(part.delete())
        if (!dest.exists() && part.length() < QWEN_BYTES) {
            fetch(part, progress)
        }
        val candidate = if (dest.exists()) dest else part
        check(candidate.length() == QWEN_BYTES) { "Tải chưa xong. Nhấn tải lại để tiếp tục." }
        progress(QWEN_BYTES)
        val sha = MessageDigest.getInstance("SHA-256")
        candidate.inputStream().use { input ->
            val buf = ByteArray(256 * 1024)
            while (true) {
                currentCoroutineContext().ensureActive()
                val n = input.read(buf)
                if (n < 0) break
                sha.update(buf, 0, n)
            }
        }
        if (sha.digest().joinToString("") { "%02x".format(it) } != DIGEST) {
            if (candidate == part) part.delete()
            error(if (candidate == part) "SHA-256 không khớp. Hãy tải lại." else "Mô hình đã hỏng. Xóa $QWEN rồi tải lại.")
        }
        currentCoroutineContext().ensureActive()
        check(candidate == dest || part.renameTo(dest)) { "Không lưu được mô hình" }
        return dest.name
    }

    private suspend fun fetch(part: File, progress: (Long) -> Unit) {
        val offset = part.length()
        progress(offset)
        var url = URL("https://huggingface.co/Qwen/Qwen3-1.7B-GGUF/resolve/90862c4b9d2787eaed51d12237eafdfe7c5f6077/$QWEN")
        repeat(6) {
            currentCoroutineContext().ensureActive()
            check(url.protocol == "https" && (url.host == "huggingface.co" || url.host.endsWith(".huggingface.co") || url.host.endsWith(".hf.co"))) {
                "Địa chỉ tải không được hỗ trợ. Hãy nhập GGUF."
            }
            val conn = url.openConnection() as HttpsURLConnection
            try {
                conn.instanceFollowRedirects = false
                conn.connectTimeout = 20000
                conn.readTimeout = 60000
                conn.setRequestProperty("Accept-Encoding", "identity")
                if (offset > 0) conn.setRequestProperty("Range", "bytes=$offset-")
                val code = conn.responseCode
                if (code in 300..399) {
                    url = URL(url, checkNotNull(conn.getHeaderField("Location")))
                    return@repeat
                }
                var size = resumeOffset(code, conn.getHeaderField("Content-Range"), offset)
                check(dir.usableSpace + offset >= QWEN_BYTES + (64L shl 20)) {
                    "Thiếu dung lượng. Cần thêm ít nhất ${(QWEN_BYTES-offset shr 20)+65} MiB trống."
                }
                conn.inputStream.use { input ->
                    FileOutputStream(part, size > 0).use { out ->
                        val buffer = ByteArray(256 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            size += n
                            check(size <= QWEN_BYTES) { "Kích thước tệp tải về không hợp lệ" }
                            out.write(buffer, 0, n)
                            progress(size)
                        }
                    }
                }
                return
            } finally { conn.disconnect() }
        }
        error("Quá nhiều chuyển hướng")
    }
}
