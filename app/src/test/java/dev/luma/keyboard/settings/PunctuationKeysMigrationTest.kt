package dev.luma.keyboard.settings

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class PunctuationKeysMigrationTest {
    @Test fun savedOptionsDropPunctuationKeysOnceThenRespectUserChoice() {
        val old=OptionsCodec.decode("""{"layoutVersion":3,"commaKey":false,"periodKey":true}""")
        assertFalse(old.commaKey);assertFalse(old.periodKey)
        val chosen=OptionsCodec.decode(OptionsCodec.encode(old.copy(periodKey=true)))
        assertTrue(chosen.periodKey)
        assertFalse(TypingOptions().commaKey);assertFalse(TypingOptions().periodKey)
    }
}
