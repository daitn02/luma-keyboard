package dev.luma.keyboard

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import dev.luma.keyboard.settings.SettingsActivity
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="w393dp-h873dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsActivityTest {
    @Test fun composeSettingsLaunchAndRenderWithoutMaterialComponents() {
        val controller=Robolectric.buildActivity(SettingsActivity::class.java).setup().visible().windowFocusChanged(true)
        try {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))
            val decor=controller.get().window.decorView
            decor.measure(View.MeasureSpec.makeMeasureSpec(786,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(1746,View.MeasureSpec.EXACTLY))
            decor.layout(0,0,786,1746)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
            val bitmap=Bitmap.createBitmap(786,1746,Bitmap.Config.ARGB_8888)
            decor.draw(Canvas(bitmap))
            val file=File("build/test-screenshots/settings.png").apply { parentFile?.mkdirs() }
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) }
            assertTrue(controller.get().hasWindowFocus())
            assertTrue(file.length()>1000)
        } finally { controller.pause().stop().destroy() }
    }
}
