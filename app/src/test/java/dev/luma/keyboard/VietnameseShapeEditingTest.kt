package dev.luma.keyboard

import dev.luma.keyboard.engine.InputLanguage
import dev.luma.keyboard.engine.VietnameseComposer
import org.junit.Assert.*
import org.junit.Test
import java.text.Normalizer

class VietnameseShapeEditingTest {
    @Test fun everyShapeTransitionKeepsAllTonesAndCaseAndCanBeUndone() {
        val telex=listOf(Triple('a','a','â'),Triple('a','w','ă'),Triple('â','w','ă'),Triple('ă','a','â'),
            Triple('e','e','ê'),Triple('o','o','ô'),Triple('o','w','ơ'),Triple('ô','w','ơ'),Triple('ơ','o','ô'),Triple('u','w','ư'))
        val vni=listOf(Triple('a','6','â'),Triple('a','8','ă'),Triple('â','8','ă'),Triple('ă','6','â'),
            Triple('e','6','ê'),Triple('o','6','ô'),Triple('o','7','ơ'),Triple('ô','7','ơ'),Triple('ơ','6','ô'),Triple('u','7','ư'))
        val marks=listOf("","\u0301","\u0300","\u0309","\u0303","\u0323")
        for((language,transitions)in listOf(InputLanguage.TELEX to telex,InputLanguage.VNI to vni)) {
            for((from,key,to)in transitions)for(mark in marks)for(upper in listOf(false,true)) {
                fun word(vowel: Char)=Normalizer.normalize("l$vowel${mark}m",Normalizer.Form.NFC).let {if(upper)it.uppercase()else it}
                val before=word(from);val expected=word(to);val composer=VietnameseComposer()
                assertTrue("$language/$before",composer.restore(before,language))
                assertEquals("$language/$before+$key",expected,composer.append(if(upper)key.uppercaseChar()else key,language))
                assertEquals(before,composer.backspace(language))
            }
        }
    }
    @Test fun modifiersCanBeEnteredAfterTheFinalGlideOrConsonant() {
        for((raw,expected)in listOf("laamsw" to "lắm","lawmsa" to "lấm","loomsw" to "lớm","lowmso" to "lốm",
            "nguoiwf" to "người","tuooiwr" to "tưởi","booiw" to "bơi","guiwr" to "gửi","cuuws" to "cứu",
            "huouw" to "hươu","duongdfw" to "đường","dand" to "đan","quow" to "quơ")) {
            assertEquals(raw,expected,VietnameseComposer.render(raw,InputLanguage.TELEX))
        }
        for((raw,expected)in listOf("lam618" to "lắm","lam816" to "lấm","lom617" to "lớm","lom716" to "lốm",
            "nguoi72" to "người","gui73" to "gửi","cuu71" to "cứu","huou7" to "hươu","duong972" to "đường")) {
            assertEquals(raw,expected,VietnameseComposer.render(raw,InputLanguage.VNI))
        }
    }
    @Test fun changingShapesDoesNotBreakEscapeOrClearMarks() {
        val pairs=listOf("aaa" to "aa","eee" to "ee","ooo" to "oo","ddd" to "dd","aww" to "aw","uoww" to "uow",
            "cuuww" to "cuuw","laamswz" to "lam","lowmsoz" to "lom","duongdfwz" to "duong")
        for((raw,expected)in pairs)assertEquals(raw,expected,VietnameseComposer.render(raw,InputLanguage.TELEX))
    }
}
