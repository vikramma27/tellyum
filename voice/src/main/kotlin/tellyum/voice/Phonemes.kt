package tellyum.voice

import java.io.File
import java.text.Normalizer

/** The pronunciation dictionary of the English model, looked up in the file's own bytes to save memory. */
internal class Dictionary(private val bytes: ByteArray) {
    constructor(file: File) : this(file.readBytes())

    /** Start of each word in [bytes] plus one, 0 for a free place. */
    private val places = IntArray(1 shl BITS)

    init {
        // One entry a line: "word": "phonemes",
        var i = 0
        while (i < bytes.size) {
            if (bytes[i] == QUOTE) {
                val start = i + 1
                var end = start
                while (bytes[end] != QUOTE) end++
                var slot = hash(end - start) { bytes[start + it] }
                while (places[slot] != 0) slot = (slot + 1) and MASK
                places[slot] = start + 1
                i = end
                while (i < bytes.size && bytes[i] != NEW_LINE) i++
            }
            i++
        }
    }

    operator fun get(word: String): String? {
        if (word.isEmpty() || word.any { it.code > 126 }) return null
        var slot = hash(word.length) { word[it].code.toByte() }
        while (places[slot] != 0) {
            val start = places[slot] - 1
            if (matches(word, start)) {
                var from = start + word.length + 1
                while (bytes[from] != QUOTE) from++
                from++
                var to = from
                while (bytes[to] != QUOTE) to++
                return String(bytes, from, to - from, Charsets.UTF_8)
            }
            slot = (slot + 1) and MASK
        }
        return null
    }

    private fun matches(word: String, start: Int): Boolean {
        if (start + word.length >= bytes.size) return false
        for (i in word.indices) if (bytes[start + i] != word[i].code.toByte()) return false
        return bytes[start + word.length] == QUOTE
    }

    private inline fun hash(length: Int, at: (Int) -> Byte): Int {
        var h = -2128831035
        for (i in 0 until length) h = (h xor at(i).toInt()) * 16777619
        return (h xor (h ushr 15)) and MASK
    }

    private companion object {
        const val BITS = 18
        const val MASK = (1 shl BITS) - 1
        const val QUOTE = '"'.code.toByte()
        const val NEW_LINE = '\n'.code.toByte()
    }
}

/**
 * Spoken English words to the phonemes of the English voice. Word lists first, then endings, then letter rules.
 * The rules for small words and endings follow misaki (Apache-2.0), with which the voice was trained.
 */
internal class Phonemes(private val dictionary: (String) -> String?) {
    /** [text] comes from [EnglishText.normalize]. */
    fun read(text: String): String {
        val plain = Normalizer.normalize(text, Normalizer.Form.NFKD).replace(ACCENTS, "").replace(INNER_HYPHEN, " ")
        val tokens = TOKEN.findAll(plain).map { it.value }.toList()
        val spoken = arrayOfNulls<String>(tokens.size)
        /** Whether the next word starts with a vowel; null before a pause. */
        var vowelNext: Boolean? = null
        for (i in tokens.indices.reversed()) {
            val token = tokens[i]
            if (!token[0].isLetter()) {
                spoken[i] = token
                vowelNext = null
                continue
            }
            val sound = token(tokens, i, vowelNext)
            spoken[i] = sound
            vowelNext = sound.firstOrNull { it != MAIN && it != SIDE }?.let { it in VOWELS || it == 'ɐ' }
        }
        val out = StringBuilder()
        for (i in tokens.indices) {
            if (tokens[i][0].isLetter() && out.isNotEmpty()) out.append(' ')
            out.append(spoken[i])
        }
        return out.toString()
    }

    private fun token(tokens: List<String>, i: Int, vowelNext: Boolean?): String {
        val token = tokens[i]
        val w = token.lowercase()
        val previous = tokens.getOrNull(i - 1)?.lowercase() ?: ""
        if (token.length in 2..4 && token.all { it in 'A'..'Z' } && (w in ACRONYMS || known(w, "", false) == null)) return spell(w)
        when (w) {
            "a" -> return "ɐ"
            "an" -> return "ɐn"
            "i" -> return "ˌI"
            "am" -> return if (vowelNext == null) "æm" else "ɐm"
            "to" -> return when (vowelNext) { null -> "tu"; true -> "tʊ"; false -> "tə" }
            "the" -> return if (vowelNext == true) "ði" else "ðə"
            "in" -> return if (vowelNext == null) "ˈɪn" else "ɪn"
            "that" -> if (vowelNext == null || previous.isEmpty() || previous in ".!?") return "ðˈæt"
            "used" -> if (tokens.getOrNull(i + 1)?.lowercase() == "to") return "jˈust"
        }
        val sound = word(if (w.endsWith("s'")) w else w.trimEnd('\''), previous, vowelNext == null)
        return if (token[0].isUpperCase()) lightStress(sound) else sound
    }

    internal fun word(w: String, previous: String = "", pause: Boolean = false): String {
        val find = { x: String -> known(x, previous, pause) }
        find(w)?.let { return it }
        if (w.endsWith("'s")) stem(w.dropLast(2), find)?.let { return withS(it) }
        if (w.endsWith("s'")) stem(w.dropLast(1), find)?.let { return it }
        stem(w, find)?.let { return it }
        val letters = w.replace("'", "")
        return if (letters.length < 2 || letters.none { it in "aeiouy" }) spell(letters) else rules(letters)
    }

    private fun known(w: String, previous: String, pause: Boolean): String? {
        Tables.food[w]?.let { return it }
        val row = Tables.english[w] ?: return dictionary(w)
        val forms = row.split('\t')
        return when {
            pause && forms.size > 1 && forms[1].isNotEmpty() -> forms[1]
            forms.size > 2 && forms[2].isNotEmpty() && previous in BEFORE_VERB -> forms[2]
            forms.size > 3 && forms[3].isNotEmpty() && previous in BEFORE_NOUN -> forms[3]
            else -> forms[0]
        }
    }

    private fun stem(w: String, find: (String) -> String?): String? {
        find(w)?.let { return it }
        val n = w.length
        if (n > 2 && w[n - 1] == 's' && w[n - 2] != 's') {
            find(w.dropLast(1))?.let { return withS(it) }
            if (n > 4 && w.endsWith("ies")) find(w.dropLast(3) + "y")?.let { return withS(it) }
            if (n > 4 && w.endsWith("es")) find(w.dropLast(2))?.let { return withS(it) }
        }
        if (n > 4 && w.endsWith("ed")) {
            if (n > 5 && w[n - 3] == w[n - 4]) find(w.dropLast(3))?.let { return withEd(it) }
            find(w.dropLast(2))?.let { return withEd(it) }
            find(w.dropLast(1))?.let { return withEd(it) }
            if (w.endsWith("ied")) find(w.dropLast(3) + "y")?.let { return withEd(it) }
        }
        if (n > 5 && w.endsWith("ing")) {
            if (w[n - 4] == w[n - 5]) find(w.dropLast(4))?.let { return withIng(it) }
            find(w.dropLast(3))?.let { return withIng(it) }
            find(w.dropLast(3) + "e")?.let { return withIng(it) }
        }
        return null
    }

    private fun withS(p: String): String = when (p.last()) {
        in "ptkfθ" -> p + "s"
        in "szʃʒʧʤ" -> p + "ᵻz"
        else -> p + "z"
    }

    private fun withEd(p: String): String = when {
        p.last() in "pkfθʃsʧ" -> p + "t"
        p.last() == 'd' -> p + "ᵻd"
        p.last() != 't' -> p + "d"
        p.length > 1 && p[p.length - 2] in SOFTENING -> p.dropLast(1) + "Tᵻd"
        else -> p + "ᵻd"
    }

    private fun withIng(p: String): String =
        if (p.length > 1 && p.last() == 't' && p[p.length - 2] in SOFTENING) p.dropLast(1) + "Tɪŋ" else p + "ɪŋ"

    /** Letter names, the last one strongest. */
    private fun spell(w: String): String {
        val all = w.filter { it in 'a'..'z' }.map { NAMES[it - 'a'].replace(MAIN, SIDE) }.joinToString("")
        val last = all.lastIndexOf(SIDE)
        return if (last < 0) all else all.substring(0, last) + MAIN + all.substring(last + 1)
    }

    private fun lightStress(p: String): String {
        if (p.indexOf(MAIN) >= 0 || p.indexOf(SIDE) >= 0) return p
        val i = p.indexOfFirst { it in VOWELS }
        return if (i < 0) p else p.substring(0, i) + SIDE + p.substring(i)
    }

    /** Unknown words are mostly Indian names and dishes, so the letters are read the way Indian words are romanised. */
    internal fun rules(w: String): String {
        val parts = ArrayList<String>()
        val n = w.length
        var i = 0
        while (i < n) {
            val c = w[i]
            if (i + 1 < n && c == w[i + 1] && !vowel(c)) { i++; continue }
            val group = GROUP_ORDER.firstOrNull { w.startsWith(it, i) }
            if (group != null) {
                val hard = group == "ng" && i + 2 < n && vowel(w[i + 2])
                parts += if (hard) "ŋɡ" else GROUPS.getValue(group)
                i += group.length
                continue
            }
            val last = i == n - 1
            val spokenBefore = parts.any { it.last() in VOWELS }
            /** As in "cake": one consonant and a silent e follow. */
            val long = i + 2 == n - 1 && w[n - 1] == 'e' && !vowel(w[i + 1]) && w[i + 1] != 'y'
            val sound = when (c) {
                'a' -> if (long) "A" else if (last || spokenBefore) "ə" else "ʌ"
                'e' -> when {
                    last -> if (spokenBefore) "" else "i"
                    i + 2 < n && !vowel(w[i + 1]) && vowel(w[i + 2]) -> "A"
                    else -> "ɛ"
                }
                'i' -> if (last) "i" else if (long) "I" else "ɪ"
                'o' -> "O"
                'u' -> if (last || long) "u" else "ʊ"
                'y' -> if (i + 1 < n && vowel(w[i + 1])) "j" else "i"
                'c' -> if (i + 1 < n && w[i + 1] in "eiy") "s" else "k"
                else -> SINGLE[c.toString()] ?: ""
            }
            if (sound.isNotEmpty()) parts += sound
            i++
        }
        val vowels = parts.indices.filter { k -> parts[k].any { it in VOWELS } }
        if (vowels.isEmpty()) return parts.joinToString("")
        val second = vowels.size > 2 && parts[vowels[0]] in SHORT && parts[vowels[1]] in LONG
        val k = if (second) vowels[1] else vowels[0]
        val at = parts[k].indexOfFirst { it in VOWELS }
        parts[k] = parts[k].substring(0, at) + MAIN + parts[k].substring(at)
        return parts.joinToString("")
    }

    private fun vowel(c: Char): Boolean = c in "aeiou"

    private companion object {
        const val MAIN = 'ˈ'
        const val SIDE = 'ˌ'
        const val VOWELS = "AIOQWYaiuæɑɒɔəɛɜɪʊʌᵻ"
        /** After these a t between vowels becomes the soft T of the model. */
        const val SOFTENING = "AIOWYiuæɑəɛɪɹʊʌ"
        val ACCENTS = Regex("[\u0300-\u036F]")
        val INNER_HYPHEN = Regex("(?<=[A-Za-z])-(?=[A-Za-z])")
        val TOKEN = Regex("[A-Za-z]+(?:'[A-Za-z]+)*'?|[.,!?—]")
        val ACRONYMS = words("am pm us it bmi bp ai id tv").toSet()
        val BEFORE_VERB = words("to i you we they can could will would should might may must don't didn't doesn't let's please do not just also i'll you'll we'll shall and").toSet()
        val BEFORE_NOUN = words("a an the your my this that some any of per no in with on for more less his her their our every each").toSet()
        val NAMES = words("ˈA bˈi sˈi dˈi ˈi ˈɛf ʤˈi ˈAʧ ˈI ʤˈA kˈA ˈɛl ˈɛm ˈɛn ˈO pˈi kjˈu ˈɑɹ ˈɛs tˈi jˈu vˈi dˈʌbᵊlju ˈɛks wˈI zˈi")
        val GROUPS = table("tion=ʃən;sion=ʒən;ough=O;igh=I;chh=ʧ;tch=ʧ;sch=ʃ;ch=ʧ;sh=ʃ;zh=l;th=t;kh=k;gh=ɡ;dh=d;bh=b;ph=f;ck=k;wh=w;qu=kw;ng=ŋ;aa=ɑ;ai=I;ay=A;au=W;aw=ɔ;ee=i;ea=i;ei=A;ey=i;ie=i;ii=i;oo=u;ou=W;oa=O;ow=W;oi=Y;oy=Y;uu=u;ue=u")
        val GROUP_ORDER = GROUPS.keys.sortedByDescending { it.length }
        val SINGLE = table("b=b;d=d;f=f;g=ɡ;h=h;j=ʤ;k=k;l=l;m=m;n=n;p=p;q=k;r=ɹ;s=s;t=t;v=v;w=w;x=ks;z=z")
        val SHORT = setOf("ʌ", "ɪ", "ʊ", "ə", "ɛ")
        val LONG = setOf("ɑ", "i", "u", "A", "O", "I", "W")
    }
}
