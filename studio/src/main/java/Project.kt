package vn.jarvis.studio

import java.io.*
import java.util.zip.*
import okhttp3.*
import org.json.*
import java.util.concurrent.TimeUnit
import vn.jarvis.core.*

val languages=setOf("kt","kts","java","py","c","h","cpp","hpp","css","html","js","jsx","ts","tsx","xml","json","md","txt","gradle","yml","yaml","rs","go")
fun validPath(path:String):Boolean = path.length in 1..240 && path.split('/').none { it.isBlank() || it==".." || it=="." || it.startsWith(".") } &&
    path.none { it.isISOControl() || it=='\\' || it==':' } && path.substringAfterLast(".").lowercase() in languages

fun InputStream.limited(limit:Int):ByteArray {
    val out=ByteArrayOutputStream()
    val buf=ByteArray(8192)
    while(true) {
        val n=read(buf)
        if(n<0) break
        check(out.size()+n<=limit) { "Dữ liệu vượt giới hạn" }
        out.write(buf,0,n)
    }
    return out.toByteArray()
}
fun readZip(input:InputStream):Map<String,String> {
    val result=linkedMapOf<String,String>()
    var total=0
    ZipInputStream(input.buffered()).use { zip ->
        var count=0
        while(true) {
            val entry=zip.nextEntry ?: break
            require(++count<=400)
            val data=zip.limited(512000)
            total+=data.size
            require(total<=4000000)
            if(!entry.isDirectory && validPath(entry.name)) {
                require(entry.name !in result)
                result[entry.name]=data.decodeToString(throwOnInvalidSequence=true)
            }
        }
    }
    check(result.isNotEmpty()) { "Không có tệp mã nguồn hỗ trợ" }
    return result
}
fun writeZip(output:OutputStream,files:Map<String,String>) {
    ZipOutputStream(output.buffered()).use { zip ->
        files.forEach { (path,text) ->
            require(validPath(path))
            zip.putNextEntry(ZipEntry(path))
            zip.write(text.toByteArray())
            zip.closeEntry()
        }
    }
}
fun diff(before:String,after:String):String {
    val a=before.lines()
    val b=after.lines()
    val head=(0 until minOf(a.size,b.size)).takeWhile { a[it]==b[it] }.size
    val tail=(1..minOf(a.size-head,b.size-head)).takeWhile { a[a.size-it]==b[b.size-it] }.size
    if(a==b) return "Không có thay đổi"
    return buildString {
        appendLine("@@ dòng ${head+1} @@")
        a.subList(head,a.size-tail).forEach { appendLine("- $it") }
        b.subList(head,b.size-tail).forEach { appendLine("+ $it") }
    }
}
class GitHub(private val config:Config,private val token:String,timeout:Int) {
    private val client=OkHttpClient.Builder().callTimeout(timeout.toLong(),TimeUnit.SECONDS)
        .followRedirects(false).followSslRedirects(false).build()
    private fun get(path:String):String {
        requireNetwork(config)
        require(token.isNotBlank()) { "Thiếu token GitHub" }
        val request=Request.Builder().url("https://api.github.com/$path")
            .header("Authorization","Bearer $token").header("Accept","application/vnd.github+json")
            .header("X-GitHub-Api-Version","2022-11-28").build()
        return client.newCall(request).execute().use {
            check(it.isSuccessful) { "GitHub HTTP ${it.code}" }
            checkNotNull(it.body).byteStream().limited(6_000_000).decodeToString()
        }
    }
    fun repos():List<String> {
        val rows=JSONArray(get("user/repos?per_page=100&sort=updated"))
        return List(rows.length()) {rows.getJSONObject(it).getString("full_name")}
    }
    private fun repo(name:String):String {
        require(name.matches(Regex("""[\w.-]+/[\w.-]+""")) && name.split("/").none { it=="."||it==".." })
        return "repos/$name"
    }
    fun tree(name:String):Map<String,String> {
        val root=JSONObject(get(repo(name)+"/git/trees/HEAD?recursive=1"))
        val rows=root.getJSONArray("tree")
        return buildMap {
            for (i in 0 until rows.length()) {
                val e=rows.getJSONObject(i)
                val path=e.getString("path")
                if(e.getString("type")=="blob" && validPath(path) && e.optLong("size")<=512000) put(path,e.getString("sha"))
            }
        }
    }
    fun file(name:String,sha:String):String {
        require(sha.matches(Regex("[0-9a-f]{40,64}")))
        val json=JSONObject(get(repo(name)+"/git/blobs/$sha"))
        require(json.getString("encoding")=="base64")
        return java.util.Base64.getMimeDecoder().decode(json.getString("content")).decodeToString(throwOnInvalidSequence=true)
    }
}

// A reply can contain explanations, fragments or several alternative patches.
fun suggestedFile(reply: String): String? {
    val fences = reply.replace("\r\n", "\n").split("```")
    if (fences.size != 3) return null
    val block = fences[1]
    if (block.substringBefore('\n').trim().lowercase() in setOf("diff","patch")) return null
    return block.substringAfter('\n', "").takeIf { it.isNotBlank() && it.toByteArray().size <= 512000 }
}
