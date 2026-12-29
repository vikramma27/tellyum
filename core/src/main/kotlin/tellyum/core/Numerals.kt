package tellyum.core

/** Tamil numbers as they are spoken: "எழுபத்தி ரெண்டு" is 72, "நூத்தம்பது" 150, "அறுபது புள்ளி அஞ்சு" 60.5. */
internal object Numerals {
    private val ONES = listOf(1 to "ஒன்று ஒன்னு ஒண்ணு", 2 to "இரண்டு ரெண்டு", 3 to "மூன்று மூணு", 4 to "நான்கு நாலு", 5 to "ஐந்து அஞ்சு", 6 to "ஆறு", 7 to "ஏழு", 8 to "எட்டு", 9 to "ஒன்பது ஒம்பது").flatMap { (n, w) -> w.split(' ').map { it to n } }.toMap()
    private val TEENS = listOf(10 to "பத்து", 11 to "பதினொன்று பதினொண்ணு பதினொன்னு பதினோரு", 12 to "பன்னிரண்டு பன்னெண்டு பன்னிரெண்டு", 13 to "பதிமூன்று பதிமூணு", 14 to "பதினான்கு பதினாலு", 15 to "பதினைந்து பதினஞ்சு", 16 to "பதினாறு", 17 to "பதினேழு", 18 to "பதினெட்டு", 19 to "பத்தொன்பது பத்தொம்பது").flatMap { (n, w) -> w.split(' ').map { it to n } }.toMap()
    /** The part all forms of a ten begin with: இருப-து, இருபத்-தி, இருபத்-தைந்து. */
    private val TENS = listOf(20 to "இருப", 30 to "முப்ப", 40 to "நாற்ப", 40 to "நாப்ப", 50 to "ஐம்ப", 50 to "அம்ப", 60 to "அறுப", 70 to "எழுப", 80 to "எண்ப", 90 to "தொண்ணூ")
    private val JOINED = mapOf("தொன்று" to 1, "தொண்ணு" to 1, "தொன்னு" to 1, "திரண்டு" to 2, "திரெண்டு" to 2, "தைந்து" to 5, "தஞ்சு" to 5, "தாறு" to 6, "தேழு" to 7, "தெட்டு" to 8, "தொன்பது" to 9, "தொம்பது" to 9)
    private val HUNDREDS = listOf(100 to "நூ", 200 to "இருநூ", 200 to "எரநூ", 200 to "இரநூ", 300 to "முந்நூ", 300 to "முன்னூ", 400 to "நானூ", 400 to "நாநூ", 500 to "ஐநூ", 500 to "ஐந்நூ", 500 to "அஞ்சநூ", 600 to "அறுநூ", 700 to "எழுநூ", 800 to "எண்ணூ", 800 to "எண்நூ")

    /** A ten: its value and whether a one still follows ("இருபத்தி ..."). */
    private fun ten(w: String): Pair<Int, Boolean>? {
        for ((n, stem) in TENS) { if (!w.startsWith(stem)) continue; val rest = w.substring(stem.length)
            if (rest == "து" || n == 90 && rest == "று") return n to false
            if (rest == "த்தி" || rest == "த்து") return n to true
            if (rest.startsWith("த்")) JOINED[rest.substring(2)]?.let { return n + it to false } }
        return null
    }
    private fun hundred(w: String): Pair<Int, Boolean>? {
        for ((n, stem) in HUNDREDS) { if (!w.startsWith(stem)) continue; val rest = w.substring(stem.length)
            if (rest == "று") return n to false
            if (rest in setOf("த்தி", "ற்றி", "த்து", "ற்று")) return n to true
            if (rest in setOf("த்தம்பது", "ற்றைம்பது", "ற்றம்பது", "த்தைம்பது")) return n + 50 to false }
        return null
    }

    /** The same text with every number above ten in digits. Small ones stay as they are: "ஒரு", "ரெண்டு" are read elsewhere. */
    fun digits(text: String): String {
        if (text.none { it in '\u0b80'..'\u0bff' }) return text
        val w = text.split(' ').toMutableList(); val out = ArrayList<String>(); var i = 0
        fun word(k: Int): String { return w.getOrNull(k).orEmpty().trimEnd(',', '.', '?', '!') }
        while (i < w.size) {
            var at = i; var sum = 0; var got = false; var open = false
            hundred(word(at))?.let { (n, more) -> sum = n; got = true; open = more; at++ }
            if (!got || open) { val t = ten(word(at)); val s = TEENS[word(at)]; val o = ONES[word(at)]
                if (t != null) { sum += t.first; got = true; at++; open = false; if (t.second) ONES[word(at)]?.let { sum += it; at++ } }
                else if (s != null) { sum += s; got = true; at++; open = false }
                else if (o != null && open) { sum += o; at++; open = false } }
            if (!got || sum <= 10 && word(i + 1) != "புள்ளி") { if (word(i + 1) == "புள்ளி" && ONES[word(i)] != null) { sum = ONES.getValue(word(i)); at = i + 1; got = true } else { out += w[i]; i++; continue } }
            var s = sum.toString(); if (word(at) == "புள்ளி") ONES[word(at + 1)]?.let { s += ".$it"; at += 2 }
            val tail = w[at - 1].let { x -> x.substring(x.trimEnd(',', '.', '?', '!').length) }; out += s + tail; i = at
        }
        return out.joinToString(" ")
    }
}
