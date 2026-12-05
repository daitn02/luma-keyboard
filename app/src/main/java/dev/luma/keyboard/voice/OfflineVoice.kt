package dev.luma.keyboard.voice

import kotlinx.coroutines.*
import org.vosk.*
import org.vosk.android.*
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/** PCM is consumed in memory. No audio files, uploads, or transcript logs. */
class OfflineVoice private constructor(private val model: Model): VoiceEngine {
    private var recognizer: Recognizer?=null
    private var speech: SpeechService?=null
    private var closed=false
    @Synchronized override fun start(listener: RecognitionListener,alive: AtomicBoolean): Boolean {
        check(speech==null && !closed)
        if(!alive.get())return false
        val recognition=Recognizer(model,16000f)
        try {
            val service=SpeechService(recognition,16000f)
            recognizer=recognition;speech=service
            if(!alive.get()){stop(true);return false}
            check(service.startListening(listener))
            return true
        } catch(exception: Exception) { speech?.shutdown();speech=null;recognizer=null;recognition.close();throw exception }
    }
    @Synchronized override fun stop(cancel: Boolean) {
        val service=speech;speech=null
        if(service!=null) { try { if(cancel)service.cancel()else service.stop() } finally { service.shutdown() } }
        recognizer?.close();recognizer=null
    }
    @Synchronized override fun close() { if(closed)return;closed=true;try { stop(true) }finally { model.close() } }
    companion object {
        suspend fun load(path: File): OfflineVoice {
            var pending: OfflineVoice?=null
            try {
                val result=withContext(Dispatchers.IO) { LibVosk.setLogLevel(LogLevel.WARNINGS);OfflineVoice(Model(path.absolutePath)).also { pending=it;currentCoroutineContext().ensureActive() } }
                pending=null;return result
            } finally { withContext(NonCancellable+Dispatchers.IO){pending?.close()} }
        }
    }
}
