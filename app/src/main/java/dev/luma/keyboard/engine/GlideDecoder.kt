package dev.luma.keyboard.engine

import java.text.Normalizer
import kotlin.math.*

data class StrokePoint(val x: Float,val y: Float)
data class LexiconWord(val text: String,val frequency: Float)

/** Offline shape matching + frequency prior. It does not turn crossed keys directly into a word. */
class GlideDecoder(language: InputLanguage,words: List<LexiconWord>) {
    private val centers=keyCenters(language)
    private data class Entry(val text: String,val frequency: Float,val path: List<StrokePoint>)
    private val dictionary=words.mapNotNull { word ->
        val letters=fold(word.text).toList().fold(mutableListOf<Char>()) { acc,c -> if(acc.lastOrNull()!=c)acc.add(c);acc }
        val points=letters.mapNotNull { centers[it] }
        if(points.size<2 || points.size!=letters.size) null else Entry(word.text,word.frequency,resample(points,24))
    }
    fun decode(stroke: List<StrokePoint>,limit: Int=3): List<String> {
        if(stroke.size<3)return emptyList()
        val sampled=resample(stroke,24)
        val start=sampled.first();val end=sampled.last()
        return dictionary.asSequence().filter { distance(it.path.first(),start)<1.6f && distance(it.path.last(),end)<1.6f }
            .map { entry ->
                val shape=dtw(sampled,entry.path)
                val endpoints=distance(start,entry.path.first())+distance(end,entry.path.last())
                entry.text to (shape + endpoints*.25f - entry.frequency*.025f)
            }.sortedBy { it.second }.take(limit).map { it.first }.toList()
    }
    companion object {
        private val marks=Regex("\\p{M}+")
        fun fold(word: String)=Normalizer.normalize(word.lowercase().replace('đ','d'),Normalizer.Form.NFD).replace(marks,"")
        fun keyCenters(language: InputLanguage): Map<Char,StrokePoint> {
            val rows=language.letterRows;val map=LinkedHashMap<Char,StrokePoint>()
            rows.forEachIndexed { row,letters ->
                letters.forEachIndexed { i,c ->
                    val x=when(row) { 0->(i+.5f)*10/letters.length;1->(10f-10f*letters.length/rows[0].length)/2+(i+.5f)*10/rows[0].length;else->(i+2f)*10/(letters.length+3) }
                    fold(c.toString()).singleOrNull()?.let { map.putIfAbsent(it,StrokePoint(x,row.toFloat())) }
                }
            }
            return map
        }
        private fun distance(a: StrokePoint,b: StrokePoint)=hypot(a.x-b.x,a.y-b.y)
        private fun resample(points: List<StrokePoint>,count: Int): List<StrokePoint> {
            val lengths=FloatArray(points.size)
            for(i in 1 until points.size)lengths[i]=lengths[i-1]+distance(points[i-1],points[i])
            if(lengths.last()<.001f)return List(count){points.first()}
            var segment=1
            return (0 until count).map { i ->
                val wanted=lengths.last()*i/(count-1)
                while(segment<points.lastIndex && lengths[segment]<wanted)segment++
                val t=((wanted-lengths[segment-1])/(lengths[segment]-lengths[segment-1]).coerceAtLeast(.001f)).coerceIn(0f,1f)
                val a=points[segment-1];val b=points[segment]
                StrokePoint(a.x+(b.x-a.x)*t,a.y+(b.y-a.y)*t)
            }
        }
        private fun dtw(a: List<StrokePoint>,b: List<StrokePoint>): Float {
            var previous=FloatArray(b.size+1){Float.POSITIVE_INFINITY};previous[0]=0f
            var current=FloatArray(b.size+1)
            for(p in a) {
                current.fill(Float.POSITIVE_INFINITY)
                for(j in b.indices) current[j+1]=distance(p,b[j])+minOf(previous[j+1],current[j],previous[j])
                val swap=previous;previous=current;current=swap
            }
            return previous.last()/(a.size+b.size)
        }
    }
}
