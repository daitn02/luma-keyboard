package dev.luma.keyboard

import dev.luma.keyboard.engine.KanaComposer
import org.junit.Assert.assertEquals
import org.junit.Test

class KanaComposerTest {
    @Test fun hiraganaWordsAndDigraphs() {
        for((raw,result) in listOf("konnichiha" to "こんにちは","nihongo" to "にほんご","shinjuku" to "しんじゅく","gakkou" to "がっこう","toukyou" to "とうきょう","nya" to "にゃ","pan'ya" to "ぱんや"))
            assertEquals(raw,result,KanaComposer.render(raw,finalize=true))
    }
    @Test fun katakanaAndIncompleteSyllables() {
        assertEquals("カタカナ",KanaComposer.render("katakana",katakana=true))
        assertEquals("かn",KanaComposer.render("kan"))
        assertEquals("かん",KanaComposer.render("kan",finalize=true))
        assertEquals("ん",KanaComposer.render("nn"))
        assertEquals("おんな",KanaComposer.render("onnna",finalize=true))
    }
}
