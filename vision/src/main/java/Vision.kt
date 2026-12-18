package vn.jarvis.vision

import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import com.googlecode.tesseract.android.TessBaseAPI
import com.google.zxing.*
import com.google.zxing.common.HybridBinarizer
import org.tensorflow.lite.Interpreter
import java.nio.*
import kotlinx.coroutines.*

fun Context.image(uri:Uri):Bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver,uri)) { decoder,info,_ ->
    decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
    decoder.setTargetSampleSize((maxOf(info.size.width,info.size.height)/1800.0).let { kotlin.math.ceil(it).toInt().coerceAtLeast(1) })
}

class Vision(private val ctx:Context) {
    fun ocr(bitmap:Bitmap,lang:String):String {
        require(lang in setOf("vie+eng","jpn+eng"))
        val dir=ctx.filesDir.resolve("tessdata").apply { mkdirs() }
        lang.split("+").forEach {
            val file=dir.resolve("$it.traineddata")
            if(!file.exists()) {
                val tmp=dir.resolve("$it.part")
                ctx.assets.open("tessdata/${file.name}").use { src -> tmp.outputStream().use { src.copyTo(it) } }
                check(tmp.renameTo(file))
            }
        }
        val engine=TessBaseAPI()
        try {
            check(engine.init(ctx.filesDir.path,lang)) { "Không nạp được OCR" }
            engine.setImage(bitmap)
            return engine.getUTF8Text().orEmpty().trim()
        } finally { engine.recycle() }
    }
    fun qr(bitmap:Bitmap):String {
        val w=bitmap.width
        val h=bitmap.height
        val pixels=IntArray(w*h)
        bitmap.getPixels(pixels,0,w,0,0,w,h)
        val binary=BinaryBitmap(HybridBinarizer(RGBLuminanceSource(w,h,pixels)))
        return try { com.google.zxing.qrcode.QRCodeReader().decode(binary).text }
        catch (_:ReaderException) { "" }
    }
    fun objects(bitmap:Bitmap):String {
        val model=ctx.assets.open("detect.tflite").use { it.readBytes() }
        val labels=ctx.assets.open("labels.txt").bufferedReader().use { it.readLines() }
        val buffer=ByteBuffer.allocateDirect(model.size).order(ByteOrder.nativeOrder())
        buffer.put(model).rewind()
        Interpreter(buffer,Interpreter.Options().setNumThreads(2)).use { net ->
            val shape=net.getInputTensor(0).shape()
            val w=shape[2]
            val h=shape[1]
            val img=Bitmap.createScaledBitmap(bitmap,w,h,true)
            val rgb=ByteBuffer.allocateDirect(3*w*h)
            for (y in 0 until h) for(x in 0 until w) {
                val p=img.getPixel(x,y)
                rgb.put((p shr 16).toByte()).put((p shr 8).toByte()).put(p.toByte())
            }
            rgb.rewind()
            val count=net.getOutputTensor(0).shape()[1]
            val classes=Array(1){ FloatArray(count) }
            val scores=Array(1){ FloatArray(count) }
            val n=FloatArray(1)
            val out=mutableMapOf<Int,Any>(0 to Array(1){ Array(count){FloatArray(4)} },1 to classes,2 to scores,3 to n)
            net.runForMultipleInputsOutputs(arrayOf(rgb),out)
            return (0 until minOf(count,n[0].toInt())).filter { scores[0][it]>=.4f }.joinToString("\n") {
                "${labels.getOrNull(classes[0][it].toInt())} • ${(scores[0][it]*100).toInt()}%"
            }
        }
    }
    suspend fun pdf(uri:Uri,lang:String,start:Int):String {
        val fd=checkNotNull(ctx.contentResolver.openFileDescriptor(uri,"r"))
        fd.use {
            PdfRenderer(fd).use { doc ->
                require(start in 1..doc.pageCount) { "Tài liệu có ${doc.pageCount} trang" }
                return buildString {
                    for(i in start-1 until minOf(doc.pageCount,start+2)) {
                        currentCoroutineContext().ensureActive()
                        doc.openPage(i).use { page ->
                            val scale=1800.0/maxOf(page.width,page.height)
                            val b=Bitmap.createBitmap((page.width*scale).toInt().coerceAtLeast(1),(page.height*scale).toInt().coerceAtLeast(1),Bitmap.Config.ARGB_8888)
                            b.eraseColor(Color.WHITE)
                            page.render(b,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            appendLine("Trang ${i+1}/${doc.pageCount}")
                            appendLine(ocr(b,lang))
                            b.recycle()
                        }
                    }
                }
            }
        }
    }
}
