package dev.luma.keyboard.debug

import android.app.Activity
import android.os.SystemClock
import android.widget.TextView
import dev.luma.keyboard.voice.*
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile

/** Exercises the production PCM/VAD path with silence and optional fixed upstream WAVs. No mic. */
class OfflineVoiceProbe(private val activity: Activity,private val status: TextView): AutoCloseable {
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main)
    init { scope.launch {
        try {
            status.text="PREPARING_MODEL"
            val model=VoiceModels.catalog.first();val path=VoiceModels(activity).prepare(model)
            val report=withContext(Dispatchers.IO) {
                val start=SystemClock.elapsedRealtime();val result=JSONObject().put("backend",model.backend.name).put("microphone",false)
                VietSpeechPipeline(path).use { pipeline ->
                    result.put("loadMs",SystemClock.elapsedRealtime()-start)
                    repeat(45){check(pipeline.accept(FloatArray(512)).completed.isEmpty())}
                    check(pipeline.finish().isEmpty());pipeline.reset();result.put("silenceNoText",true)
                    val rows=JSONArray()
                    for(i in 0..2) {
                        currentCoroutineContext().ensureActive()
                        val sample=File(activity.filesDir,"asr-bench/samples/$i.wav");if(!sample.isFile)continue
                        val bytes=wave(sample);val samples=FloatArray(bytes.size/2){j->((bytes[j*2].toInt() and 255) or (bytes[j*2+1].toInt() shl 8)).toShort()/32768f};bytes.fill(0)
                        val words=ArrayList<String>();var partials=0;var offset=0;val began=SystemClock.elapsedRealtime()
                        while(offset<samples.size){val end=minOf(offset+512,samples.size);val u=pipeline.accept(samples.copyOfRange(offset,end));words.addAll(u.completed);if(!u.partial.isNullOrBlank())partials++;offset=end}
                        // Endpoint via silence, followed by explicit stop. Never commit the same segment twice.
                        repeat(24){words.addAll(pipeline.accept(FloatArray(512)).completed)}
                        words.addAll(pipeline.finish());check(words.isNotEmpty());val again=pipeline.finish();check(again.isEmpty())
                        rows.put(JSONObject().put("sample",i).put("audioMs",samples.size/16).put("processingMs",SystemClock.elapsedRealtime()-began).put("partials",partials).put("segments",JSONArray(words)))
                        pipeline.reset();samples.fill(0f)
                    }
                    result.put("samples",rows)
                };result
            }
            File(activity.filesDir,"asr-bench").mkdirs();File(activity.filesDir,"asr-bench/pipeline-report.json").writeText(report.toString(2))
            status.text="MODEL_PASS · VIET_ASR · silence/VAD · ${report.getJSONArray("samples").length()} fixed WAVs · no microphone"
        }catch(e: CancellationException){throw e}
        catch(e: Throwable){if(isActive)status.text="FAIL · ${e.javaClass.simpleName}: ${e.message}"}
    } }
    private fun wave(file: File): ByteArray=RandomAccessFile(file,"r").use { input ->
        check(input.length()<1024*1024)
        fun tag()=ByteArray(4).also { input.readFully(it) }.toString(Charsets.US_ASCII)
        check(tag()=="RIFF");input.skipBytes(4);check(tag()=="WAVE");var valid=false
        while(input.filePointer+8<=input.length()) {
            val name=tag();val size=Integer.reverseBytes(input.readInt());val position=input.filePointer
            check(size in 0..1024*1024 && position+size<=input.length())
            if(name=="fmt "){check(java.lang.Short.reverseBytes(input.readShort()).toInt()==1);check(java.lang.Short.reverseBytes(input.readShort()).toInt()==1);check(Integer.reverseBytes(input.readInt())==16000);input.skipBytes(6);check(java.lang.Short.reverseBytes(input.readShort()).toInt()==16);valid=true}
            if(name=="data"){check(valid);return@use ByteArray(size).also {input.readFully(it)}}
            input.seek(position+size+(size%2))
        };error("No PCM data")
    }
    override fun close(){scope.cancel()}
}
