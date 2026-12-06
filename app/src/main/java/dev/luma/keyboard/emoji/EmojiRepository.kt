package dev.luma.keyboard.emoji

import android.content.Context
import java.text.Normalizer

/**
 * [keywords] are CLDR search words, [names] the English + Vietnamese CLDR names and [curated] everyday chat words
 * ("0 tim tym · 2 cảm ơn", the number is this emoji's rank for those words). Skin-tone variants only carry names.
 */
data class EmojiEntry(val glyph: String, val group: Int, val keywords: String, val names: String = "", val curated: String = "")

class EmojiRepository(val entries: List<EmojiEntry>) {
    val groups = listOf("Gần đây", "Biểu cảm", "Cử chỉ và con người", "Màu da", "Động vật và thiên nhiên", "Đồ ăn", "Du lịch", "Hoạt động", "Đồ vật", "Biểu tượng", "Cờ")

    // Inverted index: sorted unique accent-free tokens -> entries containing them with the best field weight.
    private val tokens: Array<String>
    private val postings: Array<IntArray>
    private val weights: Array<FloatArray>
    // Same words with their tones ("chó", "chờ"): a query typed with tones prefers its own spelling.
    private val accentTokens: Array<String>
    private val accentPostings: Array<IntArray>
    private val toned = BooleanArray(entries.size) { skinTone.containsMatchIn(entries[it].glyph) }
    private val phrases: Array<String>
    /** Curated multi-word phrases ("cam on", "buon ngu") with their weight, by entry. */
    private val curatedPhrases = HashMap<Int,MutableList<Pair<String,Float>>>()
    private val prior = FloatArray(entries.size)
    private val byGlyph = HashMap<String,Int>()
    private val score = FloatArray(entries.size)
    private val best = FloatArray(entries.size)

    init {
        val index = HashMap<String,HashMap<Int,Float>>()
        val accents = HashMap<String,MutableSet<Int>>()
        fun put(entry: Int, text: String, weight: Float) {
            for(token in tokenize(text)) { val map=index.getOrPut(token) { HashMap() };if((map[entry] ?: 0f)<weight)map[entry]=weight }
            for(token in accentTokenize(text)) if(token != normalize(token)) accents.getOrPut(token) { HashSet() }.add(entry)
        }
        phrases = Array(entries.size) { i ->
            val e = entries[i]
            put(i, e.names, 1f)
            put(i, e.keywords, .85f)
            for(part in e.curated.split('·')) {
                val words = part.trim().split(' ')
                val rank = words.firstOrNull()?.toIntOrNull()
                val weight = 1.3f - .02f * (rank ?: 3).coerceAtMost(12)
                // "buồn+ngủ" is a phrase: its words alone must not outrank emoji that really mean "buồn".
                for(word in if(rank == null) words else words.drop(1)) {
                    put(i, word, if('+' in word) weight * .5f else weight)
                    if('+' in word) curatedPhrases.getOrPut(i) { ArrayList() }.add(tokenize(word).joinToString(" ") to weight)
                }
            }
            " " + normalize("${e.names} ${e.keywords} ${e.curated}").replace(separators, " ") + " "
        }
        tokens = index.keys.sorted().toTypedArray()
        postings = Array(tokens.size) { index[tokens[it]]!!.keys.toIntArray().also { a -> a.sort() } }
        weights = Array(tokens.size) { t -> val map = index[tokens[t]]!!; FloatArray(postings[t].size) { map[postings[t][it]]!! } }
        accentTokens = accents.keys.sorted().toTypedArray()
        accentPostings = Array(accentTokens.size) { accents[accentTokens[it]]!!.toIntArray() }
        entries.forEachIndexed { i, e -> byGlyph.putIfAbsent(e.glyph.replace("️", ""), i) }
        popular.forEachIndexed { rank, glyph -> byGlyph[glyph.replace("️", "")]?.let { if(prior[it] == 0f) prior[it] = 1f - rank / (popular.size + 20f) } }
    }

    /**
     * Ranked search. [query] is what the user sees (Telex already applied), [raw] the typed keys ("khocs");
     * an entry scores by the better of the two, so "tim", "tym", "cuoi", "khóc", "khocs" and English all work.
     * Every query word must match (exact > prefix > inside a word); ties go to recent, then popular emoji.
     */
    @Synchronized
    fun search(query: String, recent: List<String> = emptyList(), raw: String = query): List<EmojiEntry> {
        val trimmed = query.take(64).trim()
        val recentRank = HashMap<Int,Int>()
        recent.take(40).forEachIndexed { r, g -> byGlyph[g.replace("️", "")]?.let { recentRank.putIfAbsent(it, r) } }
        if(trimmed.isEmpty()) {
            val order = LinkedHashSet<Int>()
            recent.forEach { g -> byGlyph[g.replace("️", "")]?.let(order::add) }
            popular.forEach { g -> byGlyph[g.replace("️", "")]?.let(order::add) }
            return order.map { entries[it] }
        }
        if(tokenize(trimmed).isEmpty()) return entries.filter { it.glyph == trimmed || it.glyph.replace("️", "") == trimmed.replace("️", "") }
        best.fill(0f)
        val variants = linkedSetOf(trimmed, raw.take(64).trim()).filter { tokenize(it).isNotEmpty() }
        for(variant in variants) {
            val words = tokenize(variant)
            val accented = accentTokenize(variant).takeIf { it.size == words.size }
            val toneQuery = words.any { it in toneWords }
            val joined = words.joinToString(" ")
            val phrase = " $joined"
            score.fill(0f)
            var alive: BooleanArray? = null
            for((w, word) in words.withIndex()) {
                val wordBest = FloatArray(entries.size)
                matchWord(word, wordBest)
                val typed = accented?.get(w)
                if(typed != null && typed != word) preferSpelling(typed, wordBest)
                val next = BooleanArray(entries.size) { wordBest[it] > 0f && (alive?.get(it) ?: true) }
                for(i in entries.indices) if(next[i]) score[i] += wordBest[i]
                alive = next
            }
            val matched = alive ?: continue
            for(i in entries.indices) {
                if(!matched[i] || (toned[i] && !toneQuery)) continue
                var total = score[i] / words.size * 100f
                if(words.size > 1 && phrases[i].contains(phrase)) total += 20f
                // A typed curated phrase ("xin lỗi", "cam o") ranks like a curated single word.
                if(words.size > 1) curatedPhrases[i]?.forEach { (p,w) -> if(p.startsWith(joined)) total = maxOf(total, w * 100f + 20f + 12f * prior[i]) }
                recentRank[i]?.let { total += 24f * (1f - it / 40f) }
                total += 12f * prior[i]
                if(total > best[i]) best[i] = total
            }
        }
        return entries.indices.filter { best[it] > 0f }.sortedWith(compareByDescending<Int> { best[it] }.thenBy { it }).map { entries[it] }
    }

    private fun matchWord(word: String, out: FloatArray) {
        fun credit(t: Int, match: Float) { val p = postings[t];val w = weights[t];for(k in p.indices) { val s = match * w[k];if(s > out[p[k]]) out[p[k]] = s } }
        var lo = tokens.binarySearch(word).let { if(it < 0) -it - 1 else it }
        while(lo < tokens.size && tokens[lo].startsWith(word)) {
            val t = tokens[lo]
            credit(lo, if(t.length == word.length) 1f else .55f + .35f * word.length / t.length)
            lo++
        }
        if(word.length >= 3) for(t in tokens.indices) if(!tokens[t].startsWith(word) && tokens[t].contains(word)) credit(t, .22f)
    }

    /** "chó" keeps full credit for entries spelled chó…, others ("cho bú") drop to 70%. */
    private fun preferSpelling(typed: String, out: FloatArray) {
        val keep = BooleanArray(entries.size)
        var t = accentTokens.binarySearch(typed).let { if(it < 0) -it - 1 else it }
        while(t < accentTokens.size && accentTokens[t].startsWith(typed)) { for(e in accentPostings[t]) keep[e] = true;t++ }
        for(i in out.indices) if(out[i] > 0f && !keep[i]) out[i] *= .7f
    }

    fun group(group: Int, recent: List<String>): List<EmojiEntry> = if(group == 0) recent.map { EmojiEntry(it,0,"") } else entries.filter { it.group == group }

    companion object {
        private val combiningMarks = Regex("\\p{M}+")
        private val separators = Regex("[^\\p{L}\\p{N}]+")
        private val skinTone = Regex("[\\x{1F3FB}-\\x{1F3FF}]")
        private val toneWords = setOf("skin", "tone", "da", "mau", "light", "dark", "medium")
        /** Most used emoji first; breaks ties so "heart" starts with ❤️ and "cười" with 😂. */
        val popular = ("😂 ❤️ 🤣 👍 😭 🙏 😘 🥰 😍 😊 🎉 😁 💕 🥺 😅 🔥 ☺️ 🤦 ♥️ 🤷 🙄 😆 🤗 😉 🎂 🤔 👏 🙂 😳 🥳 😎 👌 💜 😔 💪 ✨ 💖 👀 😋 😏 " +
            "😢 👉 💗 😩 💯 🌹 💞 🎈 💙 😃 😡 💐 😜 🙈 🤞 😄 🤤 🙌 🤪 ❣️ 😀 💋 💀 👇 💔 😌 💓 🤩 🙃 😬 😱 😴 🤭 😐 🌞 😒 😇 🌸 😈 🎶 ✌️ 🎊 🥵 😞 💚 ☀️ " +
            "🖤 💰 😚 👑 🎁 💥 🙋 ☹️ 😑 🥴 👈 💩 ✅ 👋 🤮 😤 🤢 🌟 ❗ 😥 🌈 💛 😝 😫 😲 ‼️ 🔴 🌻 🤯 💃 👊 🤬 🏃 😕 👁️ ⚡ ☕ 🍀 💦 ⭐ 🦋 🤨 🌺 😹 🤘 🌷 💝 " +
            "💤 🤝 🐰 😓 💘 🍻 😟 😣 🧐 😠 🤠 😻 🌙 😛 🤙 🙊 🥲 🫶 🫠 🥹 🫣 😮‍💨 🐶 🐱 🍜 🧋 🍚 🇻🇳 🧧").split(' ')
        fun load(context: Context): EmojiRepository = context.assets.open("emoji.tsv").bufferedReader().useLines { lines ->
            EmojiRepository(lines.mapNotNull { line -> val p = line.split('\t'); if(p.size >= 3) EmojiEntry(p[0], p[1].toInt(), p.getOrElse(3) { "" }, p[2], p.getOrElse(4) { "" }) else null }.toList())
        }
        fun normalize(s: String): String = Normalizer.normalize(s.lowercase().replace('đ','d'), Normalizer.Form.NFD).replace(combiningMarks, "")
        private fun accentTokenize(s: String): List<String> = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFC).split(separators).filter { it.isNotEmpty() }
        fun tokenize(s: String): List<String> = normalize(s).split(separators).filter { it.isNotEmpty() }
    }
}
