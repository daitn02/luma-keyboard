package dev.luma.keyboard.ui.rgb

import android.animation.ValueAnimator
import android.content.*
import android.graphics.*
import android.os.Build
import android.os.PowerManager
import android.view.Choreographer
import android.view.View
import androidx.core.content.ContextCompat
import dev.luma.keyboard.settings.RgbEffect
import dev.luma.keyboard.settings.RgbLightingOptions
import kotlin.math.*

/**
 * Animated scene painted beneath the (translucent) key faces. Owns its frame loop:
 * runs only while the view is attached, shown and its window visible; stops in power saver or when the system
 * disables animations (a still frame is drawn instead); never more often than [frameIntervalMs].
 * Per frame: one simulation step plus sprite/path draws, no allocation, no blur, no editor access.
 */
internal class AmbientLayer(private val view: View) {
    val field=AmbientField()
    var options=RgbLightingOptions();private set
    val enabled get()=options.enabled && options.effect.ambient
    /** 30 FPS on hardware-cached keyboards (API 29+); 20 FPS where every frame re-draws all key faces. */
    val frameIntervalMs=if(Build.VERSION.SDK_INT>=29)33L else 50L
    private var registered=false
    private var powerSave=false
    var pending=false;private set
    private var lastStep=0L
    private val power=view.context.getSystemService(PowerManager::class.java)
    private val powerReceiver=object: BroadcastReceiver() {
        override fun onReceive(context: Context?,intent: Intent?) {powerSave=power?.isPowerSaveMode==true;stopFrames();lastStep=0L;view.invalidate()}
    }
    private val choreographer=Choreographer.getInstance()
    private var lastFrameNanos=0L
    /** Vsync-aligned pacing: draw once at least [frameIntervalMs] minus half a 120 Hz frame has passed, else wait a vsync. */
    private val frame=object: Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            pending=false
            if(!visible())return
            if(frameTimeNanos-lastFrameNanos>=(frameIntervalMs*1_000_000L-4_000_000L)){lastFrameNanos=frameTimeNanos;view.invalidate()}
            else {pending=true;choreographer.postFrameCallback(this)}
        }
    }

    // Frame statistics (draw cost only), for QA/profiling. No content, just durations.
    var frames=0L;private set
    var totalDrawNanos=0L;private set
    var maxDrawNanos=0L;private set
    fun resetStats(){frames=0;totalDrawNanos=0;maxDrawNanos=0}

    fun visible()=enabled && view.isAttachedToWindow && view.isShown && view.windowVisibility==View.VISIBLE
    fun motion()=!powerSave && ValueAnimator.areAnimatorsEnabled()
    fun update(value: RgbLightingOptions) {
        val clean=value.normalized()
        if(clean!=options){options=clean;field.configure(if(clean.enabled)clean.effect else null,clean.speed);lastStep=0L}
        refreshVisibility()
    }
    fun refreshVisibility() {
        if(visible()) {
            if(!registered) {
                powerSave=power?.isPowerSaveMode==true
                ContextCompat.registerReceiver(view.context,powerReceiver,IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),ContextCompat.RECEIVER_NOT_EXPORTED)
                registered=true
            }
        }else {
            stopFrames();field.clearTouches();lastStep=0L
            if(registered){view.context.unregisterReceiver(powerReceiver);registered=false}
        }
    }
    fun clear(){stopFrames();field.clearTouches();lastStep=0L}
    fun detach(){clear();if(registered){view.context.unregisterReceiver(powerReceiver);registered=false}}
    private fun stopFrames(){if(pending)choreographer.removeFrameCallback(frame);pending=false}
    /** Key-down in view pixels. Ignored in static mode: a still picture shows no touch feedback. */
    fun touch(x: Float,y: Float) {
        if(!enabled || !motion() || view.height<=0)return
        field.resize(view.width.toFloat(),view.height.toFloat())
        field.touch(x/view.height,y/view.height)
        if(!pending && visible()){lastFrameNanos=0L;pending=true;choreographer.postFrameCallback(frame)}
    }

    // ---- rendering ----
    private val sprite: Bitmap by lazy {softSprite(64)}
    private val spritePaint=Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val fill=Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke=Paint(Paint.ANTI_ALIAS_FLAG).apply {style=Paint.Style.STROKE;strokeCap=Paint.Cap.ROUND;strokeJoin=Paint.Join.ROUND}
    private val add=PorterDuffXfermode(PorterDuff.Mode.ADD)
    private val dst=RectF()
    private val hsv=FloatArray(3)
    private var dark=true
    private var h=1f
    private var level=1f

    /** Draws the scene for this frame and schedules the next one. [now] is uptime millis. */
    fun draw(canvas: Canvas,width: Int,height: Int,dark: Boolean,now: Long) {
        if(!enabled || width<=0 || height<=0)return
        val started=System.nanoTime()
        field.resize(width.toFloat(),height.toFloat())
        val moving=motion() && visible()
        if(moving) {
            if(lastStep!=0L)field.step((now-lastStep)/1000f)
            lastStep=now
        }else lastStep=0L
        this.dark=dark;h=height.toFloat();level=options.brightness/100f
        canvas.save();canvas.clipRect(0f,0f,width.toFloat(),h)
        spritePaint.xfermode=if(dark)add else null
        when(options.effect) {
            RgbEffect.SMOKE->drawSmoke(canvas)
            RgbEffect.KOI->drawKoi(canvas)
            RgbEffect.WATER->drawWater(canvas)
            RgbEffect.AURORA->drawAurora(canvas,width)
            RgbEffect.FIREFLIES->drawFireflies(canvas)
            else->Unit
        }
        canvas.restore()
        val cost=System.nanoTime()-started
        frames++;totalDrawNanos+=cost;if(cost>maxDrawNanos)maxDrawNanos=cost
        if(moving && !pending) {
            // Sleep through most of the interval, then let the vsync callback pick the exact frame.
            pending=true;choreographer.postFrameCallbackDelayed(frame,max(0L,frameIntervalMs-14L))
        }
    }
    private fun color(hue: Float,saturation: Float,value: Float,alpha: Float): Int {
        hsv[0]=((hue%1f+1f)%1f)*360f;hsv[1]=saturation;hsv[2]=value
        return Color.HSVToColor((255*alpha.coerceIn(0f,1f)).roundToInt(),hsv)
    }
    /** Hue for tinted scenes: rainbow drifts with [shift]; a tone stays within ±[spread] of the chosen colour. */
    private fun tint(shift: Float,spread: Float=.06f)=if(options.rainbow)shift else options.tone.hue/360f+sin(shift*6.283f)*spread
    private fun blob(canvas: Canvas,x: Float,y: Float,rx: Float,ry: Float,color: Int) {
        if(Color.alpha(color)==0)return
        spritePaint.color=color
        dst.set((x-rx)*h,(y-ry)*h,(x+rx)*h,(y+ry)*h);canvas.drawBitmap(sprite,null,dst,spritePaint)
    }
    private fun drawSmoke(canvas: Canvas) {
        val f=field;val t=f.time;val base=if(dark).26f else .30f
        for(i in 0 until AmbientField.PUFFS) {
            val hue=tint(f.puffHue[i]+t*.03f+f.puffX[i]/f.aspect*.35f)
            val r=f.puffR[i];val wobX=cos(t*.4f+i)*r*.35f;val wobY=sin(t*.33f+i*1.3f)*r*.3f
            val c=color(hue,if(dark).78f else .62f,1f,base*level)
            blob(canvas,f.puffX[i]+wobX,f.puffY[i]+wobY,r*1.25f,r*.95f,c)
            blob(canvas,f.puffX[i]-wobX*.8f,f.puffY[i]-wobY,r*.8f,r*1.05f,color(hue+.05f,if(dark).7f else .58f,1f,base*.8f*level))
        }
        for(i in 0 until AmbientField.BURSTS) {
            val age=f.burstAge[i];if(age>=BURST_LIFE)continue
            val k=age/BURST_LIFE;val fade=(1f-k).pow(1.5f)
            val r=.12f+.42f*(1f-exp(-age*2.2f))
            blob(canvas,f.burstX[i],f.burstY[i],r,r*.9f,color(tint(f.burstHue[i]+k*.08f),.75f,1f,(if(dark).42f else .6f)*fade*level))
        }
        // The press itself: a short bright bloom that lights the glass from beneath.
        for(i in 0 until AmbientField.MAX_TOUCHES) {
            val age=f.touchAge[i];if(age>=AmbientField.TOUCH_LIFE || !f.touchUser[i])continue
            val k=age/AmbientField.TOUCH_LIFE;val fade=(1f-k)*(1f-k)
            val r=.1f+.32f*k
            blob(canvas,f.touchX[i],f.touchY[i],r,r,color(tint(t*.05f+f.touchX[i]*.1f),.4f,1f,(if(dark).55f else .75f)*fade*level))
        }
    }
    private fun drawWater(canvas: Canvas) {
        val f=field;val t=f.time
        // Caustic shimmer: slowly orbiting soft highlights.
        for(i in 0 until 9) {
            val x=(i*.37f%1f)*f.aspect+sin(t*.23f+i*2.1f)*.25f;val y=(i*.61f%1f)+cos(t*.19f+i*1.3f)*.2f
            blob(canvas,x,y,.38f,.26f,color(tint(.52f+i*.03f+t*.01f,.04f),.55f,if(dark).8f else 1f,(if(dark).16f else .2f)*level))
        }
        stroke.xfermode=null
        for(i in 0 until AmbientField.MAX_TOUCHES) {
            val age=f.touchAge[i];if(age>=AmbientField.TOUCH_LIFE)continue
            val k=age/AmbientField.TOUCH_LIFE;val fade=(1f-k)*(1f-k)*(if(f.touchUser[i])1f else .45f)
            val hue=tint(.5f+f.touchX[i]*.12f+i*.05f,.04f)
            if(f.touchUser[i])blob(canvas,f.touchX[i],f.touchY[i],.08f+.2f*k,.08f+.2f*k,color(hue,.4f,1f,.55f*fade*level))
            for(ring in 0 until 3) {
                val r=(age*.55f-ring*.07f);if(r<=0f)continue
                stroke.strokeWidth=h*(.014f-.003f*ring)*(1f-k*.6f)
                stroke.color=color(hue,if(dark).45f else .7f,if(dark)1f else .75f,(.8f-ring*.22f)*fade*level)
                canvas.drawCircle(f.touchX[i]*h,f.touchY[i]*h,r*h,stroke)
            }
        }
    }
    private fun drawAurora(canvas: Canvas,width: Int) {
        val f=field;val t=f.time;val columns=max(8,min(12,width/90))
        if(dark)for(i in 0 until 18){val x=(i*.618f%1f)*f.aspect;val y=(i*.383f%1f)*.9f;val tw=.5f+.5f*sin(t*1.3f+i*2.7f)
            blob(canvas,x,y,.012f,.012f,color(0f,0f,1f,.55f*tw*level))}
        // Four curtains (green, teal, blue, rose); hues drift along x and over time, upper fringe shifts to violet/red.
        for(curtain in 0 until 4) {
            val base=.28f+curtain*.16f;val hueBase=AURORA_HUES[curtain]
            // Wide landscape boards: widen each column with the spacing so curtains stay continuous, not striped.
            val rx=max(.16f,f.aspect*1.1f/(columns-1f)*.95f)
            for(j in 0 until columns) {
                val x=j/(columns-1f)*f.aspect*1.1f-.05f
                val y=base+.12f*sin(x*1.3f+t*.35f*(curtain+1)+curtain*2f)+.05f*sin(x*3.1f-t*.5f)
                val surge=f.surgeAt(x)
                val pulse=.45f+.55f*((sin(x*2.2f+t*.6f+curtain*1.7f)+1f)*.5f)
                val a=(if(dark).21f else .34f)*(pulse+surge*.8f)*level
                val hue=hueBase+.1f*sin(x*.8f+t*.15f+curtain*1.3f)+.04f*x/f.aspect
                blob(canvas,x,y,rx,.4f+.1f*pulse,color(hue,if(dark).88f else .92f,if(dark)1f else .95f,a))
                if(j%2==0)blob(canvas,x,y-.24f,rx*1.1f,.26f,color(hue+.16f,.8f,1f,a*.5f))
            }
        }
    }
    private fun drawFireflies(canvas: Canvas) {
        val f=field
        for(i in 0 until AmbientField.FLIES) {
            val g=f.flyGlow(i);val hue=if(options.rainbow)f.flyHue[i]+f.time*.02f else options.tone.hue/360f
            if(dark) {
                blob(canvas,f.flyX[i],f.flyY[i],.075f,.075f,color(hue,.75f,1f,.55f*g*level))
                blob(canvas,f.flyX[i],f.flyY[i],.016f,.016f,color(hue,.25f,1f,min(1f,(.4f+.6f*g)*(.5f+.5f*level))))
            }else {
                // On a light board a pale glow vanishes: use a saturated, slightly deeper halo and a coloured core.
                blob(canvas,f.flyX[i],f.flyY[i],.095f,.095f,color(hue,1f,.95f,.62f*g*level))
                blob(canvas,f.flyX[i],f.flyY[i],.038f,.038f,color(hue,1f,.9f,min(1f,.9f*g*(.5f+.5f*level))))
                blob(canvas,f.flyX[i],f.flyY[i],.018f,.018f,color(hue,.55f,1f,min(1f,(.5f+.5f*g)*(.5f+.5f*level))))
            }
        }
        for(i in 0 until AmbientField.MAX_TOUCHES) {
            val age=f.touchAge[i];if(age>=AmbientField.TOUCH_LIFE)continue
            val k=age/AmbientField.TOUCH_LIFE
            blob(canvas,f.touchX[i],f.touchY[i],.06f+.3f*k,.06f+.3f*k,color(tint(.14f+f.touchX[i]*.1f),if(dark).5f else .9f,1f,(if(dark).4f else .55f)*(1f-k)*(1f-k)*level))
        }
    }

    // ---- koi ----
    private val koi=KoiArt()
    private fun drawKoi(canvas: Canvas) {
        val f=field;val t=f.time
        // Pond depth and drifting caustics.
        val deep=if(dark)Color.argb((150*level).roundToInt(),10,72,72) else Color.argb((95*level).roundToInt(),90,175,170)
        // One flat tint instead of two screen-sized sprites: same pond colour, far less fill/overdraw.
        canvas.drawColor(deep)
        spritePaint.xfermode=if(dark)add else null
        // Caustic light rippling over the pond floor: many small, stretched, drifting highlights.
        for(i in 0 until 14) {
            val x=(i*.37f%1f)*f.aspect+sin(t*.22f+i*2.3f)*.22f;val y=(i*.61f%1f)+cos(t*.17f+i)*.18f
            val w=.07f+.06f*((i*7)%5)/4f;val stretch=1.6f+sin(t*.5f+i)*.6f
            blob(canvas,x,y,w*stretch,w,Color.argb(((if(dark)40 else 50)*level).roundToInt(),150,235,215))
        }
        spritePaint.xfermode=null
        for(fish in 0 until AmbientField.FISH)drawFish(canvas,fish)
        // Lily pads float above the fish, so koi visibly pass underneath them.
        for(i in 0 until 2) {
            val cx=(if(i==0).18f else .82f)*f.aspect+sin(t*.07f+i*3f)*.06f;val cy=(if(i==0).78f else .22f)+cos(t*.05f+i)*.04f
            val r=(if(i==0).15f else .11f)*h;val rot=t*4f+i*140f
            fill.color=if(dark)Color.argb((160*(.5f+.5f*level)).roundToInt(),38,96,52) else Color.argb((150*(.5f+.5f*level)).roundToInt(),96,160,92)
            canvas.drawArc(cx*h-r,cy*h-r,cx*h+r,cy*h+r,rot,325f,true,fill)
            stroke.xfermode=null;stroke.strokeWidth=h*.004f;stroke.color=if(dark)Color.argb(90,120,190,120) else Color.argb(110,60,120,60)
            canvas.drawArc(cx*h-r*.92f,cy*h-r*.92f,cx*h+r*.92f,cy*h+r*.92f,rot+20f,280f,false,stroke)
        }
        stroke.xfermode=null
        for(i in 0 until AmbientField.MAX_TOUCHES) {
            val age=f.touchAge[i];if(age>=AmbientField.TOUCH_LIFE)continue
            val k=age/AmbientField.TOUCH_LIFE
            for(ring in 0 until 2) {
                val r=age*.45f-ring*.08f;if(r<=0f)continue
                stroke.strokeWidth=h*.008f*(1f-k*.5f)
                stroke.color=Color.argb((150*(1f-k)*(1f-k)*(1f-ring*.4f)*level).roundToInt(),220,245,255)
                canvas.drawCircle(f.touchX[i]*h,f.touchY[i]*h,r*h,stroke)
            }
        }
    }
    private fun drawFish(canvas: Canvas,fish: Int) {
        val f=field;val n=AmbientField.SPINE;val sx=f.spineX[fish];val sy=f.spineY[fish]
        val heading=f.fishHeading[fish]
        // The follow-the-leader trail lags behind in a turn; its direction tells how far the tail sweeps round.
        val trail=atan2(sy[0]-sy[n-1],sx[0]-sx[n-1])
        var bend=(trail-heading)%(2f*PI.toFloat());if(bend>PI)bend-=2f*PI.toFloat();if(bend< -PI)bend+=2f*PI.toFloat()
        val depth=f.fishDepth[fish]
        val alpha=(.6f+.4f*depth)*(.55f+.45f*level)
        koi.draw(canvas,f.fishPattern[fish],sx[0]*h,sy[0]*h,heading,bend.coerceIn(-1f,1f),f.fishPhase[fish],f.fishLength[fish]*h*1.35f,depth,alpha,dark)
    }
    private companion object {
        val AURORA_HUES=floatArrayOf(.36f,.48f,.6f,.88f)
        fun softSprite(size: Int): Bitmap {
            // Gaussian-like falloff as a radial gradient into an ALPHA_8 mask; tinted at draw time by the paint colour.
            val bitmap=Bitmap.createBitmap(size,size,Bitmap.Config.ALPHA_8);val c=size/2f
            val stops=FloatArray(9){it/8f};val colors=IntArray(9){val d2=stops[it]*stops[it];Color.argb((255*exp(-3.2f*d2)*(1f-d2)).roundToInt(),255,255,255)}
            Canvas(bitmap).drawCircle(c,c,c,Paint(Paint.ANTI_ALIAS_FLAG).apply {shader=RadialGradient(c,c,c,colors,stops,Shader.TileMode.CLAMP)})
            return bitmap
        }
    }
}
