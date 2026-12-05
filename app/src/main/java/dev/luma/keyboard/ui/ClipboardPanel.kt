package dev.luma.keyboard.ui

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.*
import dev.luma.keyboard.R
import dev.luma.keyboard.clipboard.ClipEntry

/**
 * Clipboard history in the keyboard area: header (title + clear), a card grid (pinned first) and an ABC key.
 * Each card pastes on tap; pin/delete are icon buttons on the card. Card actions keep the existing CLIP_* protocol.
 */
class ClipboardPanel(context: Context): LinearLayout(context) {
    var onAction: (String)->Unit={}
    var onImage: (ClipEntry,ImageView)->Unit={_,_->}
    private val grid=LinearLayout(context).apply { orientation=VERTICAL }
    private val scroller=ScrollView(context).apply { isVerticalScrollBarEnabled=false;overScrollMode=OVER_SCROLL_NEVER }
    private val title=TextView(context)
    private val clear=TextView(context)
    private val abc=TextView(context)
    private val font=resources.getFont(R.font.inter_keyboard)
    private var dark=false
    private var items=emptyList<ClipEntry>()
    private var confirmClear=false
    private var styled=false
    private fun dp(v: Float)=(v*resources.displayMetrics.density).toInt()
    private fun dp(v: Int)=dp(v.toFloat())
    private val landscape get()=resources.configuration.orientation==Configuration.ORIENTATION_LANDSCAPE

    // iOS-like keyboard palette, matching IosKeyboardView keys.
    private val keyColor get()=if(dark)Color.rgb(79,79,79)else Color.WHITE
    private val functionColor get()=if(dark)Color.rgb(64,64,64)else Color.rgb(171,177,186)
    private val textColor get()=if(dark)Color.WHITE else Color.BLACK
    private val secondary get()=if(dark)Color.argb(150,235,235,245)else Color.argb(150,60,60,67)
    private val accent get()=if(dark)Color.rgb(10,132,255)else Color.rgb(0,122,255)
    private val destructive get()=if(dark)Color.rgb(255,69,58)else Color.rgb(255,59,48)

    init {
        orientation=VERTICAL;setPadding(dp(6),dp(2),dp(6),dp(6))
        val header=LinearLayout(context).apply { gravity=Gravity.CENTER_VERTICAL;setPadding(dp(8),0,dp(4),0) }
        title.apply { text="Bảng nhớ tạm";textSize=15f;typeface=Typeface.create(font,Typeface.BOLD) }
        header.addView(title,LayoutParams(0,-2,1f))
        clear.apply {
            textSize=14f;typeface=font;gravity=Gravity.CENTER;setPadding(dp(10),0,dp(10),0)
            setOnClickListener {
                // Clearing also removes pinned items, so it takes a second tap.
                if(confirmClear) { confirmClear=false;onAction("CLIP_CLEAR") } else { confirmClear=true;postDelayed({ confirmClear=false;refreshClear() },3000) }
                refreshClear()
            }
        }
        header.addView(clear,LayoutParams(-2,dp(36)))
        addView(header,LayoutParams(-1,dp(40)))
        scroller.addView(grid)
        addView(scroller,LayoutParams(-1,dp(170)))
        val footer=LinearLayout(context).apply { gravity=Gravity.CENTER_VERTICAL;setPadding(0,dp(6),0,0) }
        abc.apply { text="ABC";textSize=16f;typeface=font;gravity=Gravity.CENTER;contentDescription="Về bàn phím chữ";setOnClickListener { onAction("CLIP_CLOSE") } }
        footer.addView(abc,LayoutParams(dp(88),dp(42)))
        addView(footer,LayoutParams(-1,-2))
        resize();palette(false)
    }
    // Same overall height as before (≈266dp portrait) so the IME window does not jump when the panel opens.
    private fun resize() { scroller.layoutParams.height=dp(if(landscape)92 else 170);requestLayout() }
    /** Take exactly the keyboard's height (header 40 + footer 48 + padding 8 dp around the card list) so the IME window does not jump. */
    fun fitHeight(total: Int) { if(total>0) { scroller.layoutParams.height=(total-dp(96)).coerceAtLeast(dp(72));requestLayout() } }
    override fun onConfigurationChanged(newConfig: Configuration){super.onConfigurationChanged(newConfig);resize();show(items)}
    private fun rounded(color: Int,radius: Float=8f,stroke: Int?=null)=GradientDrawable().apply { cornerRadius=dp(radius).toFloat();setColor(color);stroke?.let { setStroke(dp(1.5f),it) } }
    private fun refreshClear() {
        clear.text=if(confirmClear)"Chạm lần nữa để xóa hết" else "Xóa tất cả"
        clear.setTextColor(if(confirmClear)destructive else accent)
        clear.visibility=if(items.isEmpty())View.INVISIBLE else View.VISIBLE
    }
    fun palette(value: Boolean) {
        if(styled && value==dark)return
        styled=true;dark=value
        title.setTextColor(textColor)
        abc.setTextColor(textColor);abc.background=rounded(functionColor,6f)
        refreshClear();show(items)
    }
    private fun iconButton(icon: Int,description: String,tint: Int,click: ()->Unit)=ImageButton(context).apply {
        setImageResource(icon);imageTintList=ColorStateList.valueOf(tint);contentDescription=description
        background=null;scaleType=ImageView.ScaleType.CENTER_INSIDE;setPadding(dp(5),dp(5),dp(5),dp(5))
        setOnClickListener { click() }
    }
    private fun card(e: ClipEntry): View {
        val frame=FrameLayout(context).apply {
            background=rounded(keyColor,8f,if(e.pinned)accent else null)
            contentDescription=if(e.image)"Dán hình ảnh đã sao chép" else "Dán: ${e.label}"
            setOnClickListener { onAction("CLIP_PASTE:${e.id}") }
            elevation=dp(.5f).toFloat()
        }
        if(e.image) {
            frame.addView(ImageView(context).apply {
                tag=e.id;contentDescription="Xem trước ảnh đã sao chép";scaleType=ImageView.ScaleType.CENTER_CROP
                clipToOutline=true
                outlineProvider=object: ViewOutlineProvider() { override fun getOutline(view: View,outline: Outline) { outline.setRoundRect(0,0,view.width,view.height,dp(8).toFloat()) } }
                onImage(e,this)
            },FrameLayout.LayoutParams(-1,-1))
        } else {
            frame.addView(TextView(context).apply {
                text=e.text.trim().replace(Regex("\\s*\\n\\s*")," ⏎ ");textSize=14f;typeface=font;setTextColor(textColor)
                maxLines=3;ellipsize=TextUtils.TruncateAt.END;setLineSpacing(0f,1.05f)
                setPadding(dp(10),dp(8),dp(34),dp(8))
            },FrameLayout.LayoutParams(-1,-1))
        }
        val icons=LinearLayout(context).apply { orientation=VERTICAL;gravity=Gravity.END }
        icons.addView(iconButton(if(e.pinned)R.drawable.ic_clip_pin else R.drawable.ic_clip_pin_outline,if(e.pinned)"Bỏ ghim" else "Ghim",if(e.pinned)accent else secondary) { onAction("CLIP_PIN:${e.id}") },LayoutParams(dp(30),dp(30)))
        icons.addView(View(context),LayoutParams(1,0,1f))
        icons.addView(iconButton(R.drawable.ic_clip_delete,"Xóa",secondary) { onAction("CLIP_DELETE:${e.id}") },LayoutParams(dp(30),dp(30)))
        if(e.image)icons.background=rounded(if(dark)Color.argb(150,30,30,30)else Color.argb(170,255,255,255),8f)
        frame.addView(icons,FrameLayout.LayoutParams(dp(30),-1,Gravity.END).apply { setMargins(0,dp(2),dp(2),dp(2)) })
        return frame
    }
    fun show(entries: List<ClipEntry>) {
        items=entries;grid.removeAllViews();refreshClear()
        if(entries.isEmpty()) {
            grid.addView(TextView(context).apply {
                text="Chưa có mục nào.\nNội dung bạn sao chép khi dùng Luma sẽ hiện ở đây. Mục thường tự xóa sau 1 giờ, mục đã ghim được giữ lại."
                textSize=14f;typeface=font;setTextColor(secondary);gravity=Gravity.CENTER;setPadding(dp(24),dp(28),dp(24),dp(12))
            },LayoutParams(-1,-2))
            return
        }
        val columns=if(landscape)3 else 2
        val ordered=entries.filter { it.pinned }+entries.filterNot { it.pinned }
        ordered.chunked(columns).forEach { chunk ->
            val row=LinearLayout(context)
            chunk.forEachIndexed { i,e -> row.addView(card(e),LayoutParams(0,dp(if(landscape)60 else 76),1f).apply { setMargins(if(i==0)dp(2) else dp(4),dp(3),if(i==columns-1)dp(2) else dp(4),dp(3)) }) }
            repeat(columns-chunk.size) { row.addView(Space(context),LayoutParams(0,0,1f)) }
            grid.addView(row,LayoutParams(-1,-2))
        }
    }
}
