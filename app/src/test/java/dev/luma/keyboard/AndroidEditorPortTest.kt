package dev.luma.keyboard

import android.app.Activity
import android.text.InputType
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import dev.luma.keyboard.engine.*
import dev.luma.keyboard.ime.AndroidEditorPort
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class AndroidEditorPortTest {
    private fun runWithEditor(type: Int=InputType.TYPE_CLASS_TEXT,options: Int=0,test: (EditText,InputSession,AndroidEditorPort)->Unit) {
        val controller=Robolectric.buildActivity(Activity::class.java).setup()
        try {
            val activity=controller.get()
            val edit=EditText(activity).apply { inputType=type;imeOptions=options }
            activity.setContentView(edit);edit.requestFocus()
            val info=EditorInfo();val connection=edit.onCreateInputConnection(info)
            val port=AndroidEditorPort({connection},{info},{key -> edit.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN,key));edit.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP,key)) },{connection?.commitText(it.toString(),1)})
            val session=InputSession(port).apply { autoCap=false;reset(EditorPolicy(type,options)) }
            test(edit,session,port)
        } finally { controller.pause().stop().destroy() }
    }
    @Test fun actualEditTextComposingRegionReplacesInsteadOfDuplicating() = runWithEditor { edit,s,_ ->
        "tieengs".forEach { s.type(it.toString()) };assertEquals("tiếng",edit.text.toString())
        s.delete();assertEquals("tiêng",edit.text.toString())
        s.type("s");s.type(" ");assertEquals("tiếng ",edit.text.toString())
    }
    @Test fun smsEditTextWithColorOsFlagsSupportsMarksAndReediting() = runWithEditor(0xac041,0x44000004) { edit,s,_ ->
        "tieengs vieetj ".forEach {s.type(it.toString())}
        assertEquals("tiếng việt ",edit.text.toString())
        "vieef ".forEach {s.type(it.toString())};s.delete();s.type("s")
        assertEquals("tiếng việt viế",edit.text.toString())
    }
    @Test fun selectionAndInsertionKeepCommittedVietnameseIntact() = runWithEditor { edit,s,_ ->
        edit.setText("hòa bình");edit.setSelection(1);s.selectionChanged()
        s.type("x");s.finish();assertEquals("hxòa bình",edit.text.toString())
        edit.setSelection(1,2);s.selectionChanged();s.delete();assertEquals("hòa bình",edit.text.toString())
    }
    @Test fun graphemeDeleteRemovesWholeEmojiFamilyAndFlag() = runWithEditor { edit,_,p ->
        for(emoji in listOf("😀","👍🏽","👨‍👩‍👧‍👦","🇻🇳","a\u0301")) {
            edit.setText("x$emoji");edit.setSelection(edit.length());p.deletePrevious()
            assertEquals(emoji,"x",edit.text.toString())
        }
    }
    @Test fun passwordNeverTransformsOrComposes() = runWithEditor(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD) { edit,s,_ ->
        "passwoord123".forEach { s.type(it.toString()) };assertEquals("passwoord123",edit.text.toString())
        s.delete();assertEquals("passwoord12",edit.text.toString())
        assertTrue(s.composer.isEmpty)
    }
    @Test fun multilineEditorInsertsNewline() = runWithEditor(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE) { edit,s,_ ->
        s.enter();assertEquals("\n",edit.text.toString())
    }
    @Test fun editorBatchEndsAfterFailureAndDoesNotRetainTheConnection() {
        val calls=ArrayList<String>()
        fun connection(name: String)=object: android.view.inputmethod.BaseInputConnection(android.view.View(org.robolectric.RuntimeEnvironment.getApplication()),true){
            override fun beginBatchEdit(): Boolean {calls.add("begin-$name");return true}
            override fun endBatchEdit(): Boolean {calls.add("end-$name");return true}
            override fun commitText(text: CharSequence?,newCursorPosition: Int): Boolean {calls.add("commit-$name");return true}
        }
        var active=connection("first")
        val port=AndroidEditorPort({active},{EditorInfo().apply {inputType=1}},{},{})
        assertThrows(IllegalStateException::class.java){port.batchEdit {port.commit("x");error("fixture")}}
        active=connection("second");port.batchEdit {port.commit("y")}
        assertEquals(listOf("begin-first","commit-first","end-first","begin-second","commit-second","end-second"),calls)
    }

    @Test @Config(sdk=[26,35]) fun removedSpaceAllowsToneChangeWithoutDuplicateWordOrLostSuffix() = runWithEditor {edit,s,_ ->
        "vieef".forEach {s.type(it.toString())};s.type(" ");s.delete();s.type("s");s.finish()
        assertEquals("viế",edit.text.toString())
        edit.setText("đầu viề cuối");edit.setSelection(7);s.selectionChanged();s.type("s");s.finish()
        assertEquals("đầu viế cuối",edit.text.toString())
    }
    @Test @Config(sdk=[26,35]) fun vniCanReopenAndReplaceToneAndOrdinaryDeleteStillRemovesCharacter() = runWithEditor {edit,s,_ ->
        s.language=InputLanguage.VNI
        "vie62".forEach {s.type(it.toString())};s.type(" ");s.delete();s.type("1");s.finish()
        assertEquals("viế",edit.text.toString())
        edit.setText("viề ");edit.setSelection(edit.length());s.selectionChanged();s.delete();s.delete()
        assertEquals("vi",edit.text.toString())
    }
    @Test fun unicodeCombiningWordRestoresAndSelectedTextIsNeverRecomposed() = runWithEditor {edit,s,p ->
        val word=java.text.Normalizer.normalize("viề",java.text.Normalizer.Form.NFD)
        edit.setText(word+" ");edit.setSelection(edit.length());s.selectionChanged();s.delete();s.type("s");s.finish()
        assertEquals("viế",edit.text.toString())
        edit.setText("viề cuối");edit.setSelection(0,3)
        assertFalse(p.recomposeBefore("viề"));assertEquals("viề cuối",edit.text.toString())
    }
    @Test fun recomposeRejectsMismatchedSuffixAndUnknownOffsets() = runWithEditor {edit,_,p ->
        edit.setText("viề");edit.setSelection(edit.length());assertFalse(p.recomposeBefore("khác"));assertEquals("viề",edit.text.toString())
        var calls=0
        val connection=object: android.view.inputmethod.BaseInputConnection(edit,true) {
            override fun getSurroundingText(beforeLength: Int,afterLength: Int,flags: Int)=android.view.inputmethod.SurroundingText("viề",3,3,-1)
            override fun getExtractedText(request: android.view.inputmethod.ExtractedTextRequest?,flags: Int): android.view.inputmethod.ExtractedText?=null
            override fun setComposingRegion(start: Int,end: Int): Boolean {calls++;return true}
        }
        val unknown=AndroidEditorPort({connection},{EditorInfo().apply {inputType=1}},{},{})
        assertFalse(unknown.recomposeBefore("viề"));assertEquals(0,calls)
    }

    @Test fun inlineUrlsAndWhitespaceDoNotReopenEarlierWords() = runWithEditor {edit,s,_ ->
        for(text in listOf("https://example.com ","user@example.com ","viề. ")) {
            edit.setText(text);edit.setSelection(edit.length());s.selectionChanged();s.delete();s.type("s");s.finish()
            assertEquals(text.dropLast(1)+"s",edit.text.toString())
        }
    }

}
