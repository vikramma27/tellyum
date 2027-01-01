package tellyum.core

import kotlin.math.exp
import kotlin.math.ln

/** When the recogniser is unsure what lies in one place of a photo, a small model that sees and reads is asked to choose among the recogniser's own names. It never adds a name, and it never decides alone: what it thinks is joined with what the recogniser thinks.
 * The numbers were measured on 295 places of 47 plates, each plate with numbers chosen on the others: see docs/12-photos.md. */
object SecondLook {
    /** So many names are put to it. */ const val MOST = 8
    /** From here on the recogniser is sure enough by itself. */ const val ENOUGH = .8
    /** Below this nothing on the picture looks like a food of the list. Asked to choose, the small model would still name one, and sound sure: on a black picture it did. */ const val LEAST = .15
    /** How much of the say the small model has. */ private const val WORD = .7
    const val LETTERS = "ABCDEFGH"

    fun doubtful(d: List<Pair<Food, Double>>): Boolean { return d.size > 1 && d[0].second >= LEAST && d[0].second < ENOUGH }

    /** Small models like the first of a list. So the names are mixed, always in the same way for the same names, and asked once more backwards. */
    fun orders(names: List<String>): List<List<Int>> { val a = names.indices.sortedBy { (names[it].hashCode() * -1640531527) ushr 1 }; return listOf(a, a.reversed()) }
    fun question(names: List<String>, order: List<Int>) = "This is a part of a photo of a meal, most likely Indian. Which of these is the food in the middle?\n" + order.withIndex().joinToString("") { (i, n) -> "${LETTERS[i]}. ${names[n]}\n" } + "Answer with one letter."

    /** [said]: for each order, how likely each letter is, as logarithms. Names beyond [MOST] stay behind the others. */
    fun join(d: List<Pair<Food, Double>>, orders: List<List<Int>>, said: List<FloatArray>): List<Pair<Food, Double>> {
        val n = minOf(d.size, MOST); if (said.size != orders.size || said.any { it.size < n || it.take(n).any { x -> !x.isFinite() } }) return d
        val word = DoubleArray(n); orders.forEachIndexed { k, o -> o.forEachIndexed { i, name -> word[name] += said[k][i].toDouble() / orders.size } }
        val top = word.max(); val sum = ln(word.sumOf { exp(it - top) }) + top
        val x = (0 until n).map { (1 - WORD) * ln(d[it].second.coerceAtLeast(1e-4)) + WORD * (word[it] - sum) }; val most = x.max(); val all = x.sumOf { exp(it - most) }
        val new = (0 until n).map { d[it].first to exp(x[it] - most) / all }.sortedByDescending { it.second }; val least = new.last().second
        return new + d.drop(n).map { (f, p) -> f to minOf(p, least) }
    }
}
