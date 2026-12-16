package dev.luma.keyboard.ui

import dev.luma.keyboard.engine.TrackpadMotion
import android.content.Context
import android.content.res.Configuration
import android.graphics.*
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeProvider
import dev.luma.keyboard.emoji.EmojiRepository
import dev.luma.keyboard.R
import dev.luma.keyboard.diagnostics.ImePerformance
import dev.luma.keyboard.engine.EditorPolicy
import dev.luma.keyboard.engine.StrokePoint
import dev.luma.keyboard.engine.TouchDecoder
import dev.luma.keyboard.engine.TouchParams
import dev.luma.keyboard.engine.TouchKey
import dev.luma.keyboard.settings.*
import kotlin.math.*
import java.util.Locale

/** Canvas renderer with explicit per-pointer state. No disk, network or dictionary work in touch/draw. */
class IosKeyboardView(context: Context) : View(context) {
    var onKey: (String) -> Unit = {}
    var onFeedback: () -> Unit = {}
    var onGlide: (List<StrokePoint>)->Unit = {}
    var preferences = KeyboardPreferences(); private set
    var policy = EditorPolicy(1); private set
    var shifted = false; private set
    var capsLock = false; private set
    var mode = LayoutMode.LETTERS; private set
    var repository: EmojiRepository? = null
        set(value) { field = value; updateEmoji(); rebuild(); invalidate() }
    private var group = 1
    private val availableGroups=intArrayOf(0,1,2,4,5,6,7,8,9,10)
    private var categoryOffset=0f
    private val categoryGlyphs=mapOf(0 to "◷",1 to "🙂",2 to "👋",4 to "🐾",5 to "🍎",6 to "🌍",7 to "⚽",8 to "💡",9 to "♥",10 to "🏁")
    private val categoryHeight get()=44f*dp
    private val categoryCell get()=max(44f*dp,boardWidth/availableGroups.size)
    private var page = 0
    private var searching = false
    private var query = ""
    private var emojiResults = emptyList<String>()
    private var candidates=emptyList<String>()
    private var candidateIds=emptyList<String>()
    private var preedit=""
    private var touchPriors=emptyMap<Char,Double>()
    private var touchDecoder=TouchDecoder(emptyList())
    fun setTouchPriors(values: Map<Char,Double>){touchPriors=values}
    private var touchPriorSource: (()->Map<Char,Double>)?=null
    /** Synchronous next-key weights read at tap time, so fast typing never decodes with stale or cleared priors. */
    fun setTouchPriorSource(source: (()->Map<Char,Double>)?){touchPriorSource=source}
    private var candidatePage=0
    private var candidateKeyCount=0
    private var renderConfiguration=resources.configuration.hashCode()
    private val glideStroke=ArrayList<StrokePoint>()
    private val keys = ArrayList<DrawKey>(64)
    private data class DrawKey(val value: String, val label: String, val bounds: RectF, val special: Boolean = false) {
        val upperLabel=label.uppercase(Locale.ROOT)
    }
    private data class Press(var index: Int, val startX: Float, val startY: Float,
        var x: Float, var y: Float, var cursor: Boolean = false, var handled: Boolean = false,
        var alternatives: List<String> = emptyList(), var alternativeIndex: Int = 0, var job: Runnable? = null,
        val origin: String="",val physical: String=origin,var gliding: Boolean=false,var selectedValue: String=origin,var flicked: Boolean=false,var categoryDrag: Boolean=false,
        var motion: TrackpadMotion?=null,var lastX: Float=startX,var lastTime: Long=0L,
        var vertical: TrackpadMotion?=null,var lastY: Float=startY)
    private val presses = LinkedHashMap<Int, Press>()
    private val handler = Handler(Looper.getMainLooper())
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val labelTypeface=resources.getFont(R.font.inter_keyboard)
    private val iconPath = Path()
    private val rect = RectF()
    private var pressedKeys=BooleanArray(64)
    private var bodyCache: HardwareKeyCache?=null
    private val rgbLight=dev.luma.keyboard.ui.rgb.RgbLightLayer(this)
    private val ambient=dev.luma.keyboard.ui.rgb.AmbientLayer(this)
    /** Read-only handle for tests/profiling of the scene under the keys. */
    internal val ambientScene get()=ambient
    /** Scene under the keys is on: key faces turn translucent glass so it shows through. Pref-driven, so the face cache re-records on change. */
    private val ambientOn get()=preferences.rgb.enabled && preferences.rgb.effect.ambient
    private var frameUnit=1f
    private var frameFontScale=1f
    private var lastTextSize=Float.NaN
    private var lastTextOffset=0f
    private var drawnTypeface: Typeface?=null
    private var boardLeft = 0f
    private var boardWidth = 0f
    private var referenceWidth=0
    private var hovered = -1
    var translationMode=false
        set(value){if(field!=value){field=value;rebuild();requestLayout();invalidate()}}
    private val iconKeys=setOf("SHIFT","DELETE","RETURN","EMOJI","LANG","SETTINGS","CATEGORY_PREV","CATEGORY_NEXT","PAGE_PREV","PAGE_NEXT","CLOSE_SEARCH","HANDWRITING","CLIPBOARD","VOICE","TRANSLATE")
    private val dp = resources.displayMetrics.density
    private val referenceScale get() = if(resources.configuration.orientation==Configuration.ORIENTATION_LANDSCAPE || referenceWidth==0) 1f else (min(referenceWidth.toFloat(),450*dp)/(375*dp)).coerceIn(.9f,1.2f)
    private val unit get() = dp*referenceScale
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val dark get() = when(preferences.theme) {
        KeyboardTheme.DARK -> true; KeyboardTheme.LIGHT -> false
        else -> resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    }
    private val ios26 get() = preferences.options.ios26Style
    private val backgroundColor get() = if(ios26) (if(dark) Color.rgb(36,36,38) else Color.rgb(222,224,230)) else if(dark) Color.rgb(51,51,51) else Color.rgb(213,215,223)
    private val foregroundColor get() = if(dark) Color.WHITE else Color.rgb(18,18,20)
    private val specialColor get() = if(ios26) keyColor else if(dark) Color.rgb(79,79,79) else Color.rgb(232,234,240)
    private val keyColor get() = if(ios26) (if(dark) Color.rgb(78,78,82) else Color.WHITE) else if(dark) Color.rgb(115,115,115) else Color.rgb(250,250,252)
    /** Set by the service when the window backdrop is blurred: the root paints a translucent tint, the view paints none. */
    var glass=false
        set(value) { if(field!=value) { field=value;bodyCache?.invalidate();invalidate() } }
    val surfaceColor get() = if(glass) Color.argb(if(dark)175 else 190,Color.red(backgroundColor),Color.green(backgroundColor),Color.blue(backgroundColor)) else backgroundColor
    /** Tool buttons live in the top strip (Gboard-style toolbar) while nothing is suggested; the globe stays at the bottom like iPhone. */
    /**
     * iPhone layout: tools live in the bottom row beside the globe (mic at the far right), never above the keys.
     * Kept as an empty hook so the strip code paths stay simple.
     */
    private val topTools: List<Pair<String,String>> get() = if(true) emptyList() else buildList {
        if(policy.compose && !policy.noLearning)add("TRANSLATE" to "Dịch văn bản")
        if(!policy.noLearning && !policy.numeric && preferences.options.clipboardEnabled)add("CLIPBOARD" to "Bảng nhớ tạm")
        if(policy.compose && preferences.language==dev.luma.keyboard.engine.InputLanguage.CHINESE_PINYIN)add("HANDWRITING" to "Viết tay chữ Hán")
        if(policy.compose && !policy.noLearning && preferences.options.voiceEnabled)add("VOICE" to "Nhập bằng giọng nói")
    }
    /** Compact icon group at the right end of the strip; suggestions keep the rest (predictions are almost always present). */
    private val toolsWidth get() = 0f
    /** iOS Notes style: a dedicated row of evenly spaced tool icons above the suggestion row. */
    private val toolRowHeight get() = 0f
    /** Suggestions on: tools fold into one "⋯" button at the start of the strip; tapping it swaps the strip to the tools. */
    private var toolsExpanded=false
    private val foldTools get() = suggestionVisible && topTools.isNotEmpty()
    private val toolButtonWidth get() = if(foldTools) 44f*unit else 0f
    private val suggestionVisible get() = mode==LayoutMode.LETTERS && !searching && policy.compose && (preferences.language.kana || preferences.language==dev.luma.keyboard.engine.InputLanguage.CHINESE_PINYIN || preferences.options.suggestionStrip && (!translationMode || candidates.isNotEmpty()))
    private val conversionStrip get() = mode==LayoutMode.LETTERS && !searching && (policy.compose && (preferences.language.kana || preferences.language==dev.luma.keyboard.engine.InputLanguage.CHINESE_PINYIN || preferences.options.suggestionStrip && (!translationMode || candidates.isNotEmpty())) || topTools.isNotEmpty())
    private val landscape get() = resources.configuration.orientation==Configuration.ORIENTATION_LANDSCAPE
    private val topHeight get() = if(mode==LayoutMode.EMOJI)(48f*dp+categoryHeight)else if(searching)48f*dp else (if(conversionStrip) if(landscape)32f else 42f else 0f)*unit
    private val rowHeight get() = effectiveRowHeight * unit
    private var measuredRowLimit=Float.MAX_VALUE
    private val effectiveRowHeight get() = min((if(landscape)preferences.landscapeRowHeight.coerceIn(28,48) else preferences.rowHeight.coerceIn(42,76)).toFloat(),measuredRowLimit)
    /** Phone landscape (iPhone style): tool icons live in narrow side columns, so no footer row steals height. */
    private val sideTools get() = landscape && resources.configuration.smallestScreenWidthDp<600 && mode!=LayoutMode.EMOJI && !searching
    // Portrait bottom row (globe · 文A · clipboard · mic): 66 → 50 in 0.6.4, 50 → 40 after tester feedback (2026-12-14).
    private val footerHeight get() = (if(sideTools) 0f else if(landscape) 30f else 40f) * unit
    private var sideWidth=0f
    private val toolValues=setOf("LANG","TRANSLATE","CLIPBOARD","HANDWRITING","VOICE","CLOSE_TRANSLATION")
    private fun sideTool(key: DrawKey)=sideWidth>0 && key.value in toolValues && (key.bounds.right<=boardLeft+1 || key.bounds.left>=boardLeft+boardWidth-1)
    private val emojiColumns get() = (8f*100/preferences.options.emojiSize).roundToInt().coerceIn(5,10)
    private val emojiCapacity get() = emojiColumns*4
    private val alphabetOffset get() = if(mode==LayoutMode.LETTERS && KeyboardLayout.numberRow(policy,preferences))rowHeight else 0f
    init {
        if(android.os.Build.VERSION.SDK_INT>=29) isForceDarkAllowed=false
        isFocusable = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        contentDescription = "Bàn phím Luma"
    }

    fun updateState(prefs: KeyboardPreferences, editor: EditorPolicy, shift: Boolean, locked: Boolean) {
        ImePerformance.event(2)
        val configuration=resources.configuration.hashCode()
        val configChanged=renderConfiguration!=configuration
        if(!configChanged && prefs==preferences && editor==policy && shift==shifted && locked==capsLock)return
        renderConfiguration=configuration
        if(configChanged || prefs!=preferences || editor!=policy)bodyCache?.invalidate()
        val resize = prefs.rowHeight != preferences.rowHeight || prefs.landscapeRowHeight!=preferences.landscapeRowHeight || prefs.verticalGap!=preferences.verticalGap || prefs.keyScale!=preferences.keyScale || prefs.oneHand != preferences.oneHand || prefs.options!=preferences.options
        val policyChanged = policy != editor
        val languageChanged = prefs.language != preferences.language
        val glideChanged = prefs.glide != preferences.glide
        val recentsChanged = prefs.recentEmoji != preferences.recentEmoji
        preferences = prefs; policy = editor; shifted = shift; capsLock = locked
        rgbLight.update(prefs.rgb);ambient.update(prefs.rgb)
        if(policyChanged) {
            cancelTouches(); searching = false; query = ""
            mode = if(policy.numeric) LayoutMode.NUMBER_PAD else LayoutMode.LETTERS
        }
        if(policy.password) { searching = false; if(mode == LayoutMode.EMOJI) mode = LayoutMode.LETTERS }
        if(resize || policyChanged || languageChanged || glideChanged || configChanged) requestLayout()
        // Search results keep their order after a pick, so tapping the same spot twice inserts the same emoji.
        val refreshEmoji=recentsChanged && mode==LayoutMode.EMOJI && query.isBlank()
        if(refreshEmoji) updateEmoji()
        if(resize || policyChanged || languageChanged || glideChanged || configChanged || refreshEmoji) rebuild()
        invalidate()
    }
    fun setCandidates(words: List<String>,raw: String="",ids: List<String> = words) {
        if(words==candidates && raw==preedit && ids==candidateIds)return
        val hadStrip=conversionStrip
        candidates=words;candidateIds=ids;preedit=raw;candidatePage=0
        if(hadStrip!=conversionStrip){rebuild();requestLayout();invalidate();return}
        if(conversionStrip) {
            // Candidate changes leave letter geometry intact, including pointers already held down.
            val held=presses.values.map {it to keys.getOrNull(it.index)?.value}
            repeat(candidateKeyCount){keys.removeAt(0)}
            val header=candidateKeys();candidateKeyCount=header.size;keys.addAll(0,header)
            ensurePressCapacity()
            for((press,value)in held)press.index=keys.indexOfFirst {it.value==value}
            invalidate()
        }
    }
    private fun candidateKeys(): List<DrawKey> {
        if(!conversionStrip || width==0)return emptyList()
        val tools=topTools
        val header=ArrayList<DrawKey>(5+tools.size)
        if(!suggestionVisible || toolsExpanded && foldTools) {
            // Case 1 (suggestions off) or the expanded tool strip: icons evenly spaced including both edges.
            val close=if(suggestionVisible)44f*unit else 0f
            if(close>0)header.add(DrawKey("TOOLS_CLOSE","✕",RectF(boardLeft+boardWidth-close,0f,boardLeft+boardWidth,topHeight),true))
            val area=boardWidth-close;val slot=min(area/(tools.size+1),72f*unit)
            tools.forEachIndexed { i,(value,label) -> val center=boardLeft+area*(i+1)/(tools.size+1);header.add(DrawKey(value,label,RectF(center-slot/2,0f,center+slot/2,topHeight),true)) }
            return header
        }
        // Case 2 (suggestions on): one ⋯ button at the right end (where iOS 26 puts its strip tool), suggestions share the rest.
        val start=boardLeft;val area=boardWidth-toolButtonWidth
        if(foldTools)header.add(DrawKey("TOOLS","⋯",RectF(boardLeft+area,0f,boardLeft+boardWidth,topHeight),true))
        if(preferences.options.recentEmojiStrip && candidates.isEmpty() && preedit.isBlank() && preferences.recentEmoji.isNotEmpty() && !policy.password) {
            // iOS 26: an empty strip offers recent emoji instead of blank cells.
            val emoji=preferences.recentEmoji.take(8);val cell=area/8
            emoji.forEachIndexed { i,e -> header.add(DrawKey("EMOJI:$e",e,RectF(start+i*cell,0f,start+(i+1)*cell,topHeight))) }
            return header
        }
        val extra=if(candidates.size>3)36*unit else 0f
        candidates.drop(candidatePage*3).take(3).forEachIndexed {i,word ->
            val index=candidatePage*3+i;val left=start+i*(area-extra)/3
            header.add(DrawKey("CANDIDATE:$index:${candidateIds.getOrNull(index) ?: word}",word,RectF(left,0f,left+(area-extra)/3,topHeight)))
        }
        if(extra>0)header.add(DrawKey("NEXT_CANDIDATES","›",RectF(start+area-extra,0f,start+area,topHeight),true))
        return header
    }

    fun resetTouchState() { rgbLight.clear();ambient.clear();cancelTouches();toolsExpanded=false; searching = false; query = "";mode=if(policy.numeric)LayoutMode.NUMBER_PAD else LayoutMode.LETTERS;updateEmoji(); rebuild(); requestLayout(); invalidate() }
    fun closePanel(): Boolean {
        if(mode == LayoutMode.EMOJI || searching) { mode = LayoutMode.LETTERS; searching = false; query = ""; rebuild(); requestLayout(); invalidate(); return true }
        return false
    }
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        referenceWidth=MeasureSpec.getSize(widthMeasureSpec)
        val rows = if(mode==LayoutMode.EMOJI)4 else KeyboardLayout.rows(mode,policy,preferences.language,preferences).size
        val count=rows+if(searching)1 else 0
        val screenLimit=resources.configuration.screenHeightDp*dp*(if(landscape).72f else .62f)
        val parentLimit=if(MeasureSpec.getMode(heightMeasureSpec)==MeasureSpec.UNSPECIFIED)screenLimit else min(MeasureSpec.getSize(heightMeasureSpec).toFloat(),screenLimit)
        val previous=rowHeight
        measuredRowLimit=((parentLimit-topHeight-footerHeight)/count/unit).coerceAtLeast(20f)
        if(previous!=rowHeight && width>0)rebuild()
        val extra = if(searching) rowHeight else 0f
        val wanted = (topHeight + rows * rowHeight + footerHeight + extra).roundToInt()
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec),resolveSize(wanted,heightMeasureSpec))
    }
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) { super.onSizeChanged(w,h,oldw,oldh);rgbLight.clear();ambient.clear(); if(android.os.Build.VERSION.SDK_INT>=29) { if(bodyCache==null)bodyCache=HardwareKeyCache();bodyCache?.resize(w,h) }; cancelTouches(); rebuild() }
    private fun rebuild() {
        ImePerformance.event(1)
        bodyCache?.invalidate()
        // Keys changed: always redraw, or the cached key faces would wait for an unrelated invalidate.
        invalidate()
        keys.clear()
        touchDecoder=TouchDecoder(emptyList())
        candidateKeyCount=0
        if(width == 0) return
        sideWidth=if(sideTools)(width*.105f).coerceIn(40f*dp,110f*dp)else 0f
        boardWidth = if(sideTools)width-2*sideWidth else if(landscape && resources.configuration.smallestScreenWidthDp<600)width.toFloat()else min(width.toFloat(), 620f*dp)
        if(preferences.oneHand != OneHand.OFF && resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE) boardWidth *= .82f
        boardLeft = when(if(landscape) OneHand.OFF else preferences.oneHand) { OneHand.LEFT -> 0f; OneHand.RIGHT -> width-boardWidth; else -> (width-boardWidth)/2 }
        fun add(value: String, label: String, x: Float, y: Float, w: Float, h: Float, special: Boolean = false) {
            keys.add(DrawKey(value,label,RectF(x,y,x+w,y+h),special))
        }
        if(mode == LayoutMode.EMOJI) {
            add("SEARCH","Tìm emoji",boardLeft,0f,boardWidth,48f*dp,true)
            categoryOffset=categoryOffset.coerceIn(0f,max(0f,categoryCell*availableGroups.size-boardWidth))
            availableGroups.forEachIndexed { i,id ->
                add("GROUP:$id",categoryGlyphs.getValue(id),boardLeft+i*categoryCell-categoryOffset,48f*dp,categoryCell,categoryHeight,true)
            }
            val start = page*emojiCapacity
            emojiResults.drop(start).take(emojiCapacity).forEachIndexed { i, e ->
                add("EMOJI:$e",e,boardLeft+i%emojiColumns*boardWidth/emojiColumns,topHeight+i/emojiColumns*rowHeight,boardWidth/emojiColumns,rowHeight)
            }
            val bottom = topHeight+4*rowHeight
            val controls=listOf("ABC" to "ABC", "PAGE_PREV" to "Trang trước", "PAGE_NEXT" to "Trang sau", "DELETE" to "Xóa")
            controls.forEachIndexed { i,p -> add(p.first,p.second,boardLeft+i*boardWidth/4,bottom,boardWidth/4,footerHeight,true) }
            ensurePressCapacity()
            return
        }
        var offset = topHeight
        if(conversionStrip) {
            val header=candidateKeys();candidateKeyCount=header.size;keys.addAll(header)
        }
        if(searching) {
            add("CLOSE_SEARCH","Đóng tìm emoji",boardLeft+boardWidth-48*dp,0f,48*dp,topHeight,true)
            emojiResults.take(8).forEachIndexed { i,e -> add("EMOJI:$e",e,boardLeft+i*boardWidth/8,offset,boardWidth/8,rowHeight) }
            offset += rowHeight
        }
        val allTools=if(searching) emptyList() else buildList {
            if(!policy.password && !policy.numeric && preferences.options.languageKey)add("LANG" to "Đổi ngôn ngữ")
            if(translationMode)add("CLOSE_TRANSLATION" to "ABC")
            else {
                if(policy.compose && !policy.noLearning && preferences.options.translateKey)add("TRANSLATE" to "Dịch văn bản")
                if(!policy.noLearning && !policy.numeric && preferences.options.clipboardEnabled)add("CLIPBOARD" to "Bảng nhớ tạm")
                if(policy.compose && preferences.language==dev.luma.keyboard.engine.InputLanguage.CHINESE_PINYIN)add("HANDWRITING" to "Viết tay chữ Hán")
                if(policy.compose && !policy.noLearning && preferences.options.voiceEnabled)add("VOICE" to "Nhập bằng giọng nói")
            }
        }
        val moved=if(conversionStrip)topTools.map { it.first }.toSet() else emptySet()
        val tools=allTools.filter { it.first !in moved }
        val inRow=setOf("LANG","VOICE","CLOSE_TRANSLATION")
        val baseRows=KeyboardLayout.rows(mode,policy,preferences.language,preferences)
        // iPhone landscape: globe and mic sit in the bottom row itself (globe · 123 · space · return · mic).
        // iOS 26 landscape: globe sits in the left margin level with the bottom row; the row keeps 123 · space · return.
        val layoutRows=baseRows
        layoutRows.forEachIndexed { row, specs ->
            val alphaRow=if(alphabetOffset>0)1 else 0
            val inset = if(mode == LayoutMode.LETTERS && row==alphaRow+1) boardWidth*(1f-specs.size.toFloat()/layoutRows[alphaRow].size)/2 else 0f
            val available=boardWidth-2*inset
            val total=specs.sumOf { it.weight.toDouble() }.toFloat()
            var left=boardLeft+inset
            specs.forEach { spec ->
                val keyWidth=available*spec.weight/total
                val label=if(spec.value=="SPACE") if(searching) "tìm emoji" else if(ios26) "" else preferences.language.spaceLabel else spec.label
                if(spec.value!="EMPTY") add(spec.value,label,left,offset+row*rowHeight,keyWidth,rowHeight,spec.value in setOf("SHIFT","DELETE","RETURN","MODE","SYMBOLS","EMOJI","LANG","VOICE","CLOSE_TRANSLATION"))
                left+=keyWidth
            }
        }
        val bottom=offset+layoutRows.size*rowHeight
        if(!searching) {
            if(sideWidth>0) {
                // Bottom-up stacks beside the letters, like the globe/mic placement on iPhone in landscape.
                // Remaining tools stay reachable as quiet icons in the empty side margins.
                val rest=tools.filter { it.first !in inRow || layoutRows.none { row -> row.any { k -> k.value==it.first } } }
                val leftSide=setOf("LANG","TRANSLATE","HANDWRITING")
                val columns=listOf(rest.filter { it.first in leftSide } to 0f,rest.filterNot { it.first in leftSide } to width-sideWidth)
                for((column,x) in columns) column.forEachIndexed { i,(value,label) ->
                    val row=layoutRows.size-1-i
                    if(row>=0) add(value,label,x,offset+row*rowHeight,sideWidth,rowHeight,true)
                }
            } else tools.forEachIndexed {i,(value,label)->
                val x=if(tools.size==1 && value=="LANG")16*unit else if(tools.size==1)boardWidth/2-24*unit else 16*unit+i*(boardWidth-80*unit)/(tools.size-1)
                add(value,label,boardLeft+x,bottom,48*unit,footerHeight,true)
            }
        }
        if(searching) add("ABC","ABC",boardLeft,bottom,48*dp,footerHeight,true)
        if(mode==LayoutMode.LETTERS && !searching)touchDecoder=TouchDecoder(keys.mapNotNull {key -> key.value.singleOrNull()?.takeIf {it.isLetter()}?.let {TouchKey(it,key.bounds.left,key.bounds.top,key.bounds.right,key.bounds.bottom)} },TouchParams.forLanguage(preferences.language))
        ensurePressCapacity()
    }
    private fun ensurePressCapacity(){if(pressedKeys.size<keys.size)pressedKeys=BooleanArray(keys.size)}

    override fun onDraw(canvas: Canvas) {
        ImePerformance.event(0)
        val unit=unit;frameUnit=unit
        frameFontScale=if(preferences.options.systemFontSize)min(1.3f,resources.configuration.fontScale)else preferences.options.fontSize/100f
        val dark=dark;val foregroundColor=foregroundColor;val keyColor=keyColor;val specialColor=specialColor
        if(!glass)canvas.drawColor(backgroundColor)
        if(ambient.enabled)ambient.draw(canvas,width,height,dark,android.os.SystemClock.uptimeMillis())
        val font=when(preferences.options.font) { "Hệ thống"->Typeface.DEFAULT;"Serif"->Typeface.SERIF;"Monospace"->Typeface.MONOSPACE;else->labelTypeface }
        if(drawnTypeface!==font){paint.typeface=font;drawnTypeface=font;lastTextSize=Float.NaN}
        pressedKeys.fill(false)
        var cursor=false
        for(press in presses.values){if(press.index in keys.indices)pressedKeys[press.index]=true;if(press.cursor)cursor=true}
        if(mode==LayoutMode.EMOJI) {
            if(emojiResults.isEmpty()) text(canvas,"Chưa có emoji trong nhóm này",boardLeft+boardWidth/2,topHeight+rowHeight*2,14f,foregroundColor)
        } else if(searching) {
            rect.set(boardLeft+4*dp,4*dp,boardLeft+boardWidth-48*dp,topHeight-4*dp)
            drawSearchField(canvas,rect,searchText.takeLast(24).ifBlank { "Tìm emoji" })
            if(query.isNotBlank() && emojiResults.isEmpty() && repository!=null)text(canvas,"Không có emoji phù hợp",boardLeft+boardWidth/2,topHeight+rowHeight/2,14f,foregroundColor)
        }
        if(suggestionVisible && !(toolsExpanded && foldTools) && candidates.size<=3 && !(preferences.options.recentEmojiStrip && candidates.isEmpty() && preedit.isBlank() && preferences.recentEmoji.isNotEmpty() && !policy.password)) {
            // Dividers stay put even with fewer (or no) suggestions, like iOS.
            paint.color=if(dark)Color.argb(70,255,255,255)else Color.argb(45,0,0,0)
            val top=topHeight*.25f;val bottom=topHeight*.75f;val start=boardLeft;val area=boardWidth-toolButtonWidth
            for(i in 1..(if(foldTools)3 else 2)){val x=start+area*i/3;canvas.drawRect(x-.5f*dp,top,x+.5f*dp,bottom,paint)}
        }
        if(conversionStrip && candidates.isEmpty() && !toolsExpanded) if(preedit.isNotBlank())text(canvas,preedit,boardLeft+(boardWidth-toolButtonWidth)/2,topHeight/2,14f,foregroundColor)
        val cache=bodyCache
        val cached=android.os.Build.VERSION.SDK_INT>=29 && canvas.isHardwareAccelerated && mode==LayoutMode.LETTERS && !searching && !cursor && cache!=null
        if(cached) {
            val variant=if(capsLock)2 else if(shifted)1 else 0
            if(!cache!!.hasLayer(variant)) {
                cache.record(variant) { layer ->
                    for(key in keys)if(key.bounds.top>=topHeight)drawKey(layer,key,false,false)
                }
                ImePerformance.event(3)
            }
            cache.draw(canvas,variant)
        }
        for((index,key) in keys.withIndex()) {
            val header=key.bounds.top<topHeight
            val footer=key.bounds.top>=height-footerHeight-1 || sideTool(key)
            if(!cached || header || (pressedKeys[index] && !footer))drawKey(canvas,key,pressedKeys[index],cursor,shadow=!cached || header)
            if(index==hovered) { paint.style=Paint.Style.STROKE; paint.strokeWidth=2*dp; paint.color=Color.rgb(0,122,255); canvas.drawRect(key.bounds,paint); paint.style=Paint.Style.FILL }
        }
        if(rgbLight.enabled)drawRgbLights(canvas,cursor)
        for(p in presses.values) {
            val key=keys.getOrNull(p.index) ?: continue
            if(p.alternatives.isNotEmpty()) {
                val bubble=alternativeBounds(p)
                paint.color=keyColor; canvas.drawRoundRect(bubble,8*dp,8*dp,paint)
                val cell=bubble.width()/p.alternatives.size
                p.alternatives.forEachIndexed { i,s ->
                    if(i==p.alternativeIndex) { paint.color=Color.rgb(0,122,255); rect.set(bubble.left+i*cell,bubble.top,bubble.left+(i+1)*cell,bubble.bottom); canvas.drawRoundRect(rect,6*dp,6*dp,paint) }
                    text(canvas,if(shifted) s.uppercase() else s,bubble.left+(i+.5f)*cell,bubble.centerY(),23f,if(i==p.alternativeIndex) Color.WHITE else foregroundColor)
                }
            } else if(preferences.preview && !policy.password && key.value.length==1 && !p.cursor && !p.gliding) {
                rect.set(key.bounds.centerX()-25*dp,max(0f,key.bounds.top-48*dp),key.bounds.centerX()+25*dp,key.bounds.top+6*dp)
                paint.color=keyColor; canvas.drawRoundRect(rect,8*dp,8*dp,paint)
                text(canvas,if(shifted) key.upperLabel else key.label,rect.centerX(),rect.centerY(),30f,foregroundColor)
            }
        }
        if(glideStroke.size>1) {
            paint.color=Color.argb(180,0,122,255);paint.style=Paint.Style.STROKE;paint.strokeWidth=3*unit
            iconPath.reset();glideStroke.forEachIndexed { i,p -> val x=boardLeft+p.x*boardWidth/10;val y=topHeight+alphabetOffset+(p.y+.5f)*rowHeight;if(i==0)iconPath.moveTo(x,y)else iconPath.lineTo(x,y) }
            canvas.drawPath(iconPath,paint);paint.style=Paint.Style.FILL
        }
    }
    private fun litKey(key: DrawKey)=mode!=LayoutMode.EMOJI && key.bounds.top>=topHeight && key.bounds.top<height-footerHeight-1 && !sideTool(key) && key.value !in toolValues
    private fun drawRgbLights(canvas: Canvas,cursor: Boolean) {
        val active=!cursor && mode!=LayoutMode.EMOJI && boardWidth>0f && rowHeight>0f
        val now=android.os.SystemClock.uptimeMillis()
        if(active)for(key in keys)if(litKey(key)) {
            val gap=(if(sideWidth>0)4.5f else 3f)*unit
            val extra=(100-preferences.keyScale.coerceIn(70,115))*.08f*unit
            rgbLight.drawKey(canvas,key.bounds,min(key.bounds.width()*.25f,max(dp,gap+extra)),
                min(key.bounds.height()*.22f,preferences.verticalGap.coerceIn(2,12)*unit),
                (if(ios26)8.5f else 5f)*unit,unit,(key.bounds.centerX()-boardLeft)*10f/boardWidth,
                (key.bounds.centerY()-topHeight)/rowHeight,now)
        }
        rgbLight.finishFrame(now,active)
    }
    private fun lightPress(index: Int,x: Float,y: Float) {
        if(policy.password || policy.noLearning)return
        if(ambient.enabled){ambient.touch(x,y);return}
        if(!rgbLight.enabled || boardWidth<=0f || rowHeight<=0f)return
        val key=keys.getOrNull(index) ?: return
        if(litKey(key))rgbLight.press((key.bounds.centerX()-boardLeft)*10f/boardWidth,(key.bounds.centerY()-topHeight)/rowHeight)
    }
    /** Read-only settings preview: light feedback only, no key activation or editor access. */
    fun previewLightingAt(x: Float,y: Float){lightPress(hit(x,y),x,y);invalidate()}
    private fun drawKey(canvas: Canvas,key: DrawKey,pressed: Boolean,cursor: Boolean,shadow: Boolean=true) {
        val unit=frameUnit;val dark=dark;val foregroundColor=foregroundColor
        val footer=key.bounds.top>=height-footerHeight-1 || sideTool(key)
        val emoji=key.value.startsWith("EMOJI:")
        val header=key.bounds.top<topHeight
        if(key.value.startsWith("GROUP:")) {
            canvas.save();canvas.clipRect(boardLeft,48f*dp,boardLeft+boardWidth,topHeight)
            val selected=key.value=="GROUP:$group"
            if(selected) {
                rect.set(key.bounds);rect.inset(3*dp,3*dp)
                paint.color=if(dark)Color.rgb(76,76,82)else Color.rgb(190,196,208)
                canvas.drawRoundRect(rect,10*dp,10*dp,paint)
            }
            text(canvas,key.label,key.bounds.centerX(),key.bounds.centerY(),22.5f,if(selected)Color.rgb(0,122,255)else foregroundColor)
            canvas.restore();return
        }
        if(key.value=="SEARCH" && mode==LayoutMode.EMOJI) {
            rect.set(key.bounds);rect.inset(4*dp,4*dp)
            drawSearchField(canvas,rect,searchText.ifBlank { "Tìm emoji" })
            return
        }
        if(!footer && !emoji && !header) {
            val gap=(if(sideWidth>0)4.5f else 3f)*unit
            val extra=(100-preferences.keyScale.coerceIn(70,115))*.08f*unit
            rect.set(key.bounds); rect.inset(min(key.bounds.width()*.25f,max(dp,gap+extra)),min(key.bounds.height()*.22f,preferences.verticalGap.coerceIn(2,12)*unit))
            paint.color=Color.argb(if(dark) 105 else 65,0,0,0)
            val shadowOffset=max(1f,unit*.45f)
            val radius=(if(ios26)8.5f else 5f)*unit
            if(shadow && !ios26 && !ambientOn)canvas.drawRoundRect(rect.left,rect.top+shadowOffset,rect.right,rect.bottom+shadowOffset,radius,radius,paint)
            // iOS 26: plain return is a grey ↵ key; actions (search, send, go…) stay blue.
            val action=key.value=="RETURN" && !(ios26 && policy.actionLabel=="return" && !searching)
            paint.color=if(pressed) if(action) Color.rgb(0,92,200) else if(dark) Color.rgb(150,150,157) else Color.rgb(184,190,200) else if(action) Color.rgb(0,122,255) else if(key.value=="SHIFT" && shifted) Color.WHITE else if(key.special) specialColor else keyColor
            if(ambientOn && !action) {
                // Liquid-glass face over the moving scene: translucent fill plus a thin bright rim.
                paint.alpha=if(dark)150 else 168
                canvas.drawRoundRect(rect,radius,radius,paint)
                paint.style=Paint.Style.STROKE;paint.strokeWidth=max(1f,.8f*unit);paint.color=Color.argb(if(dark)60 else 120,255,255,255)
                canvas.drawRoundRect(rect,radius,radius,paint);paint.style=Paint.Style.FILL
            }else canvas.drawRoundRect(rect,radius,radius,paint)
        }
        val label=if(key.value.length==1 && shifted) key.upperLabel else key.label
        val icon=key.value in iconKeys && (key.value!="RETURN" || policy.actionLabel=="return")
        val labelColor=if(key.value=="RETURN" && !(ios26 && policy.actionLabel=="return" && !searching)) Color.WHITE else if(key.value=="SHIFT" && shifted) Color.BLACK else foregroundColor
        canvas.save();if(header)canvas.clipRect(key.bounds.left+4*unit,key.bounds.top,key.bounds.right-4*unit,key.bounds.bottom)
        if(key.value=="RETURN" && (policy.actionLabel=="search" || searching)) icon(canvas,"SEARCH",key.bounds.centerX(),key.bounds.centerY(),Color.WHITE)
        else if(key.value=="TOOLS") {
            // Tools menu: four rounded squares (SwiftKey/iOS 26 style grid).
            paint.style=Paint.Style.STROKE;paint.strokeWidth=1.6f*unit;paint.color=labelColor
            val cell=7.5f*unit;val gap=2.5f*unit;val cx=key.bounds.centerX();val cy=key.bounds.centerY()
            for(dx in listOf(-1,1))for(dy in listOf(-1,1)){val l=cx+(if(dx<0)-gap/2-cell else gap/2);val t=cy+(if(dy<0)-gap/2-cell else gap/2);canvas.drawRoundRect(l,t,l+cell,t+cell,2.2f*unit,2.2f*unit,paint)}
            paint.style=Paint.Style.FILL
        }
        else if(icon && header && key.value in toolValues) { canvas.save();canvas.scale(.78f,.78f,key.bounds.centerX(),key.bounds.centerY());icon(canvas,key.value,key.bounds.centerX(),key.bounds.centerY(),labelColor);canvas.restore() }
        else if(icon) icon(canvas,key.value,key.bounds.centerX(),key.bounds.centerY(),labelColor)
        else text(canvas,label,key.bounds.centerX(),key.bounds.centerY(),when { emoji->29f; key.value=="TOOLS"->26f; key.value.startsWith("CANDIDATE:")->18f; key.value.length==1->if(sideWidth>0)20f else 22.5f; else->15f },labelColor,key.bounds.width()-6*dp,key.bounds.height()*.72f)
        canvas.restore()
        if(mode==LayoutMode.LETTERS && !header && (preferences.options.longPressSymbols || preferences.options.flickSymbols)) {
            KeyboardLayout.symbolFor(key.value)?.let { text(canvas,it,key.bounds.right-10*unit,key.bounds.top+10*unit,9f,foregroundColor) }
        }
    }
    private fun drawSearchField(canvas: Canvas,bounds: RectF,label: String) {
        paint.color=specialColor;canvas.drawRoundRect(bounds,10*dp,10*dp,paint)
        icon(canvas,"SEARCH",bounds.left+20*dp,bounds.centerY(),foregroundColor)
        canvas.save();canvas.clipRect(bounds.left+38*dp,bounds.top,bounds.right-8*dp,bounds.bottom)
        text(canvas,label,(bounds.left+38*dp+bounds.right-8*dp)/2,bounds.centerY(),15f,foregroundColor)
        canvas.restore()
    }
    private fun text(c: Canvas,s: String,x: Float,y: Float,size: Float,color: Int,maxWidth: Float=Float.MAX_VALUE,maxHeight: Float=Float.MAX_VALUE) {
        paint.style=Paint.Style.FILL; paint.color=color; paint.textAlign=Paint.Align.CENTER
        var pixels=min(maxHeight,size*frameUnit*frameFontScale*(if(size==29f)preferences.options.emojiSize/100f else 1f))
        paint.textSize=pixels
        val width=paint.measureText(s)
        if(width>maxWidth && width>0)pixels*=maxWidth.coerceAtLeast(1f)/width
        if(pixels!=lastTextSize){paint.textSize=pixels;lastTextSize=pixels;lastTextOffset=-(paint.ascent()+paint.descent())/2}
        c.drawText(s,x,y+lastTextOffset,paint)
    }
    private fun icon(c: Canvas,name: String,x: Float,y: Float,color: Int) {
        c.save(); c.translate(x,y); c.scale(frameUnit,frameUnit)
        val scale=when(name) { "SHIFT","DELETE"->.85f;"EMOJI"->.9f;"LANG"->1.18f;else->1f }
        c.scale(scale,scale)
        paint.style=Paint.Style.STROKE; paint.strokeWidth=1.5f; paint.color=color; paint.strokeCap=Paint.Cap.ROUND; paint.strokeJoin=Paint.Join.ROUND
        iconPath.reset()
        when(name) {
            "SHIFT" -> { iconPath.moveTo(-10f,1f);iconPath.lineTo(0f,-10f);iconPath.lineTo(10f,1f);iconPath.lineTo(5f,1f);iconPath.lineTo(5f,10f);iconPath.lineTo(-5f,10f);iconPath.lineTo(-5f,1f);iconPath.close(); if(shifted) paint.style=Paint.Style.FILL; c.drawPath(iconPath,paint); if(capsLock) c.drawLine(-5f,14f,5f,14f,paint) }
            "DELETE" -> { iconPath.moveTo(-12f,0f);iconPath.lineTo(-5f,-9f);iconPath.lineTo(12f,-9f);iconPath.lineTo(12f,9f);iconPath.lineTo(-5f,9f);iconPath.close();c.drawPath(iconPath,paint);c.drawLine(-2f,-4f,6f,4f,paint);c.drawLine(-2f,4f,6f,-4f,paint) }
            "RETURN" -> { iconPath.moveTo(9f,-7f);iconPath.lineTo(9f,1f);iconPath.lineTo(-9f,1f);iconPath.moveTo(-4f,-4f);iconPath.lineTo(-9f,1f);iconPath.lineTo(-4f,6f);c.drawPath(iconPath,paint) }
            "SEARCH" -> { c.drawCircle(-2f,-2f,7f,paint);c.drawLine(3f,3f,10f,10f,paint) }
            "CLOSE_SEARCH" -> { c.drawLine(-6f,-6f,6f,6f,paint);c.drawLine(6f,-6f,-6f,6f,paint) }
            "HANDWRITING" -> { iconPath.moveTo(-8f,5f);iconPath.lineTo(4f,-9f);iconPath.lineTo(10f,-3f);iconPath.lineTo(-3f,10f);iconPath.lineTo(-10f,12f);iconPath.close();c.drawPath(iconPath,paint);c.drawLine(2f,-7f,8f,-1f,paint) }
            "CLIPBOARD" -> { c.drawRoundRect(-9f,-10f,9f,12f,2f,2f,paint);c.drawRoundRect(-4f,-13f,4f,-7f,1f,1f,paint);c.drawLine(-5f,0f,5f,0f,paint);c.drawLine(-5f,5f,5f,5f,paint) }
            "VOICE" -> { c.drawRoundRect(-4f,-13f,4f,3f,4f,4f,paint);c.drawArc(-8f,-5f,8f,8f,0f,180f,false,paint);c.drawLine(0f,8f,0f,13f,paint);c.drawLine(-5f,13f,5f,13f,paint) }
            "TRANSLATE" -> { c.drawLine(-12f,-10f,2f,-10f,paint);c.drawLine(-5f,-14f,-5f,-10f,paint);c.drawLine(-1f,-10f,-9f,2f,paint);c.drawLine(-10f,-7f,0f,2f,paint);c.drawLine(0f,12f,7f,-5f,paint);c.drawLine(7f,-5f,14f,12f,paint);c.drawLine(3f,6f,11f,6f,paint) }
            "EMOJI" -> { c.drawCircle(0f,0f,11f,paint);c.drawArc(-6f,-3f,6f,7f,10f,160f,false,paint);paint.style=Paint.Style.FILL;c.drawCircle(-4f,-3f,1.2f,paint);c.drawCircle(4f,-3f,1.2f,paint) }
            "LANG" -> { c.drawCircle(0f,0f,11f,paint);c.drawOval(-5f,-11f,5f,11f,paint);c.drawLine(-11f,0f,11f,0f,paint);c.drawLine(-9f,-5f,9f,-5f,paint);c.drawLine(-9f,5f,9f,5f,paint) }
            "SETTINGS" -> { c.drawCircle(0f,0f,8f,paint);c.drawCircle(0f,0f,3f,paint);for(i in 0..7) { c.save();c.rotate(i*45f);c.drawLine(0f,-8f,0f,-12f,paint);c.restore() } }
            else -> { val direction=if(name.endsWith("PREV")) -1 else 1;c.drawLine(-4f*direction,-7f,4f*direction,0f,paint);c.drawLine(4f*direction,0f,-4f*direction,7f,paint) }
        }
        paint.style=Paint.Style.FILL;c.restore()
    }
    private fun hit(x: Float,y: Float) = keys.indexOfFirst { it.bounds.contains(x,y) }
    private fun hitTap(x: Float,y: Float,physical: Int): Int {
        if(mode!=LayoutMode.LETTERS || searching || !preferences.options.smartTouch || preferences.language.glideTag==null || !policy.smartTyping || policy.noLearning)return physical
        val letter=keys.getOrNull(physical)?.value?.singleOrNull()?.takeIf {it.isLetter()} ?: return physical
        val decoded=touchDecoder.resolve(x,y,letter,touchPriorSource?.invoke() ?: touchPriors)
        return if(decoded==letter)physical else keys.indexOfFirst {it.value.singleOrNull()==decoded}.takeIf {it>=0} ?: physical
    }
    private fun alternativeBounds(p: Press): RectF {
        val key=keys.getOrNull(p.index) ?: return RectF()
        val w=min(width.toFloat(),p.alternatives.size*40*dp)
        val left=(key.bounds.centerX()-20*dp).coerceIn(0f,max(0f,width-w))
        return RectF(left,max(0f,key.bounds.top-50*dp),left+w,max(0f,key.bounds.top-50*dp)+48*dp)
    }
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when(event.actionMasked) {
            MotionEvent.ACTION_DOWN,MotionEvent.ACTION_POINTER_DOWN -> {
                val i=event.actionIndex;val physical=hit(event.getX(i),event.getY(i));if(physical<0)return true
                if(presses.values.any { it.cursor || it.alternatives.isNotEmpty() || it.gliding }) return true
                // Rollover preserves key-down order when thumbs overlap and lift in reverse order.
                for(previous in presses.values) {
                    if(!previous.handled) {
                        if(previous.selectedValue.isNotEmpty()) activate(previous.selectedValue)
                        previous.handled=true;previous.job?.let(handler::removeCallbacks)
                    }
                }
                val index=hitTap(event.getX(i),event.getY(i),physical)
                val p=Press(index,event.getX(i),event.getY(i),event.getX(i),event.getY(i),origin=keys[index].value,physical=keys[physical].value); val id=event.getPointerId(i)
                glideStroke.clear()
                presses[id]=p; onFeedback()
                lightPress(index,event.getX(i),event.getY(i))
                if(keys[index].value=="DELETE") { activate("DELETE");p.handled=true }
                scheduleLongPress(id,p)
            }
            MotionEvent.ACTION_MOVE -> {
                for(i in 0 until event.pointerCount) {
                    val p=presses[event.getPointerId(i)] ?: continue
                    val x=event.getX(i);val y=event.getY(i)
                    if(mode==LayoutMode.EMOJI && p.origin.startsWith("GROUP:") && (p.categoryDrag || abs(x-p.startX)>touchSlop)) {
                        p.categoryDrag=true;p.handled=true;p.job?.let(handler::removeCallbacks)
                        categoryOffset=(categoryOffset-(x-p.x)).coerceIn(0f,max(0f,categoryCell*availableGroups.size-boardWidth))
                        rebuild();p.index=keys.indexOfFirst {it.value==p.origin}
                    } else if(p.cursor) {
                        val motion=p.motion ?: TrackpadMotion().also { p.motion=it;p.lastX=x;p.lastTime=event.eventTime }
                        val dt=event.eventTime-p.lastTime
                        val steps=motion.steps((x-p.lastX)/dp,dt)
                        // Vertical travel moves between lines (iOS trackpad is 2-D); one line per ~26dp, mild gain only.
                        val vertical=p.vertical ?: TrackpadMotion(26f,2f).also { p.vertical=it;p.lastY=y }
                        val lines=vertical.steps((y-p.lastY)/dp,dt)
                        p.lastX=x;p.lastY=y;p.lastTime=event.eventTime
                        if(steps!=0) onKey("CURSOR:$steps")
                        if(lines!=0) onKey("CURSOR_V:$lines")
                    } else if(p.origin=="SPACE" && !searching && !p.handled && abs(x-p.startX)>max(touchSlop.toFloat(),14*dp) && abs(x-p.startX)>abs(y-p.startY)*1.5f) {
                        // A clear horizontal slide on Space enters the trackpad immediately; no space is typed.
                        startTrackpad(p);p.lastX=x;p.lastY=y;p.lastTime=event.eventTime;p.motion=TrackpadMotion();p.vertical=TrackpadMotion(26f,2f)
                    } else if(p.alternatives.isNotEmpty()) {
                        val b=alternativeBounds(p);p.alternativeIndex=((x-b.left)/(b.width()/p.alternatives.size)).toInt().coerceIn(0,p.alternatives.lastIndex)
                    } else if(preferences.options.flickSymbols && !p.gliding && mode==LayoutMode.LETTERS && !searching && KeyboardLayout.symbolFor(p.physical)!=null && (p.flicked || (y-p.startY>preferences.options.flickThreshold*dp && abs(x-p.startX)<(y-p.startY)*.6f))) {
                        p.flicked=true;p.index=keys.indexOfFirst {it.value==p.physical};p.selectedValue="LITERAL:${KeyboardLayout.symbolFor(p.physical)}";p.job?.let(handler::removeCallbacks)
                    } else if(preferences.options.flickSymbols && !p.gliding && mode==LayoutMode.LETTERS && !searching && KeyboardLayout.symbolFor(p.physical)!=null && y>p.startY && abs(x-p.startX)<(y-p.startY)*.6f) {
                        // Reserve a downward stroke before the flick threshold; glide starts earlier otherwise.
                        p.job?.let(handler::removeCallbacks)
                    } else if(preferences.glide && preferences.language.glideTag!=null && mode==LayoutMode.LETTERS && policy.smartTyping && !searching && presses.size==1 && p.origin.singleOrNull()?.isLetter()==true && (p.gliding || hypot(x-p.startX,y-p.startY)>18*dp)) {
                        if(!p.gliding) { p.gliding=true;p.handled=true;p.job?.let(handler::removeCallbacks);glideStroke.add(StrokePoint((p.startX-boardLeft)*10/boardWidth,(p.startY-topHeight-alphabetOffset)/rowHeight-.5f)) }
                        if(glideStroke.size<256)glideStroke.add(StrokePoint((x-boardLeft)*10/boardWidth,(y-topHeight-alphabetOffset)/rowHeight-.5f))
                    } else if(hypot(x-p.startX,y-p.startY)>touchSlop) {
                        val next=hit(x,y)
                        if(next!=p.index) { p.job?.let(handler::removeCallbacks);p.index=next;p.selectedValue=keys.getOrNull(next)?.value ?: "" }
                    }
                    if(!p.cursor) p.x=x
                    p.y=y
                }
            }
            MotionEvent.ACTION_UP,MotionEvent.ACTION_POINTER_UP -> {
                val id=event.getPointerId(event.actionIndex);val p=presses.remove(id)
                p?.job?.let(handler::removeCallbacks)
                if(p?.gliding==true) { onGlide(glideStroke.toList());glideStroke.clear() }
                if(p?.cursor==true) onKey("CURSOR_END")
                if(p!=null && !p.cursor && !p.handled) {
                    if(p.alternatives.isNotEmpty()) { onKey("LITERAL:"+if(shifted) p.alternatives[p.alternativeIndex].uppercase() else p.alternatives[p.alternativeIndex]) }
                    else if(p.selectedValue.isNotEmpty()) activate(p.selectedValue)
                }
                if(event.actionMasked==MotionEvent.ACTION_UP) performClick()
            }
            MotionEvent.ACTION_CANCEL -> cancelTouches()
        }
        invalidate();return true
    }
    private fun scheduleLongPress(id: Int,p: Press) {
        val job=object: Runnable { override fun run() {
            if(presses[id]!==p) return
            val value=p.selectedValue
            when(value) {
                "DELETE" -> { activate("DELETE");p.handled=true;handler.postDelayed(this,55) }
                "SPACE" -> { if(!searching) startTrackpad(p) }
                "LANG" -> { onKey("PICKER");p.handled=true }
                "EMOJI" -> { onKey("SETTINGS");p.handled=true }
                else -> if(!policy.password && !searching) { p.alternatives=(if(preferences.options.longPressSymbols)listOfNotNull(KeyboardLayout.symbolFor(value))else emptyList())+KeyboardLayout.alternativeCharacters(value) }
            }
            invalidate()
        } }
        p.job=job;handler.postDelayed(job,(when(keys[p.index].value) { "DELETE"->min(350,preferences.options.longPressDelay);"SPACE"->preferences.options.trackpadDelay;else->preferences.options.longPressDelay }).toLong())
    }
    private fun startTrackpad(p: Press) {
        p.job?.let(handler::removeCallbacks)
        onKey("CURSOR_START");p.cursor=true;p.handled=true;p.motion=TrackpadMotion();p.vertical=TrackpadMotion(26f,2f);p.lastX=p.x;p.lastY=p.y;p.lastTime=android.os.SystemClock.uptimeMillis();onFeedback();announceForAccessibility("Điều khiển con trỏ")
    }
    private var typedInSymbols=false
    private fun activate(value: String) {
        if(value=="TOOLS" || value=="TOOLS_CLOSE") { toolsExpanded=value=="TOOLS";rebuild();invalidate();return }
        // Any other key (typing, a tool, a suggestion) folds the tools back into the ⋯ button.
        if(toolsExpanded) { toolsExpanded=false;rebuild() }
        when {
            value=="NEXT_CANDIDATES" -> { candidatePage=(candidatePage+1)%max(1,ceil(candidates.size/3f).toInt());rebuild() }
            // Like iOS, the query stays after a pick so several results can be inserted in a row.
            value.startsWith("EMOJI:") -> onKey(value)
            value=="EMOJI" -> if(!policy.password && !policy.numeric) { onKey("FINISH");searching=false;mode=LayoutMode.EMOJI;page=0;updateEmoji();rebuild();requestLayout() }
            value=="ABC" -> { mode=LayoutMode.LETTERS;searching=false;query="";rebuild();requestLayout() }
            value=="SEARCH" -> { searching=true;mode=LayoutMode.LETTERS;page=0;updateEmoji();rebuild();requestLayout() }
            value=="CLOSE_SEARCH" -> { searching=false;query="";mode=LayoutMode.EMOJI;updateEmoji();rebuild();requestLayout() }
            value.startsWith("GROUP:") -> {
                val selected=value.removePrefix("GROUP:").toIntOrNull()
                if(selected!=null && selected in availableGroups) {group=selected;query="";page=0;updateEmoji();rebuild();announceForAccessibility(repository?.groups?.getOrNull(group).orEmpty())}
            }
            value.startsWith("CATEGORY_") -> { query="";val current=availableGroups.indexOf(group);group=availableGroups[(current+if(value.endsWith("NEXT")) 1 else availableGroups.size-1)%availableGroups.size];page=0;updateEmoji();rebuild();announceForAccessibility(repository?.groups?.getOrNull(group).orEmpty()) }
            value.startsWith("PAGE_") -> { val count=max(1,ceil(emojiResults.size/emojiCapacity.toFloat()).toInt());page=(page+if(value.endsWith("NEXT")) 1 else count-1)%count;rebuild() }
            value=="MODE" -> { mode=if(mode==LayoutMode.LETTERS) LayoutMode.NUMBERS else LayoutMode.LETTERS;typedInSymbols=false;rebuild();requestLayout() }
            value=="SYMBOLS" -> { mode=if(mode==LayoutMode.SYMBOLS) LayoutMode.NUMBERS else LayoutMode.SYMBOLS;rebuild() }
            searching && value=="DELETE" -> { query=query.dropLast(1);updateEmoji();rebuild() }
            searching && (value.length==1 || value=="SPACE") -> { query+=if(value=="SPACE") " " else value;updateEmoji();rebuild() }
            searching && value=="RETURN" -> { mode=LayoutMode.EMOJI;searching=false;rebuild();requestLayout() }
            else -> {
                onKey(value)
                val symbols=mode==LayoutMode.NUMBERS || mode==LayoutMode.SYMBOLS
                if(value=="'" && preferences.options.apostropheReturn && mode!=LayoutMode.LETTERS) { mode=LayoutMode.LETTERS;typedInSymbols=false;rebuild();requestLayout() }
                // iPhone: after typing something on 123/#+=, Space returns to the letters (Space alone stays).
                else if(symbols && value=="SPACE" && typedInSymbols) { mode=LayoutMode.LETTERS;typedInSymbols=false;rebuild();requestLayout() }
                else if(symbols && (value.length==1 || value.startsWith("LITERAL:"))) typedInSymbols=true
            }
        }
        invalidate();sendAccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED)
    }
    /** Search keys arrive raw ("khocs"); show and search them with the active Telex/VNI rules ("khóc"). */
    // English words that are not Vietnamese syllables keep their keys ("fire", not "fiẻ"); the raw keys are searched too.
    private val searchText get() = query.split(' ').joinToString(" ") { raw -> dev.luma.keyboard.engine.VietnameseComposer.render(raw,preferences.language).takeIf { it==raw || dev.luma.keyboard.engine.VietnameseSpelling.valid(it) } ?: raw }
    private fun updateEmoji() { emojiResults=(if(searching || query.isNotBlank()) repository?.search(searchText,preferences.recentEmoji,query) else repository?.group(group,preferences.recentEmoji))?.map { it.glyph } ?: emptyList() }
    /** Touch state for `dumpsys` diagnostics: counts and flags only, never keys or text. */
    internal fun touchDiagnostics()="presses=${presses.size} cursor=${presses.values.count {it.cursor}} gliding=${presses.values.count {it.gliding}} alternatives=${presses.values.count {it.alternatives.isNotEmpty()}} mode=$mode searching=$searching"
    private fun cancelTouches() { presses.values.forEach { it.job?.let(handler::removeCallbacks) };if(presses.values.any { it.cursor })onKey("CURSOR_END"); presses.clear();glideStroke.clear();invalidate() }
    override fun onAttachedToWindow(){super.onAttachedToWindow();rgbLight.refreshVisibility();ambient.refreshVisibility()}
    override fun onWindowVisibilityChanged(visibility: Int){super.onWindowVisibilityChanged(visibility);rgbLight.refreshVisibility();ambient.refreshVisibility();if(visibility==VISIBLE && (rgbLight.enabled || ambient.enabled))invalidate()}
    override fun onVisibilityChanged(changedView: View,visibility: Int){super.onVisibilityChanged(changedView,visibility);rgbLight.refreshVisibility();ambient.refreshVisibility()}
    override fun onDetachedFromWindow() { rgbLight.detach();ambient.detach();cancelTouches();super.onDetachedFromWindow() }
    override fun performClick(): Boolean { super.performClick();return true }

    // Virtual children make every canvas key independently discoverable and clickable by TalkBack.
    private val accessibility = object: AccessibilityNodeProvider() {
        override fun createAccessibilityNodeInfo(virtualViewId: Int): AccessibilityNodeInfo? {
            if(virtualViewId==View.NO_ID) return AccessibilityNodeInfo.obtain(this@IosKeyboardView).apply {
                onInitializeAccessibilityNodeInfo(this);keys.indices.filter { i -> !keys[i].value.startsWith("GROUP:") || keys[i].bounds.right>boardLeft && keys[i].bounds.left<boardLeft+boardWidth }.forEach { addChild(this@IosKeyboardView,it) }
            }
            val key=keys.getOrNull(virtualViewId) ?: return null
            return AccessibilityNodeInfo.obtain().apply {
                setSource(this@IosKeyboardView,virtualViewId);setParent(this@IosKeyboardView)
                packageName=context.packageName;className="android.widget.Button";text=accessibleLabel(key)
                isEnabled=true;isClickable=true;isFocusable=true;isVisibleToUser=isShown && (!key.value.startsWith("GROUP:") || key.bounds.right>boardLeft && key.bounds.left<boardLeft+boardWidth)
                isSelected=key.value=="GROUP:$group"
                setBoundsInParent(Rect(key.bounds.left.toInt(),key.bounds.top.toInt(),key.bounds.right.toInt(),key.bounds.bottom.toInt()))
                val location=IntArray(2);getLocationOnScreen(location)
                setBoundsInScreen(Rect((location[0]+key.bounds.left).toInt(),(location[1]+key.bounds.top).toInt(),(location[0]+key.bounds.right).toInt(),(location[1]+key.bounds.bottom).toInt()))
                addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK)
                addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_ACCESSIBILITY_FOCUS)
                addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLEAR_ACCESSIBILITY_FOCUS)
                isAccessibilityFocused=hovered==virtualViewId
            }
        }
        override fun performAction(virtualViewId: Int,action: Int,arguments: Bundle?): Boolean {
            val key=keys.getOrNull(virtualViewId) ?: return false
            when(action) {
                AccessibilityNodeInfo.ACTION_CLICK -> { lightPress(virtualViewId,key.bounds.centerX(),key.bounds.centerY());activate(key.value);onFeedback();return true }
                AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS -> { hovered=virtualViewId;sendVirtualEvent(virtualViewId,AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED);invalidate();return true }
                AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS -> { hovered=-1;sendVirtualEvent(virtualViewId,AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED);invalidate();return true }
            }
            return false
        }
    }
    private fun accessibleLabel(key: DrawKey): String = when(key.value) {
        "SHIFT" -> if(capsLock) "Khóa chữ hoa" else if(shifted) "Chữ hoa đang bật" else "Chữ hoa"
        "DELETE" -> "Xóa"; "EMOJI" -> "Emoji"; "SPACE" -> "Dấu cách. Giữ để di chuyển con trỏ"
        "TOOLS" -> "Công cụ: dịch, bảng nhớ tạm, giọng nói"; "TOOLS_CLOSE" -> "Đóng công cụ, hiện gợi ý"
        "RETURN" -> if(searching)"Xem kết quả emoji"else if(policy.actionLabel=="return") "Xuống dòng" else key.label
        else -> if(key.value.startsWith("GROUP:"))repository?.groups?.getOrNull(key.value.removePrefix("GROUP:").toIntOrNull() ?: -1).orEmpty()else key.label
    }
    private fun sendVirtualEvent(id: Int,type: Int) {
        val e=AccessibilityEvent.obtain(type);e.setSource(this,id);e.packageName=context.packageName;e.className="android.widget.Button"
        keys.getOrNull(id)?.let { e.text.add(accessibleLabel(it)) };parent?.requestSendAccessibilityEvent(this,e)
    }
    override fun getAccessibilityNodeProvider() = accessibility
    override fun dispatchHoverEvent(event: MotionEvent): Boolean {
        val manager=context.getSystemService(AccessibilityManager::class.java)
        if(manager.isTouchExplorationEnabled) {
            val next=if(event.actionMasked==MotionEvent.ACTION_HOVER_EXIT) -1 else hit(event.x,event.y)
            if(next!=hovered) { if(hovered>=0) sendVirtualEvent(hovered,AccessibilityEvent.TYPE_VIEW_HOVER_EXIT);hovered=next;if(next>=0) sendVirtualEvent(next,AccessibilityEvent.TYPE_VIEW_HOVER_ENTER) }
            invalidate();return true
        }
        return super.dispatchHoverEvent(event)
    }
}
