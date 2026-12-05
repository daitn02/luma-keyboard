package dev.luma.keyboard.engine

/** Romaji phonetic input; this intentionally does not claim Kana-to-Kanji conversion. */
object KanaComposer {
    private val table=("a:あ i:い u:う e:え o:お " +
        "ka:か ki:き ku:く ke:け ko:こ sa:さ shi:し si:し su:す se:せ so:そ ta:た chi:ち ti:ち tsu:つ tu:つ te:て to:と " +
        "na:な ni:に nu:ぬ ne:ね no:の ha:は hi:ひ fu:ふ hu:ふ he:へ ho:ほ ma:ま mi:み mu:む me:め mo:も ya:や yu:ゆ yo:よ " +
        "ra:ら ri:り ru:る re:れ ro:ろ wa:わ wi:うぃ we:うぇ wo:を " +
        "ga:が gi:ぎ gu:ぐ ge:げ go:ご za:ざ ji:じ zi:じ zu:ず ze:ぜ zo:ぞ da:だ di:ぢ du:づ de:で do:ど ba:ば bi:び bu:ぶ be:べ bo:ぼ pa:ぱ pi:ぴ pu:ぷ pe:ぺ po:ぽ " +
        "kya:きゃ kyu:きゅ kyo:きょ gya:ぎゃ gyu:ぎゅ gyo:ぎょ sha:しゃ shu:しゅ sho:しょ she:しぇ sya:しゃ syu:しゅ syo:しょ " +
        "ja:じゃ ju:じゅ jo:じょ je:じぇ jya:じゃ jyu:じゅ jyo:じょ cha:ちゃ chu:ちゅ cho:ちょ che:ちぇ cya:ちゃ cyu:ちゅ cyo:ちょ " +
        "nya:にゃ nyu:にゅ nyo:にょ hya:ひゃ hyu:ひゅ hyo:ひょ bya:びゃ byu:びゅ byo:びょ pya:ぴゃ pyu:ぴゅ pyo:ぴょ " +
        "mya:みゃ myu:みゅ myo:みょ rya:りゃ ryu:りゅ ryo:りょ fa:ふぁ fi:ふぃ fe:ふぇ fo:ふぉ va:ゔぁ vi:ゔぃ vu:ゔ ve:ゔぇ vo:ゔぉ " +
        "xa:ぁ xi:ぃ xu:ぅ xe:ぇ xo:ぉ xya:ゃ xyu:ゅ xyo:ょ xtu:っ xtsu:っ ltu:っ ltsu:っ la:ぁ li:ぃ lu:ぅ le:ぇ lo:ぉ lya:ゃ lyu:ゅ lyo:ょ -:ー").trim().split(' ').associate { val p=it.split(':');p[0] to p[1] }
    fun render(raw: String,katakana: Boolean=false,finalize: Boolean=false): String {
        val input=raw.lowercase()
        val out=StringBuilder();var i=0
        while(i<input.length) {
            val c=input[i];val next=input.getOrNull(i+1)
            if(c=='n') {
                if(next=='\'') { out.append('ん');i+=2;continue }
                if(next=='n') { out.append('ん');i+=if(input.getOrNull(i+2)?.let { it in "aiueoy" }==true) 1 else 2;continue }
                if((next!=null && next !in "aiueoy") || (next==null && finalize)) { out.append('ん');i++;continue }
            }
            if(next==c && c in "bcdfghjklmpqrstvwxyz") { out.append('っ');i++;continue }
            val match=(4 downTo 1).firstNotNullOfOrNull { size -> input.substring(i,(i+size).coerceAtMost(input.length)).takeIf { it.length==size && it in table } }
            if(match!=null) { out.append(table.getValue(match));i+=match.length } else { out.append(c);i++ }
        }
        return if(katakana) out.map { if(it in 'ぁ'..'ゖ') (it.code+0x60).toChar() else it }.joinToString("") else out.toString()
    }
}
