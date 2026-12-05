package dev.luma.keyboard.debug

import android.app.Activity
import android.os.SystemClock
import android.widget.TextView
import com.k2fsa.sherpa.onnx.*
import dev.luma.keyboard.voice.VoiceModels
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import org.vosk.*
import java.io.File
import java.io.RandomAccessFile

/** Fixed upstream example WAVs only, staged by ADB in our externalFilesDir. Never opens a mic. */
class PairedAsrProbe(private val activity: Activity,private val status: TextView): AutoCloseable {
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main)
    init { scope.launch {
        status.text="PREPARING_PAIRED_MODELS"
        val result=withContext(Dispatchers.IO) { runCatching { run() }.getOrElse { error ->
            runCatching { File(activity.filesDir,"asr-bench/error.txt").writeText(error.stackTraceToString()) }
            "FAIL · ${error.javaClass.simpleName}: ${error.message}"
        } }
        if(isActive)status.text=result
    } }
    private suspend fun run(): String {
        val root=File(activity.filesDir,"asr-bench")
        val directory=File(root,"model")
        check(directory.isDirectory)
        val oldPath=File(activity.filesDir,"voice_models/vosk-model-small-vn-0.4")
        check(File(oldPath,"am/final.mdl").isFile) { "Stage the legacy Vosk model for comparison" }
        LibVosk.setLogLevel(LogLevel.WARNINGS)
        val report=JSONObject().put("note","Fixed public upstream WAVs; no microphone; no verified ground-truth or general accuracy claim")
        var start=SystemClock.elapsedRealtime()
        Model(oldPath.absolutePath).use { old ->
            report.put("voskLoadMs",SystemClock.elapsedRealtime()-start)
            start=SystemClock.elapsedRealtime()
            val next=OfflineRecognizer(config=OfflineRecognizerConfig(modelConfig=OfflineModelConfig(
                transducer=OfflineTransducerModelConfig(
                    encoder=File(directory,"encoder-epoch-12-avg-8.int8.onnx").absolutePath,
                    decoder=File(directory,"decoder-epoch-12-avg-8.onnx").absolutePath,
                    joiner=File(directory,"joiner-epoch-12-avg-8.int8.onnx").absolutePath),
                tokens=File(directory,"tokens.txt").absolutePath,modelType="transducer",numThreads=2,debug=false)))
            try {
                report.put("sherpaLoadMs",SystemClock.elapsedRealtime()-start)
                val rows=JSONArray()
                for(i in 0..2) {
                    currentCoroutineContext().ensureActive()
                    val pcm=wave(File(root,"samples/$i.wav"))
                    val row=JSONObject().put("sample",i).put("audioMs",pcm.size/32)
                    start=SystemClock.elapsedRealtime()
                    val text=Recognizer(old,16000f).use { r ->
                        val segments=ArrayList<String>();var offset=0
                        while(offset<pcm.size) {
                            val n=minOf(8192,pcm.size-offset);val b=pcm.copyOfRange(offset,offset+n)
                            if(r.acceptWaveForm(b,n))segments.add(JSONObject(r.result).optString("text"));offset+=n
                        }
                        segments.add(JSONObject(r.finalResult).optString("text"));segments.filter { it.isNotBlank() }.joinToString(" ")
                    }
                    row.put("voskMs",SystemClock.elapsedRealtime()-start).put("vosk",text)
                    val samples=FloatArray(pcm.size/2) { j -> ((pcm[j*2].toInt() and 255) or (pcm[j*2+1].toInt() shl 8)).toShort()/32768f }
                    start=SystemClock.elapsedRealtime()
                    val stream=next.createStream()
                    try { stream.acceptWaveform(samples,16000);next.decode(stream);row.put("sherpaMs",SystemClock.elapsedRealtime()-start).put("sherpa",next.getResult(stream).text) }finally { stream.release() }
                    rows.put(row)
                    report.put("samples",rows);File(root,"report.json").writeText(report.toString(2))
                }
                report.put("samples",rows);File(root,"report.json").writeText(report.toString(2))
            } finally { next.release() }
        }
        return "PASS · paired 3 public WAVs · no microphone"
    }
    private fun wave(file: File): ByteArray=RandomAccessFile(file,"r").use { input ->
        check(input.length()<1024*1024)
        fun tag()=ByteArray(4).also { input.readFully(it) }.toString(Charsets.US_ASCII)
        check(tag()=="RIFF");input.skipBytes(4);check(tag()=="WAVE")
        var valid=false
        while(input.filePointer+8<=input.length()) {
            val name=tag();val size=Integer.reverseBytes(input.readInt());val position=input.filePointer
            check(size in 0..1024*1024 && position+size<=input.length())
            if(name=="fmt ") { check(java.lang.Short.reverseBytes(input.readShort()).toInt()==1);check(java.lang.Short.reverseBytes(input.readShort()).toInt()==1);check(Integer.reverseBytes(input.readInt())==16000);input.skipBytes(6);check(java.lang.Short.reverseBytes(input.readShort()).toInt()==16);valid=true }
            if(name=="data") { check(valid);return@use ByteArray(size).also { input.readFully(it) } }
            input.seek(position+size+(size%2))
        }
        error("No PCM data")
    }
    override fun close(){scope.cancel()}
}
