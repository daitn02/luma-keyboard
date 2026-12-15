package dev.luma.keyboard

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Intent
import android.graphics.*
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.*
import dev.luma.keyboard.engine.EditorPolicy
import dev.luma.keyboard.settings.*
import dev.luma.keyboard.ui.IosKeyboardView
import dev.luma.keyboard.ui.rgb.AmbientLayer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="w393dp-h873dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AmbientLayerTest {
    /** Each invalidate stands in for one real frame: it draws the layer like IosKeyboardView.onDraw does. */
    private class FrameView(context: android.content.Context): View(context) {
        var redraws=0
        var layer: AmbientLayer?=null
        var simulatedWindowVisibility=VISIBLE
        private val target=Bitmap.createBitmap(216,90,Bitmap.Config.ARGB_8888)
        override fun getWindowVisibility()=simulatedWindowVisibility
        override fun invalidate(){redraws++;super.invalidate();layer?.draw(Canvas(target),target.width,target.height,true,SystemClock.uptimeMillis())}
    }
    private fun setup(): Triple<org.robolectric.android.controller.ActivityController<Activity>,FrameView,AmbientLayer> {
        val controller=Robolectric.buildActivity(Activity::class.java).setup().visible()
        val view=FrameView(controller.get());controller.get().setContentView(view)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200))
        assertTrue(view.isAttachedToWindow && view.isShown)
        val layer=AmbientLayer(view);view.layer=layer
        return Triple(controller,view,layer)
    }
    private fun setAnimatorScale(scale: Float)=ValueAnimator::class.java.getMethod("setDurationScale",Float::class.javaPrimitiveType).invoke(null,scale)

    @Test fun runsCappedAtThirtyFpsOnlyWhileVisibleAndStopsWhenOffHiddenOrDetached() {
        val (controller,view,layer)=setup();val looper=shadowOf(Looper.getMainLooper())
        val app=shadowOf(RuntimeEnvironment.getApplication());val receivers=app.registeredReceivers.size
        layer.update(RgbLightingOptions(true,RgbEffect.SMOKE))
        assertEquals("Power-saver receiver only while visible",receivers+1,app.registeredReceivers.size)
        view.invalidate() // first frame starts the loop
        val start=view.redraws;val clock=layer.field.time
        looper.idleFor(Duration.ofMillis(1000))
        val perSecond=view.redraws-start
        assertTrue("Expected ~30 frames/s, got $perSecond",perSecond in 20..32)
        assertTrue("Scene clock must advance",layer.field.time>clock)
        // Off.
        layer.update(RgbLightingOptions());looper.idleFor(Duration.ofMillis(100))
        var stopped=view.redraws;looper.idleFor(Duration.ofMillis(500));assertEquals(stopped,view.redraws)
        assertEquals(receivers,app.registeredReceivers.size);assertFalse(layer.pending)
        // Hidden view.
        layer.update(RgbLightingOptions(true,RgbEffect.KOI));view.invalidate()
        view.visibility=View.GONE;layer.refreshVisibility();looper.idleFor(Duration.ofMillis(100))
        stopped=view.redraws;looper.idleFor(Duration.ofMillis(500));assertEquals(stopped,view.redraws)
        assertEquals(receivers,app.registeredReceivers.size)
        // Hidden window (keyboard dismissed).
        view.visibility=View.VISIBLE;layer.refreshVisibility();view.invalidate()
        view.simulatedWindowVisibility=View.GONE;layer.refreshVisibility();looper.idleFor(Duration.ofMillis(100))
        stopped=view.redraws;looper.idleFor(Duration.ofMillis(500));assertEquals(stopped,view.redraws)
        // Shown again resumes; detach stops and unregisters.
        view.simulatedWindowVisibility=View.VISIBLE;layer.refreshVisibility();view.invalidate()
        val resumed=view.redraws;looper.idleFor(Duration.ofMillis(300));assertTrue(view.redraws>resumed)
        layer.detach();looper.idleFor(Duration.ofMillis(100));stopped=view.redraws
        looper.idleFor(Duration.ofMillis(500));assertEquals(stopped,view.redraws);assertEquals(receivers,app.registeredReceivers.size)
        controller.pause().stop().destroy()
    }
    @Test fun powerSaverAndReducedMotionShowAStillFrameWithoutTouchFeedback() {
        val (controller,view,layer)=setup();val looper=shadowOf(Looper.getMainLooper());val activity=controller.get()
        val power=shadowOf(activity.getSystemService(PowerManager::class.java))
        layer.update(RgbLightingOptions(true,RgbEffect.FIREFLIES));view.invalidate();looper.idleFor(Duration.ofMillis(200))
        power.setIsPowerSaveMode(true);activity.sendBroadcast(Intent(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED));looper.idleFor(Duration.ofMillis(100))
        val frozen=layer.field.time;val before=view.redraws
        looper.idleFor(Duration.ofMillis(600))
        assertEquals("Power saver: no frame loop",before,view.redraws);assertEquals(frozen,layer.field.time,0f)
        layer.touch(100f,40f);assertEquals("Still frame shows no touch feedback",0,layer.field.activeTouches)
        power.setIsPowerSaveMode(false);activity.sendBroadcast(Intent(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED));looper.idleFor(Duration.ofMillis(300))
        assertTrue("Leaving saver resumes",view.redraws>before+3)
        try {
            setAnimatorScale(0f);assertFalse(ValueAnimator.areAnimatorsEnabled())
            looper.idleFor(Duration.ofMillis(100));val still=view.redraws;val clock=layer.field.time
            looper.idleFor(Duration.ofMillis(600));assertEquals(still,view.redraws);assertEquals(clock,layer.field.time,0f)
            layer.touch(100f,40f);assertEquals(0,layer.field.activeTouches)
        }finally {setAnimatorScale(1f)}
        layer.detach();controller.pause().stop().destroy()
    }
    @Test fun touchStartsTheLoopImmediatelyAfterIdleAndMapsPixelsToTheBoard() {
        val (controller,view,layer)=setup();val looper=shadowOf(Looper.getMainLooper())
        layer.update(RgbLightingOptions(true,RgbEffect.SMOKE))
        layer.touch(view.height*1.5f,view.height*.25f)
        val i=(0 until 12).single {layer.field.touchAge[it]<1f}
        assertEquals(1.5f.coerceAtMost(layer.field.aspect),layer.field.touchX[i],1e-4f);assertEquals(.25f,layer.field.touchY[i],1e-4f)
        assertTrue("Touch must request a frame",layer.pending)
        looper.idleFor(Duration.ofMillis(50));assertTrue(view.redraws>0)
        layer.detach();controller.pause().stop().destroy()
    }

    // ---- IosKeyboardView integration ----
    private fun keyboard()=IosKeyboardView(RuntimeEnvironment.getApplication()).apply {
        updateState(KeyboardPreferences(preview=false),EditorPolicy(1),false,false)
        measure(View.MeasureSpec.makeMeasureSpec(786,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(1200,View.MeasureSpec.AT_MOST))
        layout(0,0,measuredWidth,measuredHeight)
    }
    private fun image(view: IosKeyboardView)=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888).also {view.draw(Canvas(it))}
    private fun keyBounds(view: IosKeyboardView,label: String)=(0..150).mapNotNull {view.accessibilityNodeProvider.createAccessibilityNodeInfo(it)}
        .first {it.text?.toString()==label}.let {Rect().apply {it.getBoundsInScreen(this)}}
    private fun tap(view: IosKeyboardView,x: Float,y: Float) {
        for(action in listOf(MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP))MotionEvent.obtain(1,2,action,x,y,0).also {view.onTouchEvent(it);it.recycle()}
    }
    @Test fun tappingAKeySpawnsSmokeAtThatSpotAndStillTypes() {
        val view=keyboard();val typed=mutableListOf<String>();view.onKey={typed.add(it)}
        view.updateState(view.preferences.copy(rgb=RgbLightingOptions(true,RgbEffect.SMOKE)),view.policy,false,false)
        val q=keyBounds(view,"q");tap(view,q.exactCenterX(),q.exactCenterY())
        assertEquals(listOf("q"),typed)
        val field=view.ambientScene.field
        assertEquals(4,field.activeBursts)
        val i=(0 until 12).single {field.touchAge[it]<1f}
        assertEquals(q.exactCenterX()/view.height,field.touchX[i],1e-3f);assertEquals(q.exactCenterY()/view.height,field.touchY[i],1e-3f)
    }
    @Test fun passwordFieldsGetNoTouchFeedback() {
        val view=keyboard()
        view.updateState(view.preferences.copy(rgb=RgbLightingOptions(true,RgbEffect.SMOKE)),EditorPolicy(0x81),false,false)
        val q=keyBounds(view,"q");tap(view,q.exactCenterX(),q.exactCenterY())
        assertFalse(view.ambientScene.field.hasTransients())
    }
    @Test fun everySceneRendersUnderTheKeysAndOffRestoresExactPixels() {
        val view=keyboard()
        for(theme in listOf(KeyboardTheme.DARK,KeyboardTheme.LIGHT)) {
            view.updateState(view.preferences.copy(theme=theme,rgb=RgbLightingOptions()),view.policy,false,false)
            val baseline=image(view)
            for(effect in RgbEffect.entries.filter {it.ambient}) {
                view.updateState(view.preferences.copy(rgb=RgbLightingOptions(true,effect,85)),view.policy,false,false)
                val scene=view.ambientScene.field
                repeat(150){scene.step(.033f)}
                val q=keyBounds(view,"q");val f=keyBounds(view,"f")
                tap(view,q.exactCenterX(),q.exactCenterY());tap(view,f.exactCenterX(),f.exactCenterY());scene.step(.25f)
                val lit=image(view)
                assertFalse("$effect must change the picture",baseline.sameAs(lit))
                save(lit,"ambient-${effect.name.lowercase()}-${theme.name.lowercase()}")
                lit.recycle()
            }
            view.updateState(view.preferences.copy(rgb=RgbLightingOptions()),view.policy,false,false)
            val restored=image(view);assertTrue("OFF must restore original pixels",baseline.sameAs(restored))
            baseline.recycle();restored.recycle()
        }
    }
    @Test @Config(sdk=[26]) @GraphicsMode(GraphicsMode.Mode.LEGACY) fun api26FallbackDrawsWithTwentyFpsBudget() {
        val view=keyboard();view.updateState(view.preferences.copy(rgb=RgbLightingOptions(true,RgbEffect.KOI)),view.policy,false,false)
        assertEquals(50L,view.ambientScene.frameIntervalMs)
        image(view).recycle();val values=mutableListOf<String>();view.onKey={values.add(it)}
        val q=keyBounds(view,"q");tap(view,q.exactCenterX(),q.exactCenterY());assertEquals(listOf("q"),values)
    }
    @Test fun sceneSelectionPersistsWithoutTouchingOtherSettings()=runBlocking {
        val store=SettingsStore(RuntimeEnvironment.getApplication())
        val original=KeyboardPreferences(rowHeight=60,options=TypingOptions(numberRow=true))
        store.save(original)
        for(effect in RgbEffect.entries.filter {it.ambient}) {
            val value=RgbLightingOptions(true,effect,40,4,false,RgbTone.CYAN);store.setRgb(value)
            val saved=store.preferences.first();assertEquals(value,saved.rgb);assertEquals(original,saved.copy(rgb=RgbLightingOptions()))
            assertEquals(value,RgbOptionsCodec.decode(RgbOptionsCodec.encode(value)))
        }
        store.save(KeyboardPreferences())
    }
    private fun save(bitmap: Bitmap,name: String) {
        val directory=java.io.File("build/ambient").apply {mkdirs()}
        java.io.File(directory,"$name.png").outputStream().use {bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}
    }
}
