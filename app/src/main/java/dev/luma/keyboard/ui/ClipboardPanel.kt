package dev.luma.keyboard.ui

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.widget.*
import dev.luma.keyboard.R
import dev.luma.keyboard.clipboard.ClipEntry

class ClipboardPanel(context: Context): LinearLayout(context) {
    var onAction: (String)->Unit={}
    var onImage: (ClipEntry,ImageView)->Unit={_,_->}
    private val list=LinearLayout(context).apply { orientation=VERTICAL }
    private val scroller=ScrollView(context)
    private val title=TextView(context)
    private var dark=false
    private var styled=false
    private var items=emptyList<ClipEntry>()
    private fun dp(v: Int)=(v*resources.displayMetrics.density).toInt()
    init {
        orientation=VERTICAL;setPadding(dp(8),dp(4),dp(8),dp(6))
        title.text="Bảng nhớ tạm";title.textSize=17f;title.typeface=resources.getFont(R.font.inter_keyboard);title.setPadding(dp(8),dp(8),dp(8),dp(8));addView(title,LayoutParams(-1,dp(44)))
        scroller.addView(list);addView(scroller,LayoutParams(-1,dp(168)))
        val actions=LinearLayout(context)
        actions.addView(button("ABC"){onAction("CLIP_CLOSE")},LayoutParams(0,dp(44),1f))
        actions.addView(button("Xóa tất cả"){onAction("CLIP_CLEAR")},LayoutParams(0,dp(44),1f))
        addView(actions);resize();palette(false)
    }
    private fun button(label: String,click: ()->Unit)=Button(context).apply { text=label;isAllCaps=false;textSize=13f;typeface=resources.getFont(R.font.inter_keyboard);minimumWidth=0;minWidth=0;setPadding(dp(4),0,dp(4),0);setOnClickListener{click()} }
    private fun resize() { scroller.layoutParams.height=dp(if(resources.configuration.orientation==Configuration.ORIENTATION_LANDSCAPE)90 else 168);requestLayout() }
    override fun onConfigurationChanged(newConfig: Configuration){super.onConfigurationChanged(newConfig);resize()}
    fun palette(value: Boolean) {
        if(styled && value==dark)return
        styled=true;dark=value;setBackgroundColor(if(dark)Color.rgb(51,51,51)else Color.rgb(213,215,223));title.setTextColor(if(dark)Color.WHITE else Color.BLACK)
        fun style(view: android.view.View) {
            if(view is Button) { view.setTextColor(if(dark)Color.WHITE else Color.BLACK);view.background=GradientDrawable().apply { cornerRadius=dp(5).toFloat();setColor(if(dark)Color.rgb(79,79,79)else Color.rgb(250,250,252)) } }
            if(view is android.view.ViewGroup)for(i in 0 until view.childCount)style(view.getChildAt(i))
        };style(this)
    }
    fun show(entries: List<ClipEntry>) {
        items=entries;list.removeAllViews()
        if(entries.isEmpty())list.addView(TextView(context).apply { text="Chưa có mục nào. Sao chép nội dung mới khi dùng Luma để lưu. Mục thường hết hạn sau 1 giờ.";textSize=14f;setTextColor(if(dark)Color.WHITE else Color.BLACK);setPadding(dp(12),dp(12),dp(12),dp(12)) })
        entries.forEach { e ->
            val row=LinearLayout(context).apply { gravity=android.view.Gravity.CENTER_VERTICAL }
            if(e.image)row.addView(ImageView(context).apply { tag=e.id;contentDescription="Xem trước ảnh đã sao chép";scaleType=ImageView.ScaleType.CENTER_CROP;onImage(e,this) },LayoutParams(dp(44),dp(44)))
            row.addView(button(e.label){onAction("CLIP_PASTE:${e.id}")},LayoutParams(0,dp(52),1f))
            row.addView(button(if(e.pinned)"Bỏ ghim"else"Ghim"){onAction("CLIP_PIN:${e.id}")},LayoutParams(dp(62),dp(52)))
            row.addView(button("Xóa"){onAction("CLIP_DELETE:${e.id}")},LayoutParams(dp(48),dp(52)))
            list.addView(row)
        }
        styled=false;palette(dark)
    }
}
