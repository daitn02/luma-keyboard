package dev.luma.keyboard.ui.rgb

import dev.luma.keyboard.settings.*
import kotlin.math.*

/** Independent light field. Holds only 16 transient positions/times, never characters or key IDs. */
internal class RgbLightEngine {
    var options=RgbLightingOptions();private set
    private val x=FloatArray(16)
    private val y=FloatArray(16)
    private val time=LongArray(16)
    private var count=0
    private var next=0
    val pulseCount get()=count
    val pulseDuration get()=(1800-200*options.speed).toLong()
    val cycleDuration get()=(10000-1600*options.speed).toLong()
    fun configure(value: RgbLightingOptions) {
        val clean=value.normalized()
        if(clean!=options){options=clean;clear()}
    }
    fun clear(){count=0;next=0;time.fill(0)}
    fun press(px: Float,py: Float,now: Long) {
        if(!options.enabled || !px.isFinite() || !py.isFinite())return
        x[next]=px.coerceIn(0f,10f);y[next]=py.coerceIn(0f,8f);time[next]=now
        next=(next+1)%time.size;count=min(count+1,time.size)
    }
    fun needsAnimation(now: Long,motion: Boolean): Boolean {
        if(!options.enabled || !motion)return false
        return when(options.effect) {
            RgbEffect.RAINBOW_WAVE,RgbEffect.COLOR_CYCLE,RgbEffect.BREATHING->true
            RgbEffect.STATIC_RAINBOW->false
            else->if(options.effect.ambient)false else (0 until count).any {now-time[it] in 0 until pulseDuration}
        }
    }
    /** x/y are key-grid coordinates (width 10, row height 1), independent of screen orientation. */
    fun color(px: Float,py: Float,now: Long,motion: Boolean=true): Int {
        if(!options.enabled || options.effect.ambient || !px.isFinite() || !py.isFinite())return 0
        val spatial=wrap(px*.1f+py*.035f)
        val phase=(now.coerceAtLeast(0)%cycleDuration).toFloat()/cycleDuration
        if(!motion)return argb(spatial,options.brightness*.0075f)
        var hue=spatial
        var strength=0.78f
        when(options.effect) {
            RgbEffect.STATIC_RAINBOW->Unit
            RgbEffect.RAINBOW_WAVE->hue=wrap(spatial-phase)
            RgbEffect.COLOR_CYCLE->hue=phase
            RgbEffect.BREATHING->{hue=if(options.rainbow)phase else options.tone.hue/360f;strength=.16f+.68f*((1f-cos(phase*2f*PI.toFloat()))*.5f)}
            RgbEffect.REACTIVE,RgbEffect.RIPPLE->{
                strength=0f
                for(i in 0 until count) {
                    val elapsed=now-time[i]
                    if(elapsed !in 0 until pulseDuration)continue
                    val age=elapsed.toFloat()/pulseDuration
                    val distance=hypot(px-x[i],py-y[i])
                    val spatialPulse=if(options.effect==RgbEffect.REACTIVE) {
                        if(distance<.35f)1f else 0f
                    }else (1f-abs(distance-age*10f)/.95f).coerceIn(0f,1f)
                    val fade=1f-age
                    val value=spatialPulse*fade*fade
                    if(value>strength) {
                        strength=value
                        hue=if(options.rainbow)wrap((time[i].coerceAtLeast(0)%cycleDuration).toFloat()/cycleDuration+x[i]*.1f) else options.tone.hue/360f
                    }
                }
            }
            else->strength=0f
        }
        return argb(hue,strength*options.brightness/100f)
    }
    private fun wrap(v: Float)=v-floor(v)
    private fun argb(hue: Float,strength: Float): Int {
        val a=(255*strength.coerceIn(0f,1f)).roundToInt()
        if(a==0)return 0
        val h=wrap(hue)*6f;val sector=h.toInt();val f=h-sector
        // High saturation light emitted around the existing face; glyphs/fill remain untouched.
        val low=.12f;val down=1f-f*.88f;val up=.12f+f*.88f
        val r: Float;val g: Float;val b: Float
        when(sector) {
            0->{r=1f;g=up;b=low};1->{r=down;g=1f;b=low};2->{r=low;g=1f;b=up}
            3->{r=low;g=down;b=1f};4->{r=up;g=low;b=1f};else->{r=1f;g=low;b=down}
        }
        return (a shl 24) or ((r*255).roundToInt() shl 16) or ((g*255).roundToInt() shl 8) or (b*255).roundToInt()
    }
}
