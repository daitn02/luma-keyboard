package dev.luma.keyboard.engine

import java.text.Normalizer

/** Owns only the active, uncommitted word. Backspace undoes a keystroke, including a tone. */
class VietnameseComposer {
    private val raw = StringBuilder()
    val isEmpty get() = raw.isEmpty()
    val length get() = raw.length
    val rawText get() = raw.toString()
    fun clear() { raw.setLength(0) }
    fun append(char: Char, language: InputLanguage): String {
        raw.append(char)
        return render(raw.toString(), language)
    }
    fun backspace(language: InputLanguage): String {
        if (raw.isNotEmpty()) raw.deleteCharAt(raw.lastIndex)
        return render(raw.toString(), language)
    }
    fun text(language: InputLanguage) = render(raw.toString(), language)
    /** Reconstruct editing state from an existing word; never accepts a lossy Latin/modifier conversion. */
    fun restore(text: String,language: InputLanguage): Boolean {
        if(!language.vietnamese || text.isEmpty() || text.length>64)return false
        val decomposed=Normalizer.normalize(text,Normalizer.Form.NFD)
        val encoded=StringBuilder();var tone=0;var toneCount=0;var i=0
        while(i<decomposed.length) {
            val base=decomposed[i++]
            if(!base.isLetter())return false
            var shape='\u0000'
            while(i<decomposed.length && Character.getType(decomposed[i])==Character.NON_SPACING_MARK.toInt()) {
                val mark=decomposed[i++];val index=tones.indexOf(mark)
                if(index>0){tone=index;toneCount++}else if(mark in listOf('\u0302','\u0306','\u031b'))shape=mark else return false
            }
            if(base.lowercaseChar()=='đ') {
                encoded.append(if(base.isUpperCase())'D'else'd').append(if(language==InputLanguage.TELEX)'d'else'9')
            }else {
                encoded.append(base)
                if(shape!='\u0000') {
                    if(language==InputLanguage.TELEX)encoded.append(if(shape=='\u0302')base.lowercaseChar()else'w')
                    else encoded.append(when(shape){'\u0302'->'6';'\u0306'->'8';else->'7'})
                }
            }
        }
        if(toneCount>1)return false
        if(tone>0)encoded.append(if(language==InputLanguage.TELEX)"sfrxj"[tone-1]else '0'+tone)
        if(encoded.length>=64)return false
        val candidate=encoded.toString();val rendered=render(candidate,language)
        fun withoutTone(value: String)=Normalizer.normalize(Normalizer.normalize(value,Normalizer.Form.NFD).filterNot {it in tones},Normalizer.Form.NFC)
        if(withoutTone(rendered)!=withoutTone(text))return false
        raw.setLength(0);raw.append(candidate);return true
    }

    companion object {
        /** Consonant starts after which a lone w means ư. */
        private val standaloneInitials = setOf("", "b", "c", "ch", "d", "đ", "g", "h", "k", "kh", "l", "m", "n", "ng", "nh", "p", "ph", "r", "s", "t", "th", "tr", "v", "x")
        private val tones = charArrayOf('\u0000', '\u0301', '\u0300', '\u0309', '\u0303', '\u0323')
        private fun base(c: Char) = when (c.lowercaseChar()) {
            'ă', 'â' -> 'a'; 'ê' -> 'e'; 'ô', 'ơ' -> 'o'; 'ư' -> 'u'; 'đ' -> 'd'; else -> c.lowercaseChar()
        }
        private fun vowel(c: Char) = base(c) in "aeiouy"
        private fun matchCase(original: Char, replacement: Char) = if (original.isUpperCase()) replacement.uppercaseChar() else replacement

        fun render(raw: String, language: InputLanguage): String {
            if (!language.vietnamese) return raw
            val word = StringBuilder()
            var tone = 0
            // Telex shortcut: w on its own is ư (tw → tư, nhwngx → những); index of that ư, or -1.
            var standalone = -1
            for (key in raw) {
                val lower = key.lowercaseChar()
                val wantedTone = if (language == InputLanguage.TELEX) when(lower) {
                    's' -> 1; 'f' -> 2; 'r' -> 3; 'x' -> 4; 'j' -> 5; else -> 0
                } else if (key in '1'..'5') key - '0' else 0
                if (wantedTone != 0 && word.any { vowel(it) }) {
                    if (tone == wantedTone) { tone = 0; word.append(key) } else tone = wantedTone
                    continue
                }
                if (((language == InputLanguage.TELEX && lower == 'z') || (language == InputLanguage.VNI && key == '0')) && word.any { vowel(it) }) {
                    tone = 0
                    if (language == InputLanguage.TELEX) for (i in word.indices) word.setCharAt(i, matchCase(word[i], base(word[i])))
                    continue
                }
                var consumed = false
                fun change(index: Int, from: Char, to: Char, escaped: Char = key) {
                    if (index < 0) return
                    val ch = word[index]
                    if (ch.lowercaseChar() == to) {
                        word.setCharAt(index, matchCase(ch, from)); word.append(escaped); consumed = true
                    } else if (base(ch) == from) {
                        // Swap shapes within the same vowel family, retaining the separately stored tone.
                        word.setCharAt(index, matchCase(ch, to)); consumed = true
                    }
                }
                if (language == InputLanguage.TELEX) {
                    when(lower) {
                        'd' -> change(word.indexOfLast { base(it)=='d' }, 'd', 'đ')
                        'a', 'e', 'o' -> {
                            val index = word.indexOfLast { base(it) == lower }
                            // A deferred modifier may cross the glide in âu/ây/êu/ôi (yeue → yêu).
                            if (index >= 0 && canApplyCircumflex(word,index,lower))
                                change(index, lower, when(lower) { 'a' -> 'â'; 'e' -> 'ê'; else -> 'ô' })
                        }
                        'w' -> if (standalone >= 0 && standalone == word.lastIndex) {
                            // ww → w, like UniKey.
                            word.setCharAt(standalone, matchCase(word[standalone], 'w')); standalone = -1; consumed = true
                        } else {
                            val end = hornTarget(word)
                            if (end < 0 && word.none { vowel(it) } && word.toString().lowercase() in standaloneInitials) {
                                word.append(matchCase(key, 'ư')); standalone = word.lastIndex; consumed = true
                            } else if (end >= 1 && base(word[end]) == 'o' && base(word[end - 1]) == 'u' && !(end >= 2 && word[end - 2].lowercaseChar() == 'q')) {
                                val revert = word[end-1].lowercaseChar() == 'ư' && word[end].lowercaseChar() == 'ơ'
                                word.setCharAt(end - 1, matchCase(word[end - 1], if (revert) 'u' else 'ư'))
                                word.setCharAt(end, matchCase(word[end], if (revert) 'o' else 'ơ'))
                                if (revert) word.append(key)
                                consumed = true
                            } else if (end >= 0) when(base(word[end])) {
                                'a' -> change(end, 'a', 'ă'); 'o' -> change(end, 'o', 'ơ'); 'u' -> change(end, 'u', 'ư')
                            }
                        }
                    }
                } else {
                    when(key) {
                        '6' -> {
                            val end = word.indexOfLast { base(it) in "aeo" }
                            if (end >= 0 && canApplyCircumflex(word,end,base(word[end]))) change(end, base(word[end]), when(base(word[end])) { 'a' -> 'â'; 'e' -> 'ê'; else -> 'ô' })
                        }
                        '7' -> {
                            val end = hornTarget(word,false)
                            if (end >= 1 && base(word[end]) == 'o' && base(word[end - 1]) == 'u' && !(end >= 2 && word[end - 2].lowercaseChar() == 'q')) {
                                val revert = word[end-1].lowercaseChar() == 'ư' && word[end].lowercaseChar() == 'ơ'
                                word.setCharAt(end - 1, matchCase(word[end - 1], if (revert) 'u' else 'ư'))
                                word.setCharAt(end, matchCase(word[end], if (revert) 'o' else 'ơ'))
                                if (revert) word.append(key)
                                consumed = true
                            } else if (end >= 0) change(end, base(word[end]), if (base(word[end]) == 'u') 'ư' else 'ơ')
                        }
                        '8' -> change(word.indexOfLast { base(it) == 'a' }, 'a', 'ă')
                        '9' -> change(word.indexOfLast { base(it) == 'd' }, 'd', 'đ')
                    }
                }
                if (!consumed) word.append(key)
            }
            // Accept both "thuowng" and "thuwong" without breaking the repeated-w escape.
            // A standalone ư that no longer makes a Vietnamese syllable was an English w: web, with.
            if (standalone >= 0 && standalone < word.length && word[standalone].lowercaseChar() == 'ư' && !VietnameseSpelling.valid(word.toString()))
                word.setCharAt(standalone, matchCase(word[standalone], 'w'))
            for(i in 1 until word.length) {
                if(word[i-1].lowercaseChar()=='ư' && word[i].lowercaseChar()=='o') word.setCharAt(i,matchCase(word[i],'ơ'))
            }
            if (tone == 0) return word.toString()
            val target = toneTarget(word.toString())
            if (target < 0) return word.toString()
            val result = word.substring(0, target) + Normalizer.normalize("${word[target]}${tones[tone]}", Normalizer.Form.NFC) + word.substring(target + 1)
            return Normalizer.normalize(result, Normalizer.Form.NFC)
        }

        private fun toneTarget(word: String): Int {
            // Repeated final vowels elongate the same syllable: lội + iii must keep its tone on ô.
            var end=word.lastIndex
            if(end>=0 && vowel(word[end])) {
                val last=word[end].lowercaseChar()
                while(end>0 && word[end-1].lowercaseChar()==last)end--
            }
            var indices = (0..end).filter { vowel(word[it]) }
            if (indices.size > 1) {
                indices = indices.filterNot { (it > 0 && base(word[it]) == 'u' && word[it - 1].lowercaseChar() == 'q') ||
                    (it == 1 && base(word[it]) == 'i' && word[0].lowercaseChar() == 'g') }
            }
            if (indices.isEmpty()) return -1
            indices.lastOrNull { word[it].lowercaseChar() in "êơ" }?.let { return it }
            if (indices.size == 1) return indices[0]
            if (indices.size >= 3) return indices[indices.size - 2]
            return if (indices.last() < end) indices.last() else indices.first()
        }

        private fun canApplyCircumflex(word: CharSequence,index: Int,key: Char): Boolean {
            val following=followingVowel(word,index) ?: return false
            return following=='\u0000' || when(key) {
                'a' -> following=='u' || following=='y'
                'e' -> following=='u'
                'o' -> following=='i'
                else -> false
            }
        }

        /** Null means more than one following vowel; NUL means no following vowel. */
        private fun followingVowel(word: CharSequence,index: Int): Char? {
            var found='\u0000'
            for(i in index+1 until word.length)if(vowel(word[i])) {
                if(found!='\u0000')return null
                found=word[i].lowercaseChar()
            }
            return found
        }

        private fun hornTarget(word: CharSequence,allowBreve: Boolean=true): Int {
            // The horn can be entered after the final glide: nguoiwf/huouw → người/hươu.
            for(i in word.length-1 downTo 1)if(base(word[i])=='o' && base(word[i-1])=='u' &&
                !(i>=2 && word[i-2].lowercaseChar()=='q')) {
                val following=followingVowel(word,i)
                if(following=='\u0000' || following=='i' || following=='u')return i
            }
            // ưu is formed on the first u, rather than turning uu into uư.
            for(i in word.length-2 downTo 0)if(base(word[i])=='u' && word[i+1].lowercaseChar()=='u' &&
                followingVowel(word,i)=='u' && !(i>0 && word[i-1].lowercaseChar()=='q'))return i
            // Open "ua" takes the horn on u: chuaw/luawr/vuawf → chưa/lửa/vừa (uă only exists after q: quaw → quă).
            if(word.length>=2 && base(word[word.length-2])=='u' && base(word[word.length-1])=='a' &&
                !(word.length>=3 && word[word.length-3].lowercaseChar()=='q'))return word.length-2
            for(i in word.length-1 downTo 0) {
                val following=followingVowel(word,i) ?: continue
                when(base(word[i])) {
                    'a' -> if(allowBreve && following=='\u0000')return i
                    'o' -> if(following=='\u0000' || following=='i')return i
                    'u' -> if((following=='\u0000' || following=='i') &&
                        !(following!='\u0000' && i>0 && word[i-1].lowercaseChar()=='q'))return i
                }
            }
            return -1
        }
    }
}
