package dev.luma.keyboard.engine

import android.content.Context
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.vision.digitalink.recognition.*
import java.util.Locale

data class InkSample(val x: Float,val y: Float,val time: Long)
data class HandwritingLanguage(val tag: String,val label: String)

/** Strokes are passed only to the on-device recognizer. Never logged, persisted, or sent to a custom server. */
class HandwritingRecognizer(private val context: Context) : AutoCloseable {
    private var recognizer: DigitalInkRecognizer?=null
    private var activeTag=""
    private val manager get() = RemoteModelManager.getInstance()
    private fun model(tag: String): DigitalInkRecognitionModel? {
        val normalized=when(tag) { "zh-Hans"->"zh-Hani-CN";"zh-Hant"->"zh-Hani-TW";else->tag }
        val id=DigitalInkRecognitionModelIdentifier.fromLanguageTag(normalized) ?: return null
        return DigitalInkRecognitionModel.builder(id).build()
    }
    fun downloaded(tag: String,result: (Boolean)->Unit,error: (String)->Unit) {
        val m=model(tag) ?: run { error("Không có mô hình cho $tag");return }
        manager.isModelDownloaded(m).addOnSuccessListener { result(it) }.addOnFailureListener { error("Không kiểm tra được mô hình: ${it.javaClass.simpleName}") }
    }
    fun download(tag: String,result: ()->Unit,error: (String)->Unit) {
        val m=model(tag) ?: run { error("Không có mô hình cho $tag");return }
        manager.download(m,DownloadConditions.Builder().build()).addOnSuccessListener { result() }.addOnFailureListener { error("Tải mô hình thất bại: ${it.javaClass.simpleName}. Kiểm tra mạng rồi thử lại.") }
    }
    fun recognize(tag: String,strokes: List<List<InkSample>>,width: Float,height: Float,result: (List<String>)->Unit,error: (String)->Unit) {
        if(strokes.isEmpty()) { result(emptyList());return }
        try {
        val m=model(tag) ?: run { error("Không có mô hình cho $tag");return }
        if(activeTag!=tag || recognizer==null) {
            recognizer?.close()
            recognizer=DigitalInkRecognition.getClient(DigitalInkRecognizerOptions.builder(m).setMaxResultCount(12).build())
            activeTag=tag
        }
        val ink=Ink.builder()
        strokes.filter { it.isNotEmpty() }.forEach { points ->
            val stroke=Ink.Stroke.builder()
            points.forEach { stroke.addPoint(Ink.Point.create(it.x,it.y,it.time)) }
            ink.addStroke(stroke.build())
        }
        val recognitionContext=buildRecognitionContext(width,height)
        recognizer!!.recognize(ink.build(),recognitionContext).addOnSuccessListener { result(it.candidates.map { c -> c.text }.distinct()) }.addOnFailureListener { error("Chưa nhận dạng được. Hãy kiểm tra mô hình và thử lại.") }
        } catch(exception: Exception) { error("Không khởi tạo được bộ nhận dạng. Hãy thử lại hoặc đổi mô hình.") }
    }
    override fun close() { recognizer?.close();recognizer=null;activeTag="" }
    companion object {
        // SDK19 requires preContext even when intentionally withholding editor contents.
        internal fun buildRecognitionContext(width: Float,height: Float): RecognitionContext = RecognitionContext.builder()
            .setPreContext("").setWritingArea(WritingArea(width.coerceAtLeast(1f),height.coerceAtLeast(1f))).build()
        fun languages(): List<HandwritingLanguage> = DigitalInkRecognitionModelIdentifier.allModelIdentifiers().map { it.languageTag }
            .filter { !it.contains("gesture") && !it.startsWith("zxx") }.distinct().map { tag ->
                val locale=Locale.forLanguageTag(tag)
                HandwritingLanguage(tag,"${locale.getDisplayName(Locale.forLanguageTag("vi"))} · $tag")
            }.sortedBy { it.label }
    }
}
