package dev.luma.keyboard.emoji

import android.content.Context
import java.text.Normalizer

data class EmojiEntry(val glyph: String, val group: Int, val keywords: String)
class EmojiRepository(val entries: List<EmojiEntry>) {
    val groups = listOf("Gần đây", "Biểu cảm", "Cử chỉ và con người", "Màu da", "Động vật và thiên nhiên", "Đồ ăn", "Du lịch", "Hoạt động", "Đồ vật", "Biểu tượng", "Cờ")
    private val searchIndex=entries.map { normalize(it.keywords) }
    fun search(query: String): List<EmojiEntry> {
        val normalized = normalize(query.take(64))
        return if(normalized.isBlank()) entries.take(40) else entries.indices.filter { searchIndex[it].contains(normalized) || entries[it].glyph==query }
            .sortedWith(compareBy<Int> { if(entries[it].glyph==query)0 else 1 }.thenBy { searchIndex[it].length }).map { entries[it] }
    }
    fun group(group: Int, recent: List<String>): List<EmojiEntry> = if(group == 0) recent.map { EmojiEntry(it,0,"") } else entries.filter { it.group == group }
    companion object {
        private val combiningMarks=Regex("\\p{M}+")
        fun load(context: Context): EmojiRepository = context.assets.open("emoji.tsv").bufferedReader().useLines { lines ->
            EmojiRepository(lines.mapNotNull { line -> val parts=line.split('\t'); if(parts.size>=3) EmojiEntry(parts[0],parts[1].toInt(),parts[2]) else null }.toList())
        }
        private fun normalize(s: String) = Normalizer.normalize(s.lowercase().replace('đ','d'),Normalizer.Form.NFD).replace(combiningMarks,"")
    }
}
