package dev.luma.keyboard.ui

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.widget.*
import dev.luma.keyboard.R

/** Compact dictation sheet; colors and drawables change only with state/theme. */
class VoicePanel(context: Context): LinearLayout(context) {
    var onAction: (String)->Unit={}
    private val font=resources.getFont(R.font.inter_keyboard)
    private val title=TextView(context)
    private val status=TextView(context)
    private val words=TextView(context)
    private val heading=TextView(context)
    private val indicator=TextView(context)
    private val badge=MicBadge(context)
    private val card=LinearLayout(context)
    private val start=Button(context)
    private val back=Button(context)
    private var dark=false
    private var styled=false
    private var recording=false
    private var emptyTranscript=true
    private var action="VOICE_TOGGLE"
    private var buttonState: Triple<Boolean,Boolean,Boolean>?=null
    private fun dp(v: Int)=(v*resources.displayMetrics.density).toInt()
    private fun text(view: TextView,value: String) { if(view.text.toString()!=value)view.text=value }
    init {
        orientation=VERTICAL;setPadding(dp(12),dp(4),dp(12),dp(12))
        val header=LinearLayout(context).apply { gravity=Gravity.CENTER_VERTICAL }
        for(view in listOf(title,status,words,heading,indicator))view.typeface=font
        title.text="Giọng nói";title.textSize=17f;title.typeface=Typeface.create(font,Typeface.BOLD);title.gravity=Gravity.CENTER
        back.text="ABC";back.textSize=16f;back.typeface=font;back.isAllCaps=false;back.background=null;back.minimumWidth=0;back.minWidth=0;back.setPadding(0,0,0,0);back.contentDescription="Về bàn phím và hủy đoạn đang nghe";back.setOnClickListener { onAction("VOICE_CLOSE") }
        header.addView(back,LayoutParams(dp(52),dp(44)))
        header.addView(title,LayoutParams(0,dp(44),1f))
        indicator.text="●";indicator.textSize=15f;indicator.gravity=Gravity.CENTER;indicator.contentDescription="Micro đang bật";indicator.visibility=INVISIBLE;header.addView(indicator,LayoutParams(dp(52),dp(44)))
        addView(header,LayoutParams(-1,dp(44)))
        card.orientation=HORIZONTAL;card.gravity=Gravity.CENTER_VERTICAL;card.setPadding(dp(14),dp(12),dp(14),dp(12))
        badge.importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO;card.addView(badge,LayoutParams(dp(48),dp(48)))
        val copy=LinearLayout(context).apply { orientation=VERTICAL;setPadding(dp(12),0,0,0);gravity=Gravity.CENTER_VERTICAL }
        heading.textSize=17f;heading.typeface=Typeface.create(font,Typeface.BOLD);heading.maxLines=1
        status.textSize=13f;status.maxLines=2;status.ellipsize=android.text.TextUtils.TruncateAt.END
        words.textSize=17f;words.maxLines=3;words.ellipsize=android.text.TextUtils.TruncateAt.END;words.contentDescription="Lời nói đang nhận dạng"
        copy.addView(heading,LayoutParams(-1,-2));copy.addView(status,LayoutParams(-1,-2));copy.addView(words,LayoutParams(-1,-2).apply { topMargin=dp(8) })
        card.addView(copy,LayoutParams(0,-1,1f));addView(card,LayoutParams(-1,dp(152)).apply { topMargin=dp(8) })
        start.textSize=17f;start.typeface=Typeface.create(font,Typeface.BOLD);start.isAllCaps=false;start.elevation=0f;start.stateListAnimator=null;start.backgroundTintList=null;start.setPadding(dp(12),0,dp(12),0);start.setOnClickListener { onAction(action) }
        addView(start,LayoutParams(-1,dp(48)).apply { topMargin=dp(10) })
        resize();palette(false);partial("")
    }
    fun state(message: String,ready: Boolean,busy: Boolean,recording: Boolean,permission: Boolean,bundled: Boolean=false,supported: Boolean=true) {
        this.recording=recording
        text(heading,when { recording->"Đang nghe";busy->"Đang chuẩn bị…";!supported->"Chưa hỗ trợ ngôn ngữ này";!permission->"Cho phép micro";else->"Sẵn sàng" })
        text(status,message)
        indicator.visibility=if(recording)VISIBLE else INVISIBLE;badge.listening=recording
        action=if(!ready && supported)"VOICE_MODEL"else"VOICE_TOGGLE"
        start.isEnabled=supported && !busy
        text(start,when { !supported->"Chưa có giọng nói";busy->"Đang chuẩn bị…";!ready->if(bundled)"Chuẩn bị giọng nói"else"Tải giọng nói";recording->"Dừng và chèn";!permission->"Cấp quyền micro";else->"Bắt đầu nghe" })
        buttonColors()
    }
    fun partial(value: String) { emptyTranscript=value.isBlank();text(words,value.take(240).ifBlank { "Nội dung bạn đọc sẽ hiện ở đây" });transcriptColor() }
    private fun transcriptColor(){words.setTextColor(if(emptyTranscript)if(dark)Color.rgb(190,190,198)else Color.rgb(89,89,99)else if(dark)Color.WHITE else Color.rgb(24,24,28))}
    private fun resize() {
        val landscape=resources.configuration.orientation==Configuration.ORIENTATION_LANDSCAPE
        card.layoutParams.height=dp(if(landscape)88 else 152)
        heading.visibility=if(landscape)GONE else VISIBLE;status.maxLines=if(landscape)1 else 2;words.maxLines=if(landscape)2 else 3
        requestLayout()
    }
    override fun onConfigurationChanged(newConfig: Configuration){super.onConfigurationChanged(newConfig);resize()}
    private fun rounded(color: Int)=GradientDrawable().apply { cornerRadius=dp(14).toFloat();setColor(color) }
    private fun buttonColors() {
        val state=Triple(dark,recording,start.isEnabled);if(buttonState==state)return;buttonState=state
        val color=if(!start.isEnabled)if(dark)Color.rgb(79,79,84)else Color.rgb(188,190,198)else if(recording)Color.rgb(220,55,62)else Color.rgb(0,122,255)
        start.setTextColor(Color.WHITE);start.background=RippleDrawable(ColorStateList.valueOf(Color.argb(55,255,255,255)),rounded(color),rounded(Color.WHITE))
    }
    fun palette(value: Boolean) {
        if(styled && dark==value)return;styled=true;dark=value
        val foreground=if(dark)Color.WHITE else Color.rgb(24,24,28)
        setBackgroundColor(if(dark)Color.rgb(51,51,51)else Color.rgb(213,215,223))
        title.setTextColor(foreground);heading.setTextColor(foreground);words.setTextColor(foreground);status.setTextColor(if(dark)Color.rgb(190,190,198)else Color.rgb(89,89,99))
        card.background=rounded(if(dark)Color.rgb(65,65,69)else Color.rgb(250,250,252))
        back.setTextColor(if(dark)Color.rgb(102,173,255)else Color.rgb(0,102,214));indicator.setTextColor(Color.rgb(52,199,89));badge.dark=dark;buttonState=null;buttonColors()
        transcriptColor()
    }
    private class MicBadge(context: Context): View(context) {
        private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
        private var pulse=0f
        private var animator: ValueAnimator?=null
        var dark=false;set(value){field=value;invalidate()}
        var listening=false;set(value){if(field==value)return;field=value;animateState();invalidate()}
        private fun animateState() {
            animator?.cancel();animator=null;pulse=0f
            if(listening && isShown && ValueAnimator.areAnimatorsEnabled())animator=ValueAnimator.ofFloat(0f,1f).apply { duration=850;repeatCount=ValueAnimator.INFINITE;repeatMode=ValueAnimator.REVERSE;addUpdateListener { pulse=it.animatedValue as Float;invalidate() };start() }
        }
        override fun onVisibilityAggregated(visible: Boolean){super.onVisibilityAggregated(visible);animateState()}
        override fun onDetachedFromWindow(){animator?.cancel();animator=null;super.onDetachedFromWindow()}
        override fun onDraw(canvas: Canvas) {
            val unit=width/48f;canvas.save();canvas.translate(width/2f,height/2f);canvas.scale(unit,unit)
            val blue=if(listening)Color.rgb(52,199,89)else Color.rgb(0,122,255)
            paint.style=Paint.Style.FILL;paint.color=blue;paint.alpha=if(dark)45 else 25;canvas.drawCircle(0f,0f,24f,paint);paint.alpha=255
            if(listening) { paint.style=Paint.Style.STROKE;paint.strokeWidth=1.5f;paint.alpha=(70+pulse*110).toInt();canvas.drawCircle(0f,0f,20f+pulse*3,paint);paint.alpha=255 }
            paint.color=blue;paint.style=Paint.Style.STROKE;paint.strokeWidth=2f;paint.strokeCap=Paint.Cap.ROUND
            canvas.drawRoundRect(-4f,-12f,4f,3f,4f,4f,paint);canvas.drawArc(-8f,-5f,8f,8f,0f,180f,false,paint);canvas.drawLine(0f,8f,0f,12f,paint);canvas.drawLine(-4f,12f,4f,12f,paint);canvas.restore()
        }
    }
}
