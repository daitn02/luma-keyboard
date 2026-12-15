package dev.luma.keyboard.ui.rgb

import android.animation.ValueAnimator
import android.content.*
import android.graphics.*
import android.os.PowerManager
import android.os.SystemClock
import android.view.View
import androidx.core.content.ContextCompat
import dev.luma.keyboard.settings.RgbLightingOptions

/** Cheap three-stroke glow over the cached faces. No blur, bitmap, layout or editor work per frame. */
internal class RgbLightLayer(private val view: View) {
    private val engine=RgbLightEngine()
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply {style=Paint.Style.STROKE}
    private val face=RectF()
    private var registered=false
    private var powerSave=false
    private var pending=false
    private val power=view.context.getSystemService(PowerManager::class.java)
    private val powerReceiver=object: BroadcastReceiver() {
        override fun onReceive(context: Context?,intent: Intent?) {powerSave=power?.isPowerSaveMode==true;stopFrames();view.invalidate()}
    }
    private val frame=Runnable {pending=false;if(visible())view.invalidate()}
    val enabled get()=engine.options.enabled && !engine.options.effect.ambient
    private fun visible()=enabled && view.isAttachedToWindow && view.isShown && view.windowVisibility==View.VISIBLE
    fun update(value: RgbLightingOptions){engine.configure(value);refreshVisibility()}
    fun refreshVisibility() {
        if(visible()) {
            if(!registered) {
                powerSave=power?.isPowerSaveMode==true
                ContextCompat.registerReceiver(view.context,powerReceiver,IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),ContextCompat.RECEIVER_NOT_EXPORTED)
                registered=true
            }
        }else {
            stopFrames();engine.clear()
            if(registered){view.context.unregisterReceiver(powerReceiver);registered=false}
        }
    }
    fun clear(){stopFrames();engine.clear()}
    fun detach(){clear();if(registered){view.context.unregisterReceiver(powerReceiver);registered=false}}
    private fun stopFrames(){if(pending)view.removeCallbacks(frame);pending=false}
    private fun motion()=!powerSave && ValueAnimator.areAnimatorsEnabled()
    fun press(x: Float,y: Float){if(enabled && motion())engine.press(x,y,SystemClock.uptimeMillis())}
    fun drawKey(canvas: Canvas,bounds: RectF,insetX: Float,insetY: Float,radius: Float,unit: Float,x: Float,y: Float,now: Long) {
        val color=engine.color(x,y,now,motion())
        val alpha=Color.alpha(color)
        if(alpha==0)return
        face.set(bounds);face.inset(insetX,insetY)
        canvas.save();canvas.clipRect(bounds)
        paint.color=color
        paint.strokeWidth=5.5f*unit;paint.alpha=alpha/7;canvas.drawRoundRect(face,radius,radius,paint)
        paint.strokeWidth=3f*unit;paint.alpha=alpha/3;canvas.drawRoundRect(face,radius,radius,paint)
        paint.strokeWidth=1.2f*unit;paint.alpha=alpha;canvas.drawRoundRect(face,radius,radius,paint)
        canvas.restore()
    }
    fun finishFrame(now: Long,active: Boolean) {
        if(!active || !visible() || !engine.needsAnimation(now,motion())){stopFrames();return}
        if(!pending){pending=true;view.postOnAnimationDelayed(frame,32L)}
    }
}
