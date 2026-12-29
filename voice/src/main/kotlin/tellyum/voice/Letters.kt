package tellyum.voice

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max

/** One way to read what was said. Higher [score] is likelier. */
class Heard(val text: String, val score: Double)

/**
 * From the hearing model's chances for each piece at each moment to words. It keeps the best [WIDTH] readings side by side.
 * [gain] is what a reading wins by a word that follows another, [hope] the most that a word begun like this can still win.
 */
internal class Letters(private val pieces: List<String>, private val blank: Int, private val gain: (String, String) -> Double, private val hope: (String) -> Double) {
    private inner class Reading(val before: Reading?, val piece: Int, val last: String, val word: String, val won: Double) {
        /** Chance (log) that it ended in silence, or in its last piece. */
        var quiet = NEVER
        var loud = NEVER
        var nextQuiet = NEVER
        var nextLoud = NEVER
        var turn = -1
        val next = HashMap<Int, Reading?>()
        private val ahead = hope(word)
        fun sofar(): Double { return add(quiet, loud) + won + ahead }
        fun total(): Double { return add(quiet, loud) + won + if (word.isEmpty()) 0.0 else gain(last, word) }
        fun text(): String {
            val out = ArrayList<String>()
            var at: Reading? = this
            while (at != null && at.piece >= 0) { out += pieces[at.piece]; at = at.before }
            return out.asReversed().joinToString("").trim()
        }
    }

    /** [chances]: [frames] rows of log chances, one per piece. The [most] best readings, best first. */
    fun read(chances: FloatArray, frames: Int, most: Int): List<Heard> {
        val n = chances.size / max(1, frames)
        val root = Reading(null, -1, "", "", 0.0)
        root.quiet = 0.0
        var alive = listOf(root)
        val likely = IntArray(EACH)
        for (t in 0 until frames) {
            val row = t * n
            val count = top(chances, row, n, likely)
            val found = ArrayList<Reading>()
            fun touch(r: Reading): Reading {
                if (r.turn != t) { r.turn = t; r.nextQuiet = NEVER; r.nextLoud = NEVER; found += r }
                return r
            }
            for (r in alive) for (i in 0 until count) {
                val k = likely[i]
                val x = chances[row + k].toDouble()
                val both = add(r.quiet, r.loud)
                if (k == blank) { val same = touch(r); same.nextQuiet = add(same.nextQuiet, both + x); continue }
                // The same piece again is one piece held long, unless there was silence between.
                var y = both + x
                if (r.piece == k) { val same = touch(r); same.nextLoud = add(same.nextLoud, r.loud + x); y = r.quiet + x }
                if (y < -1e8) continue
                val longer = touch(r.next.getOrPut(k) { grow(r, k) } ?: continue)
                longer.nextLoud = add(longer.nextLoud, y)
            }
            if (found.isEmpty()) continue
            for (r in found) { r.quiet = r.nextQuiet; r.loud = r.nextLoud }
            alive = if (found.size <= WIDTH) found else found.sortedByDescending { it.sofar() }.take(WIDTH)
        }
        return alive.sortedByDescending { it.total() }.take(most).map { Heard(it.text(), it.total()) }
    }

    /** Null where Tamil cannot be written so: a vowel sign stands on a consonant. */
    private fun grow(r: Reading, k: Int): Reading? {
        val p = pieces[k]
        val fresh = p.startsWith(" ")
        val add = if (fresh) p.substring(1) else p
        if (add.isNotEmpty() && add[0] in SIGNS && (fresh || r.word.isEmpty() || r.word.last() in SIGNS)) return null
        if (!fresh) return Reading(r, k, r.last, r.word + p, r.won)
        return if (r.word.isEmpty()) Reading(r, k, r.last, add, r.won) else Reading(r, k, r.word, add, r.won + gain(r.last, r.word))
    }

    /** The most likely pieces of one moment, best first. */
    private fun top(a: FloatArray, from: Int, n: Int, into: IntArray): Int {
        var size = 0
        for (k in 0 until n) {
            val x = a[from + k]
            if (x < LEAST || size == EACH && x <= a[from + into[size - 1]]) continue
            var i = if (size < EACH) size++ else size - 1
            while (i > 0 && a[from + into[i - 1]] < x) { into[i] = into[i - 1]; i-- }
            into[i] = k
        }
        return size
    }

    companion object {
        private const val WIDTH = 24
        private const val SIGNS = "\u0bbe\u0bbf\u0bc0\u0bc1\u0bc2\u0bc6\u0bc7\u0bc8\u0bca\u0bcb\u0bcc\u0bcd"
        private const val EACH = 16
        private const val LEAST = -9f
        private const val NEVER = -1e9
        private fun add(a: Double, b: Double): Double { return if (b <= NEVER) a else if (a <= NEVER) b else max(a, b) + ln(1 + exp(-abs(a - b))) }

        /** One piece a line, "piece number"; the bar of the file stands for a space. */
        fun pieces(text: String): List<String> {
            return text.lines().filter { it.contains(' ') }.map { it.substringBeforeLast(' ').replace('\u2581', ' ') to it.substringAfterLast(' ').trim().toInt() }.sortedBy { it.second }.map { it.first }
        }
    }
}
