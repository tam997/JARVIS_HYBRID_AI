package vn.jarvis.voice

import android.content.*
import android.speech.*
import android.speech.tts.*
import android.os.*
import java.util.Locale

fun wake(text:String, required:Boolean):String? {
    if (!required) return text
    val prefix=Regex("^hey[ ,]+jarvis[ ,.!?]*",RegexOption.IGNORE_CASE)
    return if(prefix.containsMatchIn(text)) text.replaceFirst(prefix,"").takeIf { it.isNotBlank() } else null
}
class Speech(private val ctx:Context, val volume:(Float)->Unit, val heard:(String)->Unit,
             val done:()->Unit, val fail:(String)->Unit):RecognitionListener {
    private var rec:SpeechRecognizer?=null
    private var ready=false
    private val main=Handler(Looper.getMainLooper())
    private var listening=false
    private var id=0
    private val tts=TextToSpeech(ctx) { ready=it==TextToSpeech.SUCCESS }
    init {
        tts.setOnUtteranceProgressListener(object:UtteranceProgressListener(){
            override fun onStart(uid:String) {}
            override fun onDone(uid:String) { main.post { if(uid==id.toString()) done() } }
            @Deprecated("Android callback")
            override fun onError(uid:String) { main.post { if(uid==id.toString()) fail("Không phát được giọng nói") } }
        })
    }
    fun listen(tag:String,auto:Boolean) {
        if (!SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx)) {
            fail("Thiếu bộ nhận dạng trên thiết bị. Hãy cài gói ngoại tuyến hoặc nhập bằng bàn phím.")
            return
        }
        try {
            if(rec==null) rec=SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx).apply { setRecognitionListener(this@Speech) }
            listening=true
            rec?.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE,tag)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true)
                if(auto && Build.VERSION.SDK_INT>=34) {
                    putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION,true)
                    putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH,RecognizerIntent.LANGUAGE_SWITCH_BALANCED)
                    putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES,arrayListOf("vi-VN","ja-JP","en-US"))
                }
            })
        } catch (_:Exception) { fail("Không khởi động được micro") }
    }
    fun say(text:String,tag:String,speed:Float,level:Float) {
        val voice = if(ready) tts.voices?.firstOrNull { !it.isNetworkConnectionRequired && it.locale.language==Locale.forLanguageTag(tag).language } else null
        if(voice==null || tts.setVoice(voice)!=TextToSpeech.SUCCESS) { fail("Cần cài giọng đọc ngoại tuyến $tag");return }
        tts.setSpeechRate(speed)
        val args=Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME,level) }
        if(tts.speak(text.take(TextToSpeech.getMaxSpeechInputLength()),TextToSpeech.QUEUE_FLUSH,args,(++id).toString())==TextToSpeech.ERROR)
            fail("TTS không khả dụng")
    }
    fun stop(){ listening=false; id++; rec?.cancel(); tts.stop() }
    fun close(){ stop();rec?.destroy();tts.shutdown() }
    override fun onResults(results:Bundle) {
        if(!listening) return
        listening=false
        results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let(heard) ?: fail("Không nghe rõ")
    }
    override fun onError(error:Int){ if(listening) { listening=false; fail("Nhận dạng dừng • mã $error. Kiểm tra gói ngôn ngữ và quyền micro.") } }
    override fun onRmsChanged(rmsdB:Float){ if(listening) volume(rmsdB/12f) }
    override fun onReadyForSpeech(params:Bundle?) {}
    override fun onBeginningOfSpeech() {}
    override fun onBufferReceived(buffer:ByteArray?) {}
    override fun onEndOfSpeech() {}
    override fun onPartialResults(partialResults:Bundle?) {}
    override fun onEvent(eventType:Int,params:Bundle?) {}
}
