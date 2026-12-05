package dev.luma.keyboard

import dev.luma.keyboard.engine.*
import org.junit.Assert.*
import org.junit.Test

class SmartPunctuationTest {
    private class Field: EditorPort {
        var text=""
        override fun commit(text: String): Boolean {this.text+=text;return true}
        override fun compose(text: String)=false
        override fun finish(){}
        override fun beforeCursor(max: Int)=text.takeLast(max)
        override fun deletePrevious(){text=text.dropLast(1)}
        override fun moveCursor(direction: Int){}
        override fun enter(){}
        override fun capsMode()=false
    }
    private fun type(keys: String,smart: Boolean=true,policy: EditorPolicy=EditorPolicy(1)): String {
        val f=Field();val s=InputSession(f);s.reset(policy);s.autoCap=false;s.smartPunctuation=smart;s.language=InputLanguage.ENGLISH
        keys.forEach {s.type(it.toString())};s.finish();return f.text
    }
    @Test fun quotesApostrophesAndDashes() {
        assertEquals("“hi”",type("\"hi\""))
        assertEquals("it’s",type("it's"))
        assertEquals("‘ok’",type("'ok'"))
        assertEquals("a—b",type("a--b"))
        assertEquals("well-known",type("well-known"))
    }
    @Test fun offOrNonProseFieldsStayLiteral() {
        assertEquals("\"hi\"",type("\"hi\"",smart=false))
        assertEquals("a--b",type("a--b",policy=EditorPolicy(0x80001)))   // NO_SUGGESTIONS: code/search style
        assertEquals("x'y",type("x'y",policy=EditorPolicy(0x21)))         // email
    }
}
