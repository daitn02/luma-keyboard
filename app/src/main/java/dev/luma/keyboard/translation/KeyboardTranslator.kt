package dev.luma.keyboard.translation

import android.content.Context
import android.os.SystemClock
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import dev.luma.keyboard.engine.*
import dev.luma.keyboard.ime.AndroidEditorPort
import dev.luma.keyboard.settings.KeyboardPreferences
import dev.luma.keyboard.ui.IosKeyboardView
import kotlinx.coroutines.*

/** Separate editor and session: source text never touches the application's InputConnection. */
class KeyboardTranslator(
    context: Context,private val scope: CoroutineScope,private val keyboard: IosKeyboardView,
    private val currentField: ()->Long,private val decodePinyin: suspend (String)->List<String>,private val insert: (String)->Boolean,private val closePanel: ()->Unit,
    private val engine: TranslationEngine=LocalTranslationEngine()
) {
    val view=TranslationPanel(context)
    val draft=TranslationDraft()
    private val info=EditorInfo()
    private val connection=view.editor.onCreateInputConnection(info)
    private val port=AndroidEditorPort({connection},{info},{code->connection?.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN,code));connection?.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP,code))},{c->connection?.commitText(c.toString(),1)})
    private val session=InputSession(port)
    private var preferences=KeyboardPreferences()
    private var active=false
    private var ready=false
    private var downloading=false
    private var job: Job?=null
    private var modelsJob: Job?=null
    private var raw=""
    private var choices=emptyList<String>()
    private var conversion=0L
    private var conversionJob: Job?=null
    private var lastShift=0L
    init {
        view.onClose=closePanel;view.onSource={setPair(it,draft.target)};view.onTarget={setPair(draft.source,it)}
        view.onSwap={val output=draft.result;setPair(draft.target,draft.source);if(output.isNotBlank()){mutate {view.editor.setText(output);view.editor.setSelection(view.editor.length())};changed()}}
        view.onText={if(active)changed()}
        view.onSelection={if(active){session.selectionChanged();raw="";conversion++;conversionJob?.cancel();keyboard.setCandidates(emptyList());update()}}
        view.onTranslate={
            if(!ready && !downloading)view.confirmDownload(::download)else translate(false)
        }
        view.onInsert=::insertResult
        view.onClear={mutate {session.reset(EditorPolicy(1));view.editor.text?.clear()};raw="";conversion++;conversionJob?.cancel();choices=emptyList();keyboard.setCandidates(emptyList());changed();update()}
        view.onCancel={cancelPending();draft.invalidateResult();view.result("");view.status("Đã hủy chờ. Tác vụ tải của SDK có thể tiếp tục trên máy.",needsModel=!ready,hasText=draft.text.isNotBlank(),notice=true)}
    }
    fun open(prefs: KeyboardPreferences,field: Long) {
        preferences=prefs;active=true;draft.open(field,"vi","en")
        info.imeOptions=EditorInfo.IME_FLAG_NO_ENTER_ACTION
        session.reset(EditorPolicy(1));session.autoCap=prefs.autoCap;session.composeWords=true
        session.doubleSpace=prefs.doubleSpace;session.language=prefs.language
        session.refreshCaps()
        if(!session.language.vietnamese)setPair(prefs.language.tag.substringBefore('-').takeIf {code->TranslationLanguages.all.any {it.code==code}} ?: "en","vi")else setPair("vi","en")
        view.editor.requestFocus();keyboard.translationMode=true;keyboard.resetTouchState();update()
    }
    fun updatePreferences(prefs: KeyboardPreferences) {preferences=prefs;update();view.palette(prefs.theme==dev.luma.keyboard.settings.KeyboardTheme.DARK || prefs.theme==dev.luma.keyboard.settings.KeyboardTheme.SYSTEM && view.resources.configuration.uiMode and 0x30==0x20)}
    private fun mutate(action: ()->Unit){view.mutating=true;try{port.batchEdit(action)}finally{view.mutating=false}}
    private fun setPair(source: String,target: String) {
        if(TranslationLanguages.all.none {it.code==source} || TranslationLanguages.all.none {it.code==target})return
        cancelPending();mutate {session.finish()};raw="";conversion++;conversionJob?.cancel();choices=emptyList();keyboard.setCandidates(emptyList())
        draft.languages(source,target);view.languages(source,target);view.result("");ready=false
        InputLanguage.entries.firstOrNull {it.tag.substringBefore('-')==source}?.let {session.language=if(source=="vi" && preferences.language.vietnamese)preferences.language else it}
        update();checkModels()
    }
    private fun valid(token: Long)=active && draft.field==currentField() && draft.version==token
    private fun checkModels() {
        view.status("Đang kiểm tra gói dịch…",busy=true,hasText=false)
        modelsJob=scope.launch {
            try {
                val found=withTimeout(15000){engine.ready(draft.source,draft.target)}
                if(!active || draft.field!=currentField())return@launch
                ready=found
                view.status(if(found)"Dịch trên máy · bản nháp không được lưu" else "Tải gói một lần để dịch ngoại tuyến",needsModel=!found,hasText=draft.text.isNotBlank())
                if(found)translate(true)
            }catch(_: TimeoutCancellationException){if(active)view.status("Kiểm tra gói quá lâu. Chạm Tải để thử lại.",needsModel=true)}catch(e: CancellationException){throw e}catch(_: Exception){if(active)view.status("Chưa kiểm tra được gói dịch. Chạm Tải để thử lại.",needsModel=true)}
        }
    }
    private fun cancelPending() {job?.cancel();modelsJob?.cancel();job=null;modelsJob=null;downloading=false}
    private fun download(wifiOnly: Boolean) {
        if(!active)return
        cancelPending();downloading=true
        val source=draft.source;val target=draft.target;val field=draft.field
        view.status("Đang tải gói · giữ kết nối mạng. Hủy chờ không dừng tải SDK.",busy=true)
        modelsJob=scope.launch {
            try {
                withTimeout(600000){engine.download(source,target,wifiOnly)}
                if(!active || field!=currentField() || draft.source!=source || draft.target!=target)return@launch
                downloading=false;ready=true;view.status("Đã tải · có thể dịch ngoại tuyến",hasText=draft.text.isNotBlank());translate(true)
            }catch(_: TimeoutCancellationException){if(active){downloading=false;view.status("Tải quá lâu. Bạn có thể thử lại; SDK có thể còn tiếp tục tải.",needsModel=true)}}catch(e: CancellationException){throw e}catch(_: Exception){if(active){downloading=false;view.status("Tải chưa thành công. Kiểm tra mạng và dung lượng, rồi thử lại.",needsModel=true)}}
        }
    }
    private fun changed() {
        draft.edit(view.editor.text?.toString().orEmpty());view.result("");job?.cancel()
        if(ready){view.status("",hasText=draft.text.isNotBlank());translate(true)}else if(!downloading)view.status("Tải gói một lần để dịch ngoại tuyến",needsModel=true)
    }
    private fun translate(debounce: Boolean) {
        job?.cancel();draft.invalidateResult();view.result("")
        if(!ready || draft.text.isBlank())return
        val token=draft.version;val field=draft.field;val source=draft.source;val target=draft.target;val text=draft.text
        job=scope.launch {
            if(debounce)delay(450)
            if(!valid(token))return@launch
            view.status("Đang dịch trên máy…",busy=true)
            try {
                val result=withTimeout(30000){engine.translate(source,target,text)}
                if(valid(token) && draft.accept(token,field,result)) {view.result(result);view.status("Bản dịch tự động · kiểm tra trước khi chèn")}
            }catch(_: TimeoutCancellationException){if(valid(token))view.status("Dịch quá lâu. Chạm Dịch để thử lại.",notice=true)}catch(e: CancellationException){throw e}catch(_: Exception){if(valid(token))view.status("Chưa dịch được. Thử lại hoặc chọn cặp ngôn ngữ khác.",notice=true)}
        }
    }
    private fun insertResult() {
        if(!active || currentField()!=draft.field || draft.result.isBlank())return
        if(insert(draft.result)){mutate {session.reset(EditorPolicy(1));view.editor.text?.clear()};raw="";choices=emptyList();keyboard.setCandidates(emptyList());changed();update()}
    }
    fun handle(key: String) {
        if(!active || draft.field!=currentField())return
        mutate {
            if(key=="CLOSE_TRANSLATION" || key=="TRANSLATE"){closePanel();return@mutate}
            if(key=="RETURN"){if(draft.result.isNotBlank())insertResult()else view.onTranslate();return@mutate}
            if(key=="LANG") {session.language=EnabledLanguages.next(session.language,preferences.enabledLanguages);raw="";conversion++;choices=emptyList();keyboard.setCandidates(emptyList());update();return@mutate}
            if(key.startsWith("CANDIDATE:")) {
                val parts=key.split(':',limit=3);val word=choices.getOrNull(parts.getOrNull(1)?.toIntOrNull() ?: -1) ?: return@mutate
                if(parts.getOrNull(2)==word){session.offerWord(word);session.finish();raw="";conversion++;choices=emptyList();keyboard.setCandidates(emptyList());update()};return@mutate
            }
            if((session.language.kana || session.language==InputLanguage.CHINESE_PINYIN) && convert(key)) {update();return@mutate}
            when {
                key=="SHIFT"->{val now=SystemClock.uptimeMillis();session.shift(preferences.options.capsLock && now-lastShift in 1..300);lastShift=now}
                key=="DELETE"->session.delete()
                key=="SPACE"->session.type(" ",SystemClock.uptimeMillis())
                key=="FINISH" || key=="CURSOR_START"->session.finish()
                key.startsWith("CURSOR:")->repeat(kotlin.math.abs(key.substringAfter(':').toIntOrNull() ?: 0)){session.move(if(key.substringAfter(':').startsWith('-'))-1 else 1)}
                key.startsWith("LITERAL:")->session.insertLiteral(key.substringAfter(':'))
                key.startsWith("EMOJI:")->session.insertEmoji(key.substringAfter(':'))
                key.length==1->session.type(key)
            }
        }
        update()
    }
    private fun convert(key: String): Boolean {
        if(key.length==1 && (key[0].isLetter() || key=="'")){raw=(raw+key.lowercase()).take(39);refreshConversion();return true}
        if(key=="DELETE" && raw.isNotEmpty()){raw=raw.dropLast(1);refreshConversion();return true}
        if(key=="SPACE" && raw.isNotEmpty()){session.offerWord(choices.firstOrNull() ?: session.compositionText);session.finish();raw="";conversion++;choices=emptyList();keyboard.setCandidates(emptyList());return true}
        if(key!="SHIFT" && raw.isNotEmpty()){session.finish();raw="";conversion++;choices=emptyList();keyboard.setCandidates(emptyList())}
        return false
    }
    private fun refreshConversion() {
        val text=raw;val token=++conversion
        if(session.language.kana){session.offerWord(KanaComposer.render(raw,session.language==InputLanguage.JAPANESE_KATAKANA));choices=listOf(KanaComposer.render(raw,false,true),KanaComposer.render(raw,true,true)).distinct();keyboard.setCandidates(choices);return}
        session.offerWord(raw);choices=emptyList();keyboard.setCandidates(emptyList())
        conversionJob?.cancel();if(raw.isEmpty())return
        conversionJob=scope.launch {
            val result=decodePinyin(text)
            if(active && token==conversion && text==raw){choices=result;keyboard.setCandidates(choices)}
        }
    }
    fun glide(stroke: List<StrokePoint>,decode: suspend (InputLanguage,List<StrokePoint>)->List<String>) {
        if(!active || !preferences.glide || session.language.glideTag==null)return
        val token=++conversion;val language=session.language;val uppercase=session.shifted
        conversionJob?.cancel()
        conversionJob=scope.launch {
            val words=decode(language,stroke)
            if(!active || currentField()!=draft.field || token!=conversion || words.isEmpty())return@launch
            mutate {
                session.finish()
                if(view.editor.selectionStart>0 && view.editor.text?.getOrNull(view.editor.selectionStart-1)?.isWhitespace()==false)session.insertLiteral(" ")
                choices=words.map {if(uppercase)it.replaceFirstChar(Char::titlecase)else it};session.offerWord(choices.first());keyboard.setCandidates(choices)
            }
            update()
        }
    }
    private fun update(){if(active)keyboard.updateState(preferences.copy(language=session.language,options=preferences.options.copy(voiceEnabled=false,clipboardEnabled=false)),EditorPolicy(1),session.shifted,session.capsLock)}
    fun relayout(){view.applyOrientation();keyboard.requestLayout()}
    fun close(){active=false;draft.close();cancelPending();conversion++;conversionJob?.cancel();mutate {session.finish();view.clear()};engine.close()}
}
