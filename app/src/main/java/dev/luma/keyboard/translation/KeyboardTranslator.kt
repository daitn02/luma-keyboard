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

/**
 * Gboard-style translation: the source is typed into a private editor (never the app's InputConnection) and the
 * translation is written live into the app's field as composing text. "Xong"/Return or leaving the panel keeps it.
 * Online (Cloud Translation, user's key, opt-in) is preferred; ML Kit on-device models are the fallback.
 */
class KeyboardTranslator(
    context: Context,private val scope: CoroutineScope,private val keyboard: IosKeyboardView,
    private val currentField: ()->Long,private val decodePinyin: suspend (String)->List<String>,
    /** (previous host text, new host text) → written. False with a non-empty previous text means the app changed it. */
    private val compose: (String,String)->Boolean,private val commit: ()->Unit,private val closePanel: ()->Unit,
    private val engine: TranslationEngine=LocalTranslationEngine(),
    private val cloud: CloudTranslationEngine=CloudTranslationEngine(context),
    private val settings: TranslationSettings=TranslationSettings(context),
    private val gemini: CloudTranslationEngine=GeminiTranslationEngine(context)
) {
    val view=TranslationPanel(context)
    val draft=TranslationDraft()
    private val info=EditorInfo()
    private val connection=view.editor.onCreateInputConnection(info)
    private val port=AndroidEditorPort({connection},{info},{code->connection?.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN,code));connection?.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP,code))},{c->connection?.commitText(c.toString(),1)})
    private val session=InputSession(port)
    private var preferences=KeyboardPreferences()
    private var active=false
    private var downloading=false
    private var downloaded=emptySet<String>()
    private var modelsKnown=false
    private var job: Job?=null
    private var modelsJob: Job?=null
    private var raw=""
    private var choices=emptyList<String>()
    private var conversion=0L
    private var conversionJob: Job?=null
    private var lastShift=0L
    /** Text this panel currently owns as composing text in the app's field. */
    var hostText="";private set
    init {
        view.onClose=closePanel
        view.onSource={if(it==draft.target)setPair(it,draft.source,remember=true)else setPair(it,draft.target,remember=true)}
        view.onTarget={if(it==draft.source)setPair(draft.target,it,remember=true)else setPair(draft.source,it,remember=true)}
        view.onSwap={
            val source=if(draft.source==TranslationLanguages.AUTO)(detected ?: TranslationLanguages.guess(draft.text)) else draft.source
            setPair(draft.target,source,remember=true)
        }
        view.onText={if(active)changed()}
        view.onSelection={if(active){session.selectionChanged();raw="";conversion++;conversionJob?.cancel();keyboard.setCandidates(emptyList());update()}}
        view.onTranslate={if(!downloading)view.confirmDownload(::download)}
        view.onInsert=::done
        view.onClear={clearSource();changed()}
        view.onCancel={cancelPending();refreshStatus()}
    }
    private var detected: String?=null
    fun open(prefs: KeyboardPreferences,field: Long) {
        preferences=prefs;active=true;hostText="";detected=null
        info.imeOptions=EditorInfo.IME_FLAG_NO_ENTER_ACTION
        // The source box is ordinary prose: same no-underline typing as the main keyboard when enabled.
        info.inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
        session.directWrite=prefs.options.directTyping
        session.reset(EditorPolicy(info.inputType,info.imeOptions));session.autoCap=prefs.autoCap;session.composeWords=true
        session.doubleSpace=prefs.doubleSpace;session.language=prefs.language
        session.refreshCaps()
        val savedSource=settings.source?.takeIf {TranslationLanguages.known(it) || it==TranslationLanguages.AUTO && settings.onlineReady}
        val savedTarget=settings.target?.takeIf {TranslationLanguages.known(it)}
        val (source,target)=when {
            savedSource!=null && savedTarget!=null && savedSource!=savedTarget->savedSource to savedTarget
            !prefs.language.vietnamese->(prefs.language.tag.substringBefore('-').takeIf {TranslationLanguages.known(it)} ?: "en") to "vi"
            else->"vi" to "en"
        }
        draft.open(field,source,target)
        setPair(source,target,remember=false)
        view.editor.requestFocus();keyboard.translationMode=true;keyboard.resetTouchState();update()
    }
    fun updatePreferences(prefs: KeyboardPreferences) {preferences=prefs;update();view.palette(prefs.theme==dev.luma.keyboard.settings.KeyboardTheme.DARK || prefs.theme==dev.luma.keyboard.settings.KeyboardTheme.SYSTEM && view.resources.configuration.uiMode and 0x30==0x20,if(keyboard.glass)android.graphics.Color.TRANSPARENT else keyboard.surfaceColor)}
    private fun mutate(action: ()->Unit){view.mutating=true;try{port.batchEdit(action)}finally{view.mutating=false}}
    private fun setPair(source: String,target: String,remember: Boolean) {
        val sourceOk=TranslationLanguages.known(source) || source==TranslationLanguages.AUTO
        if(!sourceOk || !TranslationLanguages.known(target) || source==target)return
        cancelPending();mutate {session.finish()};raw="";conversion++;conversionJob?.cancel();choices=emptyList();keyboard.setCandidates(emptyList())
        draft.languages(source,target);view.languages(source,target);detected=null
        if(remember)settings.remember(source,target)
        val typing=if(source==TranslationLanguages.AUTO)null else source
        InputLanguage.entries.firstOrNull {it.tag.substringBefore('-')==typing}?.let {session.language=if(typing=="vi" && preferences.language.vietnamese)preferences.language else it}
        view.autoDetect=settings.onlineReady;view.recentSources=settings.recent(true);view.recentTargets=settings.recent(false)
        update();loadModels()
    }
    private fun valid(token: Long)=active && draft.field==currentField() && draft.version==token
    private fun onlineEngine()=if(settings.gemini)gemini else cloud
    private fun online()=settings.onlineReady && onlineEngine().available()
    private fun offlineSource()=if(draft.source==TranslationLanguages.AUTO)TranslationLanguages.guess(draft.text) else draft.source
    private fun offlineReady()=offlineSource().let {it==draft.target || it in downloaded && draft.target in downloaded}
    private fun loadModels() {
        modelsJob?.cancel()
        modelsJob=scope.launch {
            try {downloaded=withTimeout(15000){engine.downloaded()};modelsKnown=true}
            catch(e: CancellationException){if(e is TimeoutCancellationException)modelsKnown=true else throw e}
            catch(_: Exception){modelsKnown=true}
            if(!active)return@launch
            view.downloaded=downloaded
            if(draft.text.isNotBlank())translate(false)else refreshStatus()
        }
    }
    private fun refreshStatus(error: String?=null) {
        if(!active)return
        val text=draft.text.isNotBlank()
        when {
            downloading->view.status("Đang tải gói ngoại tuyến…",busy=true,downloading=true)
            online()->view.status(error ?: if(settings.gemini)"Gemini · trực tuyến" else "Google Dịch · trực tuyến",hasText=text,notice=error!=null)
            !modelsKnown->view.status("")
            offlineReady()->view.status(error ?: (if(settings.onlineReady)"Mất mạng · dịch trên máy" else "Dịch trên máy · ngoại tuyến"),hasText=text,notice=error!=null)
            else->view.status(error ?: if(settings.onlineReady)"Mất mạng. Tải gói để dịch ngoại tuyến" else "Tải gói, hoặc bật dịch trực tuyến trong Cài đặt",needsModel=true,notice=error!=null)
        }
    }
    private fun cancelPending() {job?.cancel();job=null;if(downloading){modelsJob?.cancel();modelsJob=null;downloading=false}}
    private fun download(wifiOnly: Boolean) {
        if(!active)return
        cancelPending();downloading=true
        val source=offlineSource();val target=draft.target;val field=draft.field
        refreshStatus()
        modelsJob=scope.launch {
            try {
                withTimeout(600000){engine.download(source,target,wifiOnly)}
                downloading=false
                if(!active || field!=currentField())return@launch
                loadModels()
            }catch(_: TimeoutCancellationException){if(active){downloading=false;refreshStatus("Tải quá lâu, thử lại sau")}}catch(e: CancellationException){throw e}catch(_: Exception){if(active){downloading=false;refreshStatus("Tải chưa được. Kiểm tra mạng và dung lượng")}}
        }
    }
    private fun changed() {
        draft.edit(view.editor.text?.toString().orEmpty());job?.cancel()
        if(draft.text.isBlank()){setHost("");view.result("");detected=null;view.detected(null);refreshStatus();return}
        translate(true)
    }
    private fun setHost(text: String) {
        if(text==hostText || draft.field!=currentField())return
        if(compose(hostText,text))hostText=text
        else if(hostText.isNotEmpty()) hostCommitted()
    }
    private fun translate(debounce: Boolean) {
        job?.cancel()
        if(draft.text.isBlank())return
        val token=draft.version;val field=draft.field;val target=draft.target;val text=draft.text
        job=scope.launch {
            // Gemini free tier is rate limited per minute: wait for a real pause in typing.
            if(debounce)delay(if(settings.gemini && online()) 900 else 280)
            if(!valid(token))return@launch
            var error: String?=null
            if(online()) {
                try {
                    val result=withTimeout(if(settings.gemini)25000 else 9000){onlineEngine().translate(settings.activeKey,draft.source,target,text)}
                    if(valid(token) && draft.accept(token,field,result.text)) {
                        detected=result.detected;view.detected(result.detected);view.attribution=!settings.gemini;view.result(result.text);setHost(result.text);refreshStatus()
                    }
                    return@launch
                }catch(e: CloudTranslationException){error=e.describe();android.util.Log.w("LumaTranslate","${if(settings.gemini)"gemini" else "google"} http ${e.code}: ${e.message?.take(160)}")}
                catch(_: TimeoutCancellationException){error="Mạng chậm";android.util.Log.w("LumaTranslate","online timeout")}
                catch(e: CancellationException){throw e}
                catch(e: Exception){
                    // Only the error type/message is logged: never the key or the text being translated.
                    android.util.Log.w("LumaTranslate","${if(settings.gemini)"gemini" else "google"} failed: ${e.javaClass.simpleName}: ${e.message?.take(160)}")
                    error=if(settings.gemini)"Không kết nối được Gemini" else "Không kết nối được Google Dịch"
                }
                if(!valid(token))return@launch
            }
            if(!offlineReady()){refreshStatus(error?.let {"$it · chưa có gói ngoại tuyến"});return@launch}
            try {
                val source=offlineSource()
                val result=withTimeout(30000){engine.translate(source,target,text)}
                if(valid(token) && draft.accept(token,field,result)) {
                    view.detected(if(draft.source==TranslationLanguages.AUTO)source else null);view.attribution=true;view.result(result);setHost(result)
                    refreshStatus(error?.let {"$it · đã dịch trên máy"})
                }
            }catch(_: TimeoutCancellationException){if(valid(token))refreshStatus("Dịch quá lâu, gõ tiếp để thử lại")}catch(e: CancellationException){throw e}catch(_: Exception){if(valid(token))refreshStatus("Chưa dịch được cặp ngôn ngữ này")}
        }
    }
    private fun clearSource() {
        mutate {session.reset(EditorPolicy(info.inputType,info.imeOptions));view.editor.text?.clear()};raw="";conversion++;conversionJob?.cancel();choices=emptyList();keyboard.setCandidates(emptyList())
    }
    /** Keep the translation in the app's field and start a fresh source. */
    private fun done() {
        if(!active || currentField()!=draft.field)return
        job?.cancel()
        if(hostText.isNotEmpty()){commit();hostText=""}
        clearSource();draft.edit("");view.result("");detected=null;view.detected(null);refreshStatus();update()
    }
    /** The app finalized/removed our composing text itself (cursor moved, message sent): start over without touching it. */
    fun hostCommitted() {
        if(!active || hostText.isEmpty())return
        hostText="";job?.cancel();clearSource();draft.edit("");view.result("");refreshStatus();update()
    }
    fun handle(key: String) {
        if(!active || draft.field!=currentField())return
        mutate {
            if(key=="CLOSE_TRANSLATION" || key=="TRANSLATE"){closePanel();return@mutate}
            if(key=="RETURN"){if(hostText.isNotEmpty() || draft.result.isNotEmpty())done()else if(draft.text.isNotBlank())translate(false);return@mutate}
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
    fun close() {
        if(active && hostText.isNotEmpty() && draft.field==currentField())commit()
        hostText="";active=false;draft.close();cancelPending();modelsJob?.cancel();conversion++;conversionJob?.cancel();mutate {session.finish();view.clear()};engine.close()
    }
}
