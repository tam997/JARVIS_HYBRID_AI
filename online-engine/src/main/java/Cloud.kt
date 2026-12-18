package vn.jarvis.onlineengine

import vn.jarvis.core.*
import kotlinx.coroutines.*
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.*
import java.util.concurrent.TimeUnit
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

fun keyId(cfg: Config) = cfg.provider.name + "|" + cfg.endpoint.trim()
fun httpError(code: Int) = when(code) {
    401, 403 -> "Kiểm tra khóa API và quyền truy cập ($code)"
    429 -> "Vượt hạn mức API (429)"
    else -> "Máy chủ trả mã $code"
}

class Stream(private val emit: (String) -> Unit) {
    var result = ResultInfo(null)
    var finished = false
    fun accept(line: String) {
        if (!line.startsWith("data:")) return
        val data = line.removePrefix("data:").trim()
        if (data == "[DONE]") { finished = true; return }
        val event = JSONObject(data)
        check(!event.has("error")) { "Nhà cung cấp báo lỗi" }
        if (event.optString("type") == "message_stop") finished = true
        val usage = event.optJSONObject("usage") ?: event.optJSONObject("message")?.optJSONObject("usage")
        usage?.let {
            result = ResultInfo(it.optInt("completion_tokens", it.optInt("output_tokens",-1)).takeIf { n -> n>=0 },
                it.optInt("total_tokens",-1).takeIf { n -> n>=0 })
        }
        val delta = event.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("delta")
        val chunk = delta?.opt("content") ?: event.optJSONObject("delta")?.opt("text")
        if (chunk is String && chunk.isNotEmpty()) emit(chunk)
    }
}

class Cloud(private val cfg: Config, private val key: String) : Engine {
    companion object {
        private val client = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
            .retryOnConnectionFailure(false).callTimeout(180,TimeUnit.SECONDS).readTimeout(90,TimeUnit.SECONDS).build()
    }
    fun request(prompt: String): Request {
        requireNetwork(cfg)
        val url = cfg.endpoint.trim().toHttpUrl()
        require(url.isHttps && url.username.isEmpty() && url.password.isEmpty() && url.query == null && url.fragment == null) { "Cần URL HTTPS không kèm thông tin đăng nhập" }
        require(cfg.provider.url.isBlank() || cfg.provider.url == cfg.endpoint)
        require(cfg.model.isNotBlank()) { "Nhập mã mô hình" }
        require(key.isNotBlank() || cfg.provider in listOf(Provider.OLLAMA,Provider.CUSTOM)) { "Chưa lưu khóa API" }
        val payload = JSONObject().put("model",cfg.model).put("stream",true)
            .put("messages",JSONArray().put(JSONObject().put("role","user").put("content",prompt)))
        val req = Request.Builder().url(url)
        if (cfg.provider == Provider.CLAUDE) {
            req.header("x-api-key",key).header("anthropic-version","2023-06-01")
            payload.put("max_tokens",2048)
        } else {
            if (key.isNotBlank()) req.header("Authorization","Bearer $key")
            if (cfg.provider in listOf(Provider.OPENAI,Provider.DEEPSEEK,Provider.ROUTER))
                payload.put("stream_options",JSONObject().put("include_usage",true))
        }
        return req.post(payload.toString().toRequestBody("application/json".toMediaType())).build()
    }
    override suspend fun generate(prompt: String, emit: (String) -> Unit): ResultInfo = suspendCancellableCoroutine { c ->
        val call = client.newCall(request(prompt))
        c.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { c.resumeWithException(e) }
            override fun onResponse(call: Call, response: Response) {
                try {
                    response.use {
                        check(it.isSuccessful) { httpError(it.code) }
                        val stream = Stream(emit)
                        val source = checkNotNull(it.body).source()
                        while (c.isActive && !stream.finished) {
                            val line = source.readUtf8Line() ?: break
                            stream.accept(line)
                        }
                        check(stream.finished) { "Luồng phản hồi bị gián đoạn" }
                        c.resume(stream.result)
                    }
                } catch (e: Exception) { if (c.isActive) c.resumeWithException(e) }
            }
        })
    }
}
