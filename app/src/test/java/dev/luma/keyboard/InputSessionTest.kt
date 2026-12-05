package dev.luma.keyboard

import dev.luma.keyboard.engine.*
import org.junit.Assert.*
import org.junit.Test

class InputSessionTest {
    private class FakePort : EditorPort {
        var text = ""; var composing = ""; var cursor = 0; var reads = 0
        override fun commit(text: String): Boolean { this.text = this.text.substring(0,cursor) + text + this.text.substring(cursor); cursor += text.length; return true }
        override fun compose(text: String): Boolean { composing = text; return true }
        override fun finish() { if (composing.isNotEmpty()) { val old = composing; composing = ""; commit(old) } }
        override fun beforeCursor(max: Int): String { reads++; return text.take(cursor).takeLast(max) }
        override fun deletePrevious() { if (cursor > 0) { text = text.removeRange(cursor - 1, cursor); cursor-- } }
        override fun moveCursor(direction: Int) { cursor = (cursor + direction).coerceIn(0, text.length) }
        override fun enter() { commit("\n") }
        override fun capsMode() = text.isEmpty() || text.endsWith(". ")
        override fun replaceBefore(expected: String,replacement: String): Boolean {
            if(!text.take(cursor).endsWith(expected))return false
            text=text.removeRange(cursor-expected.length,cursor);cursor-=expected.length;commit(replacement);return true
        }
    }
    @Test fun incrementalCompositionIsNotAppendedTwice() {
        val p = FakePort(); val s = InputSession(p); s.autoCap = false; s.reset(EditorPolicy(1))
        "tieengs".forEach { s.type(it.toString()) }; assertEquals("tiếng", p.composing)
        s.type(" "); assertEquals("tiếng ", p.text); assertEquals("", p.composing)
    }
    @Test fun passwordAllVariantsRemainLiteralAndNeverReadContext() {
        for (type in listOf(0x81, 0x91, 0xe1, 0x12)) {
            val p = FakePort(); val s = InputSession(p); s.reset(EditorPolicy(type))
            "passwoord123  ".forEach { s.type(it.toString(), 100) }
            assertEquals("passwoord123  ", p.text); assertEquals(0, p.reads); assertEquals("", p.composing)
        }
    }
    @Test fun movingToMiddleDoesNotRewriteCommittedWord() {
        val p = FakePort(); val s = InputSession(p); s.autoCap = false; s.reset(EditorPolicy(1))
        "hoaf".forEach { s.type(it.toString()) }; s.type(" ")
        repeat(3) { s.move(-1) }; s.type("x"); s.finish()
        assertEquals("hxòa ", p.text)
    }
    @Test fun doubleSpaceIsTimedAndRestrictedToProse() {
        val p = FakePort(); val s = InputSession(p); s.autoCap = false; s.reset(EditorPolicy(1))
        s.type("a"); s.type(" ", 1000); s.type(" ", 1200); assertEquals("a. ", p.text)
        val email = FakePort(); val e = InputSession(email); e.reset(EditorPolicy(0x21))
        e.type("a"); e.type(" ", 1000); e.type(" ", 1200); assertEquals("a  ", email.text)
    }
    @Test fun switchingFieldDiscardsPrivateCompositionState() {
        val p = FakePort(); val s = InputSession(p); s.type("a"); s.reset(EditorPolicy(0x81))
        assertTrue(s.composer.isEmpty); assertEquals("", s.compositionText)
    }
    @Test fun policiesRespectEmailUrlNumericAndIncognito() {
        assertFalse(EditorPolicy(0x21).compose); assertFalse(EditorPolicy(0xd1).compose)
        assertFalse(EditorPolicy(0x11).smartTyping); assertFalse(EditorPolicy(0x80001).smartTyping)
        assertTrue(EditorPolicy(0x2002).decimal); assertTrue(EditorPolicy(0x1002).signed)
        assertTrue(EditorPolicy(3).phone); assertTrue(EditorPolicy(1,0x1000000).noLearning)
        assertEquals("search", EditorPolicy(1,3).actionLabel)
        assertEquals("return", EditorPolicy(0x20001,0x40000003).actionLabel)
    }
    @Test fun shortMessageWithNoSuggestionsStillComposesTelexAndVni() {
        // Actual ColorOS SMS metadata, including NO_SUGGESTIONS and NO_ENTER_ACTION.
        val policy=EditorPolicy(0xac041,0x44000004)
        assertTrue(policy.compose);assertFalse(policy.smartTyping)
        for((language,raw)in listOf(InputLanguage.TELEX to "tieengs vieetj ",InputLanguage.VNI to "tie6ng1 vie6t5 ")) {
            val port=FakePort();val session=InputSession(port)
            session.language=language;session.autoCap=false;session.reset(policy)
            raw.forEach {session.type(it.toString())}
            assertEquals(language.name,"tiếng việt ",port.text)
            assertEquals("",port.composing)
        }
    }
    @Test fun privateShortMessageAllowsDiacriticsWithoutReadingContext() {
        val port=FakePort();val session=InputSession(port)
        session.autoCap=false;session.reset(EditorPolicy(0xac041,0x45000004))
        assertTrue(session.policy.compose);assertTrue(session.policy.noLearning)
        "yeue ".forEach {session.type(it.toString())}
        assertEquals("yêu ",port.text);assertEquals(0,port.reads)
        for(type in listOf(0x81,0x91,0xe1,0x21,0xd1,0x11))assertFalse(EditorPolicy(type,0x44000004).compose)
    }
    @Test fun candidateReplacementThenDeleteRemovesOnlyTheUnacceptedWord() {
        val p=FakePort();val s=InputSession(p);s.autoCap=false;s.reset(EditorPolicy(1))
        s.insertLiteral("before ");s.offerWord("hello");s.offerWord("help")
        assertEquals("help",p.composing);s.delete()
        assertEquals("",p.composing);assertEquals("before ",p.text)
        s.offerWord("hello");s.type(" ");s.delete()
        assertEquals("before hello",p.text)
    }
    @Test fun punctuationSpaceIsOptionalAndDoesNotDuplicateExplicitSpaceOrApplyInEmail() {
        val p=FakePort();val s=InputSession(p);s.autoCap=false;s.autoSpacePunctuation=true;s.reset(EditorPolicy(1))
        s.type("a");s.type(",");s.type(" ");s.type("b");s.type("!");s.type("!")
        assertEquals("a, b!! ",p.text)
        val email=FakePort();val e=InputSession(email);e.autoSpacePunctuation=true;e.reset(EditorPolicy(0x21))
        e.type("a");e.type(".");assertEquals("a.",email.text)
    }
    @Test fun disablingDeleteWordRemovesOneLetterFromOfferedWord() {
        val p=FakePort();val s=InputSession(p);s.reset(EditorPolicy(1));s.deleteOfferedWord=false
        s.offerWord("hello");s.delete();assertEquals("hell",p.composing)
        repeat(4){s.delete()};assertEquals("",p.composing)
    }
    @Test fun deleteImmediatelyAfterCorrectionRestoresOriginalWithoutChangingPreviousWord() {
        val p=FakePort();val s=InputSession(p);s.reset(EditorPolicy(1));s.insertLiteral("before ")
        s.offerWord("hello");s.type(" ");s.rememberCorrection("helo","hello");s.delete()
        assertEquals("before helo",p.text);s.delete();assertEquals("before hel",p.text)
        s.reset(EditorPolicy(1));s.rememberCorrection("bad","other");s.delete();assertEquals("before he",p.text)
    }
}
