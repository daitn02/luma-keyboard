package dev.luma.keyboard.translation

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.*
import android.view.View
import android.view.Gravity
import android.widget.*
import dev.luma.keyboard.R

/**
 * Gboard-style panel: the translation is written live into the app's field, so the panel only holds the
 * language bar, a growing source box (up to 3 lines) and a slim status/attribution line.
 */
@android.annotation.SuppressLint("AppCompatCustomView")
class TranslationPanel(context: Context): LinearLayout(context) {
    var onSource: (String)->Unit={}
    var onTarget: (String)->Unit={}
    var onSwap: ()->Unit={}
    var onClose: ()->Unit={}
    var onTranslate: ()->Unit={}
    var onInsert: ()->Unit={}
    var onCancel: ()->Unit={}
    var onClear: ()->Unit={}
    var onText: ()->Unit={}
    var onSelection: ()->Unit={}
    var mutating=false
    /** Picker data supplied by the controller. */
    var recentSources: List<String> = emptyList()
    var recentTargets: List<String> = emptyList()
    var downloaded: Set<String> = emptySet()
    var autoDetect=false
    /** "Powered by Google Translate" only for Cloud Translation / ML Kit results, not Gemini. */
    var attribution=true
    private val density=resources.displayMetrics.density
    private var dark=false
    private val ink get()=if(dark)Color.WHITE else Color.rgb(20,20,24)
    private val secondary get()=if(dark)Color.rgb(170,170,178) else Color.rgb(98,98,106)
    private val accent get()=if(dark)Color.rgb(100,170,255) else Color.rgb(0,110,230)
    private var popup: PopupWindow?=null
    private var source="vi"
    private var target="en"
    private var translated=""
    private var busy=false
    private var downloading=false
    private var needsModel=false
    private var hasText=false
    private var notice=false
    private var message=""
    private val toolbar=LinearLayout(context)
    private val back=button("‹"){onClose()}.apply {contentDescription="Đóng bảng dịch";textSize=28f}
    private val from: TextView=button("Tiếng Việt"){pick(true)}
    private val to: TextView=button("Tiếng Anh"){pick(false)}
    private val swap=button("⇄"){onSwap()}.apply {contentDescription="Đảo ngôn ngữ dịch";textSize=20f}
    private val action=button("Xong"){when {downloading->onCancel();needsModel->onTranslate();else->onInsert()}}
    private val sourceBox=FrameLayout(context)
    val editor=object: EditText(context) {
        override fun onSelectionChanged(start: Int,end: Int) {super.onSelectionChanged(start,end);if(!mutating)onSelection()}
    }
    private val clearSource=button("×"){onClear()}.apply {contentDescription="Xóa văn bản cần dịch";textSize=22f}
    private val meta=LinearLayout(context)
    private val output=TextView(context)
    private val badge=ImageView(context)
    init {
        orientation=VERTICAL;setPadding(dp(6),0,dp(6),dp(2))
        toolbar.gravity=Gravity.CENTER_VERTICAL;addView(toolbar,LayoutParams(-1,dp(40)))
        toolbar.addView(back,LayoutParams(dp(36),-1))
        from.typeface=Typeface.DEFAULT_BOLD;to.typeface=Typeface.DEFAULT_BOLD
        toolbar.addView(from,LayoutParams(0,-1,1f));toolbar.addView(swap,LayoutParams(dp(36),-1));toolbar.addView(to,LayoutParams(0,-1,1f))
        action.textSize=13f;toolbar.addView(action,LayoutParams(dp(60),dp(32)).apply {marginStart=dp(4)})
        editor.hint="Nhập để dịch";editor.contentDescription="Văn bản cần dịch";editor.textSize=16f
        editor.inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        editor.imeOptions=android.view.inputmethod.EditorInfo.IME_FLAG_NO_ENTER_ACTION
        editor.showSoftInputOnFocus=false;editor.filters=arrayOf(InputFilter.LengthFilter(TranslationDraft.LIMIT))
        editor.isSingleLine=false;editor.setHorizontallyScrolling(false);editor.minLines=1;editor.maxLines=3;editor.isVerticalScrollBarEnabled=true
        editor.gravity=Gravity.CENTER_VERTICAL or Gravity.START;editor.minHeight=dp(42)
        editor.setPadding(dp(14),dp(8),dp(40),dp(8))
        editor.addTextChangedListener(object: TextWatcher {override fun beforeTextChanged(s: CharSequence?,start: Int,count: Int,after: Int){};override fun onTextChanged(s: CharSequence?,start: Int,before: Int,count: Int){};override fun afterTextChanged(s: Editable?){onText()}})
        sourceBox.addView(editor,FrameLayout.LayoutParams(-1,-2))
        sourceBox.addView(clearSource,FrameLayout.LayoutParams(dp(40),dp(42),Gravity.END or Gravity.TOP));addView(sourceBox,LayoutParams(-1,-2))
        meta.gravity=Gravity.CENTER_VERTICAL;meta.setPadding(dp(10),0,dp(2),0);addView(meta,LayoutParams(-1,dp(22)))
        output.textSize=12f;output.maxLines=1;output.ellipsize=TextUtils.TruncateAt.END
        meta.addView(output,LayoutParams(0,-2,1f))
        badge.scaleType=ImageView.ScaleType.FIT_END;badge.contentDescription="Powered by Google Translate"
        meta.addView(badge,LayoutParams(dp(132),dp(15)))
        render();palette(false)
    }
    private fun dp(value: Int)=(value*density).toInt()
    private fun button(label: String,click: ()->Unit)=TextView(context).apply {
        text=label;textSize=14f;maxLines=1;ellipsize=TextUtils.TruncateAt.END;gravity=Gravity.CENTER
        setPadding(dp(3),0,dp(3),0);isClickable=true;isFocusable=true;contentDescription=label;setOnClickListener {click()}
    }
    fun languages(source: String,target: String) {
        this.source=source;this.target=target
        from.text=TranslationLanguages.label(source)+" ▾";to.text=TranslationLanguages.label(target)+" ▾"
        from.contentDescription="Ngôn ngữ nguồn: ${TranslationLanguages.label(source)}";to.contentDescription="Ngôn ngữ đích: ${TranslationLanguages.label(target)}"
    }
    /** When the source is auto-detected, show what was found without changing the selection. */
    fun detected(code: String?) {
        from.text=if(source==TranslationLanguages.AUTO && code!=null)"${TranslationLanguages.label(code)} (tự nhận) ▾" else TranslationLanguages.label(source)+" ▾"
    }
    fun status(message: String,busy: Boolean=false,needsModel: Boolean=false,hasText: Boolean=true,notice: Boolean=false,downloading: Boolean=false) {
        this.message=message;this.busy=busy;this.needsModel=needsModel;this.hasText=hasText;this.notice=notice;this.downloading=downloading;render()
    }
    fun result(text: String){translated=text;render()}
    private fun render() {
        val result=translated.isNotBlank()
        action.text=when {downloading->"Hủy";needsModel->"Tải";else->"Xong"}
        action.contentDescription=when {downloading->"Hủy chờ tải";needsModel->"Tải gói dịch ngoại tuyến";else->"Xong, giữ bản dịch trong ô nhập"}
        action.visibility=if(downloading || needsModel || result)View.VISIBLE else View.INVISIBLE
        val primary=result && !downloading && !needsModel
        action.setTextColor(if(primary)Color.WHITE else accent)
        action.background=GradientDrawable().apply {setColor(if(primary)Color.rgb(0,122,255)else if(dark)Color.rgb(65,65,70)else Color.rgb(230,234,244));cornerRadius=dp(16).toFloat()}
        meta.visibility=if(result || notice || needsModel || downloading || hasText && message.isNotBlank())View.VISIBLE else View.GONE
        output.text=message
        output.setTextColor(if(notice)Color.rgb(230,120,40) else secondary)
        output.contentDescription=message
        badge.visibility=if(result && attribution)View.VISIBLE else View.GONE
        clearSource.visibility=if(editor.length()>0)View.VISIBLE else View.GONE
    }
    fun clear(){popup?.dismiss();mutating=true;editor.text?.clear();mutating=false;translated="";render()}
    fun confirmDownload(download: (Boolean)->Unit) {
        val body=LinearLayout(context).apply {orientation=VERTICAL;setPadding(dp(14),dp(10),dp(14),dp(8))}
        body.addView(TextView(context).apply {text="Tải gói ~30 MB/ngôn ngữ để dịch khi không có mạng. Bản dịch ngoại tuyến kém hơn Google Dịch trực tuyến; bật dịch trực tuyến trong Cài đặt › Dịch.";setTextColor(this@TranslationPanel.ink);textSize=14f},LayoutParams(-1,-2))
        val window=PopupWindow(body,popupWidth(),-2,false)
        listOf("Tải qua Wi-Fi" to true,"Tải qua mạng hiện tại" to false).forEach {(label,wifi)->body.addView(button(label){window.dismiss();download(wifi)}.apply {setTextColor(accent)},LayoutParams(-1,dp(46)))}
        showPopup(window,body)
    }
    private fun popupWidth()=(if(width>0)width else resources.displayMetrics.widthPixels)-dp(12)
    private fun pick(isSource: Boolean) {
        val selected=if(isSource)source else target
        val body=LinearLayout(context).apply {orientation=VERTICAL;setPadding(0,dp(4),0,dp(4))}
        val scroll=ScrollView(context).apply {addView(body)}
        val window=PopupWindow(scroll,popupWidth(),minOf(dp(320),(resources.displayMetrics.heightPixels*.45f).toInt()),false)
        fun header(text: String)=body.addView(TextView(context).apply {this.text=text;textSize=12f;typeface=Typeface.DEFAULT_BOLD;setTextColor(secondary);setPadding(dp(16),dp(10),dp(16),dp(4))},LayoutParams(-1,-2))
        fun row(code: String) {
            val line=LinearLayout(context).apply {gravity=Gravity.CENTER_VERTICAL;setPadding(dp(16),0,dp(16),0);isClickable=true;isFocusable=true
                setOnClickListener {window.dismiss();if(isSource)onSource(code)else onTarget(code)}
                contentDescription=TranslationLanguages.label(code)+(if(code==selected)", đang chọn" else "")+(if(code in downloaded)", có gói ngoại tuyến" else "")}
            line.addView(TextView(context).apply {text=TranslationLanguages.label(code);textSize=16f;setTextColor(if(code==selected)accent else ink);if(code==selected)typeface=Typeface.DEFAULT_BOLD},LayoutParams(0,-2,1f))
            if(code in downloaded)line.addView(TextView(context).apply {text="ngoại tuyến";textSize=11f;setTextColor(secondary)},LayoutParams(-2,-2).apply {marginEnd=dp(8)})
            if(code==selected)line.addView(TextView(context).apply {text="✓";textSize=16f;setTextColor(accent)})
            body.addView(line,LayoutParams(-1,dp(46)))
        }
        if(isSource && autoDetect){row(TranslationLanguages.AUTO)}
        val recent=(if(isSource)recentSources else recentTargets).filter {TranslationLanguages.known(it)}
        if(recent.isNotEmpty()){header("GẦN ĐÂY");recent.forEach(::row)}
        header("TẤT CẢ NGÔN NGỮ");TranslationLanguages.all.forEach {row(it.code)}
        showPopup(window,scroll)
    }
    private fun showPopup(window: PopupWindow,view: View) {
        popup?.dismiss();view.background=GradientDrawable().apply {setColor(if(dark)Color.rgb(44,44,46)else Color.WHITE);cornerRadius=dp(14).toFloat()}
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));window.isOutsideTouchable=true;window.elevation=dp(8).toFloat();window.inputMethodMode=PopupWindow.INPUT_METHOD_NOT_NEEDED
        popup=window;window.showAsDropDown(toolbar,dp(6),0)
    }
    fun palette(value: Boolean,background: Int?=null) {
        dark=value;setBackgroundColor(background ?: if(dark)Color.rgb(51,51,51)else Color.rgb(213,215,223))
        listOf(back,from,to,swap,editor,clearSource).forEach {it.setTextColor(ink)}
        editor.setHintTextColor(if(dark)Color.LTGRAY else Color.DKGRAY)
        editor.background=GradientDrawable().apply {setColor(if(dark)Color.rgb(75,75,78)else Color.WHITE);cornerRadius=dp(20).toFloat()}
        badge.setImageResource(if(dark)R.drawable.google_translate_attribution_white else R.drawable.google_translate_attribution)
        render()
    }
    fun applyOrientation(){toolbar.layoutParams.height=dp(if(resources.configuration.orientation==Configuration.ORIENTATION_LANDSCAPE)36 else 40);editor.maxLines=if(resources.configuration.orientation==Configuration.ORIENTATION_LANDSCAPE)2 else 3}
    override fun onDetachedFromWindow(){popup?.dismiss();super.onDetachedFromWindow()}
}
