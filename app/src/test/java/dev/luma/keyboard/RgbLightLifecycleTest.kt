package dev.luma.keyboard

import android.app.Activity
import android.content.Intent
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.View
import dev.luma.keyboard.settings.*
import dev.luma.keyboard.ui.rgb.RgbLightLayer
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class RgbLightLifecycleTest {
    private class ObservedView(context: android.content.Context): View(context) {
        var redraws=0
        // Robolectric's API35 window stays GONE even after ActivityController.visible().
        // Control only that platform signal; attachment, visibility and scheduling stay real.
        var simulatedWindowVisibility=VISIBLE
        override fun getWindowVisibility()=simulatedWindowVisibility
        override fun invalidate(){redraws++;super.invalidate()}
    }
    @Test fun liveLayerStopsRedrawsAndRemovesReceiverWhenDisabledHiddenOrDetached() {
        val controller=Robolectric.buildActivity(Activity::class.java).setup().visible();val activity=controller.get()
        val view=ObservedView(activity);activity.setContentView(view)
        val looper=shadowOf(Looper.getMainLooper());looper.idleFor(Duration.ofMillis(200))
        assertTrue("Test activity must attach the view",view.isAttachedToWindow)
        assertTrue("Test activity must show the view",view.isShown)
        assertEquals("Test window must be visible",View.VISIBLE,view.windowVisibility)
        val application=shadowOf(RuntimeEnvironment.getApplication());val originalReceivers=application.registeredReceivers.size
        val layer=RgbLightLayer(view);layer.update(RgbLightingOptions(enabled=true))
        assertEquals(originalReceivers+1,application.registeredReceivers.size)
        val before=view.redraws;layer.finishFrame(SystemClock.uptimeMillis(),true);looper.idleFor(Duration.ofMillis(100))
        assertTrue(view.redraws>before)
        layer.finishFrame(SystemClock.uptimeMillis(),true);layer.update(RgbLightingOptions())
        looper.idleFor(Duration.ofMillis(100));val stopped=view.redraws;looper.idleFor(Duration.ofMillis(500));assertEquals(stopped,view.redraws)
        assertEquals(originalReceivers,application.registeredReceivers.size)
        layer.update(RgbLightingOptions(enabled=true));layer.finishFrame(SystemClock.uptimeMillis(),true)
        view.visibility=View.GONE;layer.refreshVisibility();looper.idleFor(Duration.ofMillis(100));val hidden=view.redraws
        looper.idleFor(Duration.ofMillis(500));assertEquals(hidden,view.redraws);assertEquals(originalReceivers,application.registeredReceivers.size)
        view.visibility=View.VISIBLE;layer.update(RgbLightingOptions(enabled=true));layer.detach()
        assertEquals(originalReceivers,application.registeredReceivers.size)
        layer.update(RgbLightingOptions(enabled=true));layer.finishFrame(SystemClock.uptimeMillis(),true)
        view.simulatedWindowVisibility=View.GONE;layer.refreshVisibility()
        looper.idleFor(Duration.ofMillis(100));val windowHidden=view.redraws
        looper.idleFor(Duration.ofMillis(500));assertEquals(windowHidden,view.redraws)
        assertEquals(originalReceivers,application.registeredReceivers.size)
        layer.detach()
        controller.pause().stop().destroy()
    }
    @Test fun staticAndIdleReactiveDoNotDriveContinuousFrames() {
        val controller=Robolectric.buildActivity(Activity::class.java).setup().visible();val view=ObservedView(controller.get());controller.get().setContentView(view)
        val looper=shadowOf(Looper.getMainLooper());looper.idleFor(Duration.ofMillis(200));val layer=RgbLightLayer(view)
        for(effect in listOf(RgbEffect.STATIC_RAINBOW,RgbEffect.REACTIVE,RgbEffect.RIPPLE)) {
            layer.update(RgbLightingOptions(true,effect));val before=view.redraws
            repeat(10){layer.finishFrame(SystemClock.uptimeMillis(),true)};looper.idleFor(Duration.ofMillis(300))
            assertEquals("Idle $effect must not redraw",before,view.redraws)
        }
        layer.detach();controller.pause().stop().destroy()
    }
    @Test fun powerSaverStopsFramesAndResumesAnimationOnlyAfterLeavingSaver() {
        val controller=Robolectric.buildActivity(Activity::class.java).setup().visible()
        val activity=controller.get();val view=ObservedView(activity);activity.setContentView(view)
        val looper=shadowOf(Looper.getMainLooper());looper.idleFor(Duration.ofMillis(200))
        val power=shadowOf(activity.getSystemService(PowerManager::class.java))
        val layer=RgbLightLayer(view);layer.update(RgbLightingOptions(enabled=true))
        layer.finishFrame(SystemClock.uptimeMillis(),true)
        power.setIsPowerSaveMode(true)
        activity.sendBroadcast(Intent(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED));looper.idleFor(Duration.ofMillis(100))
        val before=view.redraws
        repeat(10){layer.finishFrame(SystemClock.uptimeMillis(),true)};looper.idleFor(Duration.ofMillis(500))
        assertEquals("Power saver must not animate",before,view.redraws)
        power.setIsPowerSaveMode(false)
        activity.sendBroadcast(Intent(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED));looper.idleFor(Duration.ofMillis(100))
        val resumed=view.redraws;layer.finishFrame(SystemClock.uptimeMillis(),true);looper.idleFor(Duration.ofMillis(100))
        assertTrue("Normal mode may animate again",view.redraws>resumed)
        layer.detach();controller.pause().stop().destroy()
    }
}
