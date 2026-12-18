package vn.jarvis.core

enum class Mode { OFFLINE, AUTO, ONLINE }

enum class Provider(val title: String, val url: String, val model: String) {
    OPENAI("OpenAI", "https://api.openai.com/v1/chat/completions", "gpt-4o-mini"),
    GEMINI("Gemini", "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions", "gemini-2.5-flash"),
    DEEPSEEK("DeepSeek", "https://api.deepseek.com/chat/completions", "deepseek-chat"),
    CLAUDE("Claude", "https://api.anthropic.com/v1/messages", "claude-sonnet-4-6"),
    ROUTER("OpenRouter", "https://openrouter.ai/api/v1/chat/completions", "openai/gpt-4o-mini"),
    OLLAMA("Ollama", "", "qwen3:1.7b"),
    CUSTOM("OpenAI compatible", "", "")
}

data class Config(
    val mode: Mode = Mode.OFFLINE,
    val provider: Provider = Provider.OPENAI,
    val endpoint: String = provider.url,
    val model: String = provider.model,
    val local: String = "",
    val window: Int = 2048,
    val temperature: Float = .6f,
    val topP: Float = .9f,
    val threads: Int = 4
)
data class ResultInfo(val tokens: Int?, val total: Int? = null)
fun interface Engine {
    suspend fun generate(prompt: String, emit: (String) -> Unit): ResultInfo
}
fun requireNetwork(config: Config) {
    check(config.mode != Mode.OFFLINE) { "Đang ở chế độ ngoại tuyến" }
}
