package dev.luma.keyboard.engine

object ClipboardEntities {
    fun extract(text: String): List<String> {
        val patterns=listOf(Regex("https?://[^\\s<>]+",RegexOption.IGNORE_CASE),Regex("[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}",RegexOption.IGNORE_CASE),Regex("(?<![\\p{L}\\d])\\+?\\d[\\d ()-]{5,}\\d(?![\\p{L}\\d])"),Regex("(?:Địa chỉ|Address)\\s*:\\s*([^\\n]+)",RegexOption.IGNORE_CASE))
        return patterns.flatMapIndexed { i,p -> p.findAll(text.take(10000)).map { if(i==3)it.groupValues[1].trim()else it.value.trimEnd('.',',',';') }.toList() }.distinct().take(10)
    }
}
