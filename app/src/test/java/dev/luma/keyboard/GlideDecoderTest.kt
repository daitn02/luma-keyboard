package dev.luma.keyboard

import dev.luma.keyboard.engine.*
import org.junit.Assert.*
import org.junit.Test

class GlideDecoderTest {
    @Test fun geometricPathRanksWholeWordsRatherThanCrossedLetters() {
        val keys=GlideDecoder.keyCenters(InputLanguage.ENGLISH)
        val decoder=GlideDecoder(InputLanguage.ENGLISH,listOf(LexiconWord("hello",5f),LexiconWord("help",5f),LexiconWord("world",5f),LexiconWord("hero",5f)))
        val path="helo".map { keys.getValue(it) }
        assertEquals("hello",decoder.decode(path).first())
        assertTrue(decoder.decode(listOf(StrokePoint(0f,0f))).isEmpty())
    }
    @Test fun vietnameseAccentsAreCandidatesFromLexicon() {
        val keys=GlideDecoder.keyCenters(InputLanguage.TELEX)
        val decoder=GlideDecoder(InputLanguage.TELEX,listOf(LexiconWord("chào",5.5f),LexiconWord("chao",3f),LexiconWord("chạy",4f)))
        assertEquals("chào",decoder.decode("chao".map { keys.getValue(it) }).first())
        assertEquals("duong",GlideDecoder.fold("đường"))
    }
}
