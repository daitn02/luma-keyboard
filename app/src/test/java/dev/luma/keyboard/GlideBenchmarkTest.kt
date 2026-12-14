package dev.luma.keyboard

import dev.luma.keyboard.engine.*
import org.junit.Test
import java.io.File
import java.text.Normalizer
import kotlin.random.Random

/**
 * Synthetic swipe benchmark for Vietnamese glide (docs/STATUS.md numbers). Words are drawn in proportion to their
 * frequency, as in real typing; each stroke passes near (not exactly through) the key centres with seeded noise.
 * "plain" = Android style (b·o·n·g for bóng), "telex" = iPhone style with tone/hook keys (b·o·n·g·s).
 */
class GlideBenchmarkTest {
    private val words=File("src/main/assets/glide/vi.tsv").readLines().mapNotNull { line ->
        val p=line.split('\t');p.getOrNull(1)?.toFloatOrNull()?.let { LexiconWord(p[0],it) }
    }

    @Test fun printAccuracyAndTiming() {
        val report=StringBuilder()
        val keys=GlideDecoder.keyCenters(InputLanguage.TELEX)
        val pool=words.take(3000).filter { plainKeys(it.text).toSet().size>=2 }
        val buildStart=System.nanoTime()
        val phrases=GlideDecoder.phrases(File("src/main/assets/glide/vi-phrases.txt").readLines().asSequence(),words)
        val telexDecoder=GlideDecoder(InputLanguage.TELEX,words,phrases)
        report.append("build telex decoder %.0f ms, %d phrases\n".format((System.nanoTime()-buildStart)/1e6,phrases.size))
        val old=GlideDecoder(InputLanguage.TELEX,words,telexPaths=false)
        for((name,decoder,style) in listOf(Triple("old",old,"plain"),Triple("old",old,"telex"),Triple("new",telexDecoder,"plain"),Triple("new",telexDecoder,"telex"),
                Triple("old",old,"phrase-plain"),Triple("new",telexDecoder,"phrase-plain"),Triple("new",telexDecoder,"phrase-telex"))) {
            val random=Random(42);val trials=1500
            var top1=0;var top3=0;var nanos=0L;val misses=ArrayList<String>()
            repeat(trials) {
                val target=if(style.startsWith("phrase"))phrases[random.nextInt(phrases.size)] else pick(pool,random)
                val path=(if(style.endsWith("plain"))plainKeys(target.text) else telexKeys(target.text))
                val stroke=stroke(path,keys,random)
                val start=System.nanoTime();val result=decoder.decode(stroke);nanos+=System.nanoTime()-start
                if(result.firstOrNull()==target.text)top1++ else if(misses.size<25)misses.add("${target.text}($path)→${result.take(3)}")
                if(target.text in result.take(3))top3++
            }
            report.append("$name %-12s top1 %.1f%%  top3 %.1f%%  avg %.2f ms/stroke  (%d trials)\n".format(style,100.0*top1/trials,100.0*top3/trials,nanos/1e6/trials,trials))
            report.append("  misses: ").append(misses.joinToString("; ")).append('\n')
        }
        File("build/glide-benchmark.txt").writeText(report.toString())
        println(report)
    }

    private fun pick(pool: List<LexiconWord>,random: Random): LexiconWord {
        val weights=pool.map { Math.pow(10.0,it.frequency.toDouble()) }
        var r=random.nextDouble()*weights.sum()
        pool.forEachIndexed { i,w -> r-=weights[i];if(r<=0)return w }
        return pool.last()
    }
    private fun plainKeys(word: String)=GlideDecoder.fold(word).filter { it!=' ' }
    /** Independent of the decoder: tone key at the end of each syllable, w for breve/horn right after the vowel. */
    private fun telexKeys(text: String)=text.lowercase().split(' ').joinToString("") { syllable ->
        var tone=""
        val body=Normalizer.normalize(syllable.replace('đ','d'),Normalizer.Form.NFD).mapNotNull { c ->
            when(c) { '́'->{tone="s";null};'̀'->{tone="f";null};'̉'->{tone="r";null};'̃'->{tone="x";null};'̣'->{tone="j";null}
                '̆','̛'->"w";'̂'->null;else->c.toString() }
        }.joinToString("")
        body+tone
    }
    private fun stroke(path: String,keys: Map<Char,StrokePoint>,random: Random): List<StrokePoint> {
        val anchors=path.map { c -> keys.getValue(c).let { StrokePoint(it.x+gauss(random)*.22f,it.y+gauss(random)*.16f) } }
        val out=ArrayList<StrokePoint>()
        anchors.zipWithNext().forEach { (a,b) ->
            val steps=maxOf(2,(Math.hypot((b.x-a.x).toDouble(),(b.y-a.y).toDouble())/.25).toInt())
            for(i in 0 until steps) { val t=i.toFloat()/steps;out.add(StrokePoint(a.x+(b.x-a.x)*t+gauss(random)*.04f,a.y+(b.y-a.y)*t+gauss(random)*.04f)) }
        }
        out.add(anchors.last())
        if(anchors.size==1)out.addAll(listOf(anchors[0],anchors[0]))
        return out
    }
    private fun gauss(random: Random):Float { val u=1-random.nextDouble();val v=random.nextDouble();return (Math.sqrt(-2*Math.log(u))*Math.cos(2*Math.PI*v)).toFloat() }
}
