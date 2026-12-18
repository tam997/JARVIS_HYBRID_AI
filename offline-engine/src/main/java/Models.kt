package vn.jarvis.offlineengine

import java.io.*
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.*

const val QWEN = "Qwen3-1.7B-Q8_0.gguf"
const val DIGEST = "061b54daade076b5d3362dac252678d17da8c68f07560be70818cace6590cb1a"
class Models(val dir: File) {
    init { dir.mkdirs() }
    fun list() = dir.listFiles().orEmpty().filter { it.extension == "gguf" }.sortedBy { it.name }
    fun file(name: String): File {
        require(name.endsWith(".gguf") && File(name).name == name)
        return File(dir, name)
    }
    suspend fun install(input: InputStream, name: String, expected: String?, progress: (Long) -> Unit): String {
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
                    require(size <= (12L shl 30)) { "Tệp lớn hơn 12 GiB" }
                    sha.update(buffer,0,n)
                    out.write(buffer,0,n)
                    progress(size)
                }
            }
            val hash = sha.digest().joinToString("") { "%02x".format(it) }
            check(expected == null || hash == expected) { "SHA-256 không khớp" }
            check(size > 1024 && temp.inputStream().use { DataInputStream(it).readInt() } == 0x47475546) { "Tệp GGUF không hợp lệ" }
            val dest = file(safe + "-" + hash.take(12) + ".gguf")
            currentCoroutineContext().ensureActive()
            check(dest.exists() || temp.renameTo(dest)) { "Không lưu được tệp" }
            return dest.name
        } finally { temp.delete() }
    }
    suspend fun download(progress: (Long) -> Unit): String {
        var url = URL("https://huggingface.co/Qwen/Qwen3-1.7B-GGUF/resolve/90862c4b9d2787eaed51d12237eafdfe7c5f6077/$QWEN")
        repeat(6) {
            currentCoroutineContext().ensureActive()
            check(url.protocol == "https" && (url.host == "huggingface.co" || url.host.endsWith(".huggingface.co") || url.host.endsWith(".hf.co")))
            val conn = url.openConnection() as HttpsURLConnection
            try {
                conn.instanceFollowRedirects = false
                conn.connectTimeout = 15000
                conn.readTimeout = 20000
                if (conn.responseCode in 300..399) url = URL(url,conn.getHeaderField("Location"))
                else {
                    check(conn.responseCode == 200) { "HTTP ${conn.responseCode}" }
                    return conn.inputStream.use { install(it,QWEN,DIGEST,progress) }
                }
            } finally { conn.disconnect() }
        }
        error("Quá nhiều chuyển hướng")
    }
}
