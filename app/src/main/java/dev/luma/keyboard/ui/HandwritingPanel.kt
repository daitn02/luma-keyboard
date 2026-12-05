package dev.luma.keyboard.ui

import android.content.Context
import android.content.res.Configuration
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.view.MotionEvent
import android.view.View
import android.widget.*
import dev.luma.keyboard.R
import dev.luma.keyboard.engine.InkSample

class HandwritingPanel(context: Context) : LinearLayout(context) {
    var onAction: (String)->Unit={}
    var onInk: (List<List<InkSample>>,Float,Float)->Unit={_,_,_->}
    private val density=resources.displayMetrics.density
    private val info=TextView(context)
    private val candidates=LinearLayout(context)
    private val download=Button(context)
    private val controls=LinearLayout(context)
    private var dark=false
    private var styled=false
    val pad=InkPad(context)
    init {
        orientation=VERTICAL
        setPadding(dp(8),dp(4),dp(8),dp(6))
        info.textSize=14f;info.setPadding(dp(8),dp(4),dp(8),dp(4));info.typeface=resources.getFont(R.font.inter_keyboard)
        addView(info,LayoutParams(-1,-2))
        download.text="Tải mô hình (~20 MB)";download.isAllCaps=false;download.setOnClickListener { onAction("INK_DOWNLOAD") };addView(download,LayoutParams(-1,dp(48)))
        candidates.orientation=HORIZONTAL;addView(candidates,LayoutParams(-1,dp(44)))
        addView(pad,LayoutParams(-1,dp(166)))
        pad.onChanged={ onInk(pad.strokes.map { it.toList() },pad.width.toFloat(),pad.height.toFloat()) }
        controls.orientation=HORIZONTAL;addView(controls,LayoutParams(-1,dp(48)))
        listOf("ABC" to "INK_CLOSE","Xóa nét" to "INK_UNDO","Xóa hết" to "INK_CLEAR","⌫" to "DELETE","space" to "SPACE").forEach { (label,action) ->
            controls.addView(button(label) { when(action) { "INK_UNDO"->pad.undo();"INK_CLEAR"->pad.clear();else->onAction(action) } },LayoutParams(0,-1,1f))
        }
        applyOrientation();setPalette(false)
    }
    private fun applyOrientation() {
        val landscape=resources.configuration.orientation==Configuration.ORIENTATION_LANDSCAPE
        pad.layoutParams.height=dp(if(landscape)80 else 166)
        controls.layoutParams.height=dp(if(landscape)38 else 48)
        candidates.layoutParams.height=dp(if(landscape)36 else 44)
        info.maxLines=if(landscape)2 else 4
        info.ellipsize=android.text.TextUtils.TruncateAt.END
        requestLayout()
    }
    override fun onConfigurationChanged(newConfig: Configuration) { super.onConfigurationChanged(newConfig);applyOrientation() }
    private fun dp(v: Int)=(v*density).toInt()
    private fun button(label: String,click: ()->Unit)=Button(context).apply {
        text=label;textSize=13f;isAllCaps=false;minWidth=0;minimumWidth=0;setPadding(0,0,0,0)
        typeface=resources.getFont(R.font.inter_keyboard)
        setOnClickListener { click() }
    }
    fun setPalette(isDark: Boolean) {
        if(styled && dark==isDark)return
        styled=true
        dark=isDark
        val bg=if(dark)Color.rgb(51,51,51)else Color.rgb(213,215,223)
        val fg=if(dark)Color.WHITE else Color.BLACK
        setBackgroundColor(bg);info.setTextColor(fg);pad.dark=dark
        for(row in listOf(controls,candidates)) for(i in 0 until row.childCount) {
            val view=row.getChildAt(i) as TextView;view.setTextColor(fg)
            view.background=GradientDrawable().apply { cornerRadius=dp(5).toFloat();setColor(if(dark)Color.rgb(90,90,90)else Color.rgb(250,250,252)) }
        }
    }
    fun status(text: String,ready: Boolean,downloading: Boolean=false) {
        info.text=text
        download.visibility=if(ready)GONE else VISIBLE
        download.isEnabled=!downloading;download.text=if(downloading)"Đang tải mô hình…"else"Tải mô hình (~20 MB)"
        pad.isEnabled=ready
    }
    fun showCandidates(words: List<String>) {
        candidates.removeAllViews()
        words.take(4).forEachIndexed { index,word -> candidates.addView(button(word){onAction("INK_CANDIDATE:$index")},LayoutParams(0,-1,1f)) }
        styled=false;setPalette(dark)
    }
    fun clearInk() { pad.clear() }
    class InkPad(context: Context) : View(context) {
        val strokes=ArrayList<MutableList<InkSample>>()
        var onChanged: ()->Unit={}
        var dark=false;set(value){if(field!=value){field=value;invalidate()}}
        private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
        private val path=Path()
        init { contentDescription="Vùng viết tay. Viết bằng ngón tay hoặc bút" }
        fun clear(){strokes.clear();invalidate();onChanged()}
        fun undo(){if(strokes.isNotEmpty())strokes.removeAt(strokes.lastIndex);invalidate();onChanged()}
        override fun onDraw(canvas: Canvas) {
            canvas.drawColor(if(dark)Color.rgb(38,38,38)else Color.rgb(247,248,251))
            paint.style=Paint.Style.STROKE;paint.strokeWidth=1f;paint.color=if(dark)Color.DKGRAY else Color.LTGRAY
            canvas.drawLine(width/2f,0f,width/2f,height.toFloat(),paint);canvas.drawLine(0f,height/2f,width.toFloat(),height/2f,paint)
            paint.color=if(dark)Color.WHITE else Color.rgb(25,25,30);paint.strokeWidth=resources.displayMetrics.density*2;paint.strokeCap=Paint.Cap.ROUND;paint.strokeJoin=Paint.Join.ROUND
            strokes.forEach { points -> path.reset();points.forEachIndexed { i,p -> if(i==0)path.moveTo(p.x,p.y)else path.lineTo(p.x,p.y) };canvas.drawPath(path,paint) }
        }
        override fun onTouchEvent(event: MotionEvent): Boolean {
            if(!isEnabled)return true
            when(event.actionMasked) {
                MotionEvent.ACTION_DOWN -> { parent?.requestDisallowInterceptTouchEvent(true);if(strokes.size>=128)strokes.removeAt(0);strokes.add(arrayListOf(InkSample(event.x,event.y,event.eventTime))) }
                MotionEvent.ACTION_MOVE -> strokes.lastOrNull()?.let { points -> if(points.size<2048)points.add(InkSample(event.x,event.y,event.eventTime)) }
                MotionEvent.ACTION_UP -> { strokes.lastOrNull()?.add(InkSample(event.x,event.y,event.eventTime));onChanged();performClick() }
                MotionEvent.ACTION_CANCEL -> { if(strokes.isNotEmpty())strokes.removeAt(strokes.lastIndex) }
            }
            invalidate();return true
        }
        override fun performClick(): Boolean { super.performClick();return true }
    }
}
