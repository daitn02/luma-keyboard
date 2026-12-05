package dev.luma.keyboard.voice

import org.junit.Assert.*
import org.junit.Test

class PcmWindowTest {
    @Test fun historyIsBoundedOrderedAndWipedBetweenUtterances(){
        val window=PcmWindow(4)
        window.append(floatArrayOf(1f,2f,3f));window.append(floatArrayOf(4f,5f,6f))
        assertEquals(4,window.size);assertArrayEquals(floatArrayOf(3f,4f,5f,6f),window.snapshot(),0f)
        assertArrayEquals(floatArrayOf(5f,6f),window.snapshot(2),0f)
        window.clear();assertEquals(0,window.size);assertTrue(window.snapshot().isEmpty())
        window.append(floatArrayOf(9f));assertArrayEquals(floatArrayOf(9f),window.snapshot(),0f)
    }
}
