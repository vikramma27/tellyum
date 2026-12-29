package tellyum.core

import kotlin.math.*

/** A plan so large, or built so oddly, that reading it would hold up the phone. */
class TooMuch : Exception()

/**
 * Writes down what a PDF page paints, in the order of painting and as a reader sees it: the first corner is at the top left, and pages stored on their side are turned.
 * The PDF library of the phone and the one of the tests both only pass on what they meet.
 */
class PageNotes(private val left: Double, private val bottom: Double, private val w: Double, private val h: Double, turn: Int = 0, private val most: Int = 400_000) {
    private val turn = Math.floorMod(turn, 360) / 90
    private val glyphs = ArrayList<Glyph>(); private val rulings = ArrayList<Ruling>(); private val covers = ArrayList<Cover>(); private var n = 0
    private val pts = ArrayList<DoubleArray>(); private val seg = ArrayList<DoubleArray>(); private var from = doubleArrayOf(0.0, 0.0)
    /** Where the pen is, in the numbers of the file. */ var x = 0.0; private set
    var y = 0.0; private set
    private fun next() { if (++n > most) throw TooMuch() }
    private fun at(px: Double, py: Double): DoubleArray { val a = px - left; val b = py - bottom; return when (turn) { 1 -> doubleArrayOf(b, a); 2 -> doubleArrayOf(w - a, b); 3 -> doubleArrayOf(h - b, w - a); else -> doubleArrayOf(a, h - b) } }

    /** [a] and [b]: where the baseline points; [c] and [d]: where the letters' height points; [wide]: the letter's width before both. */
    fun glyph(a: Double, b: Double, c: Double, d: Double, tx: Double, ty: Double, wide: Double, text: String, font: String, weight: Double, colour: Int, ghost: Boolean) { next()
        val (dx, dy) = when (turn) { 1 -> b to a; 2 -> -a to b; 3 -> -b to -a; else -> a to -b }; if (dx <= 0 || abs(dy) > .05 * dx) return
        val p = at(tx, ty); val f = font.lowercase(); glyphs += Glyph(p[0], p[0] + wide * hypot(a, b), p[1], hypot(c, d), text, "bold" in f || "black" in f || "heavy" in f || weight >= 600, n, colour, ghost) }

    fun move(px: Double, py: Double) { next(); from = doubleArrayOf(px, py); x = px; y = py; pts += at(px, py) }
    fun line(px: Double, py: Double) { next(); val p = at(x, y); val q = at(px, py); seg += doubleArrayOf(p[0], p[1], q[0], q[1]); pts += q; x = px; y = py }
    fun curve(px: Double, py: Double) { next(); pts += at(px, py); x = px; y = py }
    fun close() { if (pts.isEmpty()) return; val p = at(x, y); val q = at(from[0], from[1]); seg += doubleArrayOf(p[0], p[1], q[0], q[1]); x = from[0]; y = from[1] }
    fun done() { pts.clear(); seg.clear() }
    fun stroke() { next(); lines() }
    /** [clip]: the smallest and largest x and y that may be painted at the moment. */
    fun fill(solid: Boolean, colour: Int, clip: DoubleArray) { next(); var a = 0.0; for (i in pts.indices) { val p = pts[i]; val q = pts[(i + 1) % pts.size]; a += p[0] * q[1] - q[0] * p[1] }
        if (solid && pts.isNotEmpty()) { val x0 = pts.minOf { it[0] }; val x1 = pts.maxOf { it[0] }; val y0 = pts.minOf { it[1] }; val y1 = pts.maxOf { it[1] }; if (x1 - x0 > 4 && y1 - y0 > 4 && abs(a) / 2 > .85 * (x1 - x0) * (y1 - y0)) cover(x0, y0, x1, y1, colour, clip) }; lines() }
    /** A picture or a shading over this area of the file. */
    fun area(x0: Double, y0: Double, x1: Double, y1: Double, clip: DoubleArray) { next(); val p = at(x0, y0); val q = at(x1, y1); cover(min(p[0], q[0]), min(p[1], q[1]), max(p[0], q[0]), max(p[1], q[1]), -1, clip) }
    private fun cover(x0: Double, y0: Double, x1: Double, y1: Double, colour: Int, clip: DoubleArray) { val p = at(clip[0], clip[1]); val q = at(clip[2], clip[3]); val a = max(x0, min(p[0], q[0])); val b = max(y0, min(p[1], q[1])); val c = min(x1, max(p[0], q[0])); val d = min(y1, max(p[1], q[1])); if (c - a > 4 && d - b > 4) covers += Cover(a, b, c, d, n, colour) }
    private fun lines() { for (s in seg) { val dx = abs(s[0] - s[2]); val dy = abs(s[1] - s[3]); if (dx > 12 && dy < 1.5) rulings += Ruling(true, s[1], min(s[0], s[2]), max(s[0], s[2]), n) else if (dy > 6 && dx < 1.5) rulings += Ruling(false, s[0], min(s[1], s[3]), max(s[1], s[3]), n) } }
    fun sheet() = if (turn % 2 == 1) Sheet(h, w, glyphs, rulings, covers) else Sheet(w, h, glyphs, rulings, covers)
}
