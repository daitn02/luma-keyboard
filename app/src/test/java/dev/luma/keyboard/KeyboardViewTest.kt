package dev.luma.keyboard

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import dev.luma.keyboard.engine.EditorPolicy
import dev.luma.keyboard.settings.KeyboardPreferences
import dev.luma.keyboard.settings.KeyboardTheme
import dev.luma.keyboard.settings.OneHand
import dev.luma.keyboard.ui.IosKeyboardView
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="w393dp-h873dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class KeyboardViewTest {
    private fun create(width: Int=786): IosKeyboardView {
        val c: Context=RuntimeEnvironment.getApplication()
        return IosKeyboardView(c).apply {
            updateState(KeyboardPreferences(),EditorPolicy(1),false,false)
            measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(1000,View.MeasureSpec.AT_MOST))
            layout(0,0,measuredWidth,measuredHeight)
        }
    }
    private fun event(v: IosKeyboardView,action: Int,x: Float,y: Float) {
        val e=MotionEvent.obtain(1,1,action,x,y,0);v.onTouchEvent(e);e.recycle()
    }
    private fun center(view: IosKeyboardView,label: String): Pair<Float,Float> {
        for(id in 0..100) {
            val node=view.accessibilityNodeProvider.createAccessibilityNodeInfo(id) ?: continue
            if(node.text?.toString()==label) {
                val bounds=android.graphics.Rect();node.getBoundsInScreen(bounds)
                return bounds.exactCenterX() to bounds.exactCenterY()
            }
        }
        error("Missing key $label")
    }
    @Test @Config(sdk=[26]) @GraphicsMode(GraphicsMode.Mode.LEGACY)
    fun api26SoftwareRenderingKeepsTypingAndCandidateUpdates() {
        val view=create();val committed=mutableListOf<String>();view.onKey={committed.add(it)}
        view.setCandidates(listOf("xin","chào","bạn"))
        val bitmap=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val (x,y)=center(view,"q")
        event(view,MotionEvent.ACTION_DOWN,x,y);view.draw(Canvas(bitmap))
        event(view,MotionEvent.ACTION_UP,x,y)
        assertEquals(listOf("q"),committed)
        view.updateState(view.preferences.copy(theme=KeyboardTheme.DARK),view.policy,true,true)
        view.draw(Canvas(bitmap))
        bitmap.recycle()
    }
    @Test fun tapCommitsExactlyOnceAndCancelDoesNotCommit() {
        val view=create();val keys=mutableListOf<String>();view.onKey={keys.add(it)}
        val (x,y)=center(view,"q")
        event(view,MotionEvent.ACTION_DOWN,x,y);assertTrue(keys.isEmpty())
        event(view,MotionEvent.ACTION_UP,x,y);assertEquals(listOf("q"),keys)
        event(view,MotionEvent.ACTION_DOWN,x,y);event(view,MotionEvent.ACTION_CANCEL,x,y)
        assertEquals(listOf("q"),keys)
    }
    @Test fun spaceLongPressEntersCursorModeWithoutInsertingSpace() {
        val view=create();val keys=mutableListOf<String>();view.onKey={keys.add(it)}
        val (x,y)=center(view,"Dấu cách. Giữ để di chuyển con trỏ")
        event(view,MotionEvent.ACTION_DOWN,x,y)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(430))
        event(view,MotionEvent.ACTION_MOVE,x+60,y);event(view,MotionEvent.ACTION_UP,x+60,y)
        assertTrue(keys.contains("CURSOR_START"));assertTrue(keys.any { it.startsWith("CURSOR:") });assertFalse(keys.contains("SPACE"))
    }
    @Test fun slidingOnSpaceEntersTrackpadImmediatelyAndEndsOnRelease() {
        val view=create();val keys=mutableListOf<String>();view.onKey={keys.add(it)}
        val (x,y)=center(view,"Dấu cách. Giữ để di chuyển con trỏ")
        event(view,MotionEvent.ACTION_DOWN,x,y)
        event(view,MotionEvent.ACTION_MOVE,x+40,y);event(view,MotionEvent.ACTION_MOVE,x+120,y)
        event(view,MotionEvent.ACTION_MOVE,x-60,y);event(view,MotionEvent.ACTION_UP,x-60,y)
        assertEquals("CURSOR_START",keys.first());assertEquals("CURSOR_END",keys.last());assertFalse(keys.contains("SPACE"))
        val moves=keys.filter { it.startsWith("CURSOR:") }.map { it.substringAfter(':').toInt() }
        assertTrue(moves.any { it>0 });assertTrue(moves.any { it<0 })
        keys.clear();event(view,MotionEvent.ACTION_DOWN,x,y);event(view,MotionEvent.ACTION_UP,x,y);assertEquals(listOf("SPACE"),keys)
    }
    @Test fun trackpadMovesBetweenLinesWhenDraggingUpAndDown() {
        val view=create();val keys=mutableListOf<String>();view.onKey={keys.add(it)}
        val (x,y)=center(view,"Dấu cách. Giữ để di chuyển con trỏ")
        event(view,MotionEvent.ACTION_DOWN,x,y)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(430))
        event(view,MotionEvent.ACTION_MOVE,x,y-60);event(view,MotionEvent.ACTION_MOVE,x,y-140)
        event(view,MotionEvent.ACTION_MOVE,x,y+40);event(view,MotionEvent.ACTION_UP,x,y+40)
        val lines=keys.filter { it.startsWith("CURSOR_V:") }.map { it.substringAfter(':').toInt() }
        assertTrue("up then down: $keys",lines.any { it<0 } && lines.any { it>0 })
        assertFalse(keys.contains("SPACE"));assertEquals("CURSOR_END",keys.last())
    }
    @Test fun spaceAfterASymbolReturnsToLettersButSpaceAloneStays() {
        val view=create();val keys=mutableListOf<String>();view.onKey={keys.add(it)}
        fun tap(label: String){ val (x,y)=center(view,label);event(view,MotionEvent.ACTION_DOWN,x,y);event(view,MotionEvent.ACTION_UP,x,y) }
        fun labels()=(0..100).mapNotNull { view.accessibilityNodeProvider.createAccessibilityNodeInfo(it)?.text?.toString() }
        tap("123");assertTrue("numbers shown","1" in labels())
        tap("Dấu cách. Giữ để di chuyển con trỏ");assertTrue("space alone keeps numbers","1" in labels())
        tap("?");tap("Dấu cách. Giữ để di chuyển con trỏ")
        assertFalse("back to letters","1" in labels());assertTrue("q" in labels() || "Q" in labels())
        assertEquals(listOf("SPACE","?","SPACE"),keys)
    }
    @Test fun holdDeleteRepeatsAndStopsAfterRelease() {
        val view=create();val keys=mutableListOf<String>();view.onKey={keys.add(it)}
        val (x,y)=center(view,"Xóa")
        event(view,MotionEvent.ACTION_DOWN,x,y)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))
        event(view,MotionEvent.ACTION_UP,x,y)
        val count=keys.count { it=="DELETE" };assertTrue(count>=3)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300))
        assertEquals(count,keys.count { it=="DELETE" })
    }
    @Test fun passwordLongPressNeverShowsAlternateGlyph() {
        val view=create();view.updateState(KeyboardPreferences(),EditorPolicy(0x81),false,false)
        val keys=mutableListOf<String>();view.onKey={keys.add(it)}
        val (x,y)=center(view,"a")
        event(view,MotionEvent.ACTION_DOWN,x,y)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))
        event(view,MotionEvent.ACTION_UP,x,y)
        assertEquals(listOf("a"),keys)
    }
    @Test fun overlappingThumbsKeepDownOrderWhenReleasedInReverse() {
        val view=create();val keys=mutableListOf<String>();view.onKey={keys.add(it)}
        val (qx,qy)=center(view,"q");val (wx,wy)=center(view,"w")
        event(view,MotionEvent.ACTION_DOWN,qx,qy)
        fun multi(action: Int) {
            val props=arrayOf(MotionEvent.PointerProperties().apply { id=0;toolType=MotionEvent.TOOL_TYPE_FINGER },MotionEvent.PointerProperties().apply { id=1;toolType=MotionEvent.TOOL_TYPE_FINGER })
            val coords=arrayOf(MotionEvent.PointerCoords().apply { x=qx;y=qy;pressure=1f;size=1f },MotionEvent.PointerCoords().apply { x=wx;y=wy;pressure=1f;size=1f })
            val e=MotionEvent.obtain(1,2,action,2,props,coords,0,0,1f,1f,0,0,0,0);view.onTouchEvent(e);e.recycle()
        }
        multi(MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT))
        multi(MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT))
        event(view,MotionEvent.ACTION_UP,qx,qy)
        assertEquals(listOf("q","w"),keys)
    }
    @Test fun renderBothThemesAndOneHandFromRealView() {
        val view=create()
        val dir=File("build/test-screenshots").apply { mkdirs() }
        for((name,p) in listOf("keyboard-light" to KeyboardPreferences(theme=KeyboardTheme.LIGHT),"keyboard-dark" to KeyboardPreferences(theme=KeyboardTheme.DARK),"keyboard-one-hand" to KeyboardPreferences(oneHand=OneHand.RIGHT))) {
            view.updateState(p,EditorPolicy(1),false,false)
            val bitmap=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            File(dir,"$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) }
            assertTrue(bitmap.getPixel(0,0)!=0)
            bitmap.recycle()
        }
    }
    @Test @Config(qualifiers="w375dp-h812dp-xhdpi") fun smallPhoneKeysRemainInsideView() {
        val view=create(750)
        val provider=view.accessibilityNodeProvider
        for(i in 0 until 35) {
            val node=provider.createAccessibilityNodeInfo(i) ?: continue
            val bounds=android.graphics.Rect();node.getBoundsInScreen(bounds)
            assertTrue(bounds.left>=0);assertTrue(bounds.right<=view.width)
        }
    }
    @Test @Config(qualifiers="w873dp-h393dp-land-xhdpi") fun landscapeRendersAtCompactHeight() {
        val view=create(1746)
        val bitmap=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap));assertTrue(view.height<600)
        File("build/test-screenshots/keyboard-landscape.png").apply { parentFile?.mkdirs() }
            .outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) }
        bitmap.recycle()
    }
    @Test fun toolsSitInTheBottomRowBesideTheGlobeNeverAboveTheKeys() {
        val view=create();val keys=mutableListOf<String>();view.onKey={keys.add(it)}
        fun nodes()=(0..100).mapNotNull { view.accessibilityNodeProvider.createAccessibilityNodeInfo(it)?.let { n -> (n.text?.toString() ?: "") to android.graphics.Rect().also { r -> n.getBoundsInScreen(r) } } }
        for(strip in listOf(false,true)) {
            view.updateState(KeyboardPreferences(options=dev.luma.keyboard.settings.TypingOptions(suggestionStrip=strip,clipboardEnabled=true)),EditorPolicy(1),false,false)
            if(strip)view.setCandidates(listOf("là","và","có"))
            val all=nodes();val globe=all.first { it.first=="Đổi ngôn ngữ" }.second;val q=all.first { it.first=="q" || it.first=="Q" }.second
            for(label in listOf("Dịch văn bản","Bảng nhớ tạm","Nhập bằng giọng nói")) {
                val b=all.first { it.first==label }.second
                assertEquals(label,globe.centerY(),b.centerY());assertTrue("$label below the keys",b.top>q.bottom)
            }
            assertFalse(all.any { it.first.startsWith("Công cụ") })
        }
        val (tx,ty)=center(view,"Dịch văn bản");event(view,MotionEvent.ACTION_DOWN,tx,ty);event(view,MotionEvent.ACTION_UP,tx,ty)
        assertEquals(listOf("TRANSLATE"),keys)
        // User report: 文A could not be hidden. The switch removes it; the other tools stay.
        view.updateState(KeyboardPreferences(options=dev.luma.keyboard.settings.TypingOptions(clipboardEnabled=true,translateKey=false)),EditorPolicy(1),false,false)
        val hidden=nodes().map { it.first }
        assertFalse(hidden.contains("Dịch văn bản"));assertTrue(hidden.contains("Bảng nhớ tạm"));assertTrue(hidden.contains("Đổi ngôn ngữ"))
    }
    @Test fun hanziHandwritingIsOnlyAvailableInChineseTextFields() {
        val view=create()
        fun labels()=(0..100).mapNotNull { view.accessibilityNodeProvider.createAccessibilityNodeInfo(it)?.text?.toString() }
        for(language in dev.luma.keyboard.engine.InputLanguage.entries) {
            view.updateState(KeyboardPreferences(language=language,options=dev.luma.keyboard.settings.TypingOptions(suggestionStrip=false)),EditorPolicy(1),false,false)
            if(labels().any { it.startsWith("Công cụ:") }) { val (x,y)=center(view,"Công cụ: dịch, bảng nhớ tạm, giọng nói");event(view,MotionEvent.ACTION_DOWN,x,y);event(view,MotionEvent.ACTION_UP,x,y) }
            assertEquals(language.name,language==dev.luma.keyboard.engine.InputLanguage.CHINESE_PINYIN,"Viết tay chữ Hán" in labels())
        }
        view.updateState(KeyboardPreferences(language=dev.luma.keyboard.engine.InputLanguage.CHINESE_PINYIN),EditorPolicy(0x81),false,false)
        assertFalse("Viết tay chữ Hán" in labels())
    }
    @Test @Config(qualifiers="w873dp-h393dp-land-xhdpi") fun landscapeCentersBothOneHandPreferencesAndKeepsAllKeysInside() {
        val view=create(1746)
        for(side in OneHand.entries) {
            view.updateState(KeyboardPreferences(oneHand=side),EditorPolicy(1),false,false)
            view.measure(View.MeasureSpec.makeMeasureSpec(1746,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(786,View.MeasureSpec.AT_MOST))
            view.layout(0,0,view.measuredWidth,view.measuredHeight)
            assertTrue("Leave space for the editor",view.height<=420)
            val nodes=(0..100).mapNotNull { view.accessibilityNodeProvider.createAccessibilityNodeInfo(it)?.let { n -> (n.text?.toString() ?: "") to android.graphics.Rect().also { n.getBoundsInScreen(it) } } }
            val bounds=nodes.map { it.second }
            assertTrue(bounds.all { it.left>=0 && it.right<=view.width && it.top>=0 && it.bottom<=view.height })
            val board=nodes.filter { it.first.length==1 }.map { it.second }
            val left=board.minOf { it.left };val right=board.maxOf { it.right }
            assertTrue("Centered in landscape",kotlin.math.abs(left-(view.width-right))<=2)
            assertTrue("iPhone-style side margins",left>view.width*.08f)
            val globe=nodes.first { it.first=="Đổi ngôn ngữ" }.second;val space=nodes.first { it.first.startsWith("dấu cách") || it.first=="Dấu cách. Giữ để di chuyển con trỏ" }.second
            assertTrue("Globe sits in the left margin, level with the space row",kotlin.math.abs(globe.centerY()-space.centerY())<=2 && globe.right<=left)
        }
    }
    @Test fun glideProducesOneStrokeWithoutCommittingCrossedLettersAndPasswordRejectsIt() {
        val view=create();val keys=mutableListOf<String>();val strokes=mutableListOf<List<dev.luma.keyboard.engine.StrokePoint>>()
        view.onKey={keys.add(it)};view.onGlide={strokes.add(it)}
        fun gesture() {
            val (hx,hy)=center(view,"h");val (ex,ey)=center(view,"e");val (lx,ly)=center(view,"l");val (ox,oy)=center(view,"o")
            event(view,MotionEvent.ACTION_DOWN,hx,hy)
            event(view,MotionEvent.ACTION_MOVE,ex,ey);event(view,MotionEvent.ACTION_MOVE,lx,ly);event(view,MotionEvent.ACTION_MOVE,ox,oy)
            event(view,MotionEvent.ACTION_UP,ox,oy)
        }
        gesture();assertEquals(1,strokes.size);assertTrue(keys.isEmpty())
        view.updateState(KeyboardPreferences(),EditorPolicy(0x81),false,false)
        gesture();assertEquals(1,strokes.size)
    }
    @Test fun numberPageResizesWhenCandidateStripDisappearsAndNewEditorStartsWithLetters() {
        val view=create();val originalHeight=view.height
        val (x,y)=center(view,"123");event(view,MotionEvent.ACTION_DOWN,x,y);event(view,MotionEvent.ACTION_UP,x,y)
        assertTrue(view.isLayoutRequested)
        view.measure(View.MeasureSpec.makeMeasureSpec(786,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(1000,View.MeasureSpec.AT_MOST))
        view.layout(0,0,view.measuredWidth,view.measuredHeight)
        assertTrue(view.height<originalHeight)
        val emitted=mutableListOf<String>();view.onKey={emitted.add(it)}
        val (sixX,sixY)=center(view,"6");event(view,MotionEvent.ACTION_DOWN,sixX,sixY);event(view,MotionEvent.ACTION_UP,sixX,sixY)
        assertEquals(listOf("6"),emitted)
        view.resetTouchState();assertEquals(dev.luma.keyboard.ui.LayoutMode.LETTERS,view.mode)
    }
    @Test fun emojiSearchHasLargeTopTargetKeepsQueryOutOfEditorAndClosesToGrid() {
        val view=create();view.repository=dev.luma.keyboard.emoji.EmojiRepository.load(RuntimeEnvironment.getApplication())
        view.setCandidates(listOf("stale suggestion"))
        val emitted=mutableListOf<String>();view.onKey={emitted.add(it)}
        fun tap(label: String) { val (x,y)=center(view,label);event(view,MotionEvent.ACTION_DOWN,x,y);event(view,MotionEvent.ACTION_UP,x,y) }
        fun layout() { view.measure(View.MeasureSpec.makeMeasureSpec(786,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(1400,View.MeasureSpec.AT_MOST));view.layout(0,0,view.measuredWidth,view.measuredHeight) }
        tap("Emoji");layout();tap("Tìm emoji");layout()
        val labels=(0..100).mapNotNull { view.accessibilityNodeProvider.createAccessibilityNodeInfo(it)?.text?.toString() }
        assertFalse(labels.contains("stale suggestion"));assertFalse(labels.contains("Đổi ngôn ngữ"))
        for(c in "heart")tap(c.toString())
        assertEquals(listOf("FINISH"),emitted)
        tap("❤️");assertEquals("EMOJI:❤️",emitted.last())
        tap("Đóng tìm emoji");layout();assertEquals(dev.luma.keyboard.ui.LayoutMode.EMOJI,view.mode)
        val (_,y)=center(view,"Tìm emoji");assertTrue(y<100)
        tap("ABC");assertEquals(dev.luma.keyboard.ui.LayoutMode.LETTERS,view.mode)
    }
    @Test fun emojiSearchUnderstandsTelexKeysAndKeepsQueryAfterPick() {
        val view=create();view.repository=dev.luma.keyboard.emoji.EmojiRepository.load(RuntimeEnvironment.getApplication())
        val emitted=mutableListOf<String>();view.onKey={emitted.add(it)}
        fun tap(label: String) { val (x,y)=center(view,label);event(view,MotionEvent.ACTION_DOWN,x,y);event(view,MotionEvent.ACTION_UP,x,y) }
        fun layout() { view.measure(View.MeasureSpec.makeMeasureSpec(786,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(1400,View.MeasureSpec.AT_MOST));view.layout(0,0,view.measuredWidth,view.measuredHeight) }
        fun results()=(0..100).mapNotNull { view.accessibilityNodeProvider.createAccessibilityNodeInfo(it) }.filter { it.text?.toString()?.firstOrNull()?.isLetter()==false && it.text.length<=8 }.map { it.text.toString() }
        tap("Emoji");layout();tap("Tìm emoji");layout()
        for(c in "khocs")tap(c.toString())
        assertEquals("😭",results().first())
        tap("😭");tap("😭")
        assertEquals(listOf("EMOJI:😭","EMOJI:😭"),emitted.filter { it.startsWith("EMOJI:") })
        assertEquals("😭",results().first())
    }
    @Test fun emojiCategoryTabsSwitchContentAndHorizontalDragDoesNotInsertText() {
        val view=create();val out=mutableListOf<String>();view.onKey=out::add
        val entries=listOf(1 to "😀",2 to "👋",4 to "🐵",5 to "🍇",6 to "🌍",7 to "🎃",8 to "👓",9 to "🏧",10 to "🏁")
        view.repository=dev.luma.keyboard.emoji.EmojiRepository(entries.map {dev.luma.keyboard.emoji.EmojiEntry(it.second,it.first,"")})
        fun layout(){view.measure(View.MeasureSpec.makeMeasureSpec(786,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(1300,View.MeasureSpec.AT_MOST));view.layout(0,0,view.measuredWidth,view.measuredHeight)}
        fun tap(label: String){val(x,y)=center(view,label);event(view,MotionEvent.ACTION_DOWN,x,y);event(view,MotionEvent.ACTION_UP,x,y)}
        tap("Emoji");layout();assertEquals(listOf("FINISH"),out)
        tap("Động vật và thiên nhiên")
        assertNotNull(center(view,"🐵"))
        val (x,y)=center(view,"Đồ ăn")
        event(view,MotionEvent.ACTION_DOWN,x,y)
        for(delta in 10..280 step 10)event(view,MotionEvent.ACTION_MOVE,x-delta,y)
        event(view,MotionEvent.ACTION_UP,x-280,y)
        assertEquals(listOf("FINISH"),out)
        val provider=view.accessibilityNodeProvider
        for((id,glyph)in entries) {
            val label=view.repository!!.groups[id]
            val index=(0..100).first {provider.createAccessibilityNodeInfo(it)?.text?.toString()==label}
            assertTrue(provider.performAction(index,android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK,null))
            assertTrue(provider.createAccessibilityNodeInfo(index)!!.isSelected)
            assertNotNull(center(view,glyph))
        }
        tap("Gần đây")
        val bitmap=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888);view.draw(Canvas(bitmap));bitmap.recycle()
        assertEquals(listOf("FINISH"),out)
        tap("ABC");assertEquals(dev.luma.keyboard.ui.LayoutMode.LETTERS,view.mode)
    }
    @Test fun optionalNumberRowAndDedicatedPunctuationRespectPasswordPolicy() {
        val p=KeyboardPreferences(options=dev.luma.keyboard.settings.TypingOptions(numberRow=true,commaKey=true,periodKey=true,emojiKey=false))
        val normal=dev.luma.keyboard.ui.KeyboardLayout.rows(dev.luma.keyboard.ui.LayoutMode.LETTERS,EditorPolicy(1),p.language,p)
        assertEquals("1234567890",normal[0].joinToString(""){it.value});assertTrue(normal.last().any{it.value==","});assertFalse(normal.last().any{it.value=="EMOJI"})
        val password=dev.luma.keyboard.ui.KeyboardLayout.rows(dev.luma.keyboard.ui.LayoutMode.LETTERS,EditorPolicy(0x81),p.language,p)
        assertEquals("qwertyuiop",password[0].joinToString(""){it.value})
        val enabled=p.copy(options=p.options.copy(passwordNumberRow=true))
        assertEquals("1234567890",dev.luma.keyboard.ui.KeyboardLayout.rows(dev.luma.keyboard.ui.LayoutMode.LETTERS,EditorPolicy(0x81),enabled.language,enabled)[0].joinToString(""){it.value})
    }
    @Test fun flickSymbolCommitsOneSymbolAndDoesNotStartGlide() {
        val view=create();view.updateState(KeyboardPreferences(options=dev.luma.keyboard.settings.TypingOptions(flickSymbols=true)),EditorPolicy(1),false,false)
        val emitted=mutableListOf<String>();view.onKey={emitted.add(it)};var glides=0;view.onGlide={glides++}
        val (x,y)=center(view,"q");event(view,MotionEvent.ACTION_DOWN,x,y)
        for(delta in 2..80 step 2)event(view,MotionEvent.ACTION_MOVE,x,y+delta)
        event(view,MotionEvent.ACTION_UP,x,y+80)
        assertEquals(listOf("LITERAL:1"),emitted);assertEquals(0,glides)
    }
    @Test fun candidatePagerUpdateKeepsHeldLetterHighlightedAndCommitsOriginalKey() {
        val view=create();val events=ArrayList<String>();view.onKey=events::add
        view.setCandidates(listOf("one","two","three"))
        val (x,y)=center(view,"q");event(view,MotionEvent.ACTION_DOWN,x,y)
        view.setCandidates(listOf("a","b","c","d"))
        val bitmap=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888);view.draw(Canvas(bitmap))
        assertEquals(android.graphics.Color.rgb(184,190,200),bitmap.getPixel((x-10).toInt(),(y+18).toInt()))
        event(view,MotionEvent.ACTION_UP,x,y);assertEquals(listOf("q"),events)
    }

    @Test fun adaptiveTouchIsSeparateFromSuggestionsAndNeverChangesProtectedFieldsOrCenters() {
        val view=create();val out=ArrayList<String>();view.onKey=out::add
        val priors=mapOf('e' to .999,'r' to .001)
        fun atBoundary(policy: EditorPolicy,enabled: Boolean=true): String {
            out.clear();view.resetTouchState()
            view.updateState(KeyboardPreferences(options=dev.luma.keyboard.settings.TypingOptions(smartTouch=enabled,suggestWords=false,suggestionStrip=false)),policy,false,false)
            view.measure(View.MeasureSpec.makeMeasureSpec(786,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(1200,View.MeasureSpec.AT_MOST));view.layout(0,0,view.measuredWidth,view.measuredHeight)
            view.setTouchPriors(priors)
            val (ex,ey)=center(view,"e");val (rx,_)=center(view,"r");val x=(ex+rx)/2+(rx-ex)*.035f
            event(view,MotionEvent.ACTION_DOWN,x,ey);event(view,MotionEvent.ACTION_UP,x,ey)
            return out.single()
        }
        assertEquals("e",atBoundary(EditorPolicy(1)))
        assertEquals("r",atBoundary(EditorPolicy(1),false))
        for(policy in listOf(EditorPolicy(0x81),EditorPolicy(0x21),EditorPolicy(0x11),EditorPolicy(1,0x1000000)))assertEquals("r",atBoundary(policy))
        atBoundary(EditorPolicy(1));out.clear();val (x,y)=center(view,"r")
        event(view,MotionEvent.ACTION_DOWN,x,y);event(view,MotionEvent.ACTION_UP,x,y);assertEquals(listOf("r"),out)
    }
    @Test fun downwardSymbolFlickUsesPhysicalKeyEvenWhenTapWouldDecodeNeighbor() {
        val view=create();val out=ArrayList<String>();view.onKey=out::add
        view.updateState(KeyboardPreferences(options=dev.luma.keyboard.settings.TypingOptions(flickSymbols=true,smartTouch=true)),EditorPolicy(1),false,false)
        view.setTouchPriors(mapOf('q' to .001,'w' to .999))
        val (qx,y)=center(view,"q");val (wx,_)=center(view,"w");val x=(qx+wx)/2-(wx-qx)*.035f
        event(view,MotionEvent.ACTION_DOWN,x,y)
        for(d in 2..80 step 2)event(view,MotionEvent.ACTION_MOVE,x,y+d)
        event(view,MotionEvent.ACTION_UP,x,y+80)
        assertEquals(listOf("LITERAL:1"),out)
    }

}
