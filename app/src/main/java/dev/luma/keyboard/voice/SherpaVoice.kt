package dev.luma.keyboard.voice

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import org.vosk.android.RecognitionListener
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/** Only explicit start opens the mic. Audio stays in bounded memory on this worker. */
class SherpaVoice(directory: File): VoiceEngine {
    private val pipeline=VietSpeechPipeline(directory)
    private val main=Handler(Looper.getMainLooper())
    @Volatile private var running=false
    @Volatile private var canceled=false
    private var capture: AudioRecord?=null
    private var worker: Thread?=null
    private var closed=false
    @android.annotation.SuppressLint("MissingPermission")
    @Synchronized override fun start(listener: RecognitionListener,alive: AtomicBoolean): Boolean {
        check(!closed && worker==null)
        if(!alive.get())return false
        pipeline.reset();canceled=false
        val minimum=AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT)
        check(minimum>0)
        val recorder=AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,maxOf(64000,minimum))
        try {
            check(recorder.state==AudioRecord.STATE_INITIALIZED)
            if(!alive.get()){recorder.release();return false}
            recorder.startRecording();check(recorder.recordingState==AudioRecord.RECORDSTATE_RECORDING)
        }catch(error: Throwable){recorder.release();throw error}
        capture=recorder;running=true
        worker=Thread({
            val pcm=ShortArray(512)
            fun send(key: String,text: String,final: Boolean=false) {
                val json=JSONObject().put(key,text).toString()
                main.post { if(!canceled && alive.get())when { final->listener.onFinalResult(json);key=="partial"->listener.onPartialResult(json);else->listener.onResult(json) } }
            }
            try {
                while(running && alive.get()) {
                    val count=recorder.read(pcm,0,pcm.size,AudioRecord.READ_BLOCKING)
                    if(count<0){if(running)error("Microphone read failed");break}
                    if(count==0)continue
                    val samples=FloatArray(count){pcm[it]/32768f}
                    val update=try { pipeline.accept(samples) }finally { samples.fill(0f);pcm.fill(0) }
                    if(!canceled && alive.get()) {
                        for(text in update.completed)send("text",text)
                        update.partial?.let { send("partial",it) }
                    }
                }
                if(!canceled && alive.get()) { for(text in pipeline.finish())send("text",text);send("text","",true) }
            }catch(error: Exception){main.post { if(!canceled && alive.get())listener.onError(error) }}
            finally { running=false;pcm.fill(0);runCatching { recorder.stop() };recorder.release();pipeline.reset() }
        },"Luma-dictation").also { it.start() }
        return true
    }
    @Synchronized override fun stop(cancel: Boolean) {
        if(cancel)canceled=true
        running=false
        runCatching { capture?.stop() }
        worker?.join();worker=null;capture=null
    }
    @Synchronized override fun close(){if(closed)return;closed=true;stop(true);pipeline.close()}
}
