package dev.luma.keyboard.settings

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class PunctuationKeysMigrationTest {
    @Test fun savedOptionsMoveToPeriodOnlyOnceThenRespectUserChoice() {
        val old=OptionsCodec.decode("""{"layoutVersion":2,"commaKey":true,"periodKey":true}""")
        assertFalse(old.commaKey);assertTrue(old.periodKey)
        val chosen=OptionsCodec.decode(OptionsCodec.encode(old.copy(commaKey=true,periodKey=false)))
        assertTrue(chosen.commaKey);assertFalse(chosen.periodKey)
        assertFalse(TypingOptions().commaKey);assertTrue(TypingOptions().periodKey)
    }
}
