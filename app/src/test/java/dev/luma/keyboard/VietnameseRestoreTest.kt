package dev.luma.keyboard

import dev.luma.keyboard.engine.*
import org.junit.Assert.*
import org.junit.Test
import java.text.Normalizer

class VietnameseRestoreTest {
    @Test fun everyVietnameseVowelToneShapeAndCaseCanBeReopened() {
        val words=listOf("viề","tiếng","hòa","hoà","thủy","thuỷ","đường","nguyễn","ĐẶNG","hưởng","khuỷu","quạ","gì","già")
        for(language in listOf(InputLanguage.TELEX,InputLanguage.VNI))for(word in words) {
            val composer=VietnameseComposer();assertTrue("$language/$word",composer.restore(word,language))
            val acute=Normalizer.normalize(word,Normalizer.Form.NFD).contains('\u0301')
            val next=if(language==InputLanguage.TELEX)if(acute)'f'else's'else if(acute)'2'else'1'
            val changed=composer.append(next,language)
            assertFalse(changed.endsWith(next));assertTrue(changed.isNotBlank())
        }
        val composer=VietnameseComposer();assertTrue(composer.restore(Normalizer.normalize("viề",Normalizer.Form.NFD),InputLanguage.TELEX));assertEquals("viế",composer.append('s',InputLanguage.TELEX))
    }
    @Test fun lossyForeignOrMalformedRestoreLeavesExistingStateIntact() {
        val composer=VietnameseComposer();composer.append('a',InputLanguage.TELEX)
        for(word in listOf("words","café!","über","a\u0301e\u0300","a".repeat(65)))assertFalse(word,composer.restore(word,InputLanguage.TELEX))
        assertEquals("a",composer.text(InputLanguage.TELEX))
    }
    @Test fun elongatedWordCanBeReopenedAndRetonedWithoutMovingItsMarks() {
        for(language in listOf(InputLanguage.TELEX,InputLanguage.VNI)) {
            val composer=VietnameseComposer()
            assertTrue(composer.restore("lộiiiii",language))
            assertEquals("lộiiiii",composer.text(language))
            assertEquals("lốiiiii",composer.append(if(language==InputLanguage.TELEX)'s'else'1',language))
            assertEquals("lộiiiii",composer.backspace(language))
        }
    }
}
