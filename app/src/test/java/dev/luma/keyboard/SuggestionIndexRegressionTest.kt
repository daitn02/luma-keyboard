package dev.luma.keyboard

import dev.luma.keyboard.engine.*

import java.util.Locale
import kotlin.math.abs
import kotlin.math.min


/** Offline unigram completion and conservative edit-distance correction. No implicit learning. */
private class LegacyWordSuggestions(words: List<LexiconWord>) {
    private val ranked=words.sortedByDescending { it.frequency }
    private val frequencies=ranked.associate { it.text.lowercase(Locale.ROOT) to it.frequency }
    fun known(word: String,personal: List<PersonalWord>)=word.lowercase(Locale.ROOT) in frequencies || personal.any { it.word.equals(word,true) }
    fun advise(raw: String,personal: List<PersonalWord>,blockOffensive: Boolean=true): WordAdvice {
        if(raw.isEmpty())return WordAdvice(ranked.asSequence().filter { !blockOffensive || !offensive(it.text) }.take(3).map { it.text }.toList())
        val lower=raw.lowercase(Locale.ROOT)
        val exact=known(raw,personal)
        val shortcut=personal.firstOrNull { it.shortcut.isNotBlank() && it.shortcut.equals(raw,true) }?.word
        val completion=(personal.asSequence().map { LexiconWord(it.word,10f) }+ranked.asSequence()).filter { it.text.startsWith(lower,true) && (!blockOffensive || !offensive(it.text)) }.map { it.text }.distinct().take(3).toList()
        val near=if(!exact && raw.length>=4)ranked.asSequence().filter { abs(it.text.length-raw.length)<=1 && (it.text.firstOrNull()==lower.first() || it.text.lastOrNull()==lower.last()) && (!blockOffensive || !offensive(it.text)) }
            .map { it to distance(lower,it.text.lowercase(Locale.ROOT),1) }.filter { it.second<=1 }.sortedByDescending { it.first.frequency-(if(it.first.text.last()!=lower.last())1.4f else 0f) }.take(3).map { it.first.text }.toList() else emptyList()
        val correction=shortcut ?: near.firstOrNull { (frequencies[it.lowercase(Locale.ROOT)] ?: 0f)>=4.2f }
        val result=(listOfNotNull(shortcut)+listOf(raw)+completion+near).distinct().take(3).map { preserveCase(raw,it) }
        return WordAdvice(result,correction?.let { preserveCase(raw,it) },!exact && raw.length>=3)
    }
    companion object {
        // Transparent, local basic filter; no remote classification or claim of exhaustive moderation.
        private val excluded=setOf("fuck","fucking","shit","bitch","cunt","địt","đụ","lồn","cặc")
        fun offensive(word: String)=word.lowercase(Locale.ROOT) in excluded
        fun preserveCase(raw: String,word: String)=if(raw.length>1 && raw.all { !it.isLetter() || it.isUpperCase() })word.uppercase()else if(raw.firstOrNull()?.isUpperCase()==true)word.replaceFirstChar { it.titlecase() }else word
        fun distance(a: String,b: String,limit: Int): Int {
            if(abs(a.length-b.length)>limit)return limit+1
            var older=IntArray(b.length+1);var prev=IntArray(b.length+1){it}
            for(i in a.indices) {
                val cur=IntArray(b.length+1);cur[0]=i+1
                for(j in b.indices) {
                    cur[j+1]=min(min(cur[j]+1,prev[j+1]+1),prev[j]+if(a[i]==b[j])0 else 1)
                    if(i>0 && j>0 && a[i]==b[j-1] && a[i-1]==b[j])cur[j+1]=min(cur[j+1],older[j-1]+1)
                }
                older=prev;prev=cur
            }
            return prev.last()
        }
    }
}


class SuggestionIndexRegressionTest {
    @org.junit.Test fun indexedAdviceMatchesPreviousRankingIncludingUnicodeAndFrequencyTies(){
        val random=java.util.Random(7382)
        val words=(0 until 1400).map {
            val text=buildString {repeat(3+random.nextInt(6)){append("abcdehilmnorstuvw"[random.nextInt(16)])}}
            LexiconWord(text,3f+random.nextInt(20)/10f)
        }+listOf(LexiconWord("hello",5.5f),LexiconWord("help",5.8f),LexiconWord("chào",5.2f),LexiconWord("İstanbul",5f),LexiconWord("istanbul",5f),LexiconWord("ßeta",4.5f),LexiconWord("Ωμέγα",4.5f),LexiconWord("fuck",5.6f),LexiconWord("hello",3f))
        val old=LegacyWordSuggestions(words);val current=WordSuggestions(words)
        val personal=listOf(PersonalWord("1","Hello there","ht","*"),PersonalWord("2","CHÀO","cc","vi"))
        val raw=listOf("","Helo","HELO","hel","ht","chà","CHÀ","İs","ist","ße","Ωμ","fuc")+words.take(120).flatMap {listOf(it.text.take(2),it.text.dropLast(1),it.text+"x",it.text.reversed())}
        for(blocked in listOf(true,false))for(value in raw)org.junit.Assert.assertEquals(value,old.advise(value,personal,blocked),current.advise(value,personal,blocked))
    }
    @org.junit.Test fun boundedDistanceMatchesFullDamerauDistance(){
        val values=ArrayList<String>();fun generate(prefix: String){values.add(prefix);if(prefix.length<5)for(c in "ab")generate(prefix+c)};generate("")
        for(a in values)for(b in values)org.junit.Assert.assertEquals("$a/$b",minOf(2,LegacyWordSuggestions.distance(a,b,1)),WordSuggestions.distance(a,b,1))
        val r=java.util.Random(912)
        repeat(1200){
            fun word()=buildString {repeat(r.nextInt(10)){append("abàßΩ"[r.nextInt(5)])}}
            val a=word();val b=word();org.junit.Assert.assertEquals(minOf(2,LegacyWordSuggestions.distance(a,b,1)),WordSuggestions.distance(a,b,1))
        }
    }
    @org.junit.Test fun cancelledPrefixScanStopsPromptly(){
        val engine=WordSuggestions((0..9000).map {LexiconWord("a${it}bc",4f)})
        var checks=0
        org.junit.Assert.assertThrows(java.util.concurrent.CancellationException::class.java){engine.advise("azzz",emptyList(),true){if(++checks==3)throw java.util.concurrent.CancellationException()}}
        org.junit.Assert.assertEquals(3,checks)
    }
}
