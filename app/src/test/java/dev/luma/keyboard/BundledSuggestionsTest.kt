package dev.luma.keyboard

import dev.luma.keyboard.engine.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class BundledSuggestionsTest {
    @Test fun actualBundledEnglishDictionaryCorrectsCommonTypoWithoutDuplicatingComposition() {
        val words=RuntimeEnvironment.getApplication().assets.open("glide/en.tsv").bufferedReader().useLines { lines -> lines.take(20000).mapNotNull { line -> val p=line.split('\t');p.getOrNull(1)?.toFloatOrNull()?.let { LexiconWord(p[0],it) } }.toList() }
        val engine=WordSuggestions(words)
        assertEquals("Hello",engine.advise("Helo",emptyList()).correction)
        assertFalse(engine.advise("hello",emptyList()).misspelled)
        assertTrue(engine.advise("hel",emptyList()).words.any { it.startsWith("hel") && it.length>3 })
    }
}
