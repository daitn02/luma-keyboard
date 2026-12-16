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
            RgbEffect.SAKURA->drawSakura(canvas)
            RgbEffect.SNOW->drawSnow(canvas)
            RgbEffect.STARS->drawStars(canvas)
            RgbEffect.BUBBLES->drawBubbles(canvas)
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

    // ---- petals, snow, night sky, bubbles ----
    /** Unit cherry petal (length 1 along y, notched tip at -y); scaled/rotated per petal, never rebuilt. */
    private val petal=Path().apply {
        moveTo(0f,.5f);cubicTo(-.5f,.28f,-.44f,-.36f,-.13f,-.5f);lineTo(0f,-.36f);lineTo(.13f,-.5f);cubicTo(.44f,-.36f,.5f,.28f,0f,.5f);close()
    }
    private val vein=Path().apply {moveTo(0f,.44f);lineTo(0f,-.12f)}
    /** Dark front, dark back, light front, light back. Built once, on first use. */
    private val petalArt: Array<Bitmap> by lazy {Array(4) {k -> petalBitmap(dark=k<2,back=k%2==1)}}
    private fun petalBitmap(dark: Boolean,back: Boolean): Bitmap {
        val bitmap=Bitmap.createBitmap(PETAL_PX,PETAL_PX,Bitmap.Config.ARGB_8888);val c=Canvas(bitmap)
        c.translate(PETAL_PX/2f,PETAL_PX/2f);c.scale(PETAL_PX*.96f,PETAL_PX*.96f)
        val body=Paint(Paint.ANTI_ALIAS_FLAG)
        val sat=(if(dark).34f else .46f)+(if(back).12f else 0f)
        // Deeper pink at the base fading to near white at the notched tip, like a real cherry petal.
        body.shader=LinearGradient(0f,.5f,0f,-.5f,color(.955f,min(1f,sat+.2f),if(back).92f else 1f,1f),color(.96f,sat*.45f,1f,1f),Shader.TileMode.CLAMP)
        c.drawPath(petal,body)
        val line=Paint(Paint.ANTI_ALIAS_FLAG).apply {style=Paint.Style.STROKE;strokeCap=Paint.Cap.ROUND}
        line.strokeWidth=.05f;line.color=color(.96f,.55f,if(dark).9f else .8f,.55f);c.drawPath(vein,line)
        if(!dark){line.strokeWidth=.035f;line.color=color(.96f,.6f,.78f,.45f);c.drawPath(petal,line)}
        return bitmap
    }
    private fun drawSakura(canvas: Canvas) {
        val f=field;val t=f.time
        canvas.drawColor(if(dark)Color.argb((90*level).roundToInt(),70,22,52) else Color.argb((70*level).roundToInt(),255,214,228))
        // Soft blossom light drifting behind the petals.
        for(i in 0 until 4) {
            val x=(.15f+i*.27f)*f.aspect+sin(t*.12f+i*1.9f)*.15f;val y=.3f+.4f*((i*.53f)%1f)+cos(t*.1f+i)*.1f
            blob(canvas,x,y,.55f,.42f,color(.93f+i*.015f,if(dark).55f else .35f,1f,(if(dark).13f else .22f)*level))
        }
        spritePaint.xfermode=null
        for(i in 0 until AmbientField.PETALS) {
            val d=f.partDepth[i];val size=f.partSize[i]*h*1.9f
            // Tumbling: the petal turns in 3D, so its apparent width follows cos of the flip angle and the
            // underside (back) shows a slightly deeper pink. Pre-rendered petal bitmaps: a textured quad per petal
            // instead of re-rasterising a path at a new scale every frame.
            val flip=cos(f.partPhase[i]*1.3f);val width=max(.18f,abs(flip))
            val angle=(f.partPhase[i]*38f+i*47f)%360f
            val art=petalArt[(if(dark)0 else 2)+(if(flip<0f)1 else 0)]
            spritePaint.color=Color.WHITE;spritePaint.alpha=(255*(.55f+.45f*d)*(.5f+.5f*level)).roundToInt()
            canvas.save();canvas.translate(f.partX[i]*h,f.partY[i]*h);canvas.rotate(angle);canvas.scale(size*width/PETAL_PX,size/PETAL_PX)
            canvas.drawBitmap(art,-PETAL_PX/2f,-PETAL_PX/2f,spritePaint)
            canvas.restore()
        }
        spritePaint.alpha=255
        spritePaint.xfermode=if(dark)add else null
        for(i in 0 until AmbientField.MAX_TOUCHES) {
            val age=f.touchAge[i];if(age>=AmbientField.TOUCH_LIFE)continue
            val k=age/AmbientField.TOUCH_LIFE
            blob(canvas,f.touchX[i],f.touchY[i],.07f+.26f*k,.07f+.26f*k,color(.95f,.45f,1f,(if(dark).4f else .5f)*(1f-k)*(1f-k)*level))
        }
    }
    private fun drawSnow(canvas: Canvas) {
        val f=field;val t=f.time
        // Cold night (dark) or a pale winter sky (light) so white flakes always read.
        canvas.drawColor(if(dark)Color.argb((120*level).roundToInt(),10,24,52) else Color.argb((165*level).roundToInt(),70,104,160))
        for(i in 0 until 3)blob(canvas,(.2f+i*.32f)*f.aspect+sin(t*.08f+i)*.1f,.85f,.7f,.35f,color(.58f,.25f,1f,(if(dark).1f else .18f)*level))
        for(i in 0 until AmbientField.FLAKES) {
            val d=f.partDepth[i];val r=f.partSize[i]
            val a=(.35f+.65f*d)*(.55f+.45f*level)
            // Far flakes: a single soft dot; near flakes: glow plus a bright core (fake depth of field).
            if(d>.6f)blob(canvas,f.partX[i],f.partY[i],r*2.8f,r*2.8f,color(.58f,.12f,1f,a*.4f))
            blob(canvas,f.partX[i],f.partY[i],r*1.3f,r*1.3f,color(.58f,.04f,1f,min(1f,a*1.15f)))
        }
        for(i in 0 until AmbientField.MAX_TOUCHES) {
            val age=f.touchAge[i];if(age>=AmbientField.TOUCH_LIFE)continue
            val k=age/AmbientField.TOUCH_LIFE
            blob(canvas,f.touchX[i],f.touchY[i],.08f+.22f*k,.08f+.22f*k,color(.56f,.2f,1f,.35f*(1f-k)*(1f-k)*level))
        }
    }
    private fun drawStars(canvas: Canvas) {
        val f=field;val t=f.time
        // A night sky in both themes (stars need darkness), lighter on the light theme so the board stays airy.
        canvas.drawColor(if(dark)Color.argb((175*level).roundToInt(),6,8,30) else Color.argb((185*level).roundToInt(),24,32,78))
        spritePaint.xfermode=add
        // Nebula and a faint milky band across the sky.
        blob(canvas,f.aspect*.25f+sin(t*.03f)*.1f,.35f,.6f,.4f,color(.75f,.7f,.8f,.2f*level))
        blob(canvas,f.aspect*.72f+cos(t*.025f)*.1f,.6f,.7f,.45f,color(.58f,.75f,.8f,.18f*level))
        blob(canvas,f.aspect*.5f,.15f,.5f,.3f,color(.88f,.6f,.7f,.12f*level))
        for(i in 0 until 5){val u=i/4f;blob(canvas,u*f.aspect,.85f-u*.7f+sin(i*1.7f)*.05f,.42f,.15f,color(.62f,.2f,1f,.08f*level))}
        for(i in 0 until AmbientField.STARS) {
            val r=f.partSize[i];val tw=.45f+.55f*((sin(f.partPhase[i])+1f)*.5f).pow(2)
            val hue=if(f.partHue[i]<.6f).6f else if(f.partHue[i]<.85f).12f else .0f
            val sat=if(f.partHue[i]<.6f).08f else .3f
            val a=tw*(.5f+.5f*level)
            if(r>.0045f)blob(canvas,f.partX[i],f.partY[i],r*3f,r*3f,color(hue,sat+.2f,1f,a*.35f))
            blob(canvas,f.partX[i],f.partY[i],r,r,color(hue,sat,1f,a))
            if(r>.0075f) {
                // Brightest stars get a small diffraction cross.
                stroke.xfermode=add;stroke.strokeWidth=h*.0025f;stroke.color=color(hue,sat,1f,a*.55f)
                val x=f.partX[i]*h;val y=f.partY[i]*h;val l=r*h*(4f+3f*tw)
                canvas.drawLine(x-l,y,x+l,y,stroke);canvas.drawLine(x,y-l,x,y+l,stroke)
            }
        }
        stroke.xfermode=add
        for(i in 0 until AmbientField.STREAKS) {
            val age=f.streakAge[i];if(age>=AmbientField.STREAK_LIFE)continue
            val k=age/AmbientField.STREAK_LIFE;val fade=sin(k*PI.toFloat()).coerceAtLeast(0f)
            val x=f.streakX[i];val y=f.streakY[i];val vx=f.streakVX[i];val vy=f.streakVY[i]
            // Tail as a few fading segments behind the head, then a bright head.
            for(s in 0 until 6) {
                val a0=s*.045f;val a1=(s+1)*.045f
                stroke.strokeWidth=h*(.009f-s*.0012f);stroke.color=color(.6f,.25f,1f,fade*(.9f-s*.14f)*(.5f+.5f*level))
                canvas.drawLine((x-vx*a0)*h,(y-vy*a0)*h,(x-vx*a1)*h,(y-vy*a1)*h,stroke)
            }
            blob(canvas,x,y,.035f,.035f,color(.58f,.2f,1f,fade*level))
        }
        stroke.xfermode=null
        for(i in 0 until AmbientField.MAX_TOUCHES) {
            val age=f.touchAge[i];if(age>=AmbientField.TOUCH_LIFE)continue
            val k=age/AmbientField.TOUCH_LIFE
            blob(canvas,f.touchX[i],f.touchY[i],.05f+.2f*k,.05f+.2f*k,color(.6f,.3f,1f,.45f*(1f-k)*(1f-k)*level))
        }
        spritePaint.xfermode=if(dark)add else null
    }
    private fun drawBubbles(canvas: Canvas) {
        val f=field;val t=f.time
        canvas.drawColor(if(dark)Color.argb((110*level).roundToInt(),6,38,66) else Color.argb((80*level).roundToInt(),140,200,232))
        for(i in 0 until 3)blob(canvas,(.15f+i*.35f)*f.aspect+sin(t*.1f+i*2f)*.15f,.1f,.45f,.35f,color(.53f,.3f,1f,(if(dark).12f else .22f)*level))
        stroke.xfermode=null
        for(i in 0 until AmbientField.BUBBLES) {
            val r=f.partSize[i];val x=f.partX[i]*h;val y=f.partY[i]*h;val rp=r*h
            // Thin-film iridescence: the rim hue shifts around the bubble and over time.
            val hue=tint(f.partHue[i]+t*.04f,.08f)
            val a=.5f+.5f*level
            blob(canvas,f.partX[i],f.partY[i],r*1.05f,r*1.05f,color(hue,.35f,1f,(if(dark).12f else .18f)*a))
            stroke.strokeWidth=max(1.5f,rp*.09f)
            stroke.color=color(hue,if(dark).45f else .75f,if(dark)1f else .7f,(if(dark).7f else .85f)*a)
            canvas.drawCircle(x,y,rp,stroke)
            stroke.strokeWidth=max(1f,rp*.06f);stroke.color=color(hue+.3f,.5f,1f,.45f*a)
            canvas.drawArc(x-rp*.86f,y-rp*.86f,x+rp*.86f,y+rp*.86f,20f,110f,false,stroke)
            // Specular window highlight.
            blob(canvas,f.partX[i]-r*.38f,f.partY[i]-r*.4f,r*.28f,r*.2f,Color.argb((235*a).roundToInt(),255,255,255))
        }
        for(i in 0 until AmbientField.POPS) {
            val age=f.popAge[i];if(age>=AmbientField.POP_LIFE)continue
            val k=age/AmbientField.POP_LIFE;val fade=(1f-k)*(1f-k)
            val r=f.popR[i]*(1f+1.4f*k);val x=f.popX[i]*h;val y=f.popY[i]*h
            stroke.strokeWidth=max(1f,f.popR[i]*h*.08f*(1f-k));stroke.color=color(tint(f.popHue[i],.08f),.4f,1f,.8f*fade*level)
            canvas.drawCircle(x,y,r*h,stroke)
            // Spray of droplets.
            fill.color=color(tint(f.popHue[i],.08f),.3f,1f,.85f*fade*level)
            for(d in 0 until 8){val a=d*.785f+f.popHue[i]*3f;val rr=r*h*(1.15f+.25f*(d%2));canvas.drawCircle(x+cos(a)*rr,y+sin(a)*rr,max(1.5f,f.popR[i]*h*.08f),fill)}
        }
        for(i in 0 until AmbientField.MAX_TOUCHES) {
            val age=f.touchAge[i];if(age>=AmbientField.TOUCH_LIFE)continue
            val k=age/AmbientField.TOUCH_LIFE
            blob(canvas,f.touchX[i],f.touchY[i],.05f+.18f*k,.05f+.18f*k,color(tint(.5f+f.touchX[i]*.1f),.35f,1f,.35f*(1f-k)*(1f-k)*level))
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
        const val PETAL_PX=64
        fun softSprite(size: Int): Bitmap {
            // Gaussian-like falloff as a radial gradient into an ALPHA_8 mask; tinted at draw time by the paint colour.
            val bitmap=Bitmap.createBitmap(size,size,Bitmap.Config.ALPHA_8);val c=size/2f
            val stops=FloatArray(9){it/8f};val colors=IntArray(9){val d2=stops[it]*stops[it];Color.argb((255*exp(-3.2f*d2)*(1f-d2)).roundToInt(),255,255,255)}
            Canvas(bitmap).drawCircle(c,c,c,Paint(Paint.ANTI_ALIAS_FLAG).apply {shader=RadialGradient(c,c,c,colors,stops,Shader.TileMode.CLAMP)})
            return bitmap
        }
    }
}
