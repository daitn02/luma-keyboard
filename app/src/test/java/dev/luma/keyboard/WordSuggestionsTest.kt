package dev.luma.keyboard

import dev.luma.keyboard.engine.*
import org.junit.Assert.*
import org.junit.Test

class WordSuggestionsTest {
    private val engine=WordSuggestions(listOf(LexiconWord("hello",5.5f),LexiconWord("help",5.8f),LexiconWord("world",5.5f),LexiconWord("fuck",5.6f),LexiconWord("chào",5.2f)))
    @Test fun realLexiconCompletionCorrectionAndCaseAreIndependentOfRawChoice() {
        val advice=engine.advise("Helo",emptyList())
        assertEquals("Hello",advice.correction);assertTrue(advice.misspelled);assertEquals("Helo",advice.words.first())
        assertTrue(engine.advise("hel",emptyList()).words.contains("hello"))
        assertFalse(engine.advise("hello",emptyList()).misspelled)
        assertEquals(1,WordSuggestions.distance("wrold","world",1))
    }
    @Test fun personalWordsAndShortcutsAreNotAutomaticallyLearned() {
        val p=listOf(PersonalWord("1","Luma","lm","en"))
        assertEquals("Luma",engine.advise("lm",p).correction)
        assertFalse(engine.advise("Luma",p).misspelled)
        assertTrue(engine.advise("Luma",emptyList()).misspelled)
    }
    @Test fun offensiveFilterAffectsSuggestionsButDoesNotRewriteTypedLiteral() {
        assertFalse(engine.advise("fuc",emptyList(),true).words.contains("fuck"))
        assertTrue(engine.advise("fuc",emptyList(),false).words.contains("fuck"))
        assertEquals("fuck",engine.advise("fuck",emptyList(),true).words.first())
    }
    @Test fun grammarRulesReturnPreciseOffsetsAndLeaveOtherSentencesAlone() {
        val text="Today he are here with the the team."
        val issues=GrammarRules.check(text,"en")
        assertEquals(2,issues.size)
        assertEquals("he are",text.substring(issues[0].offset,issues[0].offset+issues[0].length))
        assertEquals(listOf("he is"),issues[0].replacements)
        assertTrue(GrammarRules.check("We are here with the team.","en").isEmpty())
        assertTrue(GrammarRules.check("xinh xinh đều đều","vi").isEmpty())
    }
}
