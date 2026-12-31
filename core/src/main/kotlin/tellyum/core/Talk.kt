package tellyum.core

import kotlin.math.ln
import kotlin.math.max

/**
 * How people talk about food in Tamil, or in English: which words there are, and which follow which. Learned from sentences written for this
 * app and from the names in the food list, a person's own foods included. It helps the listener choose between "சம்பா" and "சாம்பார்".
 * [whole]: for the search inside TinyASR, which takes its knowledge as a [table] and says "1.5" without the dot.
 */
class Talk(sentences: String, foods: Foods, private val english: Boolean = false, whole: Boolean = false) {
    private val parser = Parser(foods)
    private val words = HashMap<String, Double>()
    private val pairs = HashMap<String, HashMap<String, Double>>()
    private val follows = HashMap<String, Double>()
    /** The start of a word, and the best chance of any word that begins so. */
    private val starts = HashMap<String, Double>()
    private val total: Double

    init {
        for (l in sentences.lineSequence()) learn(Foods.norm(l).let { if (whole) it.replace(".", "") else it }, 1.0)
        for (f in foods.all) for (a in (listOf(if (english) f.en else f.ta) + f.alias).map(Foods::norm).distinct()) if (fits(a)) { learn(a, NAME); for (e in endings(a)) learn(e, ENDING) }
        for (m in listOf(Words.NUMBERS.keys, Words.UNITS.keys, Words.MEALS.keys, Words.WATER, Words.STOP, Words.TODAY, Words.YESTERDAY)) for (w in m) if (fits(w)) learn(w, NAME)
        total = words.values.sum()
        for ((w, n) in words) { val p = ln(n / total); for (i in 1..w.length) starts.merge(w.substring(0, i), p, ::maxOf) }
    }

    /** "சாதம்" is also said "சாதமும்", "சாதத்தோட". */
    private fun endings(a: String): List<String> {
        return if (english) listOf(a + "s") else when (a.last()) {
            '\u0bcd' -> listOf(a.dropLast(1) + "ும்", a.dropLast(1) + "ோட", a.dropLast(1) + "ை") + if (a.endsWith("ம்")) listOf(a.dropLast(2) + "த்தோட") else emptyList()
            '\u0bc1' -> listOf(a + "ம்", a + "வோட")
            in "\u0bbf\u0bc0\u0bc8\u0bc6\u0bc7" -> listOf(a + "யும்", a + "யோட")
            else -> listOf(a + "வும்", a + "வோட")
        }
    }
    private fun fits(s: String): Boolean { return s.isNotEmpty() && s.all { it == ' ' || if (english) it in 'a'..'z' else it in '\u0b80'..'\u0bff' } }
    private fun learn(s: String, n: Double) {
        var last = START
        for (w in s.split(' ')) { if (w.isEmpty()) continue; words.merge(w, n, Double::plus); pairs.getOrPut(last) { HashMap() }.merge(w, n, Double::plus); follows.merge(last, n, Double::plus); last = w }
    }

    /** What the listener gains by reading [word] after [last] ("" at the start). A string that is no word costs. */
    fun gain(last: String, word: String): Double {
        val u = (words[word] ?: return -strange(word)) / total; val after = pairs[last.ifEmpty { START }]
        val p = if (after == null) u else ((after[word] ?: 0.0) + after.size * u) / (follows[last.ifEmpty { START }]!! + after.size)
        return WEIGHT * ln(max(p, 1e-12)) + EACH
    }
    /** The most a word beginning with [open] can still gain. */
    fun hope(open: String): Double { return if (open.isEmpty()) 0.0 else starts[open]?.let { WEIGHT * it + EACH } ?: -strange(open) }

    private fun strange(word: String): Double { return STRANGE + LONG * word.length }

    /** The same knowledge for runtime/src/main/rust/food.rs, which does the sums of [gain] and [hope] in the middle of its search. */
    fun table(): String { return buildString {
        for ((w, n) in words) append("w\t$w\t${n / total}\n")
        for ((w, n) in follows) append("f\t$w\t$n\t${pairs[w]!!.size}\n")
        for ((l, m) in pairs) for ((w, n) in m) append("p\t$l\t$w\t$n\n")
    } }

    /** Among readings that sound alike, the one that makes sense as a report of food. */
    fun pick(readings: List<Pair<String, Double>>): String {
        return readings.maxByOrNull { (text, score) -> val meal = parser.read(text).filterIsInstance<Act.Eat>().firstOrNull(); val known = meal?.items.orEmpty().count { !it.food.id.startsWith("mix:") && it.sure > .8 }; score + SENSE * (known - (meal?.rest?.size ?: 1)) }?.first.orEmpty()
    }

    /** Every word of it is food the list knows, with nothing left over. */
    fun clear(text: String): Boolean { val meal = parser.read(text).filterIsInstance<Act.Eat>().firstOrNull() ?: return false; return meal.items.isNotEmpty() && meal.rest.isEmpty() && meal.items.all { !it.food.id.startsWith("mix:") && it.sure > .8 } }

    companion object {
        private const val START = "\u0002"
        private const val NAME = 0.3
        private const val ENDING = 0.1
        // Tuned on spoken food sentences: bench/README.md.
        private const val WEIGHT = 0.5
        private const val EACH = 3.0
        private const val STRANGE = 3.0
        private const val LONG = 0.5
        private const val SENSE = 2.0
    }
}
