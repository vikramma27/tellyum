package tellyum.core

import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import kotlin.math.exp
import kotlin.math.ln

/** Replays the 47 plates through the app's own rules, with many ways of using the second look. plates/choose.py counts them. */
class ReplayTest {
    private class P(val k: String, val box: List<Double>, val sure: Double, val colour: Double, val d: List<Triple<Food, Double, Double>>)
    @Test fun replay() { val f = File(System.getenv("LETTERS") ?: ""); assumeTrue(f.exists()); val by = FOODS.all.associateBy { it.en }
        val l = f.readLines().filter { it.isNotEmpty() }.map { x -> val (k, b, s, c, d) = x.split('\t'); P(k, b.split(',').map { it.toDouble() }, s.toDouble(), c.toDouble(), d.split('|').mapNotNull { y -> val (n, p, z) = y.split('~'); by[n]?.let { Triple(it, p.toDouble(), z.toDouble()) } }) }.groupBy { it.k }
        val out = File(System.getenv("REPLAY")).apply { mkdirs() }
        fun write(name: String, way: (P) -> List<Pair<Food, Double>>) = File(out, "$name.tsv").writeText(l.entries.joinToString("") { (k, ps) -> val r = Plate.place(ps.map { Plate.Spot(it.box[0], it.box[1], it.box[2], it.box[3], it.sure, way(it), it.colour) }, FOODS)
            val p = r?.result?.parts.orEmpty(); "$k\t0\t${p.joinToString("|") { "${it.food.food.en}~${it.food.amount}" }}\t${(p.flatMap { it.others } + r?.maybe.orEmpty().map { it.food.food }).map { it.en }.distinct().joinToString("|")}\n" })
        fun own(p: P): List<Pair<Food, Double>> { return p.d.map { it.first to it.second } }
        write("none") { own(it) }
        for (gate in listOf(0.0, .4)) for (top in listOf(.35, .45, .6, .8)) { fun ask(p: P): Boolean { return p.sure >= gate && p.d.size > 1 && p.d[0].second >= .15 && p.d[0].second < top }
            for (w in listOf(.3, .5, .7)) for (whole in listOf(true, false)) write("join g$gate t$top w$w ${if (whole) "one" else "own"}") { p -> if (!ask(p)) own(p) else { val x = p.d.map { (1 - w) * ln(it.second.coerceAtLeast(1e-4)) + w * it.third }; val m = x.max(); val all = x.sumOf { exp(it - m) }; val mass = if (whole) 1.0 else p.d.sumOf { it.second }; p.d.indices.map { p.d[it].first to mass * exp(x[it] - m) / all }.sortedByDescending { it.second } } }
            // It may only take away: a name it finds unlikely is offered and not listed.
            for (v in listOf(.03, .1, .2)) write("veto g$gate t$top v$v") { p -> if (!ask(p) || exp(p.d[0].third) >= v) own(p) else p.d.map { it.first to it.second * .34 / maxOf(.34, p.d[0].second) } } } }
}
