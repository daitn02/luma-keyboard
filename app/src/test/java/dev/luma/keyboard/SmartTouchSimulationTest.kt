package dev.luma.keyboard

import dev.luma.keyboard.engine.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class SmartTouchSimulationTest {
    @Test fun closedLoopSeededTouchNoiseImprovesChosenEnglishAndTelexPhrases() {
        val report=JSONArray()
        for(language in listOf(InputLanguage.ENGLISH,InputLanguage.TELEX)) {
            val app=RuntimeEnvironment.getApplication()
            val words=app.assets.open("glide/${language.glideTag}.tsv").bufferedReader().useLines {ls->ls.take(20000).mapNotNull {line->val p=line.split('\t');p.getOrNull(1)?.toFloatOrNull()?.let {LexiconWord(p[0],it)}}.toList()}
            val model=NextKeyModel(words)
            val keys=language.letterRows.flatMapIndexed {row,letters->letters.mapIndexed {i,c->val x=when(row){0->i.toFloat();1->i+.5f;else->i+1.5f};TouchKey(c,x,row*1.5f,x+1,(row+1)*1.5f)}}
            val byLetter=keys.associateBy {it.letter};val decoder=TouchDecoder(keys)
            val phrases=if(language==InputLanguage.ENGLISH)listOf("the","there","this","hello","world","keyboard","write","morning","thanks","please","text","people","typing","today","friend","home","quick","brown","fox","over","lazy","dog")else listOf("xin","chaof","bajn","tieengs","vieetj","hoom","nay","ddang","gox","banf","phims","muwowtj","nhanh","nhe","khoong","ddau","dduwowngf")
            val random=Random(0x14C0D31)
            var total=0;var fixedErrors=0;var adaptiveErrors=0;var fixedWords=0;var adaptiveWords=0;var changed=0;var rescued=0;var harmed=0
            val cached=HashMap<String,Map<Char,Double>>()
            repeat(80) {for(word in phrases) {
                var fixedRaw="";var adaptiveRaw=""
                for(target in word) {
                    val k=byLetter.getValue(target)
                    val x=(k.x+random.nextGaussian()*.28*k.width).toFloat();val y=(k.y+random.nextGaussian()*.16*k.height).toFloat()
                    val fixed=keys.firstOrNull {x>=it.left && x<it.right && y>=it.top && y<it.bottom}?.letter ?: '#'
                    val priors=cached.getOrPut(adaptiveRaw){model.predict(adaptiveRaw,language)}
                    val adaptive=decoder.resolve(x,y,fixed,priors)
                    total++;if(fixed!=target)fixedErrors++;if(adaptive!=target)adaptiveErrors++
                    if(adaptive!=fixed){changed++;if(adaptive==target)rescued++;if(fixed==target)harmed++}
                    fixedRaw+=fixed;adaptiveRaw+=adaptive
                }
                fun rendered(raw: String)=if(language.vietnamese)VietnameseComposer.render(raw,language)else raw
                if(rendered(fixedRaw)!=rendered(word))fixedWords++
                if(rendered(adaptiveRaw)!=rendered(word))adaptiveWords++
            }}
            report.put(JSONObject().put("language",language.name).put("seed",0x14C0D31).put("characters",total).put("fixedKeyErrors",fixedErrors).put("adaptiveKeyErrors",adaptiveErrors).put("fixedWordErrors",fixedWords).put("adaptiveWordErrors",adaptiveWords).put("changed",changed).put("rescued",rescued).put("harmed",harmed))
            assertTrue("$language: $adaptiveErrors vs $fixedErrors",adaptiveErrors<fixedErrors)
            assertTrue("$language word error",adaptiveWords<=fixedWords)
        }
        val file=File("build/reports/smart-touch-simulation.json");file.parentFile?.mkdirs()
        file.writeText(JSONObject().put("method","Seeded closed-loop noisy touch replay; context uses decoded keys, not intended prefix. Chosen common phrases; not a human accuracy benchmark.").put("sigmaXCell",.28).put("sigmaYCell",.16).put("results",report).toString(2))
        println(file.absolutePath)
    }
}
