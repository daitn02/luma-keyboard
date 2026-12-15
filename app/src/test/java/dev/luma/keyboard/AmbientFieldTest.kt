package dev.luma.keyboard

import dev.luma.keyboard.settings.*
import dev.luma.keyboard.ui.rgb.AmbientField
import dev.luma.keyboard.ui.rgb.BURST_LIFE
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.hypot
import kotlin.math.max

class AmbientFieldTest {
    private fun field(effect: RgbEffect,speed: Int=3)=AmbientField().apply {resize(1080f,450f);configure(effect,speed)}

    @Test fun onlyAmbientEffectsActivateTheScene() {
        val f=AmbientField()
        for(effect in RgbEffect.entries) {
            f.configure(effect,3)
            assertEquals(effect.name,if(effect.ambient)effect else null,f.effect)
        }
        f.configure(null,3);assertNull(f.effect)
        f.touch(1f,.5f);assertEquals("Disabled scene must ignore touches",0,f.activeTouches)
        assertEquals(setOf(RgbEffect.SMOKE,RgbEffect.KOI,RgbEffect.WATER,RgbEffect.AURORA,RgbEffect.FIREFLIES),RgbEffect.entries.filter {it.ambient}.toSet())
    }
    @Test fun touchSpawnsSmokeAtThePressThatSpreadsAndFades() {
        val f=field(RgbEffect.SMOKE)
        f.touch(1.2f,.4f)
        assertEquals(1,f.activeTouches);assertEquals(4,f.activeBursts)
        val burst=(0 until AmbientField.BURSTS).filter {f.burstAge[it]<BURST_LIFE}
        burst.forEach {assertEquals(1.2f,f.burstX[it],1e-6f);assertEquals(.4f,f.burstY[it],1e-6f)}
        repeat(10){f.step(.05f)}
        // Every burst puff moved outward from the press.
        burst.forEach {assertTrue(hypot(f.burstX[it]-1.2f,f.burstY[it]-.4f)>.05f)}
        repeat(40){f.step(.05f)}
        assertEquals("Smoke from a press must fade out",0,f.activeBursts);assertEquals(0,f.activeTouches);assertFalse(f.hasTransients())
    }
    @Test fun touchPushesNearbyAmbientSmokeAwayButNotFarSmoke() {
        val f=field(RgbEffect.SMOKE)
        val near=(0 until AmbientField.PUFFS).minByOrNull {hypot(f.puffX[it]-1f,f.puffY[it]-.5f)}!!
        val before=hypot(f.puffX[near]-1f,f.puffY[near]-.5f)
        f.touch(1f,.5f)
        val far=(0 until AmbientField.PUFFS).filter {hypot(f.puffX[it]-1f,f.puffY[it]-.5f)>.6f}
        val farX=far.map {f.puffX[it]}
        f.step(.05f)
        if(before in 1e-3f..0.55f)assertTrue("Near puff must be pushed out",hypot(f.puffX[near]-1f,f.puffY[near]-.5f)>before)
        // Far puffs only drift with the slow flow.
        far.forEachIndexed {k,i -> assertEquals(farX[k],f.puffX[i],.03f)}
    }
    @Test fun rapidTypingStaysBoundedAndIgnoresBadInput() {
        for(effect in RgbEffect.entries.filter {it.ambient}) {
            val f=field(effect)
            repeat(10000){f.touch((it%30)*.08f,(it%7)*.15f)}
            assertTrue(f.activeTouches<=AmbientField.MAX_TOUCHES);assertTrue(f.activeBursts<=AmbientField.BURSTS)
            f.touch(Float.NaN,.5f);f.touch(1f,Float.POSITIVE_INFINITY)
            f.clearTouches();assertFalse(f.hasTransients())
            f.touch(-50f,99f) // clamped into the board
            val i=(0 until AmbientField.MAX_TOUCHES).single {f.touchAge[it]<AmbientField.TOUCH_LIFE}
            assertEquals(0f,f.touchX[i],0f);assertEquals(1f,f.touchY[i],0f)
        }
    }
    @Test fun stepIsClampedSoPausesDoNotTeleport() {
        val f=field(RgbEffect.KOI)
        f.step(30f);assertEquals(AmbientField.MAX_STEP*f.speedScale,f.time,1e-5f)
        f.step(-1f);f.step(Float.NaN);assertEquals(AmbientField.MAX_STEP*f.speedScale,f.time,1e-5f)
    }
    @Test fun speedScalesSceneClockButTouchFeedbackKeepsRealTime() {
        val slow=field(RgbEffect.WATER,1);val fast=field(RgbEffect.WATER,5)
        slow.touch(1f,.5f);fast.touch(1f,.5f)
        slow.step(.05f);fast.step(.05f)
        assertTrue(fast.time>slow.time)
        assertEquals(slow.touchAge.filter {it<AmbientField.TOUCH_LIFE}.max(),fast.touchAge.filter {it<AmbientField.TOUCH_LIFE}.max(),1e-6f)
    }
    @Test fun koiKeepSwimmingInsideThePondWithIntactSpines() {
        val f=field(RgbEffect.KOI)
        repeat(3000){f.step(.033f)} // ~100 s at normal speed
        for(fish in 0 until AmbientField.FISH) {
            val x=f.spineX[fish][0];val y=f.spineY[fish][0]
            assertTrue("fish $fish x=$x",x in -.4f..f.aspect+.4f);assertTrue("fish $fish y=$y",y in -.4f..1.4f)
            val seg=f.fishLength[fish]/(AmbientField.SPINE-1)
            for(s in 1 until AmbientField.SPINE)assertEquals(seg,hypot(f.spineX[fish][s]-f.spineX[fish][s-1],f.spineY[fish][s]-f.spineY[fish][s-1]),seg*.02f)
        }
    }
    @Test fun onlyTheNearestKoiReactsGentlyAndThenCalmsDown() {
        val f=field(RgbEffect.KOI);repeat(30){f.step(.033f)}
        val cruise=(0 until AmbientField.FISH).map {f.fishSpeed[it]}
        val fish=0;val hx=f.spineX[fish][0];val hy=f.spineY[fish][0]
        f.touch(hx+.05f,hy)
        repeat(30){f.step(.033f)}
        assertTrue("Nearest fish swims a little faster",f.fishSpeed[fish]>.085f*f.fishDepth[fish]*1.15f)
        assertTrue("…but never darts",f.fishSpeed[fish]<.085f*f.fishDepth[fish]*2.31f)
        repeat(300){f.step(.033f)}
        assertEquals("Settles back to cruising",.085f*f.fishDepth[fish],f.fishSpeed[fish],.085f*f.fishDepth[fish]*.05f)
        assertTrue(cruise.isNotEmpty())
    }
    @Test fun steadyTypingDoesNotMakeKoiHyperactive() {
        val f=field(RgbEffect.KOI);repeat(60){f.step(.033f)}
        var maxRatio=0f
        // ~8 keys/s for 6 s, typed right on top of the fish.
        repeat(180) {k ->
            if(k%4==0)f.touch(f.spineX[k/4%AmbientField.FISH][0],f.spineY[k/4%AmbientField.FISH][0])
            f.step(.033f)
            for(i in 0 until AmbientField.FISH)maxRatio=max(maxRatio,f.fishSpeed[i]/(.085f*f.fishDepth[i]))
        }
        assertTrue("Fish speed must stay calm while typing, ratio=$maxRatio",maxRatio<2f)
        assertTrue("Steady typing habituates the pond",f.koiStir>3f)
    }
    @Test fun fireflyFlareAndAuroraSurgeComeFromTouches() {
        val flies=field(RgbEffect.FIREFLIES)
        val i=0;flies.touch(flies.flyX[i],flies.flyY[i]);assertEquals(1f,flies.flyGlow(i),1e-6f)
        repeat(60){flies.step(.05f)};assertTrue(flies.flyGlow(i)<1f)
        val aurora=field(RgbEffect.AURORA);assertEquals(0f,aurora.surgeAt(1f),0f)
        aurora.touch(1f,.5f);assertTrue(aurora.surgeAt(1f)>aurora.surgeAt(2f));assertTrue(aurora.surgeAt(1f)>.9f)
    }
    @Test fun waterRainsOnItsOwnButEveryScenePausesWithoutSteps() {
        val f=field(RgbEffect.WATER);repeat(100){f.step(.05f)}
        assertTrue("Ambient raindrops expected",f.activeTouches>0)
        assertTrue((0 until AmbientField.MAX_TOUCHES).none {f.touchUser[it] && f.touchAge[it]<AmbientField.TOUCH_LIFE})
        // Static fallback: without step() the same seed always draws the same still picture.
        val a=field(RgbEffect.SMOKE);val b=field(RgbEffect.SMOKE)
        assertArrayEquals(a.puffX,b.puffX,0f);assertArrayEquals(a.puffY,b.puffY,0f);assertEquals(0f,a.time,0f)
    }
    @Test fun resizeKeepsPositionsProportionalAndRejectsInvalidSizes() {
        val f=field(RgbEffect.FIREFLIES);val aspect=f.aspect;val x=f.flyX[3]
        f.resize(0f,100f);f.resize(Float.NaN,1f);assertEquals(aspect,f.aspect,0f)
        f.resize(2160f,450f);assertEquals(x*f.aspect/aspect,f.flyX[3],1e-4f)
    }
}
