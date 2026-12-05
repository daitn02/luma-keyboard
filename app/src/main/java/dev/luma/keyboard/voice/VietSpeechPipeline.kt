package dev.luma.keyboard.voice

import com.k2fsa.sherpa.onnx.*
import java.io.File
import java.util.Locale

/** One worker owns ASR/VAD. No AudioRecord here, so the production segmentation is testable with PCM. */
class VietSpeechPipeline(directory: File): AutoCloseable {
    private val recognizer=OfflineRecognizer(config=OfflineRecognizerConfig(modelConfig=OfflineModelConfig(
        transducer=OfflineTransducerModelConfig(
            encoder=File(directory,"encoder-epoch-12-avg-8.int8.onnx").absolutePath,
            decoder=File(directory,"decoder-epoch-12-avg-8.onnx").absolutePath,
            joiner=File(directory,"joiner-epoch-12-avg-8.int8.onnx").absolutePath),
        tokens=File(directory,"tokens.txt").absolutePath,modelType="transducer",numThreads=2,debug=false)))
    private val vad=try { Vad(config=VadModelConfig(sileroVadModelConfig=SileroVadModelConfig(
        model=File(directory,"silero_vad.onnx").absolutePath,minSilenceDuration=.45f,minSpeechDuration=.12f,
        maxSpeechDuration=12f),sampleRate=16000,numThreads=1,debug=false)) }catch(error: Throwable){recognizer.release();throw error}
    private val history=PcmWindow(16000*13)
    private var speech=false
    private var sincePreview=0
    data class Update(val completed: List<String>,val partial: String?=null)
    fun accept(samples: FloatArray): Update {
        history.append(samples);vad.acceptWaveform(samples);sincePreview+=samples.size
        val completed=drain()
        val detected=vad.isSpeechDetected()
        if(!detected && !speech) {
            val preroll=history.snapshot(4000);history.clear();history.append(preroll)
        }
        speech=detected
        val partial=if(completed.isEmpty() && speech && sincePreview>=11200){sincePreview=0;decode(history.snapshot())}else null
        return Update(completed,partial)
    }
    fun finish(): List<String> { vad.flush();return drain() }
    private fun drain(): List<String> {
        val completed=ArrayList<String>()
        while(!vad.empty()) {
            val segment=vad.front()
            try { decode(segment.samples).takeIf { it.isNotBlank() }?.let(completed::add) }finally { segment.samples.fill(0f);vad.pop() }
            history.clear();sincePreview=0;speech=false
        }
        return completed
    }
    private fun decode(samples: FloatArray): String {
        if(samples.size<1600)return ""
        val stream=recognizer.createStream()
        return try { stream.acceptWaveform(samples,16000);recognizer.decode(stream);recognizer.getResult(stream).text.trim().lowercase(Locale.ROOT) }
        finally { samples.fill(0f);stream.release() }
    }
    fun reset(){history.clear();sincePreview=0;speech=false;vad.reset()}
    override fun close(){reset();vad.release();recognizer.release()}
}
