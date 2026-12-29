package tellyum.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** A letter (or a few) on a page: left, right, base line, letter size. Coordinates run right and down. */
class Glyph(val x0: Double, val x1: Double, val base: Double, val size: Double, val text: String, val bold: Boolean = false, /** When it was painted: what comes later lies on top. */ val at: Int = 0, /** 0xRRGGBB, or -1 when it is not one plain colour. */ val colour: Int = 0, /** Never painted, as the text that scanners lay under a picture. */ val ghost: Boolean = false)
/** A straight line on a page, as tables have them: [flat] ones lie at height [at], the others at that distance from the left. */
class Ruling(val flat: Boolean, val at: Double, val from: Double, val to: Double, val painted: Int = 0)
/** An area painted over with something one cannot look through. */
class Cover(val x0: Double, val y0: Double, val x1: Double, val y1: Double, val at: Int, val colour: Int = -1) { fun has(x: Double, y: Double) = x in x0..x1 && y in y0..y1 }
class Sheet(val width: Double, val height: Double, val glyphs: List<Glyph>, val rulings: List<Ruling> = emptyList(), val covers: List<Cover> = emptyList()) {
    /**
     * The page as the eye sees it. People often make a new plan by laying white boxes over an old one; the old words are still in the file and must not be read.
     * Words in the colour of what lies behind them do not count either.
     */
    fun seen(): Sheet {
        val lit = glyphs.filter { g -> val x = (g.x0 + g.x1) / 2; val y = g.base - g.size * .3; !g.ghost && x in 0.0..width && y in 0.0..height && covers.none { it.at > g.at && it.has(x, y) } && (g.colour < 0 || (covers.lastOrNull { it.at < g.at && it.has(x, y) }?.colour ?: 0xFFFFFF).let { b -> b < 0 || near(b, g.colour) > 24 }) }
        val r = rulings.filter { r -> val m = (r.from + r.to) / 2; val (x, y) = if (r.flat) m to r.at else r.at to m; covers.none { it.at > r.painted && x > it.x0 + 1 && x < it.x1 - 1 && y > it.y0 + 1 && y < it.y1 - 1 } }
        return Sheet(width, height, lit.ifEmpty { glyphs.filter { it.ghost } }, r)
    }
    private fun near(a: Int, b: Int) = listOf(16, 8, 0).maxOf { abs((a shr it and 255) - (b shr it and 255)) }
}

/** What was read, and everything a person should look at before trusting it. */
class Reading(val plan: DietPlan, val doubts: List<Doubt>, /** Lines nobody could place. */ val left: List<String>)
enum class DoubtKind { DAY_GUESSED, MEAL_EMPTY, MEAL_MISSING, NO_MEALS, NO_TEXT, CLASH }
class Doubt(val kind: DoubtKind, val day: Int = 0, val slot: Slot? = null, val text: String = "")

/**
 * Reads a diet plan from where its words stand on the pages. It knows no particular plan: it looks for names of days and meals, finds out how they are
 * arranged (one day a page, a week as a table either way round, cards side by side, a running list), and then asks of every other word which meal it belongs to.
 */
class PlanReader(private val foods: Foods) {
    private class Word(val text: String, val x0: Double, val x1: Double, val base: Double, val size: Double, val bold: Boolean)
    /** Words that stand together in one line. */
    private inner class Seg(val page: Int, val words: List<Word>) {
        val x0 = words.first().x0; val x1 = words.maxOf { it.x1 }; val size = words.maxOf { it.size }; val base = words.maxByOrNull { it.size }!!.base; val top = base - size * .8; val bot = base + size * .22; val mid = (top + bot) / 2; val bold = words.count { it.bold } * 2 > words.size
        val text = words.joinToString(" ") { it.text }; override fun toString() = text
    }
    private class Page(val n: Int, val sheet: Sheet, val words: List<Word>, var segs: List<Any>)
    private class Anchor<X>(val what: X, val seg: Any, val x0: Double, val x1: Double, val top: Double, var bot: Double, var times: PlanWords.Times?, val rest: String, val used: List<Any>)
    private class Found(val day: PlanWords.Days?, val slot: Slot, val times: PlanWords.Times?, val text: String, val sure: Boolean, val page: Int, /** Which table or list of the document it stood in. */ val table: Int = 0)

    // ---------- letters to words to lines
    private fun words(s: Sheet): List<Word> {
        val rows = ArrayList<MutableList<Glyph>>(); for (g in s.glyphs.filter { it.size > 1 && it.x1 >= it.x0 }.sortedBy { it.base }) { val r = rows.lastOrNull { abs(it[0].base - g.base) < .3 * min(it[0].size, g.size) }; if (r != null && rows.indexOf(r) >= rows.size - 4) r += g else rows += mutableListOf(g) }
        val ups = s.rulings.filter { !it.flat }; val out = ArrayList<Word>()
        for (r in rows) { r.sortWith(compareBy({ it.x0 }, { it.x1 })); val b = StringBuilder(); var x0 = 0.0; var last: Glyph? = null; var big = 0.0; var bold = 0; var n = 0
            fun close() { val t = PlanWords.tidy(b.toString()).trim(); if (t.isNotEmpty()) out += Word(t, x0, last!!.x1, r[0].base, big, bold * 2 > n); b.clear(); big = 0.0; bold = 0; n = 0 }
            for (g in r) { val l = last; if (g.text.isBlank()) { if (b.isNotEmpty()) close(); last = null; continue }
                // The same letter printed twice in the same place is a trick to make it look bold.
                if (l != null && b.isNotEmpty() && g.text == l.text && abs(g.x0 - l.x0) < .12 * g.size) continue
                // Two texts that touch: the second was painted at another time and starts before the first has ended, or a line stands between them.
                if (l != null && b.isNotEmpty() && (g.at != l.at + 1 && g.at != l.at && g.x0 < l.x1 - .03 * g.size || g.x0 < l.x1 - .11 * g.size && ups.any { it.at in l.x0 - g.size..g.x1 + g.size && g.base - g.size * .4 in it.from..it.to } || b.length in 6..9 && g.text[0].isLetter() && !g.text[0].equals('s', true) && b.toString().lowercase() in PlanWords.WEEK)) close()
                if (l != null && b.isNotEmpty() && (g.x0 - l.x1 > .17 * min(g.size, l.size) || ups.any { it.at in l.x1 - .5..g.x0 + .5 && g.base - g.size * .4 in it.from..it.to })) close()
                if (b.isEmpty()) x0 = g.x0; b.append(g.text); last = g; big = max(big, g.size); n++; if (g.bold) bold++ }
            if (b.isNotEmpty()) close() }
        return out
    }
    private fun lines(n: Int, l: List<Word>, s: Sheet): List<Seg> {
        val ups = s.rulings.filter { !it.flat }; val out = ArrayList<Seg>()
        for (r in l.groupBy { it.base }.toSortedMap().values) { val cur = ArrayList<Word>(); for (w in r.sortedBy { it.x0 }) { val p = cur.lastOrNull(); val dot = cur.size == 1 && p!!.text.length <= 2 && PlanWords.BULLET.containsMatchIn(p.text + " ")
            if (p != null && (w.x0 - p.x1 < .15 * w.size && p.text.lowercase() in PlanWords.WEEK || ups.any { (it.at in p.x1 - .5..w.x0 + .5 || w.x0 < p.x1 + .1 * w.size && it.at in p.x0..w.x1) && w.base - w.size * .4 in it.from..it.to } || w.x0 - p.x1 > (if (dot) 4.0 else 1.35) * min(w.size, p.size))) { out += Seg(n, cur.toList()); cur.clear() }; cur += w }; if (cur.isNotEmpty()) out += Seg(n, cur.toList()) }
        // A wide word may come close to the next column. Where many lines begin, a line that runs across is cut too.
        val starts = l.groupBy { it.base }.values.flatMap { r -> r.sortedBy { it.x0 }.let { w -> w.filterIndexed { i, x -> i == 0 || x.x0 - w[i - 1].x1 > .5 * min(x.size, w[i - 1].size) } } }.map { it.x0 }; fun many(x: Double) = starts.count { abs(it - x) < 1.2 } >= 4
        return out.flatMap { g -> val at = (1 until g.words.size).firstOrNull { g.words[it].x0 - g.words[it - 1].x1 > .5 * min(g.words[it].size, g.words[it - 1].size) && many(g.words[it].x0) && !(it == 1 && PlanWords.BULLET.containsMatchIn(g.words[0].text + " ")) }; if (at == null) listOf(g) else listOf(Seg(n, g.words.take(at)), Seg(n, g.words.drop(at))) }.sortedWith(compareBy({ it.base }, { it.x0 }))
    }
    /** The name of the firm, page numbers, a motto: whatever stands in the same place page after page. */
    private fun furniture(pages: List<Pair<Int, List<Seg>>>, h: Map<Int, Double>): Set<Seg> {
        fun key(s: Seg) = s.text.lowercase().filter { it.isLetter() };
        val by = pages.flatMap { it.second }.filter { key(it).length >= 3 }.groupBy(::key); val out = HashSet<Seg>()
        for ((k, l) in by) { val n = l.map { it.page }.distinct().size; if (n >= 3 && n * 5 >= pages.size * 2 && l.all { PlanWords.meal(it.text) == null && PlanWords.day(it.text) == null } && l.count { it.mid / h.getValue(it.page) < .13 || it.mid / h.getValue(it.page) > .85 } * 3 >= l.size * 2) out += l }
        val num = Regex("(?i)^(page\\s*)?\\|?\\s*\\d+\\s*(\\|?\\s*(of|/)\\s*\\d+|\\|?\\s*p\\s*a\\s*g\\s*e)?$"); pages.flatMap { it.second }.filter { (it.mid / h.getValue(it.page) < .07 || it.mid / h.getValue(it.page) > .92) && num.matches(it.text.trim()) }.forEach { out += it }; return out
    }

    private val NUTRIENT = Regex("(?i)^(?:calories?|energy|k?cals?|kcals?|proteins?|carbs?|carbohydrates?|(?:total )?fats?|fib(?:er|re)|sodium|sugars?)\\s*(?:\\((?:kcal|cal|g|gm|mg)\\)|in g|kcal)?\\s*:?$"); private val FIGURE = Regex("(?i)^~?\\d+(?:[.,]\\d+)?\\s*(?:-\\s*\\d+)?\\s*(?:kcals?|cals?|g|gm|mg)?$")
    /** Names of nutrients with figures under them, in a column of the table or in the corner of each cell. They are no food. */
    private fun figures(l: List<Seg>): Set<Word> { val heads = l.filter { NUTRIENT.matches(it.text.trim()) }; if (heads.isEmpty()) return emptySet(); val out = HashSet<Word>(); var n = 0; val used = HashSet<Seg>()
        fun under(w: List<Word>, top: Double) = heads.filter { h -> h.top < top - 1 && (w.first().x0 + w.last().x1) / 2 in h.x0 - w[0].size..h.x1 + w[0].size }
        for (x in l) { var i = 0; while (i < x.words.size) { var k = i; while (k + 1 < x.words.size && x.words[k + 1].x0 - x.words[k].x1 < .8 * x.size) k++; val w = x.words.subList(i, k + 1); if (FIGURE.matches(w.joinToString(" ") { it.text })) { val h = under(w, x.top); if (h.isNotEmpty()) { out += w; used += h; n++ } }; i = k + 1 } }
        return if (n < 3) emptySet() else out + used.flatMap { it.words } }

    // ---------- names of meals and days on a page
    private fun under(s: Seg, all: List<Seg>) = all.filter { it !== s && it.top > s.mid && it.top - s.bot < .75 * max(s.size, it.size) && min(it.x1, s.x1) - max(it.x0, s.x0) > .3 * min(it.x1 - it.x0, s.x1 - s.x0) }.minByOrNull { it.top }
    private fun meals(all: List<Seg>): List<Anchor<Slot>> {
        val out = ArrayList<Anchor<Slot>>(); val used = HashSet<Seg>()
        for (s in all) { if (s in used) continue; val run = ArrayList<Seg>(); var c: Seg? = s; while (c != null && run.size < 5) { run += c; c = under(c, all)?.takeIf { it !in used } }
            // A name may be broken over lines: "Early / Morning / (6-7 / am)".
            var hit: Anchor<Slot>? = null
            for (n in run.size downTo 1) { val part = run.take(n); val l = PlanWords.meal(part.joinToString(" ") { it.text }, ends = true) ?: continue
                hit = Anchor(l.what, s, part.minOf { it.x0 }, part.maxOf { it.x1 }, s.top, part.maxOf { it.bot }, l.times, "", part); break }
            if (hit == null) PlanWords.meal(s.text)?.let { l -> hit = Anchor(l.what, s, s.x0, s.x0 + 1, s.top, s.bot, l.times, l.rest, listOf(s)) }
            hit?.let { out += it; it.used.forEach { u -> used += u as Seg } } }
        return out
    }
    private fun days(all: List<Seg>, taken: Set<Any>): List<Anchor<PlanWords.Days>> {
        val out = ArrayList<Anchor<PlanWords.Days>>(); val used = HashSet<Seg>()
        for (s in all) { if (s in taken || s in used) continue; val d = PlanWords.day(s.text); val two = if (d == null || s.text.trim().lowercase() == "day") under(s, all)?.let { u -> PlanWords.day(s.text + " " + u.text)?.takeIf { it.rest.isEmpty() }?.let { it to listOf(s, u) } } else null
            val (l, u) = two ?: (d ?: continue).let { it to listOf(s) }; used += u; out += Anchor(l.what, s, u.minOf { it.x0 }, u.maxOf { it.x1 }, s.top, u.maxOf { it.bot }, null, l.rest, u) }
        return out
    }
    /** Things in one line across the page. */
    private fun <X> across(l: List<Anchor<X>>): List<List<Anchor<X>>> { val out = ArrayList<MutableList<Anchor<X>>>(); for (a in l.sortedBy { it.top }) { val h = (a.seg as Seg).size; val r = out.lastOrNull { abs(it[0].top - a.top) < 1.1 * h || abs((it[0].top + it[0].bot) / 2 - (a.top + a.bot) / 2) < .6 * h }; if (r != null) r += a else out += mutableListOf(a) }; return out.map { it.sortedBy { a -> a.x0 } } }
    /** Things under each other. */
    private fun <X> down(l: List<Anchor<X>>): List<List<Anchor<X>>> { val out = ArrayList<MutableList<Anchor<X>>>(); for (a in l.sortedBy { it.x0 }) { val s = (a.seg as Seg).size; val c = out.firstOrNull { o -> o.any { b -> abs(b.x0 - a.x0) < 2.2 * s || abs((b.x0 + b.x1) / 2 - (a.x0 + a.x1) / 2) < 2.2 * s } }; if (c != null) c += a else out += mutableListOf(a) }; return out.map { it.sortedBy { a -> a.top } } }

    // ---------- which row a piece of text belongs to
    /**
     * Gives the lines of a column to the rows of a table, never crossing: what stands higher belongs to the same row or an earlier one. Names of rows stand
     * level with the first line of their cell or with its middle, sometimes all a little off; every way is tried for the whole column and the one that fits best wins.
     */
    private fun <X> rows(rows: List<Anchor<X>>, col: List<Seg>, r: List<Ruling>): List<List<Seg>> {
        val m = rows.size; val none = List(m) { emptyList<Seg>() }; if (m == 0 || col.isEmpty()) return none; if (m == 1) return listOf(col)
        val l = ArrayList<MutableList<Seg>>(); for (s in col.sortedBy { it.base }) { val p = l.lastOrNull(); if (p != null && abs(p[0].base - s.base) < .45 * s.size) p += s else l += mutableListOf(s) }
        val n = l.size; val top = l.map { x -> x.minOf { it.top } }; val bot = l.map { x -> x.maxOf { it.bot } }; val mid = l.map { x -> x.map { it.mid }.average() }; val x0 = col.minOf { it.x0 }; val x1 = col.maxOf { it.x1 }; val size = col.map { it.size }.average()
        val flats = r.filter { it.flat && min(it.to, x1) - max(it.from, x0) > .5 * (x1 - x0) }.map { it.at }; val rule = BooleanArray(n) { i -> i > 0 && flats.any { it in mid[i - 1]..mid[i] } }; val ruled = rule.any { it } && rule.count { it } * 4 >= (min(m, n) - 1) * 3
        val pitch = (rows.last().top - rows[0].top) / (m - 1); val empty = min(pitch * .35, 6 * size)
        fun solve(middle: Boolean, off: Double): Pair<Double, IntArray> {
            // best[i][j]: the first i lines given to the first j rows.
            val best = Array(n + 1) { DoubleArray(m + 1) { 1e18 } }; val from = Array(n + 1) { IntArray(m + 1) }; best[0][0] = 0.0
            for (j in 1..m) { val a = rows[j - 1]; for (i in 0..n) { if (best[i][j - 1] + empty < best[i][j]) { best[i][j] = best[i][j - 1] + empty; from[i][j] = i }
                for (k in i - 1 downTo 0) { if (ruled && (k + 1 until i).any { rule[it] }) { val c = cost(a, top[k], bot[i - 1], middle, off) + 1e4; if (best[k][j - 1] + c < best[i][j]) { best[i][j] = best[k][j - 1] + c; from[i][j] = k }; continue }
                    // It is good to cut where the space is wide, and wrong to cut inside a ruled cell.
                    val cut = if (k == 0) 0.0 else if (ruled) (if (rule[k]) 0.0 else 1e4) else -.8 * (if (rule[k]) 3 * size else min(top[k] - bot[k - 1], 3 * size)); val v = best[k][j - 1] + cost(a, top[k], bot[i - 1], middle, off) + cut; if (v < best[i][j]) { best[i][j] = v; from[i][j] = k } } } }
            val cuts = IntArray(m + 1); var i = n; for (j in m downTo 1) { cuts[j] = i; i = from[i][j] }; return best[n][m] to cuts }
        var win: Pair<Double, IntArray>? = null; for (middle in listOf(false, true)) { var off = 0.0; repeat(3) { val s = solve(middle, off); val total = s.first + .5 * abs(off) * m; if (win == null || total < win!!.first - 1e-6) win = total to s.second
            val d = (0 until m).filter { s.second[it + 1] > s.second[it] }.map { j -> val a = rows[j]; val t = top[s.second[j]]; val b = bot[s.second[j + 1] - 1]; if (middle) (t + b) / 2 - (a.top + a.bot) / 2 else t - a.top }.sorted(); val o = d[d.size / 2]; off = if (abs(o) < .45 * pitch) o else 0.0 } }
        val c = win!!.second; return (0 until m).map { j -> (c[j] until c[j + 1]).flatMap { l[it] } }
    }
    private fun cost(a: Anchor<*>, top: Double, bot: Double, middle: Boolean, off: Double) = if (middle) abs((top + bot) / 2 - (a.top + a.bot) / 2 - off) else abs(top - a.top - off)
    /** The lines of a cell as text. A line that ran to the edge goes on in the next one; otherwise a new line is a new thing. */
    private fun join(l: List<Seg>, width: Double): String {
        val rows = ArrayList<MutableList<Seg>>(); for (s in l.sortedBy { it.base }) { val r = rows.lastOrNull(); if (r != null && abs(r[0].base - s.base) < .4 * s.size) r += s else rows += mutableListOf(s) }; val b = StringBuilder(); var before: List<Seg>? = null
        for (r in rows) { r.sortBy { it.x0 }; val t = r.joinToString(" ") { it.text }; val bullet = PlanWords.BULLET.find(t); val clean = if (bullet != null && !Regex("^\\s*\\d+[.)]?\\s").containsMatchIn(bullet.value) || bullet != null && Regex("^\\s*\\d+[.)]\\s").containsMatchIn(bullet.value)) t.substring(bullet.range.last + 1) else t; val p = before
            if (p != null && b.isNotEmpty()) { val wide = p.last().x1 - p[0].x0; val first = r[0].words[0].let { it.x1 - it.x0 }; val open = b.trimEnd().last() in "+/,&-(" || Regex("(?i)\\b(or|and|with|of)$").containsMatchIn(b.trimEnd()) || clean[0] in "+/&),(" || Regex("(?i)^(or|and|with|of)\\b").containsMatchIn(clean) || Regex("(?i)^\\d+\\s*(g|gm|gms|ml|nos|no|kcal|cups?|tsp|tbsp|pcs?)\\b\\s*(\\(|$|[+/,])").containsMatchIn(clean)
                b.append(if (bullet == null && (open || wide + first + .3 * r[0].size > width * .97 && clean[0].let { it.isLowerCase() || it.isDigit() || wide > width * .8 })) " " else "\n") }
            b.append(clean); before = r }
        return b.toString().trim()
    }

    // ---------- a page
    private inner class State { var day: PlanWords.Days? = null; var last: Slot? = null; var cols: List<Pair<PlanWords.Days, Pair<Double, Double>>>? = null; var mealCols: List<Triple<Slot, PlanWords.Times?, Pair<Double, Double>>>? = null; var labelX = 0.0; val found = ArrayList<Found>(); val doubts = ArrayList<Doubt>(); val free = ArrayList<List<Seg>>(); var table = 0; val weeks = HashMap<Int, String>(); var week = "" }
    /** Where one column ends and the next begins: the place that the fewest words cross. */
    private fun gutters(at: List<Pair<Double, Double>>, words: List<Word>, s: Sheet, top: Double, bot: Double, right: Double): List<Pair<Double, Double>> {
        val ups = s.rulings.filter { !it.flat && min(it.to, bot) - max(it.from, top) > .3 * (bot - top) }.map { it.at }; val cuts = ArrayList<Double>()
        for (i in 0 until at.size - 1) { val a = at[i]; val b = at[i + 1]; val u = ups.filter { it in a.second - 1..b.first + 1 }; if (u.isNotEmpty()) { cuts += u.minByOrNull { abs(it - (a.second + b.first) / 2) }!!; continue }
            val lo = min((a.first + a.second) / 2, a.second); val hi = max((b.first + b.second) / 2, b.first); val w = words.filter { it.x1 > lo && it.x0 < hi }; val mid = (a.second + b.first) / 2; cuts += (0..60).map { lo + (hi - lo) * it / 60 }.minByOrNull { x -> w.count { it.x0 < x - .3 && it.x1 > x + .3 } * 1000 + abs(x - mid) * .5 - min(12.0, w.minOfOrNull { min(abs(it.x0 - x), abs(it.x1 - x)) } ?: 12.0) * 8 }!! }
        val span = if (at.size > 1) (at.last().first - at[0].first) / (at.size - 1) else right - at[0].first; val l0 = ups.filter { it < at[0].first + 1 }.maxOrNull() ?: (at[0].first - .5 * span); return at.indices.map { i -> (if (i == 0) l0 else cuts[i - 1]) to (if (i == at.lastIndex) max(right, at[i].second) else cuts[i]) }
    }
    private fun cells(n: Int, w: List<Word>, s: Sheet, c: Pair<Double, Double>, top: Double, bot: Double): List<Seg> { val l = w.filter { (it.x0 + it.x1) / 2 in c.first..c.second && it.base - it.size * .3 in top..bot }; val usual = l.map { it.size }.sorted().getOrNull(l.size / 2) ?: 0.0; /* Huge letters are decoration. */ return lines(n, l.filter { it.size < 1.9 * usual }, s) }

    private val WEEK = Regex("(?i)^(?:week|phase)\\s*-?\\s*(?:\\d{1,2}|one|two|three|four|i{1,3}|iv)(?:\\s*(?:-|to|&|and)\\s*\\d{1,2})?(?=\\s*(?:$|[:(-]))")
    private fun page(n: Int, sheet: Sheet, words: List<Word>, segs: List<Seg>, st: State) {
        segs.firstNotNullOfOrNull { WEEK.find(PlanWords.flat(it.text)) }?.let { st.week = it.value.trim(' ', ':', '-').lowercase().replaceFirstChar { c -> c.uppercase() } }
        val m = meals(segs); val taken = m.flatMap { it.used }.toHashSet(); val d = days(segs, taken).toMutableList()
        val heads = across(d).filter { r -> r.size >= 2 && r.map { it.what }.distinct().size == r.size }; val mealRows = across(m).filter { r -> r.size >= 3 && r.map { it.what }.distinct().size >= 3 && r.all { it.rest.isEmpty() } }
        val stacks = down(m).filter { it.size >= 2 && it.map { a -> a.what }.distinct().size >= 2 }
        when {
            mealRows.isNotEmpty() && stacks.isEmpty() || mealRows.any { it.size >= 4 } -> acrossMeals(n, sheet, words, segs, mealRows, d, st)
            heads.isNotEmpty() && stacks.size <= 1 && (stacks.isNotEmpty() || heads.any { it.size >= 3 }) -> acrossDays(n, sheet, words, segs, heads, m, st)
            // Later pages of a table do not always say its headings again.
            st.cols != null && d.isEmpty() && stacks.size == 1 && abs(stacks[0][0].x0 - st.labelX) < 30 -> grid(n, sheet, words, segs, st.cols!!, stacks[0], 0.0, sheet.height, st)
            st.mealCols != null && m.isEmpty() && d.isNotEmpty() && down(d).size == 1 -> mealGrid(n, sheet, words, segs, st.mealCols!!, d, 0.0, sheet.height, st)
            stacks.size >= 2 && (heads.isNotEmpty() || stacks.zipWithNext().all { (a, b) -> a.map { it.what }.intersect(b.map { it.what }.toSet()).size >= 2 }) -> cards(n, sheet, words, segs, stacks, d, st)
            m.size >= 2 || m.isNotEmpty() && (d.isNotEmpty() || st.last != null && m[0].what > st.last!!) -> stacked(n, sheet, segs, m, d, st)
            else -> st.free += segs
        }
    }
    private fun acrossDays(n: Int, sheet: Sheet, words: List<Word>, segs: List<Seg>, heads: List<List<Anchor<PlanWords.Days>>>, m: List<Anchor<Slot>>, st: State) {
        st.free += segs.filter { it.bot < heads[0][0].top - 1 && m.none { a -> it in a.used } }
        heads.forEachIndexed { i, h -> val top = h.maxOf { it.bot }; val bot = heads.getOrNull(i + 1)?.minOf { it.top } ?: sheet.height; val rows = m.filter { it.top > h[0].top - 2 && it.top < bot }.let { l -> down(l).maxByOrNull { it.size } ?: emptyList() }
            val w = words.filter { it.base in top..bot }; val g = gutters(h.map { it.x0 to it.x1 }, w, sheet, top, bot, min(sheet.width, max(h.last().x1, w.maxOfOrNull { it.x1 } ?: 0.0) + 1)).toMutableList(); rows.maxOfOrNull { it.x1 }?.let { e -> if (g[0].first < e && sheet.rulings.none { !it.flat && abs(it.at - g[0].first) < .5 }) g[0] = e + .5 to g[0].second }
            val cols = h.mapIndexed { k, a -> a.what to g[k] }; if (rows.isEmpty()) cols.forEach { (day, c) -> val z = cells(n, words, sheet, c, top, bot); val zm = meals(z); if (zm.isNotEmpty()) { st.day = day; st.last = null; stacked(n, sheet, z, zm, emptyList(), st) } } else { st.cols = cols; st.labelX = rows[0].x0; grid(n, sheet, words, segs, cols, rows, top, bot, st) } }
    }
    private fun grid(n: Int, sheet: Sheet, words: List<Word>, segs: List<Seg>, cols: List<Pair<PlanWords.Days, Pair<Double, Double>>>, rows: List<Anchor<Slot>>, top: Double, bot: Double, st: State) {
        st.table++; val end = floor(sheet, segs, rows, cols[0].second.first, cols.last().second.second, bot); val names = named(rows)
        for ((day, c) in cols) { val inside = cells(n, words, sheet, c, max(top, rows[0].top - 4 * (rows[0].seg as Seg).size), end); rows(rows, inside, sheet.rulings).forEachIndexed { i, l -> add(st, day, names[i], rows[i].times, join(l, c.second - c.first), true, n) } }
        st.last = null; st.free += segs.filter { it.mid > end && it.mid < bot }
    }
    private fun acrossMeals(n: Int, sheet: Sheet, words: List<Word>, segs: List<Seg>, heads: List<List<Anchor<Slot>>>, d: List<Anchor<PlanWords.Days>>, st: State) {
        st.free += segs.filter { it.bot < heads[0][0].top - 1 && d.none { a -> it in a.used } }; d.lastOrNull { it.bot < heads[0][0].top }?.let { st.day = it.what }
        heads.forEachIndexed { i, h -> val top = h.maxOf { it.bot }; val bot = heads.getOrNull(i + 1)?.minOf { it.top } ?: sheet.height; val rows = d.filter { it.top > h[0].top + 1 && it.top < bot }.let { l -> down(l).maxByOrNull { it.size } ?: emptyList() }; val w = words.filter { it.base in top..bot }
            val g = gutters(h.map { it.x0 to it.x1 }, w, sheet, top, bot, min(sheet.width, max(h.last().x1, w.maxOfOrNull { it.x1 } ?: 0.0) + 1)).toMutableList(); rows.maxOfOrNull { it.x1 }?.let { e -> if (g[0].first < e && sheet.rulings.none { !it.flat && abs(it.at - g[0].first) < .5 }) g[0] = e + .5 to g[0].second }; val names = named(h, false); val cols = h.mapIndexed { k, a -> Triple(names[k], a.times, g[k]) }; st.mealCols = cols
            if (rows.isNotEmpty()) mealGrid(n, sheet, words, segs, cols, rows, top, bot, st) else { st.table++; val end = floor(sheet, segs, h, g[0].first, g.last().second, bot); for ((slot, t, c) in cols) add(st, st.day, slot, t, join(cells(n, words, sheet, c, top, end), c.second - c.first), true, n) } }
    }
    private fun mealGrid(n: Int, sheet: Sheet, words: List<Word>, segs: List<Seg>, cols: List<Triple<Slot, PlanWords.Times?, Pair<Double, Double>>>, rows: List<Anchor<PlanWords.Days>>, top: Double, bot: Double, st: State) {
        st.table++; val end = floor(sheet, segs, rows, cols[0].third.first, cols.last().third.second, bot); for ((slot, t, c) in cols) rows(rows, cells(n, words, sheet, c, max(top, rows[0].top - 6 * (rows[0].seg as Seg).size), end), sheet.rulings).forEachIndexed { i, l -> add(st, rows[i].what, slot, t, join(l, c.second - c.first), true, n) }
        st.free += segs.filter { it.mid > end && it.mid < bot }
    }
    /** Whole days beside each other, each with its own list of meals. */
    private fun cards(n: Int, sheet: Sheet, words: List<Word>, segs: List<Seg>, stacks: List<List<Anchor<Slot>>>, d: List<Anchor<PlanWords.Days>>, st: State) {
        val left = stacks.map { it.minOf { a -> a.x0 } }.sorted(); val edges = left.indices.map { i -> (if (i == 0) 0.0 else left[i] - 3.0) to (left.getOrNull(i + 1)?.minus(3.0) ?: sheet.width) }
        for (e in edges) { val z = lines(n, words.filter { it.x0 >= e.first - 8 && it.x0 < e.second - 8 }, sheet); val zm = meals(z); val zd = days(z, zm.flatMap { it.used }.toHashSet()); st.last = null; if (zm.isNotEmpty()) stacked(n, sheet, z, zm, zd, st) else st.free += z }
    }
    /** Where a table ends: at its last line, or where a new subject or a wide gap begins. */
    private fun floor(sheet: Sheet, segs: List<Seg>, rows: List<Anchor<*>>, x0: Double, x1: Double, bot: Double): Double {
        val a = rows.maxByOrNull { it.top }!!; val pitch = if (rows.size > 1) (a.top - rows.minOf { it.top }) / (rows.size - 1) else 12 * (a.seg as Seg).size; val low = segs.filter { it.top > a.top + 1 && it.mid < bot }.sortedBy { it.top }
        sheet.rulings.filter { it.flat && it.at > a.bot - 1 && it.at < bot && min(it.to, x1) - max(it.from, x0) > .4 * (x1 - x0) }.map { it.at }.maxOrNull()?.let { r -> if (r - a.top < 3.5 * max(pitch, 40.0)) return r }
        var last = a.bot; for (s in low) { if (heading(s.text) != null || s.top - last > max(2.4 * s.size, .0 + pitch * .8)) return s.top - 1; last = max(last, s.bot) }; return bot
    }
    /** "Snacks" is the morning's or the evening's, depending on what stands before it. */
    private fun named(l: List<Anchor<Slot>>, vertical: Boolean = true): List<Slot> { val o = l.map { it.what }.toMutableList(); for (i in o.indices) { val s = PlanWords.flat((l[i].used.first() as Seg).text).lowercase(); if (o[i] == Slot.EVENING && s.startsWith("snack")) { val t = l[i].times; val b = o.subList(0, i).lastOrNull(); val next = l.drop(i + 1).map { it.what }; if (t != null && t.from < 720 || t == null && b == Slot.BREAKFAST && Slot.LUNCH in next) o[i] = Slot.MID_MORNING else if (b == Slot.DINNER && (t == null || t.from >= 1200)) o[i] = Slot.BEDTIME else if (b == Slot.EVENING) o[i] = Slot.EVENING } }; return o }

    /** Meals under each other: beside their names or below them. */
    private fun stacked(n: Int, sheet: Sheet, segs: List<Seg>, all: List<Anchor<Slot>>, d: List<Anchor<PlanWords.Days>>, st: State) {
        // Only the column with most of the names counts; "after dinner" in a remark elsewhere does not.
        val m = (down(all).maxByOrNull { it.size } ?: return).let { c -> val x = c.minOf { it.x0 }; all.filter { a -> a in c || abs(a.x0 - x) < 40 } }.sortedBy { it.top }; val names = named(m); val used = (m.flatMap { it.used } + d.flatMap { it.used }).toHashSet()
        // A new day begins where the meals start over.
        val group = IntArray(m.size); for (i in 1 until m.size) group[i] = group[i - 1] + if (names[i] <= names[i - 1] && !(names[i] == names[i - 1] && names[i] == Slot.EVENING) || d.any { it.top > m[i - 1].top && it.top <= m[i].top + 2 && it.bot < m[i].bot + 2 && it.x0 <= m[i].x1 + 1 && it.x0 > m[i].x0 - 60 && it.top < m[i].top - 1 && it.bot > m[i - 1].bot }) 1 else 0
        val groups = group.last() + 1; val ds = d.sortedBy { it.top }; val own = arrayOfNulls<PlanWords.Days>(groups); val goesOn = st.day != null && st.last != null && names[0] > st.last!! && (ds.isEmpty() || ds[0].top > m[0].top && ds.size < groups)
        if (ds.size == groups) ds.forEachIndexed { i, a -> own[i] = a.what } else if (goesOn && ds.size == groups - 1) { own[0] = st.day; ds.forEachIndexed { i, a -> own[i + 1] = a.what } } else for (g in 0 until groups) { val first = m[group.indexOf(g)]; own[g] = ds.lastOrNull { it.top <= first.top + 1.5 * (first.seg as Seg).size }?.what ?: if (g == 0) st.day.takeIf { goesOn } else null }
        val edge = m.filter { it.rest.isEmpty() }.map { it.x1 }.sorted().let { l -> if (l.isEmpty()) m.maxOf { it.x1 } else l[l.size * 9 / 10] }; val first = m[0].top; val size = m.map { (it.seg as Seg).size }.average(); val lone = segs.filter { it !in used }
        val beside = m.count { a -> a.rest.isEmpty() && lone.any { it.x0 > a.x1 - 2 && it.bot > a.top - 1.3 * size && it.top < a.bot + .6 * size } }; val under = m.withIndex().count { (i, a) -> val nx = m.getOrNull(i + 1)?.top ?: (a.bot + 6 * size); a.rest.isNotEmpty() || lone.any { it.top > a.bot - .5 * size && it.bot < nx + 2 && it.x0 < a.x1 && it.x0 < edge && PlanWords.times(it.text)?.second?.isEmpty() != true } }
        val end = floor(sheet, segs.filter { it !in used || true }.filter { s -> s.top > m.last().top }, m, 0.0, sheet.width, sheet.height)
        if (beside > under && beside * 2 >= m.size) {
            val times = lone.filter { it.mid > first - 2 * size && it.mid < end && PlanWords.times(it.text)?.second?.isEmpty() == true }; for (a in m) if (a.times == null) times.filter { min(it.bot, a.bot) - max(it.top, a.top) > .3 * it.size }.firstOrNull()?.let { a.times = PlanWords.times(it.text, a.what.minute)?.first }
            val col = lone.filter { it !in times && it.x0 > edge - .35 * size && it.mid > first - 1.6 * size && it.mid < end && !header(it.text) }; val wide = (col.maxOfOrNull { it.x1 } ?: 0.0) - (col.minOfOrNull { it.x0 } ?: 0.0); val cellWide = cellWidth(sheet, col, wide)
            val got = List(m.size) { ArrayList<Seg>() }; val seen = HashSet<Seg>()
            for (g in 0 until groups) { val at = m.indices.filter { group[it] == g }; val lo = if (g == 0) -1e9 else (ds.firstOrNull { it.top > m[at[0] - 1].top && it.top < m[at[0]].top }?.top ?: (m[at[0]].top - .6 * size)); val hi = if (g == groups - 1) 1e9 else m[at.last() + 1].let { x -> ds.firstOrNull { it.top > m[at.last()].top && it.top < x.top }?.top ?: (x.top - .6 * size) }
                val part = col.filter { it.mid >= lo && it.mid < hi }; rows(at.map { m[it] }, part, sheet.rulings).forEachIndexed { k, l -> got[at[k]] += l; seen += l } }
            st.table++; m.forEachIndexed { i, a -> if (i > 0 && group[i] != group[i - 1]) st.table++; add(st, own[group[i]], names[i], a.times, listOf(a.rest, join(got[i], cellWide)).filter { it.isNotEmpty() }.joinToString("\n"), true, n) }
            st.free += lone.filter { it !in seen && it !in times && !header(it.text) }
        } else {
            st.table++; val seen = HashSet<Seg>(); m.forEachIndexed { i, a -> if (i > 0 && group[i] != group[i - 1]) st.table++; val to = min(end, m.getOrNull(i + 1)?.top?.minus(1) ?: end).let { t -> ds.firstOrNull { it.top > a.top + 1 && it.top < t }?.top ?: t }; val l = lone.filter { it.mid > a.bot - .4 * size && it.mid < to || it.x0 > a.x1 && abs(it.base - (a.seg as Seg).base) < .4 * size }.toMutableList()
                l.firstOrNull()?.let { f -> val t = PlanWords.times(f.text, a.what.minute); if (a.times == null && t != null && t.second.isEmpty()) { a.times = t.first; l.removeAt(0); seen += f } }
                seen += l; val body = join(l, (l.maxOfOrNull { it.x1 } ?: 0.0) - (l.minOfOrNull { it.x0 } ?: 0.0)); val run = a.rest.isNotEmpty() && body.isNotEmpty() && (a.rest.last() in "+/,&" || body[0].isLowerCase() || body[0] in "+/&("); add(st, own[group[i]], names[i], a.times, listOf(a.rest, body).filter { it.isNotEmpty() }.joinToString(if (run) " " else "\n"), true, n) }
            st.free += lone.filter { it !in seen }
        }
        st.day = own[groups - 1] ?: st.day.takeIf { goesOn }; st.last = names.last(); mangled(segs, m, own, st, n)
    }
    private fun cellWidth(s: Sheet, col: List<Seg>, wide: Double): Double { val mid = col.map { (it.x0 + it.x1) / 2 }.average(); val ups = s.rulings.filter { !it.flat }.map { it.at }; val l = ups.filter { it < mid - wide * .3 }.maxOrNull(); val r = ups.filter { it > mid + wide * .3 }.minOrNull(); return if (l != null && r != null && r - l < wide * 1.3) max(wide, (r - l) * .97) else wide }
    private fun header(t: String) = Regex("(?i)^(sl\\.?|s\\.? ?no\\.?|time|timings?|meals?|menu|food( items?)?|items?|quantity|qty|portion|amount|calories|kcal|what to eat|options?|diet|day|days|description|serving( size)?)(\\s*/?\\s*(time|timings?|meals?|menu|food|items?|quantity|amount|kcal|calories|day|plan))*\\s*(\\([^)]*\\))?$").matches(t.trim(' ', ':', '-'))
    /** No name of a day was found on the page: perhaps one is there that programs print twice or in pieces. */
    private fun mangled(segs: List<Seg>, m: List<Anchor<Slot>>, own: Array<PlanWords.Days?>, st: State, n: Int) { if (own[0] != null || own.size > 1) return; val top = segs.filter { it.top < m[0].top && it.size > 1.1 * (m[0].seg as Seg).size }.flatMap { it.words }; if (top.isEmpty()) return
        PlanWords.mangledDay(top.sortedWith(compareBy({ it.x0 }, { it.base })).joinToString("") { it.text })?.let { d -> val x = PlanWords.Days(1 shl d); for (i in st.found.indices) if (st.found[i].page == n && st.found[i].day == null) { val f = st.found[i]; st.found[i] = Found(x, f.slot, f.times, f.text, true, n, f.table) }; st.day = x } }
    private fun add(st: State, day: PlanWords.Days?, slot: Slot, t: PlanWords.Times?, text: String, sure: Boolean, page: Int) { st.weeks[st.table] = st.week; st.found += Found(day, slot, t, text, sure, page, st.table) }

    // ---------- everything that is not a meal
    private val KINDS = listOf(RuleKind.LIMIT to Regex("(?i)\\b(limit(ed)?|moderation|moderate(ly)?|occasional(ly)?|restrict(ed)?|reduce)\\b"), RuleKind.AVOID to Regex("(?i)\\b(avoid(ed)?|exclu\\w*|not allowed|don'?ts?|do not|never|forbidden|stay away|foods? to skip|தவிர்\\S*)\\b"), RuleKind.HOW to Regex("(?i)\\b(detox (waters?|drinks?|recipes?)|how to (make|prepare)|preparation|recipes?)\\b"), RuleKind.EAT to Regex("(?i)\\b(includ\\w*|allowed|recommend\\w*|foods? to (eat|have|take)|can (eat|have)|sources?|good foods?|preferred|permitted|சேர்\\S*)\\b"), RuleKind.DO to Regex("(?i)\\b(instructions?|guidelines?|tips?|do'?s|advice|remember|notes?|rules?|general|lifestyle|follow|குறிப்பு\\S*)\\b"))
    /** A heading above a list, and what the list is about. */
    private fun heading(t: String): RuleKind? { val s = t.replace(Regex("[^\\p{L}\\p{M}\\p{N}':;,/&() -]"), " ").trim(); val w = s.split(Regex("\\s+")).filter { x -> x.any { it.isLetter() } }; if (w.isEmpty() || w.size > 7 || s.length > 60) return null; val k = KINDS.firstOrNull { it.second.containsMatchIn(s) }?.first ?: return null
        if (s.endsWith(":") || s.endsWith(";")) return k; val plainWords = w.count { it.lowercase().trim(':', ',') in HEADISH }; return if (plainWords == w.size) k else null }
    private val HEADISH = "important instructions instruction guidelines guideline to be followed general tips tip notes note avoid avoided excluded exclude include included includes foods food items item limit limited list allowed not recommended for do's dos don'ts donts and the these following protein proteins carb carbs fiber fibre fat sources source of health healthy diet dietary rules advice lifestyle / & eat have take can you strictly completely in moderation occasionally detox water drinks how make prepare please remember".split(' ').toSet()

    private fun columns(l: List<Seg>, deep: Int = 0): List<List<Seg>> {
        val whole = listOf(l.sortedWith(compareBy({ it.base }, { it.x0 }))); if (l.size < 6 || deep > 5) return whole; val size = l.map { it.size }.sorted()[l.size / 2]; var best: Triple<Double, Double, List<Seg>>? = null; var score = 0.0
        for (e in l.map { it.x1 }.distinct()) { val over = l.filter { it.x0 < e - .1 && it.x1 > e + .1 }; if (over.size > 2 || over.size * 6 > l.size) continue; val next = l.filter { it.x0 >= e }.minOfOrNull { it.x0 } ?: continue; val a = l.count { it.x1 <= e + .1 }; val b = l.size - a - over.size; val v = next - e - over.size * 4 * size; if (a >= 3 && b >= 3 && next - e > .7 * size && (best == null || v > score)) { best = Triple(e, next, over); score = v } }
        val g = best ?: return whole
        // A line across everything parts what stands above it from what stands below.
        if (g.third.isNotEmpty()) { val x = g.third.minByOrNull { it.base }!!; val up = l.filter { it !== x && it.base < x.base }; val low = l.filter { it !== x && it.base >= x.base }; return (if (up.isEmpty()) emptyList() else columns(up, deep + 1)) + listOf(listOf(x)) + (if (low.isEmpty()) emptyList() else columns(low, deep + 1)) }
        val (a, b) = l.partition { it.x1 <= g.first + .1 }
        // A list and its amounts belong together.
        val rows = a.count { p -> b.any { abs(it.base - p.base) < .3 * p.size } }; if (rows * 10 > min(a.size, b.size) * 9 && b.count { x -> x.text.length < 12 && x.text.any { it.isDigit() } } * 2 > b.size) return whole; return columns(a, deep + 1) + columns(b, deep + 1)
    }
    /** Lines about the person and the targets; they are kept as numbers. */
    private val FACT = Regex("(?i)^\\W*(?:(?:client |patient )?name|age|sex|gender|height|ht|weight|wt|bmi|duration|date|prepared by|dieti[ct]ian|(?:total |daily |goal |target )*(?:calor\\w*|energy|kcal|proteins?|carb\\w*|fib(?:er|re)|fats?)(?: goal| target| intake)?|given)\\s*(?:[:=(-]|\\d).*");
    /** Letters standing alone: pieces of a picture or a shadow, not words. */ private fun noise(t: String): Boolean { val w = t.split(' ').filter { x -> x.any { it.isLetter() } }; return w.isNotEmpty() && t.none { it.isDigit() } && (w.size >= 3 && w.map { it.length }.average() < 2.1 || w.all { it.length < 3 } && t.all { it.code < 128 }) }
    private class Line(val text: String, val seg: Any, val fresh: Boolean)
    private fun rules(free: List<List<Seg>>): List<PlanRule> {
        val out = ArrayList<PlanRule>(); var kind: RuleKind? = null; var group = ""
        var end: Seg? = null
        for (page in free) { if (page.isEmpty()) continue; val first = page.minByOrNull { it.base }!!; val e = end; if (kind == null || e != null && !PlanWords.BULLET.containsMatchIn(first.text + " ") && (abs(e.size - first.size) > .04 * e.size || abs(e.x0 - first.x0) > 2 * e.size)) { kind = null; group = "" }; end = page.maxByOrNull { it.base }; for (col in columns(page)) { val rows = ArrayList<MutableList<Seg>>(); for (s in col) { val r = rows.lastOrNull(); if (r != null && abs(r[0].base - s.base) < .3 * s.size) r += s else rows += mutableListOf(s) }; val wide = rows.maxOfOrNull { it.last().x1 - it[0].x0 } ?: 0.0; val bullets = rows.count { PlanWords.BULLET.containsMatchIn(it.joinToString(" ") { s -> s.text }) }; val lines = ArrayList<Line>()
            for ((i, r) in rows.withIndex()) { val raw = r.joinToString(" ") { it.text }; val b = PlanWords.BULLET.find(raw)?.takeIf { it.value.trim() != "*" || true }; val t = PlanWords.flat(if (b != null) raw.substring(b.range.last + 1) else raw).trim('*', ' '); if (t.none { it.isLetterOrDigit() } || t.count { it.isLetterOrDigit() } < 2 || noise(t)) continue
                val p = rows.getOrNull(i - 1); val pl = lines.lastOrNull(); val hang = pl != null && Regex("(?i)(\\b(to|or|and|with|of)|[,&+(])$").containsMatchIn(pl.text); val near = p != null && r[0].top - p.maxOf { it.bot } < (if (hang) 2.5 else .9) * r[0].size; val head = heading(raw) != null; val sign = !raw[0].isLetterOrDigit() && raw[0] !in "(\"'½¼¾"
                val goes = b == null && !sign && !head && near && pl != null && heading(pl.text) == null && !pl.text.endsWith(":") && (pl.text.endsWith(",") || pl.text.endsWith("&") || pl.text.endsWith("-") || Regex("(?i)\\b(to|or|and|with|of)$").containsMatchIn(pl.text) || t[0].isLowerCase() || t[0] == '(' || bullets * 2 > rows.size && p.last().x1 - p[0].x0 > .6 * wide && r[0].x0 > p[0].x0 - .5 * r[0].size && abs(r[0].size - p[0].size) < 1 && !t.first().isUpperCase() || p.last().x1 - p[0].x0 + r[0].words[0].let { it.x1 - it.x0 } > wide * .98 && wide > 14 * r[0].size && !t[0].isUpperCase() || pl.text.count { it == '(' } > pl.text.count { it == ')' })
                if (goes) lines[lines.lastIndex] = Line(pl!!.text + " " + t, pl.seg, pl.fresh) else lines += Line(t, r[0], b != null) }
            val body = lines.map { (it.seg as Seg).size }.sorted().let { if (it.isEmpty()) 0.0 else it[it.size / 2] }; val boldAll = lines.count { (it.seg as Seg).bold } * 2 > lines.size
            for (l in lines) { val s = l.seg as Seg; val h = heading(l.text); if (FACT.matches(l.text) && l.text.length < 60 && l.text.any { it.isDigit() } || l.text.length < 13 && l.text.count { it.isLetter() } > 5 && PlanWords.mangledDay(l.text) != null || Regex("(?i)^\\W*(client |patient )?name\\s*:.*").matches(l.text)) continue; val inline = Regex("^([^:\\-]{3,40})\\s*(?::|\\s-)\\s*(.+)$").find(l.text)
                if (h != null) { kind = h; group = l.text.trim(':', ';', ' ', '*'); continue }
                if (inline != null) { val k = heading(inline.groupValues[1] + ":"); if (k != null && (kind != null || !l.fresh && heading(inline.groupValues[1]) != null) || k == RuleKind.AVOID || k == RuleKind.LIMIT) { if (!l.fresh && k != null && heading(inline.groupValues[1]) != null) { kind = k; group = inline.groupValues[1].trim('*', ' ') }; out += PlanRule(k ?: RuleKind.DO, inline.groupValues[2].trim(), inline.groupValues[1].trim('*', ' ')); continue } }
                val title = l.text.length < 48 && l.text.split(' ').size <= 6 && !l.fresh && (l.text.endsWith(":") || s.bold && !boldAll || s.size > 1.15 * body || !s.text[0].isLetterOrDigit() && s.text[0] !in "•▪●-*(\"'½¼¾"); if (title && l.text.none { it.isDigit() }) { group = l.text.trim(':', ';', ' ', '*'); continue }
                // "Avoid coconut water", and beneath it just "Coconut products".
                val before = out.lastOrNull(); if ((kind == null || kind == RuleKind.DO && (l.text.endsWith(",") || l.text.lowercase().split(' ', ',').any { w -> w.length > 4 && before != null && w in before.text.lowercase() })) && !l.fresh && before?.kind == RuleKind.AVOID && FORBIDS.containsMatchIn(before.text) && before.text.length < 40 && l.text.split(' ').size <= 3 && l.text.none { it.isDigit() }) { out += PlanRule(RuleKind.AVOID, l.text.trim(',', ' '), group); continue }
                rule(l.text, kind, group, out) } } }
        return out.distinctBy { it.kind to it.text.lowercase() }
    }
    private val FORBIDS = Regex("(?i)^(avoid|don'?t|do not|never|no |stop|skip|தவிர்)"); private val HOW = Regex("(?i)\\b(water|tea|drink|kashayam|kanji)\\b.*(?<!\\p{L})(soak\\w*|boil\\w*|tsp|tbsp|piece|stick|ginger)")
    private fun rule(t: String, k: RuleKind?, group: String, out: MutableList<PlanRule>) {
        if (HOW.containsMatchIn(t) && t.length < 120 && k != RuleKind.AVOID && !FORBIDS.containsMatchIn(t) && !t.contains("before", true)) { out += PlanRule(RuleKind.HOW, t, group); return }
        // "Include easy foods, not hard foods like millets": two rules in one sentence.
        val two = Regex("(?i)^(.*?),?\\s+(?:not|but not|avoid|and avoid)\\s+(.*(?:like|such as).*)$").find(t); if (two != null && !FORBIDS.containsMatchIn(t)) { out += PlanRule(k ?: RuleKind.DO, two.groupValues[1].trim(), group); out += PlanRule(RuleKind.AVOID, two.groupValues[2].trim(), group); return }
        // "Avoid skipping meals" and "don't eat late" are about habits, not foods.
        val habit = Regex("(?i)^(avoid|don'?t|do not|never)\\s+(skip\\w*|eat\\w*|long|lying|sleep\\w*|over ?eat\\w*|late|stress|heavy|sit\\w*|drink\\w* water)").containsMatchIn(t); val kd = when { habit -> RuleKind.DO; FORBIDS.containsMatchIn(t) -> RuleKind.AVOID; k == RuleKind.EAT && Regex("(?i)\\blimit").containsMatchIn(t) && !t.contains("(") -> RuleKind.LIMIT; k == null -> RuleKind.DO; else -> k }
        out += PlanRule(kd, t, group)
    }

    // ---------- numbers and names
    private class Facts { var person = ""; var kcal: Int? = null; var given: Int? = null; var protein: Int? = null; var carbs: Int? = null; var fat: Int? = null; var fibre: Int? = null; var water: Int? = null; var salt: Double? = null; var sleep: Double? = null; var move0: Int? = null; var move1: Int? = null; var height: Double? = null; var weight: Double? = null; var d0: Int? = null; var d1: Int? = null; var from: Int? = null; var to: Int? = null; var by = "" }
    private val N = "(\\d+(?:[.,]\\d+)?)"; private fun rx(s: String) = Regex("(?i)$s");
        private fun num(s: String) = s.replace(Regex(",(?=\\d{3})"), "").replace(',', '.').toDoubleOrNull()
    private val MACRO = listOf("protein" to "proteins?", "carbs" to "carb(?:ohydrate)?s?|cho", "fibre" to "(?:dietary )?fib(?:er|re)", "fat" to "(?:total )?fats?").map { (k, r) -> k to listOf(rx("(?:^|[^\\p{L}])(?:$r)\\s*(?:goal|target|intake)?\\s*[:=(\\-]*\\s*$N\\s*(?:-\\s*\\d+\\s*)?(?:g|gm|gms|grams?)\\b"), rx("\\b$N\\s*(?:g|gm|gms|grams?)\\s*(?:of\\s+)?(?:$r)\\b")) }
    private fun facts(text: List<String>): Facts { val f = Facts()
        fun first(r: Regex, l: List<String> = text) = l.firstNotNullOfOrNull { r.find(it)?.groupValues }
        for (t in text) { val given = rx("\\b(given|provided|supplied)\\b").containsMatchIn(t); val k = rx("(?:calorie\\w*|energy|kcals?|cals?)\\b[^\\d\\n]{0,28}(\\d[\\d,]{2,5})(?!\\s*(?:ml|g|mg)\\b)").find(t) ?: rx("\\b(\\d[\\d,]{2,5})\\s*(?:-\\s*\\d[\\d,]*\\s*)?k?cals?(?:orie)?s?\\b").find(t); val v = k?.groupValues?.get(1)?.let(::num)?.toInt()?.takeIf { it in 600..6000 }; if (v != null && t.length < 110) { if (given) f.given = f.given ?: v else f.kcal = f.kcal ?: v } }
        for ((k, r) in MACRO) { val v = text.filter { it.length < 110 }.firstNotNullOfOrNull { t -> r.firstNotNullOfOrNull { it.find(t)?.groupValues?.get(1)?.let(::num)?.toInt() } }?.takeIf { it in 5..600 }; when (k) { "protein" -> f.protein = v; "carbs" -> f.carbs = v; "fat" -> f.fat = v; else -> f.fibre = v } }
        val WET = listOf(rx("(?:water|fluids?|தண்ணீர்)\\D{0,45}?$N\\s*(?:(?:-|to)\\s*$N\\s*)?(l|lit\\w*|ml|glass\\w*)\\b"), rx("\\b$N\\s*(?:(?:-|to)\\s*$N\\s*)?(l|lit\\w*|glass\\w*)\\s*(?:of\\s+)?(?:\\w+\\s+)?(?:water|fluids?)"))
        f.water = text.firstNotNullOfOrNull { t -> WET.firstNotNullOfOrNull { w -> w.findAll(t).firstNotNullOfOrNull { val g = it.groupValues; val v = num(g[2].ifEmpty { g[1] }) ?: 0.0; (if (g[3].startsWith("m", true)) v else if (g[3].startsWith("g", true)) v * 250 else v * 1000).toInt().takeIf { n -> n in 1000..6000 } } } }
        f.salt = first(rx("\\bsalt\\b\\D{0,14}$N\\s*(?:g|gm|gms|grams?)\\b"))?.let { num(it[1]) }?.takeIf { it in .5..15.0 }; f.sleep = (first(rx("$N\\s*(?:(?:-|to)\\s*\\d+\\s*)?(?:hours?|hrs?)\\s*(?:of\\s+)?(?:\\w+\\s+)?sleep")) ?: first(rx("sleep\\D{0,30}$N\\s*(?:(?:-|to)\\s*\\d+\\s*)?(?:hours?|hrs?)")))?.let { num(it[1]) }?.takeIf { it in 4.0..12.0 }
        text.firstOrNull { rx("exercis|walk|workout|activity|cycling|yoga").containsMatchIn(it) && rx("\\d\\s*min").containsMatchIn(it) }?.let { rx("(\\d+)\\s*(?:(?:-|to)\\s*(\\d+)\\s*)?min").find(it)?.groupValues?.let { g -> f.move0 = g[1].toInt().takeIf { it in 5..240 }; f.move1 = g[2].toIntOrNull()?.takeIf { it in 5..240 } } }
        f.height = first(rx("\\b(?:height|ht)\\b\\s*[:=\\-.]*\\s*$N\\s*(cm|cms|m|ft|feet|')?"))?.let { g -> val v = num(g[1])!!; when { g[2].startsWith("f", true) || g[2] == "'" -> null; v in 1.0..2.3 -> v * 100; v in 100.0..230.0 -> v; else -> null } } ?: first(rx("\\b(?:height|ht)\\b\\s*[:=\\-.]*\\s*(\\d)\\s*(?:ft|feet|')\\s*(\\d{1,2})?"))?.let { g -> (g[1].toInt() * 12 + (g[2].toIntOrNull() ?: 0)) * 2.54 }?.takeIf { it in 100.0..230.0 }
        f.weight = first(rx("(?<!target )(?<!ideal )(?<!goal )\\b(?:current |present )?(?:body )?(?:weight|wt)\\b\\s*[:=\\-.]+\\s*$N\\s*(kgs?|lbs?)?"))?.let { g -> num(g[1])?.let { if (g[2].startsWith("l", true)) it * .45359237 else it } }?.takeIf { it in 25.0..300.0 }
        f.person = first(rx("^(?:client |patient )?(?:name|பெயர்)\\s*[:=\\-]\\s*(.{2,60})$"))?.get(1)?.split(rx("\\s{2,}|\\b(?:age|sex|gender|height|weight|date)\\b"))?.first()?.trim(' ', '.', ',', '-', ':')?.takeIf { x -> x.split(' ').size <= 5 } ?: ""; f.by = first(rx("^(?:prepared by|dietiti?an|dietician|nutritionist|coach|by)\\s*[:=\\-]\\s*(.{2,60})$"))?.get(1)?.trim() ?: ""
        first(rx("(?:duration|valid(?: for)?|period|plan for|follow for)\\s*[:=\\-]?\\s*(\\d{1,3})\\s*(?:(?:-|to)\\s*(\\d{1,3})\\s*)?(day|week|month)"))?.let { g -> val u = when (g[3].lowercase()) { "day" -> 1; "week" -> 7; else -> 30 }; f.d0 = g[1].toInt() * u; f.d1 = (g[2].toIntOrNull() ?: g[1].toInt()) * u; if (f.d0!! !in 1..400 || f.d1!! < f.d0!!) { f.d0 = null; f.d1 = null } }
        val date = "(\\d{1,2})[./-](\\d{1,2})[./-](\\d{2,4})"; fun day(a: String, b: String, c: String) = runCatching { java.time.LocalDate.of(c.toInt().let { if (it < 100) 2000 + it else it }, b.toInt(), a.toInt()).toEpochDay().toInt() }.getOrNull();
        first(rx("(?:from|start\\w*|valid|date|w\\.?e\\.?f)\\D{0,14}$date(?:\\s*(?:-|to|till|until)\\s*$date)?"))?.let { g -> f.from = day(g[1], g[2], g[3]); if (g[4].isNotEmpty()) f.to = day(g[4], g[5], g[6]) }
        return f }

    // ---------- all together
    fun read(all: List<Sheet>, today: Int, name: String = ""): Reading {
        val sheets = all.map { it.seen() }; val words = sheets.map(::words); var pages = sheets.mapIndexed { i, s -> i to lines(i, words[i], s) }; val gone = furniture(pages, sheets.mapIndexed { i, s -> i to s.height }.toMap()); pages = pages.map { (i, l) -> i to l.filter { it !in gone } }; val st = State(); val tables = sheets.indices.associateWith { figures(lines(it, words[it], sheets[it])) }; val out = HashSet<Word>().apply { gone.forEach { addAll(it.words) } }
        for ((i, l) in pages) { val f = tables.getValue(i); out += f; val w = words[i].filter { it !in out }; page(i, sheets[i], w, if (f.isEmpty()) l else lines(i, w, sheets[i]), st) }
        val doubts = ArrayList<Doubt>(); if (pages.all { it.second.isEmpty() }) doubts += Doubt(DoubtKind.NO_TEXT); guess(st, doubts)
        val title = headline(pages); val rules = rules(st.free).filter { title.isEmpty() || !it.text.equals(title, true) }; val flat = pages.flatMap { (_, l) -> rowsOf(l) } + pages.map { (_, l) -> columns(l).joinToString(" ") { c -> c.joinToString(" ") { it.text } } }; val used = st.found.flatMap { it.text.split('\n') }.map { PlanWords.flat(it) }.filter { it.length > 5 }.toSet(); val f = facts(flat.filter { x -> x.length < 4000 && used.none { it in x && x.length < 300 } }.flatMap { if (it.length < 300) listOf(it) else rx("(?:duration|valid for|period)[^.]{0,40}").findAll(it).map { m -> m.value }.toList() } )
        val week = week(st.found, st.weeks, doubts); if (week.isEmpty()) doubts += Doubt(DoubtKind.NO_MEALS); for (d in week) { val all = week.maxOf { it.meals.size }; if (d.meals.size < all - 1) doubts += Doubt(DoubtKind.MEAL_MISSING, d.days, text = d.nth.toString()) }
        val from = f.from?.takeIf { abs(it - today) < 400 } ?: today; val plan = DietPlan(from, f.to?.takeIf { it > from } ?: f.d1?.let { from + it - 1 }, name.ifEmpty { title }, f.by, f.person, f.d0, f.d1, f.kcal, f.given, f.protein, f.carbs, f.fat, f.fibre, f.water, f.salt, f.sleep, f.move0, f.move1, f.height, f.weight, week, rules)
        Plans.clashes(plan).forEach { doubts += Doubt(DoubtKind.CLASH, text = it.word) }; return Reading(plan, doubts, st.free.flatten().map { PlanWords.BULLET.replace(it.text, "").trim('*', ' ') }.filter { t -> t.count { it.isLetter() } > 3 && !(t.length < 13 && t.count { it.isLetter() } > 5 && PlanWords.mangledDay(t) != null) && !noise(t) && !FACT.matches(t) && heading(t) == null && rules.none { t.take(12) in it.text || t.take(12) in it.group || it.text.length > 14 && it.text.take(14) in t } }.distinct())
    }
    /** What the plan calls itself: the largest line at the top of the first pages, if it is one. */
    private fun headline(pages: List<Pair<Int, List<Seg>>>): String {
        val all = pages.flatMap { it.second }.map { it.size }.sorted(); if (all.isEmpty()) return ""; val body = all[all.size / 2]
        for ((_, l) in pages.take(2)) { val top = l.filter { it.size > 1.3 * body && it.text.length in 4..60 }.sortedByDescending { it.size }
            for (x in top) { val t = x.text.trim(' ', ':', '*', '-', '–', '|'); if (t.count { it.isLetter() } >= 4 && t.count { it.isDigit() } * 2 < t.length && PlanWords.day(t) == null && PlanWords.meal(t) == null && !FACT.matches(t) && !noise(t) && !Regex("(?i)\\b(name|date|age|weight|height|ph|phone|mobile|dr|clinic|hospital)\\b").containsMatchIn(t)) return t.replace(Regex("\\s+"), " ") } }
        return ""
    }
    private fun rowsOf(l: List<Seg>): List<String> = l.map { it.text } + l.groupBy { (it.base * 2).toInt() }.values.filter { it.size > 1 }.map { r -> r.sortedBy { it.x0 }.joinToString("  ") { it.text } }
    /** A page between Monday and Wednesday that names no day is Tuesday's. */
    private fun guess(st: State, doubts: MutableList<Doubt>) {
        val by = st.found.groupBy { it.page }.toSortedMap(); val one = by.mapValues { (_, l) -> l.map { it.day }.distinct().singleOrNull() }; val keys = by.keys.toList(); if (by.size < 3 || one.values.count { it != null && it.bits.countOneBits() == 1 } < 2) return
        for ((i, k) in keys.withIndex()) { if (by.getValue(k).any { it.day != null }) continue; fun bit(j: Int) = one[keys.getOrNull(j)]?.bits?.takeIf { it.countOneBits() == 1 }?.countTrailingZeroBits();
        val d = bit(i - 1)?.let { (it + 1) % 7 } ?: bit(i + 1)?.let { (it + 6) % 7 } ?: continue; if (one.values.any { it?.bits == 1 shl d }) continue
            for (x in st.found.indices) if (st.found[x].page == k) { val f = st.found[x]; st.found[x] = Found(PlanWords.Days(1 shl d), f.slot, f.times, f.text, false, k, f.table) }; doubts += Doubt(DoubtKind.DAY_GUESSED, 1 shl d) } }
    /** A second table for the same days is another week or another menu, never more food for the same day. */
    private fun sets(l: List<Found>, weeks: Map<Int, String>): Map<Int, Pair<Int, String>> { val out = HashMap<Int, Pair<Int, String>>(); val have = HashMap<Int, HashSet<Pair<PlanWords.Days?, Slot>>>(); val names = LinkedHashMap<String, Int>(); var set = 0
        for ((t, f) in l.filter { x -> x.text.any { it.isLetter() } }.groupBy { it.table }.toSortedMap()) { val mine = f.map { it.day to it.slot }.toSet(); val w = weeks[t].orEmpty()
            if (w.isNotEmpty()) set = names.getOrPut(w) { if (names.isEmpty() && have.isEmpty()) 0 else (have.keys.maxOrNull() ?: -1) + 1 }; if (w.isEmpty() || (have[set]?.intersect(mine)?.size ?: 0) >= 2) { val fit = have.keys.sorted().filter { w.isEmpty() || out.values.any { o -> o.first == it && o.second == w } }.lastOrNull { have.getValue(it).intersect(mine).size < 2 }; set = fit ?: if (have.isEmpty()) 0 else have.keys.maxOrNull()!! + 1 }
            have.getOrPut(set) { HashSet() } += mine; out[t] = set to w }
        val n = have.size; return out.mapValues { (_, v) -> v.first to if (n < 2) "" else v.second.ifEmpty { "Menu ${v.first + 1}" } } }
    private fun week(l: List<Found>, weeks: Map<Int, String>, doubts: MutableList<Doubt>): List<PlanDay> {
        val out = ArrayList<PlanDay>(); val sets = sets(l, weeks)
        for ((key, f) in l.groupBy { (it.day ?: PlanWords.Days(127)) to (sets[it.table] ?: (0 to "")) }) { val (day, set) = key; val meals = ArrayList<PlanMeal>()
            for (x in f) { val t = clean(x.text); if (t.none { it.isLetter() }) { if (f.none { it.slot == x.slot && it.text.any { c -> c.isLetter() } }) doubts += Doubt(DoubtKind.MEAL_EMPTY, day.bits, x.slot, day.nth.toString()); continue }
                val old = meals.indexOfFirst { it.slot == x.slot && (x.times == null || it.from == null || it.from == x.times.from) }; if (old >= 0) { if (meals[old].text != t) { val both = meals[old].text + "\n" + t; meals[old] = meals[old].copy(text = both, parts = PlanWords.parts(both, foods)) } } else meals += PlanMeal(x.slot, x.times?.from, x.times?.to, t, PlanWords.parts(t, foods)) }
            if (meals.isNotEmpty()) out += PlanDay(day.bits, day.nth, meals.sortedBy { it.start }, listOf(set.second, day.name).filter { it.isNotEmpty() }.joinToString(", "), set.first) }
        // Times are often printed once only.
        val times = out.flatMap { it.meals }.filter { it.from != null }.groupBy { it.slot }.mapValues { e -> e.value.groupBy { it.from to it.to }.maxByOrNull { it.value.size }!!.key }
        return out.map { d -> d.copy(meals = d.meals.map { m -> if (m.from == null) times[m.slot]?.let { m.copy(from = it.first, to = it.second) } ?: m else m }.sortedBy { it.start }) }.sortedWith(compareBy({ it.set }, { it.nth }, { if (it.days == 127) 0 else it.days.countTrailingZeroBits() }, { it.name }))
    }
    private fun clean(s: String) = s.split('\n').joinToString("\n") { PlanWords.flat(it).trim(' ', '.', '-', ':') }.trim()
}
