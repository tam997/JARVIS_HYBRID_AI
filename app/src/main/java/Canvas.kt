package vn.jarvis.app

import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import vn.jarvis.aiengine.*
import vn.jarvis.vision.image
import kotlin.math.roundToInt

val artKeys = listOf("SD 1.5","FLUX.1","CLIP-L","T5 XXL","VAE")
fun artFile(name:String) = name.endsWith(".safetensors") ||
    Regex("^(flux[.1_-]|t5xxl|clip[-_]l|sd[-_]v?1[._]5)",RegexOption.IGNORE_CASE).containsMatchIn(name)

@Composable fun ChatModel.Budget() {
    val health = remember(busy) { app.health() }
    Title("Giới hạn RAM • $budget GB")
    Hint("Trống %.1f / %.1f GB • tối đa 20 GB cho tiến trình AI. Android có thể dừng tác vụ sớm hơn.".format(health.available.toDouble()/GB,health.ram.toDouble()/GB))
    Slider(budget.toFloat(), {
        budget=it.roundToInt()
        prefs.edit().putInt("budget",budget).apply()
    }, enabled=!busy,valueRange=1f..20f,steps=18)
}

private fun Bitmap.squareRGB(side:Int):ByteArray {
    val edge=minOf(width,height)
    val square=Bitmap.createBitmap(this,(width-edge)/2,(height-edge)/2,edge,edge)
    val pixels=IntArray(side*side)
    Bitmap.createScaledBitmap(square,side,side,true).getPixels(pixels,0,side,0,0,side,side)
    return ByteArray(pixels.size*3) { i -> (pixels[i/3] ushr (16-8*(i%3))).toByte() }
}

private fun bitmapOf(bytes:ByteArray,side:Int):Bitmap {
    check(bytes.size == side*side*3)
    val pixels=IntArray(side*side) { i ->
        android.graphics.Color.rgb(bytes[i*3].toInt() and 255, bytes[i*3+1].toInt() and 255, bytes[i*3+2].toInt() and 255)
    }
    return Bitmap.createBitmap(pixels,side,side,Bitmap.Config.ARGB_8888)
}

private fun ChatModel.paint(keys:List<String>,side:Int,steps:Int,strength:Float) = work("Đang nạp mô hình ảnh…") {
    val selected = keys.map { key ->
        val name = slots[key]
        checkNotNull(files.firstOrNull { it.name == name }) { "Thiếu $key" }
    }
    check(selected.distinct().size==keys.size) { "Chọn đúng tệp riêng cho từng thành phần" }
    val h=app.health()
    h.checkBudget(budget,selected.sumOf { it.length() },true)
    val initial=artInput
    val source=app.cacheDir.resolve("input.rgb")
    val result=app.cacheDir.resolve("output.rgb")
    try {
        if (initial!=null) withContext(Dispatchers.IO) { source.writeBytes(initial.squareRGB(side)) }
        status="Đang vẽ $side × $side • $steps bước. Giữ ứng dụng mở."
        compute(Bundle().apply {
            putStringArray("files",selected.map { it.name }.toTypedArray())
            putBoolean("art",true)
            putBoolean("edit",initial!=null)
            putString("prompt",artPrompt.trim())
            putInt("side",side)
            putInt("steps",steps)
            putFloat("strength",strength)
            putInt("threads",if(h.saver || h.thermal>=2) 2 else cfg.threads)
            putInt("gb",budget)
        })
        artResult=withContext(Dispatchers.IO) { bitmapOf(result.readBytes(),side) }
        status="Đã vẽ • Nhấn Lưu PNG để giữ ảnh"
    } finally { source.delete(); result.delete() }
}

@Composable fun ChatModel.ArtScreen() {
    var flux by rememberSaveable { mutableStateOf(slots.containsKey("FLUX.1")) }
    var side by rememberSaveable { mutableIntStateOf(384) }
    var steps by rememberSaveable(flux) { mutableIntStateOf(if(flux) 4 else 16) }
    var strength by rememberSaveable { mutableFloatStateOf(.55f) }
    val keys=if(flux) artKeys.drop(1) else artKeys.take(1)
    val pickImage=rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if(uri!=null) work("Đọc ảnh…") {
            artInput=withContext(Dispatchers.IO) { app.image(uri) }
            status="Ảnh đầu vào sẽ được cắt vuông từ giữa"
        }
    }
    val export=rememberLauncherForActivityResult(CreateDocument("image/png")) { uri ->
        if(uri!=null) work("Lưu PNG…") {
            val img=checkNotNull(artResult)
            withContext(Dispatchers.IO) {
                checkNotNull(app.contentResolver.openOutputStream(uri,"wt")).use {
                    check(img.compress(Bitmap.CompressFormat.PNG,100,it))
                }
            }
            status="Đã lưu ảnh"
        }
    }
    artResult?.let {
        Image(it.asImageBitmap(),"Ảnh đã tạo",Modifier.fillMaxWidth().height(280.dp))
        Row {
            Button(enabled=!busy,onClick={ export.launch("Jarvis-${System.currentTimeMillis()}.png") }) { Text("Lưu PNG") }
            TextButton(enabled=!busy,onClick={artInput=it}) { Text("Sửa tiếp") }
        }
    }
    Title("Vẽ và chỉnh sửa ngoại tuyến")
    Hint("Chạy bằng CPU, có thể mất nhiều phút. Dùng mô tả tiếng Anh để có kết quả tốt hơn.")
    Row(horizontalArrangement=gap) {
        FilterChip(!flux,{flux=false},{Text("SD 1.5")},enabled=!busy)
        FilterChip(flux,{flux=true},{Text("FLUX.1")},enabled=!busy)
    }
    Hint(if (flux) "FLUX.1 Schnell hoặc Dev cần 4 tệp. Chọn 4 bước cho Schnell, 20 cho Dev. T5 có thể dùng GGUF." else "Chọn một checkpoint SD 1.5 đầy đủ gồm cả CLIP và VAE. Chỉ nhập GGUF hoặc Safetensors từ nguồn tin cậy.")
    keys.forEach { key -> key(key) { WeightPicker(key) } }
    OutlinedTextField(artPrompt,{ artPrompt=it.take(1200) },Modifier.fillMaxWidth(),
        label={Text("Mô tả ảnh mong muốn")},enabled=!busy,minLines=2)
    Row {
        OutlinedButton(enabled=!busy,onClick={
            runCatching { pickImage.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }
                .onFailure { status="Không mở được thư viện" }
        }) {Text("Chọn ảnh để sửa")}
        if(artInput!=null) TextButton(enabled=!busy,onClick={artInput=null}) {Text("Bỏ ảnh")}
    }
    artInput?.let {
        Image(it.asImageBitmap(),"Ảnh gốc",Modifier.fillMaxWidth().height(150.dp))
        Hint("Vẽ lại toàn ảnh • mức thay đổi ${(strength*100).roundToInt()}%")
        Slider(strength,{strength=it},enabled=!busy,valueRange=.1f.. .95f)
    }
    Row(horizontalArrangement=gap) {
        listOf(256,384,512).forEach { n -> FilterChip(side==n,{side=n},{Text("$n px")},enabled=!busy) }
    }
    Hint("$steps bước")
    Slider(steps.toFloat(),{steps=it.roundToInt()},valueRange=2f..30f,steps=27,enabled=!busy)
    Button(onClick={paint(keys,side,steps,strength)},enabled=!busy && artPrompt.isNotBlank(),modifier=Modifier.fillMaxWidth()) {
        Text(if (artInput==null) "Vẽ ảnh" else "Vẽ lại từ ảnh gốc")
    }
    Budget()
}

@Composable private fun ChatModel.WeightPicker(label:String) {
    var show by remember { mutableStateOf(false) }
    val picker=rememberLauncherForActivityResult(OpenDocument()) { if(it!=null) install(it,label) }
    val active=slots[label]
    Tile(label, files.firstOrNull { it.name==active }?.name ?: "Chọn tệp…") { if(!busy) show=!show }
    if (show) {
        OutlinedButton(onClick={show=false;picker.launch(arrayOf("*/*"))},enabled=!busy) { Text("Nhập $label từ máy") }
        files.forEach { file ->
            TextButton(enabled=!busy,onClick={
                show=false
                confirm("Dùng ${file.name} cho $label?") { assign(label,file.name) }
            }) { Text(file.name) }
        }
        if(active!=null) TextButton(onClick={slots.remove(label);prefs.edit().remove("art.$label").apply();show=false},enabled=!busy) { Text("Bỏ chọn") }
    }
}
