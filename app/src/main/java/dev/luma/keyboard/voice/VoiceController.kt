package dev.luma.keyboard.voice

import android.Manifest
import android.content.*
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import dev.luma.keyboard.engine.InputLanguage
import dev.luma.keyboard.ui.VoicePanel
import kotlinx.coroutines.*
import org.json.JSONObject
import org.vosk.android.RecognitionListener
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.io.File

class VoiceController(private val context: Context,private val scope: CoroutineScope,private val field: ()->Long,private val allowed: ()->Boolean,private val commit: (String,InputLanguage)->Unit,private val leave: ()->Unit,
    private val loadEngine: suspend (VoiceModel,File)->VoiceEngine={selected,directory -> if(selected.backend==VoiceBackend.VIET_ASR)SherpaVoice(directory)else OfflineVoice.load(directory)}) : AutoCloseable {
    val view=VoicePanel(context)
    private val models=VoiceModels(context)
    private var language=InputLanguage.TELEX
    private var model: VoiceModel?=null
    private var engine: VoiceEngine?=null
    private var job: Job?=null
    private var token=0L
    private var alive=AtomicBoolean(false)
    private var active=false
    private var busy=false
    var showing=false;private set
    private fun permission()=ContextCompat.checkSelfPermission(context,Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED
    private fun label()=model?.language?.let { Locale.forLanguageTag(it).getDisplayLanguage(Locale.forLanguageTag("vi")) }.orEmpty()
    init { view.onAction={ action -> when(action) {
        "VOICE_CLOSE"->{close();leave()}
        "VOICE_MODEL"->prepare()
        "VOICE_TOGGLE"->if(active)stop(false)else start()
    } } }
    private fun status(message: String) { view.state(message,model?.let { models.installed(it)!=null }==true,busy,active,permission(),model?.bundled==true,model!=null) }
    fun open(value: InputLanguage) {
        close();showing=true;language=value;model=VoiceModels.forLanguage(value);view.partial("")
        val selected=model
        if(selected==null) { status("Chọn ngôn ngữ khác để nhập giọng nói.");return }
        if(models.installed(selected)!=null) {
            if(permission())warm(false)else status("Nhận dạng ${label()} trên thiết bị")
        }else if(selected.bundled)prepare()
        else status("Tải một lần · ${selected.megabytes} MB · Dùng ngoại tuyến")
    }
    private fun prepare() {
        val selected=model ?: return
        if(busy || !showing)return
        val request=++token;val editor=field();busy=true;status("Chuẩn bị giọng nói ${label()}…")
        job=scope.launch {
            try {
                models.prepare(selected) { percent -> scope.launch { if(request==token && showing)status("Chuẩn bị giọng nói · $percent%") } }
                if(request!=token || editor!=field() || !showing)return@launch
                busy=false
                if(permission())warm(false)else status("Nhận dạng ${label()} trên thiết bị")
            }catch(error: CancellationException){throw error}
            catch(error: Exception){if(request==token && showing){busy=false;status("Chưa chuẩn bị được. Kiểm tra dung lượng và thử lại.")}}
        }
    }
    /** Warm native models without opening the microphone. Start follows an explicit tap only. */
    private fun warm(startAfter: Boolean) {
        val selected=model ?: return
        val directory=models.installed(selected) ?: return
        if(busy || !showing)return
        val request=++token;val editor=field();busy=true;status("Đang chuẩn bị bộ nhận dạng…")
        job=scope.launch {
            var pending: VoiceEngine?=null
            try {
                val loaded=withContext(Dispatchers.IO) {
                    loadEngine(selected,directory).also { pending=it }
                }
                if(request!=token || editor!=field() || !showing)return@launch
                engine=loaded;pending=null;busy=false
                status("${label()} · Ngoại tuyến")
                if(startAfter)start()
            }catch(error: CancellationException){throw error}
            catch(error: Exception){if(request==token && showing){busy=false;status("Không mở được bộ nhận dạng. Hãy thử lại.")}}
            finally { withContext(NonCancellable+Dispatchers.IO){pending?.close()} }
        }
    }
    private fun start() {
        if(!showing || !allowed() || busy)return
        if(!permission()) { context.startActivity(Intent(context,VoicePermissionActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));return }
        val currentEngine=engine ?: run { warm(true);return }
        val request=++token;val editor=field();val requestAlive=AtomicBoolean(true);alive=requestAlive
        busy=true;status("Đang mở micro…")
        fun current()=request==token && editor==field() && showing && allowed() && requestAlive.get()
        fun recognized(json: String,key: String)=runCatching { JSONObject(json).optString(key) }.getOrDefault("")
        val listener=object: RecognitionListener {
            override fun onPartialResult(hypothesis: String) { if(current() && active)view.partial(recognized(hypothesis,"partial")) }
            override fun onResult(hypothesis: String) { if(current())recognized(hypothesis,"text").takeIf { it.isNotBlank() }?.let { commit(it,language);view.partial("") } }
            override fun onFinalResult(hypothesis: String) { if(current()) {
                recognized(hypothesis,"text").takeIf { it.isNotBlank() }?.let { commit(it,language) }
                view.partial("");active=false;status("Đã dừng · Chạm để đọc tiếp")
            } }
            override fun onError(exception: Exception) { if(current())stop(true,"Không đọc được micro. Kiểm tra quyền và thử lại.") }
            override fun onTimeout() { if(current())stop(false) }
        }
        job=scope.launch {
            try {
                val started=withContext(Dispatchers.IO){currentEngine.start(listener,requestAlive)}
                if(!current())return@launch
                busy=false;active=started
                status(if(started)"${label()} · Xử lý trên thiết bị"else"Chạm để thử lại")
            }catch(error: CancellationException){throw error}
            catch(error: Exception){if(current())stop(true,"Không mở được micro. Hãy thử lại.")}
        }
    }
    private fun stop(cancel: Boolean,message: String?=null) {
        if(busy && !cancel)return
        if(cancel){alive.set(false);token++}
        active=false;busy=true
        val request=token;val current=engine
        status(message ?: "Đang hoàn tất đoạn vừa đọc…")
        job=scope.launch {
            withContext(NonCancellable+Dispatchers.IO){runCatching { current?.stop(cancel) }}
            if(request==token && showing){busy=false;status(message ?: if(cancel)"Đã hủy nghe"else"Đã dừng · Chạm để đọc tiếp")}
        }
    }
    override fun close() {
        showing=false;alive.set(false);token++;job?.cancel();job=null;active=false;busy=false
        val previous=engine;engine=null;view.partial("")
        // Cleanup survives serviceScope cancellation on hide/destroy.
        if(previous!=null)scope.launch(NonCancellable+Dispatchers.IO){runCatching { previous.close() }}
    }
}
