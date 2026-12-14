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
    @Test fun telexPathsIncludeToneAndHookKeysLikeIphone() {
        assertEquals(setOf("bong","bongs"),GlideDecoder.keyPaths("bóng",true))
        assertEquals(setOf("nguoi","nguoiwf","nguwowif","nguowif"),GlideDecoder.keyPaths("người",true))
        assertEquals(setOf("duong","duongwf","duwowngf","duowngf"),GlideDecoder.keyPaths("đường",true))
        assertEquals(setOf("camon","camronw","camrown"),GlideDecoder.keyPaths("cảm ơn",true))
        assertEquals(setOf("bong"),GlideDecoder.keyPaths("bóng",false))
    }
    @Test fun swipingThroughTheToneKeyPicksTheTonedWordAndPlainSwipeStillWorks() {
        val keys=GlideDecoder.keyCenters(InputLanguage.TELEX)
        val lexicon=listOf(LexiconWord("bông",5.2f),LexiconWord("bóng",4.6f),LexiconWord("bọng",3f),LexiconWord("bong",3.5f),LexiconWord("người",6.5f),LexiconWord("nguôi",3f))
        val telex=GlideDecoder(InputLanguage.TELEX,lexicon)
        assertEquals("bóng",telex.decode("bongs".map { keys.getValue(it) }).first())
        assertEquals("bọng",telex.decode("bongj".map { keys.getValue(it) }).first())
        assertEquals("người",telex.decode("nguoiwf".map { keys.getValue(it) }).first())
        assertEquals("bông",telex.decode("bong".map { keys.getValue(it) }).first())
        // VNI keeps the plain behaviour: the tone key s is not part of a VNI swipe.
        assertNotEquals("bóng",GlideDecoder(InputLanguage.VNI,lexicon).decode("bongs".map { keys.getValue(it) }).firstOrNull())
    }
    @Test fun aPhraseIsSwipedInOneStrokeButDoesNotStealSingleWords() {
        val keys=GlideDecoder.keyCenters(InputLanguage.TELEX)
        val lexicon=listOf(LexiconWord("cảm",5f),LexiconWord("ơn",5.2f),LexiconWord("cam",4f),LexiconWord("xin",5f),LexiconWord("chào",5.5f),LexiconWord("ở",6f),LexiconWord("đâu",5.3f))
        val phrases=GlideDecoder.phrases(sequenceOf("# comment","cảm ơn","xin chào","ở đâu","không có trong từ điển","video"),lexicon)
        assertEquals(listOf("cảm ơn","xin chào","ở đâu"),phrases.map { it.text })
        assertEquals(5f,phrases.first().frequency)
        val decoder=GlideDecoder(InputLanguage.TELEX,lexicon,phrases)
        assertEquals("cảm ơn",decoder.decode("camon".map { keys.getValue(it) }).first())
        assertEquals("cảm ơn",decoder.decode("camrown".map { keys.getValue(it) }).first())
        assertEquals("xin chào",decoder.decode("xinchaof".map { keys.getValue(it) }).first())
        assertEquals("cảm",decoder.decode("camr".map { keys.getValue(it) }).first())
    }
}
