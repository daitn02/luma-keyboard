package dev.luma.keyboard

import android.graphics.*
import android.view.*
import dev.luma.keyboard.engine.EditorPolicy
import dev.luma.keyboard.settings.*
import dev.luma.keyboard.ui.IosKeyboardView
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="w393dp-h873dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RgbLightingIntegrationTest {
    private fun create()=IosKeyboardView(RuntimeEnvironment.getApplication()).apply {
        updateState(KeyboardPreferences(preview=false),EditorPolicy(1),false,false)
        measure(View.MeasureSpec.makeMeasureSpec(786,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(1200,View.MeasureSpec.AT_MOST))
        layout(0,0,measuredWidth,measuredHeight)
    }
    private fun image(view: IosKeyboardView)=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888).also {view.draw(Canvas(it))}
    private fun savePreview(bitmap: Bitmap,name: String) {
        val directory=java.io.File("build/rgb-lighting").apply {mkdirs()}
        java.io.File(directory,"$name.png").outputStream().use {bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}
    }
    private fun keys(view: IosKeyboardView)=(0..150).mapNotNull {view.accessibilityNodeProvider.createAccessibilityNodeInfo(it)}.filter {it.text!=null}.map {it.text.toString() to Rect().apply {it.getBoundsInScreen(this)}}
    private fun tap(view: IosKeyboardView,label: String) {
        val bounds=keys(view).first {it.first==label}.second
        for(action in listOf(MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP))MotionEvent.obtain(1,2,action,bounds.exactCenterX(),bounds.exactCenterY(),0).also {view.onTouchEvent(it);it.recycle()}
    }
    @Test fun switchingOffRestoresExactPixelsAndLeavesTextCentersAlone() {
        val view=create()
        for(theme in listOf(KeyboardTheme.LIGHT,KeyboardTheme.DARK)) {
            view.updateState(view.preferences.copy(theme=theme),view.policy,false,false)
            val baseline=image(view);val geometry=keys(view)
            view.updateState(view.preferences.copy(rgb=RgbLightingOptions(true,RgbEffect.STATIC_RAINBOW,100)),view.policy,false,false)
            val lit=image(view);assertFalse("RGB should visibly color key edges",baseline.sameAs(lit));assertEquals(geometry,keys(view))
            savePreview(lit,"rgb-${theme.name.lowercase()}")
            val q=geometry.first {it.first=="q"}.second
            for(x in q.centerX()-4..q.centerX()+4)for(y in q.centerY()-4..q.centerY()+4)assertEquals("Glyph/fill must be unchanged",baseline.getPixel(x,y),lit.getPixel(x,y))
            view.updateState(view.preferences.copy(rgb=RgbLightingOptions()),view.policy,false,false)
            val restored=image(view);assertTrue("OFF must restore original pixels",baseline.sameAs(restored))
            baseline.recycle();lit.recycle();restored.recycle()
        }
    }
    @Test fun everyEffectKeepsTheSameKeysBoundsAndTapCallbacks() {
        val view=create();val geometry=keys(view);val values=mutableListOf<String>();view.onKey={values.add(it)}
        for(effect in RgbEffect.entries) {
            view.updateState(view.preferences.copy(rgb=RgbLightingOptions(true,effect)),view.policy,false,false)
            assertEquals(geometry,keys(view));values.clear()
            tap(view,"q");tap(view,"w");tap(view,"Dấu cách. Giữ để di chuyển con trỏ");tap(view,"Xóa");tap(view,"Xuống dòng")
            assertEquals(listOf("q","w","SPACE","DELETE","RETURN"),values)
            val bitmap=image(view);bitmap.recycle()
        }
    }
    @Test @Config(qualifiers="w873dp-h393dp-land-xhdpi") fun landscapeRgbPreservesGeometryAndOffRestoration() {
        val view=create();val old=keys(view);val baseline=image(view)
        view.updateState(view.preferences.copy(rgb=RgbLightingOptions(true,RgbEffect.RAINBOW_WAVE)),view.policy,false,false)
        assertEquals(old,keys(view));assertEquals(786,view.width)
        view.updateState(view.preferences.copy(rgb=RgbLightingOptions()),view.policy,false,false)
        val restored=image(view);assertTrue(baseline.sameAs(restored));baseline.recycle();restored.recycle()
    }
    @Test fun readOnlyLightingPreviewNeverActivatesKeys() {
        val view=create();val values=mutableListOf<String>();view.onKey={values.add(it)}
        view.updateState(view.preferences.copy(rgb=RgbLightingOptions(true,RgbEffect.RIPPLE)),view.policy,false,false)
        val bounds=keys(view).first {it.first=="q"}.second
        view.previewLightingAt(bounds.exactCenterX(),bounds.exactCenterY());assertTrue(values.isEmpty())
        image(view).recycle()
    }
    @Test @Config(sdk=[26]) @GraphicsMode(GraphicsMode.Mode.LEGACY) fun api26SupportsLightLayerWithoutChangingCallbacks() {
        val view=create();view.updateState(view.preferences.copy(rgb=RgbLightingOptions(true)),view.policy,false,false)
        image(view).recycle();val values=mutableListOf<String>();view.onKey={values.add(it)};tap(view,"q");assertEquals(listOf("q"),values)
    }
    @Test fun rgbPersistenceDoesNotChangeAnyOtherSettingAndCorruptionDefaultsOff()=runBlocking {
        val store=SettingsStore(RuntimeEnvironment.getApplication())
        val original=KeyboardPreferences(language=dev.luma.keyboard.engine.InputLanguage.RUSSIAN,enabledLanguages=listOf(dev.luma.keyboard.engine.InputLanguage.RUSSIAN,dev.luma.keyboard.engine.InputLanguage.ENGLISH),rowHeight=64,options=TypingOptions(numberRow=true,soundVolume=65))
        store.save(original)
        val value=RgbLightingOptions(true,RgbEffect.RIPPLE,80,2,false,RgbTone.BLUE);store.setRgb(value)
        val saved=store.preferences.first();assertEquals(value,saved.rgb);assertEquals(original,saved.copy(rgb=RgbLightingOptions()))
        assertFalse(RgbOptionsCodec.decode("broken json").enabled);assertFalse(RgbOptionsCodec.decode("{\"enabled\":true,\"effect\":\"FUTURE\"}").enabled)
        assertEquals(value,RgbOptionsCodec.decode(RgbOptionsCodec.encode(value)))
        store.save(KeyboardPreferences())
    }
}
