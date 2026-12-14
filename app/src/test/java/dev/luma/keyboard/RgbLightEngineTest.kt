package dev.luma.keyboard

import dev.luma.keyboard.settings.*
import dev.luma.keyboard.ui.rgb.RgbLightEngine
import org.junit.Assert.*
import org.junit.Test

class RgbLightEngineTest {
    @Test fun disabledHasNoLightOrAnimationAndHoldsNoPresses() {
        val field=RgbLightEngine();repeat(100){field.press(1f,1f,it.toLong())}
        assertEquals(0,field.pulseCount);assertEquals(0,field.color(1f,1f,100));assertFalse(field.needsAnimation(100,true))
    }
    @Test fun rainbowWaveIsSpatialAndPeriodicWhileCycleIsUniform() {
        val field=RgbLightEngine();field.configure(RgbLightingOptions(enabled=true))
        val color=field.color(1f,1f,500)
        assertNotEquals(color,field.color(4f,1f,500));assertNotEquals(color,field.color(1f,1f,1000))
        assertEquals(color,field.color(1f,1f,500+field.cycleDuration))
        field.configure(field.options.copy(effect=RgbEffect.COLOR_CYCLE))
        assertEquals(field.color(1f,1f,500),field.color(8f,3f,500))
        field.configure(field.options.copy(effect=RgbEffect.STATIC_RAINBOW))
        assertEquals(field.color(1f,1f,500),field.color(1f,1f,9000));assertFalse(field.needsAnimation(500,true))
    }
    @Test fun reactiveFadesLocallyAndRippleTravelsBeforeItExpires() {
        val field=RgbLightEngine();field.configure(RgbLightingOptions(true,RgbEffect.REACTIVE))
        field.press(2f,1f,1000)
        val start=field.color(2f,1f,1000) ushr 24
        assertTrue(start>0);assertEquals(0,field.color(3f,1f,1000))
        assertTrue((field.color(2f,1f,1000+field.pulseDuration/2) ushr 24)<start)
        assertEquals(0,field.color(2f,1f,1000+field.pulseDuration));assertFalse(field.needsAnimation(1000+field.pulseDuration,true))
        field.configure(field.options.copy(effect=RgbEffect.RIPPLE));field.press(2f,1f,1000)
        assertEquals(0,field.color(5f,1f,1000))
        assertTrue(field.color(5f,1f,1000+field.pulseDuration*3/10) ushr 24>0)
        assertEquals(0,field.color(5f,1f,1000+field.pulseDuration))
    }
    @Test fun motionDisabledIsStaticForEveryModeAndRapidInputIsBounded() {
        val field=RgbLightEngine()
        RgbEffect.entries.forEach {effect ->
            field.configure(RgbLightingOptions(true,effect));repeat(10000){field.press(1f,1f,it.toLong())}
            assertEquals(16,field.pulseCount)
            assertEquals(field.color(1f,1f,100,false),field.color(1f,1f,99999,false));assertFalse(field.needsAnimation(9999,false))
        }
        field.configure(RgbLightingOptions());assertEquals(0,field.pulseCount)
        field.configure(RgbLightingOptions(enabled=true));field.press(Float.NaN,1f,0);assertEquals(0,field.pulseCount)
    }
    @Test fun brightnessSpeedAndBreathingStayBounded() {
        val field=RgbLightEngine();field.configure(RgbLightingOptions(true,RgbEffect.BREATHING,999,999,false,RgbTone.GREEN))
        assertEquals(100,field.options.brightness);assertEquals(5,field.options.speed)
        val low=field.color(1f,1f,0) ushr 24;val high=field.color(1f,1f,field.cycleDuration/2) ushr 24
        assertTrue(high>low);assertTrue(high<=255);assertEquals(field.color(1f,1f,0),field.color(1f,1f,field.cycleDuration))
        field.configure(field.options.copy(brightness=-100,speed=-100));assertEquals(15,field.options.brightness);assertEquals(1,field.options.speed)
    }
}
