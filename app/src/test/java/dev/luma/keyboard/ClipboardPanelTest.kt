package dev.luma.keyboard

import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import dev.luma.keyboard.clipboard.ClipEntry
import dev.luma.keyboard.ui.ClipboardPanel
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class ClipboardPanelTest {
    private fun all(v: View): List<View> = listOf(v)+if(v is ViewGroup)(0 until v.childCount).flatMap { all(v.getChildAt(it)) } else emptyList()
    @Test fun pinIsAnIconPinnedFirstAndClearNeedsTwoTaps() {
        val actions=ArrayList<String>()
        val panel=ClipboardPanel(RuntimeEnvironment.getApplication()).apply { onAction={ actions+=it } }
        panel.show(listOf(ClipEntry("a","xin chào","text/plain",1),ClipEntry("b","ghim tôi","text/plain",2,pinned=true)))
        val views=all(panel)
        assertTrue(views.filterIsInstance<TextView>().none { it.text.toString()=="Ghim" || it.text.toString()=="Bỏ ghim" })
        val pins=views.filterIsInstance<ImageButton>().filter { it.contentDescription in listOf("Ghim","Bỏ ghim") }
        assertEquals(listOf("Bỏ ghim","Ghim"),pins.map { it.contentDescription.toString() }) // pinned card comes first
        pins[1].performClick();assertEquals("CLIP_PIN:a",actions.last())
        views.filterIsInstance<ImageButton>().first { it.contentDescription=="Xóa" }.performClick();assertEquals("CLIP_DELETE:b",actions.last())
        views.first { it.contentDescription=="Dán: xin chào" }.performClick();assertEquals("CLIP_PASTE:a",actions.last())
        val clear=views.filterIsInstance<TextView>().first { it.text=="Xóa tất cả" }
        clear.performClick();assertFalse("CLIP_CLEAR" in actions);clear.performClick();assertEquals("CLIP_CLEAR",actions.last())
        views.first { it.contentDescription=="Về bàn phím chữ" }.performClick();assertEquals("CLIP_CLOSE",actions.last())
        panel.show(emptyList());assertTrue(all(panel).filterIsInstance<TextView>().any { it.text.startsWith("Chưa có mục nào") })
    }
}
