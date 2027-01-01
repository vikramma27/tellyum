package tellyum.core

import kotlin.math.abs
import kotlin.math.roundToInt

/** Plain arithmetic about the past. Every statement needs enough days behind it, otherwise there is none. */
object Insights {
    class Day(val day: Int, val total: Total, val meals: Map<MealType, Double>, val waterMl: Int, val burned: Int, val minutes: Int)
    class Period(val from: Int, val to: Int, val days: List<Day>) {
        /** Days on which something was eaten and written down. The others are unknown, not zero. */ val logged = days.filter { it.total.sums[0] > 0 }
        val average: Total? = if (logged.isEmpty()) null else logged.fold(Total()) { a, d -> a + d.total } / logged.size.toDouble()
        val waterDays = days.filter { it.waterMl > 0 }
    }
    fun period(records: List<Body>, from: Int, to: Int): Period {
        val meals = records.filterIsInstance<Meal>().groupBy { it.day }; val water = records.filterIsInstance<Water>().groupBy { it.day }; val moves = records.filterIsInstance<Activity>().groupBy { it.day }
        return Period(from, to, (from..to).map { d -> val m = meals[d].orEmpty(); Day(d, m.fold(Total()) { a, x -> a + x.total }, m.groupBy { it.type }.mapValues { e -> e.value.sumOf { it.total[Nutrient.KCAL] } }, water[d].orEmpty().sumOf { it.ml }, moves[d].orEmpty().sumOf { it.kcal ?: 0 }, moves[d].orEmpty().sumOf { it.minutes }) })
    }

    enum class Tone { GOOD, NOTE }
    /** [key] chooses the sentence, [a] and [b] are its numbers. */
    data class Insight(val key: String, val tone: Tone, val a: Double, val b: Double = 0.0, val name: String = "")

    /** [target] gives the goal that was in force on a day. */
    fun find(p: Period, target: (Int) -> Target?, foodCount: Map<String, Int> = emptyMap()): List<Insight> {
        val d = p.logged; val out = ArrayList<Insight>(); if (d.size < 4) return out; val n = d.size.toDouble()
        val with = d.mapNotNull { x -> target(x.day)?.let { x to it } }
        if (with.size >= 4) {
            val low = with.count { (x, t) -> !x.total.atLeast(Nutrient.PROTEIN) && x.total[Nutrient.PROTEIN] < t.protein * 0.9 }; if (low * 2 >= with.size) out += Insight("protein_low", Tone.NOTE, low.toDouble(), with.size.toDouble()) else if (low * 5 <= with.size) out += Insight("protein_good", Tone.GOOD, (with.size - low).toDouble(), with.size.toDouble())
            val fib = with.filter { !it.first.total.atLeast(Nutrient.FIBRE) }; if (fib.size >= 4) { val l = fib.count { (x, t) -> x.total[Nutrient.FIBRE] < t.fibre * 0.8 }; if (l * 2 >= fib.size) out += Insight("fibre_low", Tone.NOTE, l.toDouble(), fib.size.toDouble()) }
            val near = with.count { (x, t) -> abs(x.total[Nutrient.KCAL] - t.kcal) <= t.kcal * 0.1 }; if (near * 2 >= with.size) out += Insight("energy_steady", Tone.GOOD, near.toDouble(), with.size.toDouble())
            val w = p.waterDays; if (w.size >= 4) { val ok = w.count { x -> target(x.day)?.let { x.waterMl >= it.waterMl } == true }; if (ok * 2 >= w.size) out += Insight("water_good", Tone.GOOD, ok.toDouble(), w.size.toDouble()) }
        }
        val salt = d.filter { !it.total.atLeast(Nutrient.SODIUM) }; if (salt.size >= 4) { val a = salt.sumOf { it.total[Nutrient.SODIUM] } / salt.size; if (a > 2000) out += Insight("salt_high", Tone.NOTE, a, 2000.0) }
        val late = d.sumOf { it.meals[MealType.DINNER] ?: 0.0 } / d.sumOf { it.total[Nutrient.KCAL] }; if (late > 0.45) out += Insight("dinner_heavy", Tone.NOTE, late * 100)
        foodCount.entries.maxByOrNull { it.value }?.takeIf { it.value >= 4 }?.let { out += Insight("top_food", Tone.GOOD, it.value.toDouble(), n, it.key) }
        return out
    }

    /** Weight moves by a kilo or two within days because of water and salt. The trend smooths this out. */
    class Trend(val points: List<Pair<Int, Double>>, val smooth: List<Pair<Int, Double>>, /** Kilos per week; null until there is enough to say. */ val perWeek: Double?, val noise: Double)
    fun trend(w: List<Weight>): Trend {
        val day = w.groupBy { it.day }.map { (d, l) -> d to l.sumOf { it.kg } / l.size }.sortedBy { it.first }; if (day.isEmpty()) return Trend(day, day, null, 0.0)
// Looks both ways, so that the line lies in the middle of the entries and not behind them.
        val sm = day.map { (d, _) -> var a = 0.0; var b = 0.0; for ((e, k) in day) { val w = Math.exp(-abs(d - e) / 6.0); a += w * k; b += w }; d to a / b }
        val r = day.filter { it.first > day.last().first - 42 }; val per = if (r.size >= 4 && r.last().first - r.first().first >= 10) { val mx = r.map { it.first.toDouble() }.average(); val my = r.map { it.second }.average(); r.sumOf { (it.first - mx) * (it.second - my) } / r.sumOf { (it.first - mx) * (it.first - mx) } * 7 } else null
        return Trend(day, sm, per, day.zip(sm).map { (a, b) -> abs(a.second - b.second) }.average())
    }
}

object Kitchen {
    fun per100(r: Recipe): Values { val raw = r.items.sumOf { it.grams }; val y = r.yieldGrams ?: raw; return if (y <= 0) List(8) { null } else List(8) { i -> if (r.items.any { it.per100[i] == null && it.grams > raw * 0.02 }) null else r.items.sumOf { (it.per100[i] ?: 0.0) * it.grams / 100 } * 100 / y } }
    fun serving(id: String, r: Recipe, servings: Double = 1.0): MealItem { val y = r.yieldGrams ?: r.items.sumOf { it.grams }; return MealItem(foodId = "recipe:$id", name = r.name, amount = servings, unit = "serving", grams = y / r.servings * servings, per100 = per100(r), source = "recipe", conf = if (r.items.any { it.conf == "estimated" || it.conf == "yours" }) "estimated" else "calculated", look = r.look) }

    /** Dishes from the list and the own recipes that need little more than what is at home. */
    class Idea(val food: Food?, val recipeId: String?, val name: String, val have: Int, val need: Int, val missing: List<Food>)
    private val always = setOf("salt", "water", "turmeric", "chilli_powder", "mustard_seed", "gingelly_oil", "groundnut_oil", "sunflower_oil", "coconut_oil", "cumin", "pepper", "coriander_seed", "fenugreek_seed", "sambar_powder", "garam_masala", "sugar", "baking_soda")
    /** Things that stand in for each other well enough: raw and cooked rice, big and small onion. */
    private fun root(f: Food) = f.en.lowercase().split(' ', ',')[0].removeSuffix("s").removeSuffix("e")
    fun ideas(home: List<Food>, foods: Foods, recipes: List<Pair<String, Recipe>>, diet: Diet, limit: Int = 12): List<Idea> {
        if (home.isEmpty()) return emptyList(); val ids = home.map { it.id }.toSet(); val roots = home.map(::root).toSet(); fun at(f: Food) = f.id in ids || root(f) in roots
        val a = foods.builtIn.filter { it.recipe != null && it.suits(diet) != false && it.cat !in setOf("condiment") }.map { f -> val need = f.recipe!!.items.mapNotNull { foods[it.name] }.filter { it.id !in always }; Idea(f, null, f.en, need.count(::at), need.size, need.filterNot(::at)) }
        val b = recipes.map { (id, r) -> val need = r.items.mapNotNull { foods[it.foodId] }.filter { it.id !in always }; Idea(null, id, r.name, need.count(::at), need.size, need.filterNot(::at)) }
        return (a + b).filter { it.have >= 1 && it.need > 0 && it.have * 2 >= it.need }.sortedWith(compareBy<Idea> { it.missing.size }.thenByDescending { it.have }).take(limit)
    }

    /** A recipe as a food that can be found and logged. What its ingredients can do to somebody, it can do too; one ingredient nobody knows makes the whole pot unknown. */
    fun asFood(id: String, r: Recipe, foods: Foods, recipes: Map<String, Recipe>): Food { val g = (r.yieldGrams ?: r.items.sumOf { it.grams }) / r.servings.coerceAtLeast(0.1); val w = within(r, foods, recipes, setOf(id))
        return Food("recipe:$id", r.name, look = r.look, allergens = w.has.toList(), traces = (w.traces - w.has).toList(), told = w.known, n = per100(r), units = listOf(Portion("serving", g)), def = Portion("serving", 1.0), src = "recipe", conf = "calculated") }
    private class Within(val has: Set<String>, val traces: Set<String>, val known: Boolean)
    private fun within(r: Recipe, foods: Foods, recipes: Map<String, Recipe>, seen: Set<String>): Within { val has = LinkedHashSet<String>(); val traces = LinkedHashSet<String>(); var known = true
        for (i in r.items) { val k = i.foodId?.takeIf { it.startsWith("recipe:") }?.removePrefix("recipe:")
            if (k != null) { val x = recipes[k]; if (x == null || k in seen || seen.size > 6) known = false else within(x, foods, recipes, seen + k).let { has += it.has; traces += it.traces; known = known && it.known } }
            else { val f = foods[i.foodId]; if (f == null) known = false else { has += f.allergens; traces += f.traces; if (f.unsaid) known = false } } }
        return Within(has, traces, known) }

    /** One line per thing to buy: the same ingredient of several dishes becomes one amount. */
    fun shopping(plans: List<Plan>, foods: Foods, recipes: Map<String, Recipe>): List<Grocery> {
        val sum = LinkedHashMap<String, Double>(); val odd = LinkedHashMap<String, Double>()
        fun add(id: String?, name: String, g: Double, depth: Int) {
            val r = id?.takeIf { it.startsWith("recipe:") }?.let { recipes[it.removePrefix("recipe:")] }
            if (r != null && depth < 4) { val y = r.yieldGrams ?: r.items.sumOf { it.grams }; if (y > 0) r.items.forEach { add(it.foodId, it.name, it.grams * g / y, depth + 1) }; return }
            val f = foods[id]; val m = f?.recipe
            if (f == null) odd.merge(name, g, Double::plus) else if (m != null && depth < 4) m.items.forEach { p -> add(p.name, foods[p.name]?.en ?: p.name, p.value * g / m.yield, depth + 1) } else if (f.id != "water") sum.merge(f.id, g, Double::plus)
        }
        plans.filter { !it.eaten }.forEach { p -> p.items.forEach { add(it.foodId, it.name, it.grams, 0) } }
        return sum.map { (id, g) -> val f = foods[id]!!; Grocery(f.en, f.ta, id, round(g), cat = f.cat, planned = true) }.sortedWith(compareBy({ it.cat }, { it.name })) + odd.map { (n, g) -> Grocery(n, grams = round(g), planned = true) }
    }
    private fun round(g: Double) = if (g < 20) g.roundToInt().coerceAtLeast(1).toDouble() else Math.ceil(g / 10) * 10
}
