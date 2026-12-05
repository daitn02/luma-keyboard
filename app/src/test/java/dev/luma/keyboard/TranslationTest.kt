package dev.luma.keyboard

import android.app.Activity
import android.os.Looper
import android.widget.LinearLayout
import dev.luma.keyboard.engine.InputLanguage
import dev.luma.keyboard.settings.KeyboardPreferences
import dev.luma.keyboard.translation.*
import dev.luma.keyboard.ui.IosKeyboardView
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class TranslationTest {
    @Test @Config(qualifiers="w360dp-h800dp-xhdpi") fun compactPanelDoesNotReserveEmptyResultOrSeparateActionRows() {
        val activity=Robolectric.buildActivity(Activity::class.java).setup().get()
        val panel=TranslationPanel(activity);activity.setContentView(panel)
        panel.status("Sẵn sàng",hasText=false)
        fun height(): Int {panel.measure(android.view.View.MeasureSpec.makeMeasureSpec(720,android.view.View.MeasureSpec.EXACTLY),android.view.View.MeasureSpec.makeMeasureSpec(800,android.view.View.MeasureSpec.AT_MOST));panel.layout(0,0,720,panel.measuredHeight);return panel.height}
        assertTrue("Empty panel must stay within two compact rows",height()<=180)
        panel.result("Hello");assertTrue("Result preview may add only one compact line",height()<=240)
        panel.result("");assertTrue(height()<=180)
        activity.finish()
    }
    @Test fun draftRejectsOldTextLanguageAndFieldResultsAndWipesOnClose() {
        val draft=TranslationDraft();draft.open(7,"vi","en");draft.edit("xin chào");val old=draft.version
        draft.edit("chào bạn");assertFalse(draft.accept(old,7,"old"))
        val current=draft.version;assertFalse(draft.accept(current,8,"wrong editor"))
        assertTrue(draft.accept(current,7,"hello"));draft.languages("en","vi");assertEquals("",draft.result)
        assertFalse(draft.accept(current,7,"old pair"));draft.close();assertEquals("",draft.text);assertEquals("",draft.result)
    }
    @Test fun supportedCatalogAndSpaceLabelsAreConsistentAcrossLayouts() {
        assertTrue(TranslationLanguages.all.size>=50)
        assertEquals(TranslationLanguages.all.size,TranslationLanguages.all.map {it.code}.distinct().size)
        assertEquals("dấu cách",InputLanguage.TELEX.spaceLabel);assertEquals("空格",InputLanguage.CHINESE_PINYIN.spaceLabel)
        InputLanguage.entries.forEach {assertTrue(it.spaceLabel.isNotBlank())}
    }
    @Test fun sourceEditorUsesVietnameseWithoutLeakingBeforeExplicitInsert() {
        val activity=Robolectric.buildActivity(Activity::class.java).setup().get()
        val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
        val keys=IosKeyboardView(activity);val inserted=mutableListOf<String>();var field=3L
        val engine=object: TranslationEngine {
            override suspend fun ready(source: String,target: String)=true
            override suspend fun download(source: String,target: String,wifiOnly: Boolean){}
            override suspend fun translate(source: String,target: String,text: String)="result:$text"
            override fun close(){}
        }
        val controller=KeyboardTranslator(activity,scope,keys,{field},{emptyList()},{inserted.add(it);true},{},engine)
        activity.setContentView(LinearLayout(activity).apply {orientation=LinearLayout.VERTICAL;addView(controller.view);addView(keys)})
        controller.open(KeyboardPreferences(autoCap=false),field)
        "tieengs".forEach {controller.handle(it.toString())}
        assertEquals("tiếng",controller.view.editor.text.toString());assertTrue(inserted.isEmpty())
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        assertEquals("result:tiếng",controller.draft.result)
        controller.view.onInsert();assertEquals(listOf("result:tiếng"),inserted)
        assertEquals("",controller.view.editor.text.toString());controller.view.onInsert();assertEquals(1,inserted.size)
        "hello".forEach {controller.handle(it.toString())};shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));field++
        controller.view.onInsert();assertEquals(1,inserted.size)
        controller.close();scope.cancel();activity.finish()
    }
}
