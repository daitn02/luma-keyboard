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
    private fun fakeEngine(downloaded: Set<String> = setOf("vi","en"))=object: TranslationEngine {
        override suspend fun ready(source: String,target: String)=true
        override suspend fun download(source: String,target: String,wifiOnly: Boolean){}
        override suspend fun translate(source: String,target: String,text: String)="result:$text"
        override suspend fun downloaded()=downloaded
        override fun close(){}
    }
    private class FakeCloud(context: android.content.Context,var up: Boolean,var fail: Int=0): CloudTranslationEngine(context) {
        val calls=mutableListOf<String>()
        override fun available()=up
        override suspend fun translate(key: String,source: String,target: String,text: String): CloudResult {
            calls+=text;if(fail!=0)throw CloudTranslationException(fail,"bad")
            return CloudResult("cloud:$text",if(source==TranslationLanguages.AUTO)"vi" else null)
        }
    }
    @Test fun sentenceSplitterRoundTripsAndKeepsSpacingAndLines() {
        val text="Xin chào. Bạn khỏe không?  Tôi ổn!\nDòng hai…  cuối。次"
        val parts=SentenceSplitter.split(text);assertEquals(text,parts.joinToString(""));assertTrue(parts.size>=5)
        val out=runBlocking {SentenceSplitter.translate(" a. b\n\nc ") {"[$it]"}}
        assertEquals(" [a.] [b]\n\n[c] ",out)
        assertEquals("vi",TranslationLanguages.guess("Tôi yêu em"));assertEquals("ja",TranslationLanguages.guess("こんにちは"));assertEquals("en",TranslationLanguages.guess("hello"))
    }
    @Test fun translationIsComposedLiveIntoHostAndKeptOnDone() {
        val activity=Robolectric.buildActivity(Activity::class.java).setup().get()
        activity.getSharedPreferences("translation",0).edit().clear().commit()
        val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
        val keys=IosKeyboardView(activity);val composed=mutableListOf<String>();var commits=0;var field=3L
        val cloud=FakeCloud(activity,up=false)
        val controller=KeyboardTranslator(activity,scope,keys,{field},{emptyList()},{_,text->composed.add(text);true},{commits++},{},fakeEngine(),cloud)
        activity.setContentView(LinearLayout(activity).apply {orientation=LinearLayout.VERTICAL;addView(controller.view);addView(keys)})
        controller.open(KeyboardPreferences(autoCap=false),field)
        shadowOf(Looper.getMainLooper()).idle()
        "tieengs".forEach {controller.handle(it.toString())}
        assertEquals("tiếng",controller.view.editor.text.toString());assertTrue("source never reaches host",composed.none {it.contains("tie")&&!it.startsWith("result")})
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        assertEquals("result:tiếng",composed.last());assertEquals("result:tiếng",controller.hostText);assertTrue(cloud.calls.isEmpty())
        controller.handle("RETURN");assertEquals(1,commits);assertEquals("",controller.hostText);assertEquals("",controller.view.editor.text.toString())
        val before=composed.size;shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));assertEquals("done must not erase committed text",before,composed.size)
        "hello".forEach {controller.handle(it.toString())};shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        assertEquals("result:hello",controller.hostText)
        controller.view.onClear();assertEquals("",composed.last());assertEquals("",controller.hostText)
        "abc".forEach {controller.handle(it.toString())};shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        controller.hostCommitted();assertEquals("",controller.view.editor.text.toString());assertEquals(1,commits)
        "xyz".forEach {controller.handle(it.toString())};field++;shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        assertFalse("stale field never receives text",composed.last().contains("xyz"))
        controller.close();scope.cancel();activity.finish()
    }
    @Test fun onlineIsPreferredAndFallsBackOfflineOnKeyErrors() {
        val activity=Robolectric.buildActivity(Activity::class.java).setup().get()
        val settings=TranslationSettings(activity);activity.getSharedPreferences("translation",0).edit().clear().commit()
        settings.online=true;settings.apiKey="test-key"
        val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
        val keys=IosKeyboardView(activity);val composed=mutableListOf<String>();val field=1L
        val cloud=FakeCloud(activity,up=true)
        val controller=KeyboardTranslator(activity,scope,keys,{field},{emptyList()},{_,text->composed.add(text);true},{},{},fakeEngine(),cloud,settings)
        activity.setContentView(LinearLayout(activity).apply {orientation=LinearLayout.VERTICAL;addView(controller.view);addView(keys)})
        controller.open(KeyboardPreferences(autoCap=false),field);shadowOf(Looper.getMainLooper()).idle()
        "chao".forEach {controller.handle(it.toString())};shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        assertTrue(controller.hostText.startsWith("cloud:"))
        cloud.fail=403;controller.handle("x");shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        assertTrue(controller.hostText.startsWith("result:"))
        cloud.fail=0;cloud.up=false;controller.handle("y");shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        assertTrue(controller.hostText.startsWith("result:"))
        controller.close();scope.cancel();activity.finish()
    }
    @Test fun geminiProviderUsesItsOwnKeyAndFallsBackOfflineWhenOutOfQuota() {
        val activity=Robolectric.buildActivity(Activity::class.java).setup().get()
        val settings=TranslationSettings(activity);activity.getSharedPreferences("translation",0).edit().clear().commit()
        settings.online=true;settings.provider="gemini";settings.geminiKey="gem-key"
        assertTrue(settings.onlineReady);assertEquals("gem-key",settings.activeKey)
        val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
        val keys=IosKeyboardView(activity);val field=1L
        val google=FakeCloud(activity,up=true);val gemini=FakeCloud(activity,up=true)
        val controller=KeyboardTranslator(activity,scope,keys,{field},{emptyList()},{_,_->true},{},{},fakeEngine(),google,settings,gemini)
        activity.setContentView(LinearLayout(activity).apply {orientation=LinearLayout.VERTICAL;addView(controller.view);addView(keys)})
        controller.open(KeyboardPreferences(autoCap=false),field);shadowOf(Looper.getMainLooper()).idle()
        "chao".forEach {controller.handle(it.toString())};shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
        assertTrue(controller.hostText.startsWith("cloud:"));assertTrue(google.calls.isEmpty());assertFalse(gemini.calls.isEmpty())
        gemini.fail=429;controller.handle("x");shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
        assertTrue("quota → offline",controller.hostText.startsWith("result:"))
        assertEquals("Gemini tạm hết lượt miễn phí",CloudTranslationException(429,"","gemini").describe())
        controller.close();scope.cancel();activity.finish()
    }
}
