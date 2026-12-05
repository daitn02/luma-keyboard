package dev.luma.keyboard.engine

data class GrammarIssue(val offset: Int,val length: Int,val replacements: List<String>)
/** Deliberately limited offline rules, separate from lexical spelling and never auto-applied. */
object GrammarRules {
    fun check(text: String,language: String): List<GrammarIssue> {
        val result=ArrayList<GrammarIssue>()
        val repeated=if(language=="vi")Regex("\\b(và|của|là)\\s+\\1\\b",RegexOption.IGNORE_CASE)else Regex("\\b(the|a|an|is|are|and|of|to)\\s+\\1\\b",RegexOption.IGNORE_CASE)
        repeated.findAll(text).forEach { result.add(GrammarIssue(it.range.first,it.value.length,listOf(it.groupValues[1]))) }
        if(language=="en") {
            val rules=listOf("\\bI is\\b" to "I am","\\bhe are\\b" to "he is","\\bshe are\\b" to "she is","\\bthey is\\b" to "they are","\\bwe is\\b" to "we are","\\byou is\\b" to "you are")
            rules.forEach { (pattern,replacement) -> Regex(pattern,RegexOption.IGNORE_CASE).findAll(text).forEach { match -> result.add(GrammarIssue(match.range.first,match.value.length,listOf(WordSuggestions.preserveCase(match.value,replacement)))) } }
        }
        return result.sortedBy { it.offset }
    }
}
