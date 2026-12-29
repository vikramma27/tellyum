package tellyum.voice

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max

/**
 * From the hearing model's chances for each piece at each moment to words. It keeps the best [WIDTH] readings side by side,
 * and a reading gains a little for each word that [worth] knows, so "sambar" beats a slip of one letter.
 */
internal class Letters(private val pieces: List<String>, private val blank: Int, private val worth: (String) -> Double) {
    private class Reading(val before: Reading?, val piece: Int, val word: String, val gained: Double) {
        /** Chance (log) that it ended in silence, or in its last piece. */
        var quiet = NEVER
        var loud = NEVER
        var nextQuiet = NEVER
        var nextLoud = NEVER
        val next = HashMap<Int, Reading>()
        var turn = -1
        fun score(): Double { return add(quiet, loud) + gained }
    }

    /** [chances]: [frames] rows of log chances, one per piece. */
    fun read(chances: FloatArray, frames: Int): String {
        val n = chances.size / max(1, frames)
        val root = Reading(null, -1, "", 0.0)
        root.quiet = 0.0
        var alive = listOf(root)
        val likely = IntArray(EACH)
        for (t in 0 until frames) {
            val row = t * n
            val count = top(chances, row, n, likely)
            val found = ArrayList<Reading>()
            fun touch(r: Reading): Reading { if (r.turn != t) { r.turn = t; r.nextQuiet = NEVER; r.nextLoud = NEVER; found += r }; return r }
            for (r in alive) for (i in 0 until count) {
                val k = likely[i]
                val x = chances[row + k].toDouble()
                if (k == blank) { val same = touch(r); same.nextQuiet = add(same.nextQuiet, add(r.quiet, r.loud) + x); continue }
                // The same piece again is one piece held long, unless there was silence between.
                var y = add(r.quiet, r.loud) + x
                if (r.piece == k) { val same = touch(r); same.nextLoud = add(same.nextLoud, r.loud + x); y = r.quiet + x }
                if (y < -1e8) continue
                val longer = touch(r.next.getOrPut(k) { grow(r, k) })
                longer.nextLoud = add(longer.nextLoud, y)
            }
            for (r in found) { r.quiet = r.nextQuiet; r.loud = r.nextLoud }
            alive = if (found.size <= WIDTH) found else found.sortedByDescending { it.score() }.take(WIDTH)
        }
        var at: Reading? = alive.maxByOrNull { it.score() + if (it.word.isEmpty()) 0.0 else worth(it.word) }
        val out = ArrayList<String>()
        while (at != null && at.piece >= 0) { out += pieces[at.piece]; at = at.before }
        return out.asReversed().joinToString("").trim()
    }

    private fun grow(r: Reading, k: Int): Reading {
        val p = pieces[k]
        return if (p.startsWith(" ")) Reading(r, k, p.substring(1), r.gained + if (r.word.isEmpty()) 0.0 else worth(r.word)) else Reading(r, k, r.word + p, r.gained)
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
        private const val EACH = 12
        private const val LEAST = -7f
        private const val NEVER = -1e9
        private fun add(a: Double, b: Double): Double { return if (b <= NEVER) a else if (a <= NEVER) b else max(a, b) + ln(1 + exp(-abs(a - b))) }

        /** One piece a line, "piece number"; the bar of the file stands for a space. */
        fun pieces(text: String): List<String> {
            return text.lines().filter { it.contains(' ') }.map { it.substringBeforeLast(' ').replace('\u2581', ' ') to it.substringAfterLast(' ').trim().toInt() }.sortedBy { it.second }.map { it.first }
        }
    }
}
