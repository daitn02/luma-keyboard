package dev.luma.keyboard

import dev.luma.keyboard.engine.InputLanguage
import dev.luma.keyboard.engine.VietnameseComposer
import org.junit.Assert.*
import org.junit.Test
import java.text.Normalizer

class VietnameseComposerTest {
    private fun check(language: InputLanguage, vararg pairs: Pair<String, String>) {
        pairs.forEach { (raw, result) -> assertEquals(raw, result, VietnameseComposer.render(raw, language)) }
    }
    @Test fun telexWordsAndToneRelocation() = check(InputLanguage.TELEX,
        "tieengs" to "tiếng", "Vieetj" to "Việt", "ddawng" to "đăng", "DDawng" to "Đăng",
        "ddooj" to "độ", "nguowif" to "người", "thuwowng" to "thương", "thuwong" to "thương", "thuowng" to "thương", "truwongf" to "trường", "truwowngf" to "trường",
        "dduwowngf" to "đường", "chuyeenr" to "chuyển", "nghieeng" to "nghiêng", "nghieengx" to "nghiễng",
        "hoaf" to "hòa", "hoangf" to "hoàng", "hoanf" to "hoàn", "quas" to "quá", "quys" to "quý",
        "quyeens" to "quyến", "gias" to "giá", "gif" to "gì", "giaof" to "giào",
        "thuyr" to "thủy", "khoer" to "khỏe", "tuis" to "túi", "tieeus" to "tiếu",
        "asng" to "áng", "aans" to "ấn", "oocs" to "ốc", "DDIEENJ" to "ĐIỆN")
    @Test fun vniWords() = check(InputLanguage.VNI,
        "tie6ng1" to "tiếng", "Vie6t5" to "Việt", "d9a8ng" to "đăng", "d9o65" to "độ",
        "nguoi72" to "người", "truong72" to "trường", "chuyen63" to "chuyển",
        "hoa2" to "hòa", "hoang2" to "hoàng", "qua1" to "quá", "D9IE6N5" to "ĐIỆN")
    @Test fun telexCircumflexCanFollowTheFinalGlide() = check(InputLanguage.TELEX,
        "yeeu" to "yêu", "yeue" to "yêu", "Yeue" to "Yêu", "YEUE" to "YÊU",
        "yeues" to "yếu", "yeuse" to "yếu", "yeufe" to "yều",
        "tieue" to "tiêu", "tieuse" to "tiếu", "chieuef" to "chiều",
        "saua" to "sâu", "caay" to "cây", "caya" to "cây",
        "loio" to "lôi", "loijo" to "lội", "loioj" to "lội",
        "theoe" to "theoe", "naoa" to "naoa")
    @Test fun repeatedFinalVowelsKeepTheToneOnTheOriginalSyllable() {
        val marks=mapOf('s' to "lối",'f' to "lồi",'r' to "lổi",'x' to "lỗi",'j' to "lội")
        for((key,word)in marks)for(count in 1..12) {
            val extra="i".repeat(count)
            assertEquals("loo i$key/$count",word+extra,VietnameseComposer.render("looi"+key+extra,InputLanguage.TELEX))
            assertEquals(word+extra,VietnameseComposer.render("loo"+key+"i"+extra,InputLanguage.TELEX))
        }
        check(InputLanguage.TELEX,"LOOIJIIII" to "LỘIIIII", "maisi" to "máii", "huysi" to "huýi",
            "khuyruuuu" to "khuỷuuuu", "loojiiiiis" to "lốiiiii")
        check(InputLanguage.VNI,"lo6i5iiii" to "lộiiiii", "loi65iiii" to "lộiiiii")
    }
    @Test fun flexibleOrderAndElongationStillUndoOneRawKeyAtATime() {
        val c=VietnameseComposer()
        "yeue".forEach {c.append(it,InputLanguage.TELEX)}
        assertEquals("yêu",c.text(InputLanguage.TELEX));assertEquals("yeu",c.backspace(InputLanguage.TELEX))
        c.clear();"looijiiii".forEach {c.append(it,InputLanguage.TELEX)}
        assertEquals("lộiiiii",c.text(InputLanguage.TELEX))
        repeat(4){c.backspace(InputLanguage.TELEX)};assertEquals("lội",c.text(InputLanguage.TELEX))
        assertEquals("lôi",c.backspace(InputLanguage.TELEX))
    }
    @Test fun escapingAndRemovingMarks() = check(InputLanguage.TELEX,
        "aaa" to "aa", "eee" to "ee", "ooo" to "oo", "ddd" to "dd", "ass" to "as",
        "aww" to "aw", "uoww" to "uow", "asz" to "a", "ddawngz" to "dang", "asf" to "à")
    @Test fun unconvertibleModifiersRemainLiteral() = check(InputLanguage.VNI, "123" to "123", "b6" to "b6", "a9" to "a9")
    @Test fun englishRemainsExact() = check(InputLanguage.ENGLISH, "password123" to "password123", "coffee" to "coffee", "DDIEENJ" to "DDIEENJ")
    @Test fun backspaceUndoesModifiersInsteadOfDestroyingWord() {
        val c = VietnameseComposer()
        "tieengs".forEach { c.append(it, InputLanguage.TELEX) }
        assertEquals("tiêng", c.backspace(InputLanguage.TELEX))
        assertEquals("tiên", c.backspace(InputLanguage.TELEX))
        assertEquals("tiê", c.backspace(InputLanguage.TELEX))
        assertEquals("tie", c.backspace(InputLanguage.TELEX))
        c.clear(); assertTrue(c.isEmpty)
        assertEquals("", c.backspace(InputLanguage.TELEX))
    }
    @Test fun everyVietnameseVowelToneAndCaseIsNfc() {
        val forms = mapOf("a" to "a", "aw" to "ă", "aa" to "â", "e" to "e", "ee" to "ê", "i" to "i", "o" to "o", "oo" to "ô", "ow" to "ơ", "u" to "u", "uw" to "ư", "y" to "y")
        val marks = mapOf('s' to '\u0301', 'f' to '\u0300', 'r' to '\u0309', 'x' to '\u0303', 'j' to '\u0323')
        forms.forEach { (raw, vowel) -> marks.forEach { (key, mark) ->
            for (upper in listOf(false, true)) {
                val input = if (upper) raw.uppercase() else raw
                val expected = Normalizer.normalize((if (upper) vowel.uppercase() else vowel) + mark, Normalizer.Form.NFC)
                assertEquals(input + key, expected, VietnameseComposer.render(input + key, InputLanguage.TELEX))
            }
        } }
    }
    @Test fun editingByUndoAndRetypingChangesTone() {
        val c = VietnameseComposer()
        "hoas".forEach { c.append(it, InputLanguage.TELEX) }
        assertEquals("hóa", c.text(InputLanguage.TELEX))
        c.backspace(InputLanguage.TELEX)
        assertEquals("hòa", c.append('f', InputLanguage.TELEX))
        assertEquals("hoàn", c.append('n', InputLanguage.TELEX))
    }
    @Test fun everyVniVowelToneAndCaseIsNfc() {
        val forms=mapOf("a" to "a","a8" to "ă","a6" to "â","e" to "e","e6" to "ê","i" to "i","o" to "o","o6" to "ô","o7" to "ơ","u" to "u","u7" to "ư","y" to "y")
        val marks=listOf('\u0301','\u0300','\u0309','\u0303','\u0323')
        forms.forEach { (raw,vowel) -> marks.forEachIndexed { index,mark ->
            for(upper in listOf(false,true)) {
                val input=(if(upper) raw.uppercase() else raw)+(index+1)
                val expected=Normalizer.normalize((if(upper) vowel.uppercase() else vowel)+mark,Normalizer.Form.NFC)
                assertEquals(input,expected,VietnameseComposer.render(input,InputLanguage.VNI))
            }
        } }
    }
    @Test fun hornAfterOpenUaLandsOnU() {
        check(InputLanguage.TELEX,"chuaw" to "chưa","luawr" to "lửa","vuawf" to "vừa","muaw" to "mưa","cuawr" to "cửa","Chuaw" to "Chưa",
            "chuwa" to "chưa","quaw" to "quă","quawng" to "quăng","chuaww" to "chuaw")
        check(InputLanguage.VNI,"chua7" to "chưa","lua73" to "lửa")
    }
    @Test fun loneWIsUWithoutTypingU() {
        // FB request: w alone gives ư (tw → tư), as in UniKey; ww escapes to a literal w.
        check(InputLanguage.TELEX,"w" to "ư","W" to "Ư","tw" to "tư","nhwngx" to "những","nhwng" to "nhưng","ddwngs" to "đứng",
            "trwowngf" to "trường","ngwowif" to "người","cwj" to "cự","thwf" to "thừ","ww" to "w","tww" to "tw","Ww" to "W")
        // English words fall back to w once they stop being a Vietnamese syllable.
        check(InputLanguage.TELEX,"web" to "web","with" to "with","we" to "we")
        // Unchanged: horn after a vowel, and w after a start that is not a Vietnamese initial.
        check(InputLanguage.TELEX,"uw" to "ư","tuw" to "tư","qw" to "qw")
    }
}
