package dev.luma.keyboard

import dev.luma.keyboard.emoji.EmojiRepository
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class EmojiSearchTest {
    private val repo by lazy { EmojiRepository.load(RuntimeEnvironment.getApplication()) }
    private fun top(query: String,n: Int=8,recent: List<String> = emptyList(),raw: String=query)=repo.search(query,recent,raw).take(n).map { it.glyph }
    private fun assertFirst(expected: String,query: String,raw: String=query)=assertEquals("query \"$query\": ${top(query,raw=raw)}",expected,top(query,1,raw=raw).firstOrNull())

    @Test fun vietnameseWithAndWithoutTonesAndChatWords() {
        assertFirst("❤️","tim");assertFirst("❤️","tym");assertFirst("❤️","thả tim")
        assertFirst("😂","cười");assertFirst("😂","cuoi");assertFirst("😂","haha");assertFirst("😂","hihi")
        assertFirst("😭","khóc");assertFirst("😭","khoc");assertFirst("😭","huhu")
        assertFirst("🙏","cảm ơn");assertFirst("🙏","cam on");assertFirst("🙏","xin lỗi")
        assertFirst("🎂","sinh nhật");assertFirst("🎂","sinh nhat");assertFirst("🎉","chúc mừng")
        assertFirst("😴","ngủ");assertFirst("😡","giận");assertFirst("👌","ok");assertFirst("👍","like")
        assertFirst("🍜","phở");assertFirst("☕","cà phê");assertFirst("☕","ca phe");assertFirst("🧋","tra sua")
        assertFirst("🇻🇳","Việt Nam");assertFirst("🇻🇳","viet nam");assertFirst("🐶","chó");assertFirst("🐱","mèo")
        assertTrue(top("buồn").take(3).containsAll(listOf("😭","😔")));assertFalse("😴" in top("buồn",3))
        assertFalse("tim alone is not sadness" ,"😭" in top("tim",3))
    }
    @Test fun telexKeysStillTypedAreSearchedThroughTheRenderedWord() {
        // The keyboard view shows "khóc" for keys k-h-o-c-s and passes both forms.
        assertFirst("😭","khóc",raw="khocs");assertFirst("😂","cười",raw="cuoiwf")
        assertFirst("🔥","fire",raw="fire")
    }
    @Test fun englishNamesAndKeywords() {
        assertFirst("❤️","heart");assertFirst("😂","laugh");assertFirst("😭","cry");assertFirst("❤️","love")
        assertFirst("👍","thumbs up");assertFirst("🔥","fire");assertFirst("🎉","party");assertFirst("🐶","dog")
        assertFirst("🙏","thanks");assertFirst("🇻🇳","vietnam");assertFirst("🎂","birthday")
        assertTrue("😢" in top("sad",3))
    }
    @Test fun prefixesShowResultsWhileTypingAndEveryWordMustMatch() {
        assertFirst("❤️","hea");assertFirst("😭","kho");assertFirst("🎂","sinh nh")
        assertTrue(top("zzzqqq").isEmpty())
        assertFalse("🐶" in top("dog heart"))
    }
    @Test fun skinToneVariantsOnlyWhenAsked() {
        assertEquals(listOf("👍","👎"),top("thumbs"))
        assertTrue(top("thumbs up dark").contains("👍🏿"))
        assertTrue(top("đồng ý màu da tối").any { it.startsWith("👍") && it!="👍" })
    }
    @Test fun recentEmojiRankHigherAndFillTheEmptyQuery() {
        val plain=top("heart",20);val recent=plain[5]
        assertEquals(recent,top("heart",recent=listOf(recent)).first())
        assertEquals(listOf("🐸","😂"),top("",2,recent=listOf("🐸")))
        assertEquals("❤️",repo.search("❤️").first().glyph)
    }
    @Test fun searchIsFastEnoughForEveryKeystroke() {
        val prefixes=listOf("tim","cuoi","khoc","cam on","sinh nhat","heart","thumbs up","birthday").flatMap { q -> (1..q.length).map { q.take(it) } }
        repeat(3) { prefixes.forEach { repo.search(it) } }
        val start=System.nanoTime();repeat(5) { prefixes.forEach { repo.search(it) } }
        val micros=(System.nanoTime()-start)/1000.0/(5*prefixes.size)
        // One 120Hz frame is 8.3ms; the JVM average is ~0.2ms. A generous bound keeps slow CI machines green.
        assertTrue("avg $micros us per keystroke",micros<4000)
    }
}
