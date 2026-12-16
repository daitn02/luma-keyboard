package dev.luma.keyboard.ui.rgb

import dev.luma.keyboard.settings.RgbEffect
import kotlin.math.*
import kotlin.random.Random

/**
 * Pure simulation behind the "under the keys" scenes. No Android types, so every rule is JVM-testable.
 *
 * World units: the view height is 1, the width is [aspect]. Holds only positions/ages of at most [MAX_TOUCHES]
 * transient touches; never characters, key IDs or editor content.
 */
internal class AmbientField(private val seed: Int=7) {
    companion object {
        const val MAX_TOUCHES=12
        const val TOUCH_LIFE=1.8f
        const val PUFFS=14
        const val BURSTS=24
        const val FISH=5
        const val SPINE=10
        const val FLIES=26
        /** Shared particle pool for petals, snowflakes, stars and bubbles (each scene uses its own count). */
        const val PARTS=72
        const val PETALS=30
        const val FLAKES=68
        const val STARS=70
        const val BUBBLES=22
        const val STREAKS=6
        const val STREAK_LIFE=1.1f
        const val POPS=10
        const val POP_LIFE=.55f
        /** Larger frame gaps (app switch, GC pause) are treated as one ordinary frame so nothing teleports. */
        const val MAX_STEP=.1f
    }
    var effect: RgbEffect?=null;private set
    var aspect=2.4f;private set
    var speedScale=1f;private set
    /** Simulated seconds; drives every periodic motion so a static fallback frame is fully deterministic. */
    var time=0f;private set
    private var random=Random(seed)

    // Transient touches shared by every scene (smoke glow, water rings, koi startle, aurora surge, firefly flare).
    val touchX=FloatArray(MAX_TOUCHES);val touchY=FloatArray(MAX_TOUCHES);val touchAge=FloatArray(MAX_TOUCHES){TOUCH_LIFE}
    val touchUser=BooleanArray(MAX_TOUCHES)
    private var nextTouch=0
    val activeTouches get()=touchAge.count {it<TOUCH_LIFE}

    // Smoke: slow ambient puffs plus short-lived bursts pushed out of each touch.
    val puffX=FloatArray(PUFFS);val puffY=FloatArray(PUFFS);val puffVX=FloatArray(PUFFS);val puffVY=FloatArray(PUFFS)
    val puffR=FloatArray(PUFFS);val puffHue=FloatArray(PUFFS)
    val burstX=FloatArray(BURSTS);val burstY=FloatArray(BURSTS);val burstVX=FloatArray(BURSTS);val burstVY=FloatArray(BURSTS)
    val burstAge=FloatArray(BURSTS){BURST_LIFE};val burstHue=FloatArray(BURSTS)
    private var nextBurst=0
    val activeBursts get()=burstAge.count {it<BURST_LIFE}

    // Koi: head + follow-the-leader spine; [fishDepth] 0.6..1 scales size and shadow offset.
    val spineX=Array(FISH){FloatArray(SPINE)};val spineY=Array(FISH){FloatArray(SPINE)}
    val fishHeading=FloatArray(FISH);val fishSpeed=FloatArray(FISH);val fishPhase=FloatArray(FISH)
    val fishLength=FloatArray(FISH);val fishDepth=FloatArray(FISH);val fishPattern=IntArray(FISH)
    private val fishTarget=FloatArray(FISH);private val fishTimer=FloatArray(FISH);private val fishBoost=FloatArray(FISH);private val fishCalm=FloatArray(FISH)
    /** Recent typing intensity; koi get used to steady typing and stop reacting (habituation). */
    var koiStir=0f;private set

    // Fireflies.
    val flyX=FloatArray(FLIES);val flyY=FloatArray(FLIES);val flyVX=FloatArray(FLIES);val flyVY=FloatArray(FLIES)
    val flyPhase=FloatArray(FLIES);val flyRate=FloatArray(FLIES);val flyEnergy=FloatArray(FLIES);val flyHue=FloatArray(FLIES)
    private var rainTimer=0f

    // Petals / snow / stars / bubbles: one pool, meaning depends on the scene. [partDepth] 0.35..1 is parallax.
    val partX=FloatArray(PARTS);val partY=FloatArray(PARTS);val partVX=FloatArray(PARTS);val partVY=FloatArray(PARTS)
    val partSize=FloatArray(PARTS);val partPhase=FloatArray(PARTS);val partRate=FloatArray(PARTS);val partDepth=FloatArray(PARTS)
    val partHue=FloatArray(PARTS);val partSpin=FloatArray(PARTS)
    /** Particles the current scene uses. */
    val partCount get()=when(effect){RgbEffect.SAKURA->PETALS;RgbEffect.SNOW->FLAKES;RgbEffect.STARS->STARS;RgbEffect.BUBBLES->BUBBLES;else->0}
    // Shooting stars.
    val streakX=FloatArray(STREAKS);val streakY=FloatArray(STREAKS);val streakVX=FloatArray(STREAKS);val streakVY=FloatArray(STREAKS)
    val streakAge=FloatArray(STREAKS){STREAK_LIFE}
    private var nextStreak=0;private var streakTimer=0f
    val activeStreaks get()=streakAge.count {it<STREAK_LIFE}
    // Bubble pops.
    val popX=FloatArray(POPS);val popY=FloatArray(POPS);val popR=FloatArray(POPS);val popAge=FloatArray(POPS){POP_LIFE};val popHue=FloatArray(POPS)
    private var nextPop=0
    val activePops get()=popAge.count {it<POP_LIFE}

    fun configure(effect: RgbEffect?,speed: Int) {
        speedScale=.45f+.2f*speed.coerceIn(1,5)
        val ambient=effect?.takeIf {it.ambient}
        if(ambient!=this.effect){this.effect=ambient;reset()}
    }
    fun resize(width: Float,height: Float) {
        if(width<=0f || height<=0f || !width.isFinite() || !height.isFinite())return
        val next=(width/height).coerceIn(.5f,6f)
        if(abs(next-aspect)<1e-3f)return
        val scale=next/aspect;aspect=next
        for(i in 0 until PUFFS)puffX[i]*=scale
        for(i in 0 until FLIES)flyX[i]*=scale
        for(i in 0 until PARTS)partX[i]*=scale
        for(f in 0 until FISH)for(s in 0 until SPINE)spineX[f][s]*=scale
        clearTouches()
    }
    /** Back to the seeded start; used on effect change so a static fallback frame is always the same picture. */
    fun reset() {
        random=Random(seed);time=0f;rainTimer=0f;clearTouches()
        for(i in 0 until PUFFS) {
            puffX[i]=random.nextFloat()*aspect;puffY[i]=random.nextFloat()
            puffVX[i]=0f;puffVY[i]=0f;puffR[i]=.28f+random.nextFloat()*.26f;puffHue[i]=random.nextFloat()
        }
        for(f in 0 until FISH) {
            fishDepth[f]=.62f+.38f*f/(FISH-1f)
            fishLength[f]=(.36f+random.nextFloat()*.12f)*fishDepth[f]
            fishPattern[f]=(f*2+seed+1)%5
            fishHeading[f]=random.nextFloat()*2f*PI.toFloat();fishTarget[f]=fishHeading[f]
            fishSpeed[f]=0f;fishPhase[f]=random.nextFloat()*6f;fishTimer[f]=1f+random.nextFloat()*3f;fishBoost[f]=0f
            val hx=(.15f+.7f*random.nextFloat())*aspect;val hy=.2f+.6f*random.nextFloat()
            val seg=fishLength[f]/(SPINE-1)
            for(s in 0 until SPINE){spineX[f][s]=hx-cos(fishHeading[f])*seg*s;spineY[f][s]=hy-sin(fishHeading[f])*seg*s}
        }
        streakTimer=2f
        for(i in 0 until PARTS)spawnPart(i,random.nextFloat()*aspect,random.nextFloat()*1.1f-.05f)
        for(i in 0 until FLIES) {
            flyX[i]=random.nextFloat()*aspect;flyY[i]=random.nextFloat();flyVX[i]=0f;flyVY[i]=0f
            flyPhase[i]=random.nextFloat()*6.283f;flyRate[i]=.6f+random.nextFloat()*.9f;flyEnergy[i]=0f;flyHue[i]=random.nextFloat()
        }
    }
    fun clearTouches() {
        touchAge.fill(TOUCH_LIFE);burstAge.fill(BURST_LIFE);streakAge.fill(STREAK_LIFE);popAge.fill(POP_LIFE);nextStreak=0;nextPop=0;flyEnergy.fill(0f);fishBoost.fill(0f);fishCalm.fill(0f);koiStir=0f;nextTouch=0;nextBurst=0
    }
    /** A key-down at world coordinates (height units). Non-finite input is ignored. */
    fun touch(x: Float,y: Float) {
        val e=effect ?: return
        if(!x.isFinite() || !y.isFinite())return
        val px=x.coerceIn(0f,aspect);val py=y.coerceIn(0f,1f)
        addTouch(px,py,true)
        when(e) {
            RgbEffect.SMOKE->{
                // Puff out of the press and shove nearby smoke aside, so the cloud visibly "opens" at the finger.
                val baseHue=random.nextFloat()
                repeat(4) {k ->
                    val angle=k*PI.toFloat()/2f+random.nextFloat()*.8f;val speed=.32f+random.nextFloat()*.18f
                    val i=nextBurst;nextBurst=(nextBurst+1)%BURSTS
                    burstX[i]=px;burstY[i]=py;burstVX[i]=cos(angle)*speed;burstVY[i]=sin(angle)*speed;burstAge[i]=0f
                    burstHue[i]=baseHue+k*.06f
                }
                for(i in 0 until PUFFS) {
                    val dx=puffX[i]-px;val dy=puffY[i]-py;val d=hypot(dx,dy)
                    if(d<.6f && d>1e-4f){val push=.35f*(1f-d/.6f);puffVX[i]+=dx/d*push;puffVY[i]+=dy/d*push}
                }
            }
            RgbEffect.KOI->{
                // Koi are calm: only the nearest fish close to the ripple reacts, gently, then ignores touches for a
                // while; steady typing habituates the pond so fish keep cruising instead of darting on every key.
                koiStir=min(6f,koiStir+1f)
                val habituated=koiStir>3f
                var nearest=-1;var best=.32f
                for(f in 0 until FISH){val d=hypot(spineX[f][0]-px,spineY[f][0]-py);if(d<best && fishCalm[f]<=0f){best=d;nearest=f}}
                if(nearest>=0 && !habituated) {
                    val f=nearest
                    val away=atan2(spineY[f][0]-py,spineX[f][0]-px)
                    fishTarget[f]=fishHeading[f]+angleDelta(fishHeading[f],away).coerceIn(-1.2f,1.2f)
                    fishBoost[f]=.6f;fishTimer[f]=2f;fishCalm[f]=3f
                }
            }
            RgbEffect.FIREFLIES->for(i in 0 until FLIES) {
                val dx=flyX[i]-px;val dy=flyY[i]-py;val d=hypot(dx,dy)
                if(d<.45f){flyEnergy[i]=1f;if(d>1e-4f){flyVX[i]+=dx/d*.35f;flyVY[i]+=dy/d*.35f}}
            }
            RgbEffect.SAKURA->{
                // A soft gust: nearby petals tumble away from the finger and spin faster, then settle back to falling.
                for(i in 0 until PETALS) {
                    val dx=partX[i]-px;val dy=partY[i]-py;val d=hypot(dx,dy)
                    if(d<.38f && d>1e-4f){val push=.42f*(1f-d/.38f);partVX[i]+=dx/d*push;partVY[i]+=dy/d*push-.12f*(1f-d/.38f);partSpin[i]+=2.5f*(1f-d/.38f)}
                }
            }
            RgbEffect.SNOW->for(i in 0 until FLAKES) {
                val dx=partX[i]-px;val dy=partY[i]-py;val d=hypot(dx,dy)
                // Swirl: push out plus a tangential twist, stronger for near (large) flakes.
                if(d<.3f && d>1e-4f){val k=(1f-d/.3f)*.3f*partDepth[i];partVX[i]+=(dx-dy*.8f)/d*k;partVY[i]+=(dy+dx*.8f)/d*k}
            }
            RgbEffect.STARS->{
                val angle=(if(random.nextBoolean())PI.toFloat()*.2f else PI.toFloat()*.8f)+(random.nextFloat()-.5f)*.4f
                launchStreak(px,py,angle,1.1f+random.nextFloat()*.4f)
            }
            RgbEffect.BUBBLES->{
                // Pop every bubble under the finger, then blow two small new ones from the press.
                for(i in 0 until BUBBLES)if(hypot(partX[i]-px,partY[i]-py)<partSize[i]+.06f){pop(i);spawnPart(i,random.nextFloat()*aspect,1f+partSize[i]+random.nextFloat()*.3f)}
                repeat(2) {
                    var top=0;for(i in 1 until BUBBLES)if(partY[i]<partY[top])top=i
                    spawnPart(top,px+(random.nextFloat()-.5f)*.08f,py)
                    partSize[top]=.016f+random.nextFloat()*.016f;partVY[top]=-.12f;partVX[top]=(random.nextFloat()-.5f)*.12f
                }
            }
            else->Unit
        }
    }
    private fun launchStreak(x: Float,y: Float,angle: Float,speed: Float) {
        val i=nextStreak;nextStreak=(nextStreak+1)%STREAKS
        streakX[i]=x;streakY[i]=y;streakVX[i]=cos(angle)*speed;streakVY[i]=sin(angle)*speed;streakAge[i]=0f
    }
    private fun pop(i: Int) {
        val k=nextPop;nextPop=(nextPop+1)%POPS
        popX[k]=partX[i];popY[k]=partY[i];popR[k]=partSize[i];popAge[k]=0f;popHue[k]=partHue[i]
    }
    /** (Re)creates particle [i] for the current scene at x,y. */
    private fun spawnPart(i: Int,x: Float,y: Float) {
        partX[i]=x;partY[i]=y;partVX[i]=0f;partVY[i]=0f
        partPhase[i]=random.nextFloat()*6.283f;partRate[i]=.6f+random.nextFloat()*.9f;partHue[i]=random.nextFloat()
        partDepth[i]=.35f+.65f*random.nextFloat()
        partSpin[i]=0f
        partSize[i]=when(effect) {
            RgbEffect.SAKURA->(.026f+.022f*random.nextFloat())*(.55f+.45f*partDepth[i])
            RgbEffect.SNOW->.005f+.017f*partDepth[i]*partDepth[i]
            RgbEffect.STARS->.003f+.008f*random.nextFloat().pow(3)
            RgbEffect.BUBBLES->.03f+.06f*random.nextFloat()
            else->.02f
        }
    }
    private fun addTouch(x: Float,y: Float,user: Boolean) {
        val i=nextTouch;nextTouch=(nextTouch+1)%MAX_TOUCHES
        touchX[i]=x;touchY[i]=y;touchAge[i]=0f;touchUser[i]=user
    }
    /** Advances by [seconds] real time; speed setting scales the scene clock, not frame count. */
    fun step(seconds: Float) {
        val e=effect ?: return
        if(!(seconds>0f))return
        val real=min(seconds,MAX_STEP);val dt=real*speedScale
        time+=dt
        // Touch feedback keeps a fixed real-time length so typing feels the same at every speed.
        for(i in 0 until MAX_TOUCHES)if(touchAge[i]<TOUCH_LIFE)touchAge[i]=min(TOUCH_LIFE,touchAge[i]+real)
        when(e) {
            RgbEffect.SMOKE->stepSmoke(dt,real)
            RgbEffect.KOI->stepKoi(dt,real)
            RgbEffect.FIREFLIES->stepFlies(dt,real)
            RgbEffect.SAKURA->stepPetals(dt,real)
            RgbEffect.SNOW->stepSnow(dt,real)
            RgbEffect.STARS->stepStars(dt,real)
            RgbEffect.BUBBLES->stepBubbles(dt,real)
            RgbEffect.WATER->{
                rainTimer-=dt
                if(rainTimer<=0f){rainTimer=.9f+random.nextFloat()*1.4f;addTouch(random.nextFloat()*aspect,random.nextFloat(),false)}
            }
            else->Unit
        }
    }
    private fun stepSmoke(dt: Float,real: Float) {
        val drag=exp(-1.6f*real)
        for(i in 0 until PUFFS) {
            // Divergence-free-ish flow: two sine fields at different scales give lazy curling drift.
            val fx=.05f*sin(time*.21f+i*1.7f+puffY[i]*2.3f)+.025f
            val fy=.035f*cos(time*.17f+i*2.1f+puffX[i]*1.3f)
            puffVX[i]*=drag;puffVY[i]*=drag
            // Drift follows the speed setting; the push from a touch uses real time so it always feels immediate.
            puffX[i]+=fx*dt+puffVX[i]*real
            puffY[i]+=fy*dt+puffVY[i]*real
            val r=puffR[i]
            if(puffX[i]>aspect+r)puffX[i]=-r else if(puffX[i]< -r)puffX[i]=aspect+r
            if(puffY[i]>1f+r)puffY[i]=-r else if(puffY[i]< -r)puffY[i]=1f+r
        }
        val burstDrag=exp(-1.8f*real)
        for(i in 0 until BURSTS)if(burstAge[i]<BURST_LIFE) {
            burstX[i]+=burstVX[i]*real;burstY[i]+=burstVY[i]*real
            burstVX[i]*=burstDrag;burstVY[i]*=burstDrag
            burstAge[i]=min(BURST_LIFE,burstAge[i]+real)
        }
    }
    private fun stepKoi(dt: Float,real: Float) {
        koiStir=max(0f,koiStir-real*1.2f)
        val margin=.12f
        for(f in 0 until FISH) {
            fishTimer[f]-=dt
            val hx=spineX[f][0];val hy=spineY[f][0]
            if(fishTimer[f]<=0f){fishTimer[f]=2f+random.nextFloat()*4f;fishTarget[f]=fishHeading[f]+(random.nextFloat()-.5f)*2.2f}
            // Stay near the pond: steer toward the middle once the head leaves the inner area.
            if(hx< margin || hx>aspect-margin || hy<margin || hy>1f-margin)fishTarget[f]=atan2(.5f-hy,aspect/2f-hx)+(f-1.5f)*.25f
            for(o in 0 until FISH)if(o!=f) {
                val dx=hx-spineX[o][0];val dy=hy-spineY[o][0]
                if(hypot(dx,dy)<.18f*fishDepth[f])fishTarget[f]=atan2(dy,dx)
            }
            val turn=angleDelta(fishHeading[f],fishTarget[f])
            fishCalm[f]=max(0f,fishCalm[f]-real)
            val maxTurn=(.9f+fishBoost[f]*1.2f)*dt
            fishHeading[f]+=turn.coerceIn(-maxTurn,maxTurn)
            val cruise=.085f*fishDepth[f]
            val target=cruise*(1f+1.3f*fishBoost[f])
            fishSpeed[f]+=(target-fishSpeed[f])*min(1f,real*1.5f)
            fishBoost[f]=max(0f,fishBoost[f]-real*.35f)
            fishPhase[f]+=dt*(2.4f+fishSpeed[f]*30f)
            spineX[f][0]=hx+cos(fishHeading[f])*fishSpeed[f]*dt
            spineY[f][0]=hy+sin(fishHeading[f])*fishSpeed[f]*dt
            val seg=fishLength[f]/(SPINE-1)
            for(s in 1 until SPINE) {
                val dx=spineX[f][s]-spineX[f][s-1];val dy=spineY[f][s]-spineY[f][s-1]
                val d=hypot(dx,dy).takeIf {it>1e-6f} ?: 1f
                spineX[f][s]=spineX[f][s-1]+dx/d*seg;spineY[f][s]=spineY[f][s-1]+dy/d*seg
            }
        }
    }
    private fun stepFlies(dt: Float,real: Float) {
        val drag=exp(-1.2f*real)
        for(i in 0 until FLIES) {
            val wx=.06f*sin(time*.7f*flyRate[i]+i*3.1f);val wy=.05f*cos(time*.55f*flyRate[i]+i*1.9f)
            flyVX[i]*=drag;flyVY[i]*=drag
            flyX[i]+=(wx+flyVX[i])*dt;flyY[i]+=(wy+flyVY[i])*dt
            if(flyX[i]>aspect+.05f)flyX[i]=-.05f else if(flyX[i]< -.05f)flyX[i]=aspect+.05f
            if(flyY[i]>1.05f)flyY[i]=-.05f else if(flyY[i]< -.05f)flyY[i]=1.05f
            flyEnergy[i]=max(0f,flyEnergy[i]-real*.7f)
        }
    }
    private fun stepPetals(dt: Float,real: Float) {
        val drag=exp(-1.4f*real);val wind=.035f+.025f*sin(time*.23f)
        for(i in 0 until PETALS) {
            val d=partDepth[i]
            partVX[i]*=drag;partVY[i]*=drag;partSpin[i]*=exp(-.8f*real)
            partPhase[i]+=dt*partRate[i]*(1.6f+partSpin[i])
            // Fall with a side-to-side flutter; nearer petals fall faster (parallax).
            partX[i]+=(wind+.05f*cos(partPhase[i]*.7f))*d*dt+partVX[i]*real
            partY[i]+=(.05f+.06f*d)*dt+partVY[i]*real
            wrapFalling(i,.08f)
        }
    }
    private fun stepSnow(dt: Float,real: Float) {
        val drag=exp(-1.5f*real);val wind=.02f*sin(time*.17f)
        for(i in 0 until FLAKES) {
            val d=partDepth[i]
            partVX[i]*=drag;partVY[i]*=drag
            partPhase[i]+=dt*partRate[i]
            partX[i]+=(wind+.018f*sin(partPhase[i]*1.3f))*d*dt+partVX[i]*real
            partY[i]+=(.025f+.065f*d)*dt+partVY[i]*real
            wrapFalling(i,.03f)
        }
    }
    private fun wrapFalling(i: Int,pad: Float) {
        if(partY[i]>1f+pad){partY[i]=-pad;partX[i]=random.nextFloat()*aspect;partVX[i]=0f;partVY[i]=0f}
        else if(partY[i]< -pad*3f)partY[i]=-pad*3f
        if(partX[i]>aspect+pad)partX[i]=-pad else if(partX[i]< -pad)partX[i]=aspect+pad
    }
    private fun stepStars(dt: Float,real: Float) {
        // The sky turns very slowly; near stars drift a little faster.
        for(i in 0 until STARS) {
            partPhase[i]+=dt*partRate[i]*2f
            partX[i]-=.006f*partDepth[i]*dt
            if(partX[i]< -.02f)partX[i]=aspect+.02f
        }
        streakTimer-=dt
        if(streakTimer<=0f){streakTimer=3.5f+random.nextFloat()*5f
            launchStreak(random.nextFloat()*aspect,random.nextFloat()*.35f,PI.toFloat()*(.15f+random.nextFloat()*.12f)+(if(random.nextBoolean())0f else PI.toFloat()*.55f),.9f+random.nextFloat()*.4f)}
        for(i in 0 until STREAKS)if(streakAge[i]<STREAK_LIFE) {
            streakX[i]+=streakVX[i]*real;streakY[i]+=streakVY[i]*real;streakAge[i]=min(STREAK_LIFE,streakAge[i]+real)
        }
    }
    private fun stepBubbles(dt: Float,real: Float) {
        val drag=exp(-1.2f*real)
        for(i in 0 until BUBBLES) {
            val r=partSize[i]
            partVX[i]*=drag;partVY[i]*=drag
            partPhase[i]+=dt*partRate[i]*2.2f
            // Bigger bubbles rise faster and wobble less.
            partX[i]+=(.03f*sin(partPhase[i])*(1.2f-r*8f))*dt+partVX[i]*real
            partY[i]-=(.04f+r*1.1f)*dt-partVY[i]*real
            if(partY[i]< -r-.02f){spawnPart(i,random.nextFloat()*aspect,1f+r+random.nextFloat()*.2f)}
            if(partX[i]>aspect+r)partX[i]=-r else if(partX[i]< -r)partX[i]=aspect+r
        }
        for(i in 0 until POPS)if(popAge[i]<POP_LIFE)popAge[i]=min(POP_LIFE,popAge[i]+real)
    }
    /** Brightness of a firefly 0..1: slow blink plus touch flare. */
    fun flyGlow(i: Int)=(.25f+.75f*((sin(time*flyRate[i]*2.2f+flyPhase[i])+1f)*.5f).pow(3)).coerceAtMost(1f).let {max(it,flyEnergy[i])}
    /** Sum of recent touch glow along x, used by the aurora surge. */
    fun surgeAt(x: Float): Float {
        var s=0f
        for(i in 0 until MAX_TOUCHES)if(touchAge[i]<TOUCH_LIFE){val f=1f-touchAge[i]/TOUCH_LIFE;s+=f*f*exp(-abs(x-touchX[i])*3.5f)}
        return min(s,1.5f)
    }
    /** Any touch/burst transient still visible: lets the static (reduced-motion) mode skip work. */
    fun hasTransients()=activeTouches>0 || activeBursts>0 || activeStreaks>0 || activePops>0
    private fun angleDelta(from: Float,to: Float): Float {var d=(to-from)%(2f*PI.toFloat());if(d>PI)d-=2f*PI.toFloat();if(d< -PI)d+=2f*PI.toFloat();return d}
}
internal const val BURST_LIFE=1.6f
