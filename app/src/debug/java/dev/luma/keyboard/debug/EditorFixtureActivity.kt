package dev.luma.keyboard.debug

import android.app.Activity
import android.os.Bundle
import android.text.InputType
import android.text.Editable
import android.text.TextWatcher
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import dev.luma.keyboard.engine.*
import dev.luma.keyboard.settings.*
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first

/** Native host for connected IME tests. Excluded from release builds. */
class EditorFixtureActivity : Activity() {
    lateinit var editor: EditText
    private var performanceProbe: PerformanceProbe?=null
    private var voiceProbe: OfflineVoiceProbe?=null
    private var pairedProbe: PairedAsrProbe?=null
    private var spellProbe: android.view.textservice.SpellCheckerSession?=null
    private var testImageId: String?=null
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if(intent.hasExtra("dictionaryWord"))runBlocking {
            PersonalDictionary(this@EditorFixtureActivity).put(intent.getStringExtra("dictionaryWord").orEmpty(),intent.getStringExtra("dictionaryShortcut").orEmpty(),"en","luma-debug-dictionary")
        }
        if(intent.getBooleanExtra("deleteTestDictionary",false))runBlocking { PersonalDictionary(this@EditorFixtureActivity).delete("luma-debug-dictionary") }
        intent.getStringExtra("clipboardSeed")?.let { seed -> runBlocking { dev.luma.keyboard.clipboard.ClipboardHistory(this@EditorFixtureActivity).addText(seed) } }
        intent.getStringExtra("deleteClipboardSeed")?.let { seed -> runBlocking {
            val history=dev.luma.keyboard.clipboard.ClipboardHistory(this@EditorFixtureActivity)
            history.entries.first().filter { it.text==seed && !it.image }.forEach { history.delete(it.id) }
        } }
        val testLanguage=intent.getStringExtra("testLanguage")?.let { name -> InputLanguage.entries.find { it.name==name } }
        val testEnabled=intent.getStringExtra("testEnabledLanguages")?.split('|')?.mapNotNull { name -> InputLanguage.entries.find { it.name==name } }
        if(testLanguage!=null || testEnabled!=null || intent.hasExtra("systemTheme") || intent.hasExtra("testOptions"))runBlocking {
            val store=SettingsStore(this@EditorFixtureActivity)
            if(!testEnabled.isNullOrEmpty())store.save(store.preferences.first().copy(enabledLanguages=testEnabled))
            if(testLanguage!=null)store.setLanguage(testLanguage)
            if(intent.getBooleanExtra("systemTheme",false))store.save(store.preferences.first().copy(theme=KeyboardTheme.SYSTEM))
            intent.getStringExtra("testOptions")?.let { encoded ->
                val json=String(android.util.Base64.decode(encoded,android.util.Base64.DEFAULT),Charsets.UTF_8)
                store.save(store.preferences.first().copy(options=OptionsCodec.decode(json)))
            }
        }
        if(intent.hasExtra("orientation"))requestedOrientation=intent.getIntExtra("orientation",-1)
        val column=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL;setPadding(24,60,24,24) }
        column.setOnApplyWindowInsetsListener { view,insets ->
            @Suppress("DEPRECATION")
            view.setPadding(24,insets.systemWindowInsetTop+24,24,24)
            insets
        }
        column.addView(TextView(this).apply { text="Luma · Kiểm thử IME";textSize=22f })
        val imageResult=TextView(this).apply { contentDescription="Luma image receiver validation";text="PENDING" }
        editor=(if(intent.getBooleanExtra("imageReceiverProbe",false))ImageReceiverEditText(this){imageResult.text=it}else EditText(this)).apply {
            inputType=intent.getIntExtra("inputType",InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE)
            imeOptions=intent.getIntExtra("imeOptions",0)
            hint="Văn bản kiểm thử";contentDescription="Luma test editor";isSaveEnabled=false
            intent.getStringExtra("initialText")?.let { initial -> setText(initial);setSelection(length()) }
        }
        column.addView(editor)
        if(intent.getBooleanExtra("asrBenchmark",false)) {
            val result=TextView(this).apply { contentDescription="Luma paired ASR validation";text="PENDING" };column.addView(result)
            pairedProbe=PairedAsrProbe(this,result)
        }
        if(intent.getBooleanExtra("imageReceiverProbe",false)) {
            column.addView(imageResult)
            runBlocking {
                val file=java.io.File(cacheDir,"luma-receiver-probe.png")
                val bitmap=android.graphics.Bitmap.createBitmap(4,4,android.graphics.Bitmap.Config.ARGB_8888)
                file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) };bitmap.recycle()
                try { testImageId=dev.luma.keyboard.clipboard.ClipboardHistory(this@EditorFixtureActivity).addImage(android.net.Uri.fromFile(file),"image/png")?.id }finally{file.delete()}
            }
        }
        if(intent.getBooleanExtra("spellProbe",false)) {
            val status=TextView(this).apply { contentDescription="Luma spelling provider validation";text="PENDING" };column.addView(status)
            val listener=object: android.view.textservice.SpellCheckerSession.SpellCheckerSessionListener {
                override fun onGetSuggestions(results: Array<out android.view.textservice.SuggestionsInfo>) {}
                override fun onGetSentenceSuggestions(results: Array<out android.view.textservice.SentenceSuggestionsInfo>) {
                    var typo=false;var grammar=false
                    results.forEach { sentence -> for(i in 0 until sentence.suggestionsCount) {
                        val flags=sentence.getSuggestionsInfoAt(i).suggestionsAttributes
                        if(flags and 2!=0)typo=true;if(flags and 8!=0)grammar=true
                    } }
                    status.text=if(typo && grammar)"PASS · spelling and grammar"else"FAIL · typo=$typo grammar=$grammar"
                }
            }
            val manager=getSystemService(android.view.textservice.TextServicesManager::class.java)
            spellProbe=if(android.os.Build.VERSION.SDK_INT>=31)manager.newSpellCheckerSession(android.view.textservice.SpellCheckerSession.SpellCheckerSessionParams.Builder().setLocale(java.util.Locale.US).setShouldReferToSpellCheckerLanguageSettings(false).setSupportedAttributes(android.view.textservice.SuggestionsInfo.RESULT_ATTR_IN_THE_DICTIONARY or android.view.textservice.SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_TYPO or android.view.textservice.SuggestionsInfo.RESULT_ATTR_HAS_RECOMMENDED_SUGGESTIONS or android.view.textservice.SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_GRAMMAR_ERROR).build(),mainExecutor,listener)
                else @Suppress("DEPRECATION") manager.newSpellCheckerSession(Bundle(),java.util.Locale.US,listener,false)
            if(spellProbe==null)status.text="UNAVAILABLE · select Luma provider"
            else spellProbe?.getSentenceSuggestions(arrayOf(android.view.textservice.TextInfo("helo he are the the team",99,1)),5)
        }
        if(intent.getBooleanExtra("voiceProbe",false)) {
            val status=TextView(this).apply { contentDescription="Luma offline voice validation";text="PENDING" };column.addView(status)
            voiceProbe=OfflineVoiceProbe(this,status)
        }
        if(intent.getBooleanExtra("capabilityProbe",false))column.addView(TextView(this).apply {
            contentDescription="Luma speech capability"
            val available=android.os.Build.VERSION.SDK_INT>=31 && android.speech.SpeechRecognizer.isOnDeviceRecognitionAvailable(this@EditorFixtureActivity)
            text="ON_DEVICE=$available"
        })
        if(intent.getBooleanExtra("clipboardProbe",false)) {
            val result=TextView(this).apply { contentDescription="Luma clipboard provider validation";text="PENDING" };column.addView(result)
            Thread {
                val report=runCatching { runBlocking {
                    val h=dev.luma.keyboard.clipboard.ClipboardHistory(this@EditorFixtureActivity)
                    val file=java.io.File(cacheDir,"luma-clip-probe.png")
                    val bitmap=android.graphics.Bitmap.createBitmap(4,4,android.graphics.Bitmap.Config.ARGB_8888)
                    file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) };bitmap.recycle()
                    val e=h.addImage(android.net.Uri.fromFile(file),"image/png") ?: error("cache")
                    try {
                        val uri=h.imageUri(e) ?: error("uri");check(contentResolver.getType(uri)=="image/png")
                        check(contentResolver.openInputStream(uri)?.use { it.read() }==137)
                        "PASS · PNG content URI read"
                    } finally { h.delete(e.id);file.delete() }
                } }.getOrElse { "FAIL · ${it.javaClass.simpleName}" }
                runOnUiThread { result.text=report }
            }.start()
        }
        if(intent.getBooleanExtra("nativeProbe",false)) {
            val result=TextView(this).apply { contentDescription="Luma native decoder validation";text="PENDING" }
            column.addView(result)
            Thread {
                val report=runCatching {
                    val decoder=PinyinDecoder();check(decoder.initialize(this))
                    val nihao=decoder.search("nihao");check(nihao.any { it.text=="你好" }) { "nihao candidates" }
                    val chosen=decoder.choose(nihao.first { it.text=="你好" }.id);check(chosen.first=="你好" && chosen.second.isEmpty()) { "choose nihao" }
                    check(decoder.search("zhongguo").any { it.text=="中国" }) { "zhongguo candidates" }
                    "PASS · nihao/zhongguo/choose"
                }.getOrElse { "FAIL · ${it.javaClass.simpleName}: ${it.message}" }
                runOnUiThread { result.text=report }
            }.start()
        }
        intent.getStringExtra("expected")?.let { expected ->
            val status=TextView(this).apply { text="PENDING";contentDescription="Luma fixture validation" }
            column.addView(status)
            editor.addTextChangedListener(object: TextWatcher {
                override fun beforeTextChanged(s: CharSequence?,start: Int,count: Int,after: Int) {}
                override fun onTextChanged(s: CharSequence?,start: Int,before: Int,count: Int) { status.text=if(s?.toString()==expected) "PASS" else "PENDING" }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        if(intent.getBooleanExtra("performanceProbe",false)) {
            val result=TextView(this).apply {contentDescription="Luma IME performance validation";text="PENDING"};column.addView(result)
            performanceProbe=PerformanceProbe(this,editor,result)
        }
        setContentView(column)
        editor.requestFocus()
        editor.postDelayed({ getSystemService(InputMethodManager::class.java).showSoftInput(editor,InputMethodManager.SHOW_IMPLICIT) },300)
    }
    override fun onDestroy(){performanceProbe?.close();pairedProbe?.close();voiceProbe?.close();spellProbe?.close();testImageId?.let { id -> runBlocking { dev.luma.keyboard.clipboard.ClipboardHistory(this@EditorFixtureActivity).delete(id) } };super.onDestroy()}
}
