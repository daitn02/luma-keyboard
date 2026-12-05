package dev.luma.keyboard.ime

import android.service.textservice.SpellCheckerService
import android.view.textservice.*
import dev.luma.keyboard.engine.*
import dev.luma.keyboard.settings.*
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first

/** Explicitly selectable Android text-service provider; all work stays on the device. */
class LumaSpellCheckerService : SpellCheckerService() {
    override fun createSession(): Session = object : Session() {
        private var advisor: WordSuggestions?=null
        private var language="en"
        override fun onCreate() {
            language=locale.substringBefore('_').substringBefore('-')
            advisor=runCatching {
                assets.open("glide/$language.tsv").bufferedReader().useLines { lines -> WordSuggestions(lines.take(20000).mapNotNull { line -> val p=line.split('\t');p.getOrNull(1)?.toFloatOrNull()?.let { LexiconWord(p[0],it) } }.toList()) }
            }.getOrNull()
        }
        override fun onGetSuggestions(info: TextInfo,limit: Int): SuggestionsInfo {
            val o=runBlocking { SettingsStore(this@LumaSpellCheckerService).preferences.first().options }
            val dictionary=runBlocking { PersonalDictionary(this@LumaSpellCheckerService).entries.first() }.filter { it.language==language || it.language=="*" }
            return checkWord(info,limit,o,dictionary)
        }
        private fun checkWord(info: TextInfo,limit: Int,o: TypingOptions,dictionary: List<PersonalWord>): SuggestionsInfo {
            val result=if(o.checkSpelling && info.text.length in 2..64)advisor?.advise(info.text,dictionary,o.blockOffensive)else null
            val flags=when { result==null->0;result.misspelled->SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_TYPO;else->SuggestionsInfo.RESULT_ATTR_IN_THE_DICTIONARY }
            return SuggestionsInfo(flags,result?.words?.filterNot { it==info.text }?.take(limit)?.toTypedArray() ?: emptyArray(),info.cookie,info.sequence)
        }
        override fun onGetSentenceSuggestionsMultiple(infos: Array<out TextInfo>,limit: Int): Array<SentenceSuggestionsInfo> {
            val options=runBlocking { SettingsStore(this@LumaSpellCheckerService).preferences.first().options }
            val dictionary=runBlocking { PersonalDictionary(this@LumaSpellCheckerService).entries.first() }.filter { it.language==language || it.language=="*" }
            return infos.map { info ->
                val suggestions=ArrayList<SuggestionsInfo>();val offsets=ArrayList<Int>();val lengths=ArrayList<Int>()
                if(options.checkSpelling)Regex("[\\p{L}\\p{M}']+").findAll(info.text.take(4000)).take(200).forEach { token ->
                    val checked=checkWord(TextInfo(token.value,info.cookie,info.sequence),limit,options,dictionary)
                    suggestions.add(checked);offsets.add(token.range.first);lengths.add(token.value.length)
                }
                if(options.checkGrammar && android.os.Build.VERSION.SDK_INT>=31)GrammarRules.check(info.text.take(4000),language).forEach { issue ->
                    suggestions.add(SuggestionsInfo(SuggestionsInfo.RESULT_ATTR_LOOKS_LIKE_GRAMMAR_ERROR,issue.replacements.take(limit).toTypedArray(),info.cookie,info.sequence));offsets.add(issue.offset);lengths.add(issue.length)
                }
                SentenceSuggestionsInfo(suggestions.toTypedArray(),offsets.toIntArray(),lengths.toIntArray())
            }.toTypedArray()
        }
    }
}
