package dev.luma.keyboard.engine

import kotlin.math.abs
import kotlin.math.ln

/** The visible layout stays fixed. Only ambiguous letter-boundary taps can change their interpretation. */
data class TouchKey(val letter: Char,val left: Float,val top: Float,val right: Float,val bottom: Float) {
    val width get()=right-left
    val height get()=bottom-top
    val x get()=(left+right)/2
    val y get()=(top+bottom)/2
}
class TouchDecoder(private val keys: List<TouchKey>) {
    fun resolve(x: Float,y: Float,physical: Char,priors: Map<Char,Double>): Char {
        val original=keys.firstOrNull {it.letter==physical} ?: return physical
        if(!x.isFinite() || !y.isFinite() || priors.isEmpty() || original.width<=0 || original.height<=0)return physical
        if(x<original.left || x>=original.right || y<original.top || y>=original.bottom)return physical
        val ox=(x-original.x)/original.width;val oy=(y-original.y)/original.height
        if(abs(ox)<=.30f && abs(oy)<=.30f)return physical
        val max=priors.values.maxOrNull() ?: return physical
        if(!max.isFinite() || max<=0.0)return physical
        val floor=max*.025
        fun prior(c: Char)=priors[c]?.takeIf {it.isFinite() && it>0.0} ?: 0.0
        fun score(key: TouchKey): Double {
            val dx=(x-key.x)/(key.width*.40);val dy=(y-key.y)/(key.height*.38)
            return -.5*(dx*dx+dy*dy)+.38*ln((prior(key.letter)+floor)/(max+floor))
        }
        var best=physical;val originalScore=score(original);var bestScore=originalScore
        val originalPrior=prior(physical)
        for(key in keys) {
            if(key.letter==physical || key.width<=0 || key.height<=0)continue
            // Bound growth to 18% horizontally/12% vertically; never jump across a full key.
            if(x<key.left-.18f*key.width || x>key.right+.18f*key.width || y<key.top-.12f*key.height || y>key.bottom+.12f*key.height)continue
            if(prior(key.letter)<=originalPrior*1.5)continue
            val candidate=score(key)
            if(candidate>bestScore){best=key.letter;bestScore=candidate}
        }
        return if(bestScore>originalScore+.10)best else physical
    }
}
