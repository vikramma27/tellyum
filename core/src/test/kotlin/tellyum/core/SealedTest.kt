package tellyum.core

import org.junit.Assert.*
import org.junit.Test

/**
 * Names and sentences written by somebody who had seen neither the food list nor the rules. They are only scored: what goes wrong is counted and never printed,
 * so that nobody can tune towards them. The practice sentences are printed and may be tuned.
 */
class SealedTest {
    private fun lines(f: String) = javaClass.getResource("/$f")!!.readText().lines().filter { it.isNotBlank() }.map { it.split('\t') }
    private fun text(f: Food) = (listOf(f.en, f.ta, f.id.replace('_', ' ')) + f.alias).joinToString(" ; ")
    private fun share(a: Int, b: Int) = "$a of $b (${if (b == 0) 0 else Math.round(a * 100.0 / b)} %)"

    @Test fun names() {
        class Sum { var all = 0; var known = 0; var shown = 0; var wrong = 0; var none = 0 }
        val by = java.util.TreeMap<String, Sum>(); val total = Sum()
        for ((name, group, want, range) in lines("sealed-names.tsv")) { val r = Regex(want, RegexOption.IGNORE_CASE); val (lo, hi) = range.split('-').map { it.trim().toDouble() }
            fun right(f: Food) = r.containsMatchIn(text(f)) && f.n.kcal!! in lo * .9 - 2..hi * 1.1 + 2
            val f = FOODS.exact(name) ?: FOODS.made(name) ?: FOODS.wide(name); val list = (listOfNotNull(f) + FOODS.search(name, 6) + FOODS.maybe(name, 6)).distinctBy { it.id }
            for (s in listOf(total, by.getOrPut(group) { Sum() })) { s.all++; if (f != null && right(f)) s.known++ else if (f != null) s.wrong++; if (list.any(::right)) s.shown++; if (list.isEmpty()) s.none++ } }
        for ((g, s) in by + ("ALL" to total)) println("SEALED names $g: known at once ${share(s.known, s.all)}, among those shown ${share(s.shown, s.all)}, taken for something else ${s.wrong}, nothing to show ${s.none}")
        assertTrue(total.all >= 500)
    }

    private class Score { var foods = 0; var found = 0; var amounts = 0; var right = 0; var free = 0; var guess = 0; var whole = 0; var all = 0; var extra = 0 }
    private fun sentences(file: String, tell: Boolean): Map<String, Score> {
        val by = java.util.TreeMap<String, Score>(); val p = Parser(FOODS)
        for ((s, group, want) in lines(file)) { val acts = p.read(s); val items = acts.filterIsInstance<Act.Eat>().flatMap { it.items }.toMutableList(); var water = acts.filterIsInstance<Act.Drink>().sumOf { it.ml }; val bad = ArrayList<String>()
            val sums = listOf(by.getOrPut(group) { Score() }, by.getOrPut("~ALL") { Score() })
            for (w in want.split(" ; ")) { val (what, range) = w.split(" @ ").map { it.trim() }; val free = range == "?"; val (lo, hi) = if (free) listOf(0.0, 1e9) else range.split('-').map { it.trim().toDouble() }
                val got: Double?; var guessed = false
                if (what == "WATER") { got = water.toDouble().takeIf { it > 0 }; water = 0; guessed = true } else { val r = Regex(what, RegexOption.IGNORE_CASE); val i = items.firstOrNull { r.containsMatchIn(text(it.food)) }; items.remove(i); got = i?.grams; guessed = i?.guessed == true }
                val ok = got != null && if (free) guessed else got in lo * .97..hi * 1.03
                sums.forEach { it.foods++; if (got != null) it.found++; if (free) { it.free++; if (ok) it.guess++ } else { it.amounts++; if (ok) it.right++ } }
                if (!ok) bad += "$what ${range} got ${got ?: "nothing"}${if (guessed) " guessed" else ""}" }
            if (water > 0) bad += "water $water"; items.forEach { bad += "extra ${it.food.id} ${it.grams}" }
            sums.forEach { it.all++; if (bad.isEmpty()) it.whole++; it.extra += items.size }
            if (tell && bad.isNotEmpty()) println("PRACTICE $s -> ${bad.joinToString()} | ${acts.joinToString { a -> if (a is Act.Eat) a.items.joinToString { "${it.food.id} ${it.amount} ${it.unit} ${it.grams}${if (it.guessed) "?" else ""}" } + " rest ${a.rest}" else a.toString() }}") }
        for ((g, s) in by) println("${if (tell) "PRACTICE" else "SEALED"} sentences $g: foods ${share(s.found, s.foods)}, stated amounts ${share(s.right, s.amounts)}, unstated ones marked as a guess ${share(s.guess, s.free)}, invented foods ${s.extra}, whole sentence ${share(s.whole, s.all)}")
        return by
    }
    @Test fun sentences() { sentences("sealed-sentences.tsv", false) }
    @Test fun practice() { sentences("practice-sentences.tsv", true) }
}
