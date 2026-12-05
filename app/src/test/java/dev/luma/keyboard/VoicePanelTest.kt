package dev.luma.keyboard

import android.content.res.Configuration
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import dev.luma.keyboard.ui.VoicePanel
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class VoicePanelTest {
    private fun all(v: View): List<View> = listOf(v)+if(v is ViewGroup)(0 until v.childCount).flatMap {all(v.getChildAt(it))}else emptyList()
    @Test fun actionsBusyAndThemeKeepLayoutStable() {
        val context=RuntimeEnvironment.getApplication();val panel=VoicePanel(context);val actions=ArrayList<String>();panel.onAction={actions.add(it)}
        fun buttons()=all(panel).filterIsInstance<Button>()
        panel.state("Chuẩn bị",true,true,false,true,true);val primary=buttons().last();assertFalse(primary.isEnabled)
        panel.state("Sẵn sàng",true,false,false,true,true);primary.performClick();assertEquals("VOICE_TOGGLE",actions.last())
        val background=primary.background;panel.palette(false);assertSame(background,primary.background)
        panel.state("Đang nghe",true,false,true,true,true);assertEquals("Dừng và chèn",primary.text)
        panel.state("Chưa có",false,false,false,true,false);primary.performClick();assertEquals("VOICE_MODEL",actions.last())
        buttons().first().performClick();assertEquals("VOICE_CLOSE",actions.last())
    }
    @Test fun landscapeCopyFitsCardAndControlsRemainSeparate() {
        val app=RuntimeEnvironment.getApplication();val config=Configuration(app.resources.configuration).apply {orientation=Configuration.ORIENTATION_LANDSCAPE}
        val panel=VoicePanel(app.createConfigurationContext(config));panel.partial("Nội dung nhận dạng thử nghiệm hiển thị trên hai dòng")
        panel.state("Tiếng Việt · Ngoại tuyến",true,false,false,true,true)
        panel.measure(View.MeasureSpec.makeMeasureSpec(780,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(1000,View.MeasureSpec.AT_MOST));panel.layout(0,0,panel.measuredWidth,panel.measuredHeight)
        val primary=all(panel).filterIsInstance<Button>().last();val card=(0 until panel.childCount).map(panel::getChildAt).filterIsInstance<ViewGroup>().last()
        assertTrue(primary.top>=card.bottom);assertTrue(primary.bottom<=panel.height)
        val words=all(card).filterIsInstance<TextView>().last();assertTrue(words.bottom<=((words.parent as View).height))
    }
}
