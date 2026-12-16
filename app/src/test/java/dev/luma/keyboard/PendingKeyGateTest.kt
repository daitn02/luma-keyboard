package dev.luma.keyboard

import dev.luma.keyboard.ime.PendingKeyGate
import org.junit.Assert.*
import org.junit.Test

class PendingKeyGateTest {
    @Test fun openGatePassesKeysStraightThrough() {
        val gate=PendingKeyGate()
        assertFalse(gate.holding);assertEquals(emptyList<String>(),gate.offer("DELETE",0))
    }
    @Test fun keysTypedDuringADecisionAreQueuedInOrderAndReleasedByTheOwner() {
        val gate=PendingKeyGate();val hold=gate.hold(100)
        listOf("a","DELETE","SPACE").forEach {assertNull(gate.offer(it,200))}
        assertEquals(listOf("a","DELETE","SPACE"),gate.release(hold))
        assertFalse(gate.holding);assertEquals(emptyList<String>(),gate.offer("SPACE",300))
    }
    @Test fun aSupersededDecisionCannotReleaseANewerHold() {
        // Space starts a hold, a swipe supersedes it, a newer Space holds again: the stale job must not open it.
        val gate=PendingKeyGate();val old=gate.hold(0);gate.release(old)
        val current=gate.hold(10);gate.offer("x",20)
        assertEquals(emptyList<String>(),gate.release(old));assertTrue(gate.holding)
        assertEquals(listOf("x"),gate.release(current))
    }
    @Test fun aLostDecisionNeverLeavesDeleteAndSpaceStuck() {
        // Regression: TikTok chat — Space (auto-correct pending) then a swipe left the gate closed until re-entry.
        val gate=PendingKeyGate(timeoutMs=1500)
        gate.hold(1000)
        assertNull(gate.offer("DELETE",1200))
        assertNull(gate.offer("SPACE",2400))
        assertEquals("Overdue hold opens and hands back what was queued",listOf("DELETE","SPACE"),gate.offer("DELETE",2600))
        assertFalse(gate.holding);assertEquals(emptyList<String>(),gate.offer("SPACE",2700))
    }
    @Test fun clearDropsTheHoldOnFieldChangeAndQueueIsBounded() {
        val gate=PendingKeyGate(capacity=3);val hold=gate.hold(0)
        repeat(10){gate.offer("a",1)}
        assertEquals(3,gate.queued)
        gate.clear();assertFalse(gate.holding);assertEquals(0,gate.queued)
        assertEquals(emptyList<String>(),gate.release(hold))
    }
    @Test fun anOverdueSpaceIsCommittedBeforeTheKeysTypedAfterIt() {
        val gate=PendingKeyGate(timeoutMs=1500);val log=mutableListOf<String>()
        val hold=gate.hold(0){log+="SPACE(commit)"}
        assertNull(gate.offer("h",100))
        gate.offer("i",2000)!!.forEach {log+=it};log+="i"
        assertEquals(listOf("SPACE(commit)","h","i"),log)
        assertFalse("A late decision no longer owns the gate",gate.owns(hold))
        assertEquals(emptyList<String>(),gate.release(hold))
    }
    @Test fun releasingOnTimeDropsTheFallback() {
        var ran=false;val gate=PendingKeyGate();val hold=gate.hold(0){ran=true}
        assertTrue(gate.owns(hold));gate.release(hold)
        gate.hold(10);gate.clear();gate.offer("a",99999)
        assertFalse(ran)
    }
}
