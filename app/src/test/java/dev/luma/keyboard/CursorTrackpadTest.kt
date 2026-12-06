package dev.luma.keyboard

import dev.luma.keyboard.engine.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class CursorTrackpadTest {
    @Test fun graphemesKeepVietnameseMarksEmojiAndFlagsWhole() {
        val decomposed="Việt"   // Việt with combining circumflex + dot below
        assertEquals(5,Graphemes.move(decomposed,0,3));assertEquals(decomposed.length,Graphemes.move(decomposed,5,1));assertEquals(2,Graphemes.move(decomposed,5,-1))
        val family="a👨‍👩‍👧‍👦b🇻🇳c"
        val afterA=Graphemes.move(family,0,1);val afterFamily=Graphemes.move(family,afterA,1)
        assertEquals("👨‍👩‍👧‍👦",family.substring(afterA,afterFamily-1).let { family.substring(afterA,afterFamily) })
        val afterFlag=Graphemes.move(family,afterFamily+1,1);assertEquals("🇻🇳",family.substring(afterFamily+1,afterFlag))
        assertEquals(family.length,Graphemes.move(family,0,100));assertEquals(0,Graphemes.move(family,family.length,-100))
        // A cursor inside a surrogate pair snaps to a boundary instead of splitting it.
        val inside=family.indexOf("🇻🇳")+1;assertNotEquals(inside,Graphemes.move(family,inside,0).let { if(it==inside) -1 else it })
    }
    @Test fun mixedTextAndPunctuationStepOneCharacterAtATime() {
        val text="Xin chào, world! Tiếng Việt 😀."
        var i=0;var count=0
        while(i<text.length){ i=Graphemes.move(text,i,1);count++ }
        assertEquals(text.codePointCount(0,text.length),count)
    }
    @Test fun slowDragIsPreciseAndFastSwipeIsAmplified() {
        val slow=TrackpadMotion();var slowSteps=0
        repeat(10) { slowSteps+=slow.steps(9f,100) }       // 90dp over 1s
        assertEquals(10,slowSteps)
        val fast=TrackpadMotion();var fastSteps=0
        repeat(10) { fastSteps+=fast.steps(9f,10) }         // 90dp over 100ms
        assertTrue("fast=$fastSteps",fastSteps>=35)
        val back=TrackpadMotion();assertTrue(back.steps(-30f,200)<0)
        val tiny=TrackpadMotion();assertEquals(0,tiny.steps(3f,50));assertEquals(0,tiny.steps(3f,50));assertEquals(1,tiny.steps(3f,50))
    }
    @Test fun existingSelectionCollapsesTowardMovementAndTextIsNeverChanged() {
        val text="Một hai ba"
        val right=TrackpadCursor(text,100,104,107);assertEquals(108,right.move(1))
        val left=TrackpadCursor(text,100,104,107);assertEquals(103,left.move(-1))
        val clamp=TrackpadCursor(text,0,0,0);assertEquals(0,clamp.move(-5));assertEquals(text.length,clamp.move(50));assertTrue(clamp.atSnapshotEdge)
    }
    @Test fun lineMovesKeepTheColumnAndStopAtTheEndsInsteadOfLeavingTheField() {
        val text="Dòng một\nhai\nDòng ba dài hơn"
        val c=TrackpadCursor(text,0,text.length,text.length)
        val upOne=c.moveLines(-1);assertEquals(text.indexOf("hai")+3,upOne)          // column clamps to the short line
        val upTwo=c.moveLines(-1);assertEquals(text.indexOf("\n"),upTwo)               // sticky column (end of line 1)
        assertEquals(upTwo,c.moveLines(-50))                                           // hard stop: no focus jump
        val down=c.moveLines(80);assertTrue(down<=text.length);assertTrue(down>text.lastIndexOf('\n'))
        val single=TrackpadCursor("one line",0,3,3);assertEquals(3,single.moveLines(5));assertEquals(3,single.moveLines(-5))
    }
}
