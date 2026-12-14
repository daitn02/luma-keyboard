package dev.luma.keyboard.engine

import java.text.Normalizer
import kotlin.math.*

data class StrokePoint(val x: Float,val y: Float)
data class LexiconWord(val text: String,val frequency: Float)

/**
 * Offline shape matching + frequency prior. It does not turn crossed keys directly into a word.
 * Telex (iPhone style): a word may also be swiped through its tone/hook keys, bóng = b·o·n·g·s, người = n·g·u·o·i·w·f;
 * the old Android style b·o·n·g keeps working. [phrases] are swiped in one stroke (cảm ơn = c·a·m·o·n or c·a·m·r·o·w·n).
 */
class GlideDecoder(language: InputLanguage,words: List<LexiconWord>,phrases: List<LexiconWord> = emptyList(),telexPaths: Boolean = language==InputLanguage.TELEX) {
    private val centers=keyCenters(language)
    private class Entry(val text: String,val frequency: Float,val path: List<StrokePoint>,val length: Float)
    private val dictionary=words.flatMap { entries(it,telexPaths,0f) }+phrases.flatMap { entries(it,telexPaths,PHRASE_PENALTY) }
    private fun entries(word: LexiconWord,telex: Boolean,penalty: Float)=keyPaths(word.text,telex).mapNotNull { keys ->
        val letters=keys.fold(StringBuilder()) { acc,c -> if(acc.lastOrNull()!=c)acc.append(c);acc }
        val points=letters.mapNotNull { centers[it] }
        if(points.size<2 || points.size!=letters.length) null else Entry(word.text,word.frequency-penalty,resample(points,24),pathLength(points))
    }
    fun decode(stroke: List<StrokePoint>,limit: Int=3): List<String> {
        if(stroke.size<3)return emptyList()
        val sampled=resample(stroke,24)
        val start=sampled.first();val end=sampled.last();val length=pathLength(stroke)
        val best=HashMap<String,Float>()
        for(entry in dictionary) {
            if(distance(entry.path.first(),start)>=1.6f || distance(entry.path.last(),end)>=1.6f)continue
            // Cheap pre-filter before DTW: a stroke far shorter/longer than the key path cannot be that word.
            if(length<entry.length*.45f-1f || length>entry.length*2.2f+2f)continue
            val endpoints=distance(start,entry.path.first())+distance(end,entry.path.last())
            val score=dtw(sampled,entry.path)+endpoints*.25f-entry.frequency*.025f
            if(score<(best[entry.text] ?: Float.POSITIVE_INFINITY))best[entry.text]=score
        }
        return best.entries.sortedBy { it.value }.take(limit).map { it.key }
    }
    companion object {
        /** Phrases only win when the stroke really covers several syllables. */
        const val PHRASE_PENALTY=1.0f
        private val marks=Regex("\\p{M}+")
        fun fold(word: String)=Normalizer.normalize(word.lowercase().replace('đ','d'),Normalizer.Form.NFD).replace(marks,"")
        /**
         * Key sequences a swipe of [text] may follow. Always the bare letters; with [telex] also the Telex spelling with
         * the tone key at the end of each syllable and w (breve/horn) either before the tone or right after its vowel
         * (plus the common "uow" for ươ). Circumflex and đ are doubled letters, invisible in a swipe.
         */
        fun keyPaths(text: String,telex: Boolean): Set<String> {
            val syllables=text.lowercase().split(' ').filter { it.isNotEmpty() }
            val plain=syllables.joinToString("") { fold(it) }
            if(!telex)return setOf(plain)
            val hookLast=syllables.joinToString("") { telexSyllable(it,false) }
            val hookInline=syllables.joinToString("") { telexSyllable(it,true) }
            return linkedSetOf(plain,hookLast,hookInline,hookInline.replace("uwow","uow"))
        }
        private fun telexSyllable(syllable: String,inline: Boolean): String {
            val out=StringBuilder();var tone="";var hook=false
            for(c in Normalizer.normalize(syllable.replace('đ','d'),Normalizer.Form.NFD)) when(c) {
                '\u0301'->tone="s";'\u0300'->tone="f";'\u0309'->tone="r";'\u0303'->tone="x";'\u0323'->tone="j"
                '\u0306','\u031B'->if(inline)out.append('w') else hook=true
                '\u0302'->{}
                else->out.append(c)
            }
            if(hook)out.append('w')
            return out.append(tone).toString()
        }
        /**
         * Phrase list (one per line, # comments). Its frequency is that of its rarest syllable; one-letter syllables
         * (ở, ý, à) are not in the lexicon, which only keeps 2+ letters, so they are ignored. Other unknown syllables drop it.
         */
        fun phrases(lines: Sequence<String>,lexicon: List<LexiconWord>): List<LexiconWord> {
            val frequency=HashMap<String,Float>().apply { lexicon.forEach { putIfAbsent(it.text.lowercase(),it.frequency) } }
            return lines.map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") && ' ' in it }.mapNotNull { phrase ->
                val known=phrase.lowercase().split(' ').filter { it.isNotEmpty() }.mapNotNull { s -> frequency[s] ?: if(s.length==1)null else return@mapNotNull null }
                known.minOrNull()?.let { LexiconWord(phrase,it) }
            }.toList()
        }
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
        private fun pathLength(points: List<StrokePoint>)=(1 until points.size).sumOf { distance(points[it-1],points[it]).toDouble() }.toFloat()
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
