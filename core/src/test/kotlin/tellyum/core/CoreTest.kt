package tellyum.core

import org.junit.Assert.*
import org.junit.Test

class CoreTest {
    private fun food(id: String, vararg n: Double?) = Food(id, id, n = n.toList() + List(8 - n.size) { null }, units = listOf(Portion("cup", 100.0)))
    private fun item(id: String, amount: Double, unit: String = "piece", kcal: Double = 100.0) = MealItem(foodId = id, name = id, amount = amount, unit = unit, grams = 100.0, per100 = listOf(kcal, 5.0, 10.0, 2.0, 1.0, 1.0, 1.0, 300.0), source = "t", conf = "measured")
    private fun rec(b: Body, id: String = newId(), t: Long = 1000, dev: String = "A") = Record(id, b, t, t, dev)

    @Test fun proportion() { val t = Nutrition.of(listOf(200.0, 10.0, 30.0, 4.0, null, 1.0, 1.0, 100.0), 150.0); assertEquals(300.0, t[Nutrient.KCAL], 1e-9); assertEquals(15.0, t[Nutrient.PROTEIN], 1e-9); assertTrue(t.atLeast(Nutrient.FIBRE)); assertFalse(t.atLeast(Nutrient.KCAL)); assertTrue((t + Nutrition.of(List(8) { 1.0 }, 100.0)).atLeast(Nutrient.FIBRE)) }
    @Test fun recipeWaterAndGaps() { val a = food("a", 360.0, 7.0); val b = food("b", null, 20.0); val r = Nutrition.recipe(listOf(a to 100.0, b to 1.0), 300.0); assertEquals(120.0, r[0]!!, 1e-9); assertEquals((7 + .2) / 3, r[1]!!, 1e-9); assertNull(Nutrition.recipe(listOf(a to 100.0, b to 50.0), 300.0)[0]) }
    @Test fun labels() { assertTrue(Nutrition.plausible(listOf(400.0, 10.0, 60.0, 13.0, null, null, null, null))); assertFalse(Nutrition.plausible(listOf(100.0, 50.0, 60.0, 13.0, null, null, null, null))); assertFalse(Nutrition.plausible(listOf(-1.0, null, null, null, null, null, null, null))); assertFalse(Nutrition.plausible(listOf(50.0, 20.0, 20.0, 20.0, null, null, null, null))) }
    @Test fun badAmounts() { val f = food("a", 1.0); for (x in listOf(0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY, 1e9)) assertNull(Nutrition.grams(f, x, "g")); assertNull(Nutrition.grams(f, 1.0, "slice")); assertEquals(125.0, Nutrition.grams(f, 250.0, "ml")!!, 1e-9) }

    private val man = Profile(birthYear = 1990, heightCm = 175.0, sex = Sex.MALE, moves = Moves.SOME, goal = Goal.MAINTAIN)
    @Test fun targets() {
        val s = Targets.suggest(man, 75.0, 2026, 0)!!; assertEquals(1669, s.bmr); assertEquals("1668.75 x 1.375, to the ten", 2290, s.target.kcal); assertEquals(62, s.target.protein); assertEquals(2650, s.target.waterMl.let { it / 50 * 50 })
        val l = Targets.suggest(man.copy(goal = Goal.LOSE), 75.0, 2026, 0)!!; assertTrue(l.target.kcal < s.target.kcal && l.target.kcal >= l.bmr - 10)
        val e = l.target; assertEquals(e.kcal.toDouble(), e.protein * 4.0 + e.carbs * 4 + e.fat * 9, 30.0)
        assertEquals("nobody underweight is told to eat less", 0, Targets.suggest(man.copy(goal = Goal.LOSE), 52.0, 2026, 0)!!.change)
        assertTrue("too little for anybody", Targets.low(1100, Profile(), null, 2026)); assertTrue("under the resting need of 1,669", Targets.low(1500, man, 75.0, 2026)); assertFalse(Targets.low(1670, man, 75.0, 2026)); assertFalse(Targets.low(1500, Profile(), null, 2026)); assertFalse("still being typed", Targets.low(200, man, 75.0, 2026))
        assertNull("not for children", Targets.suggest(man.copy(birthYear = 2012), 45.0, 2026, 0)); assertEquals(listOf(Targets.Missing.AGE, Targets.Missing.HEIGHT, Targets.Missing.WEIGHT), Targets.missing(Profile(), null, 2026))
        for (kg in 35..200 step 5) for (cm in 140..200 step 10) for (g in Goal.entries) { val t = Targets.suggest(man.copy(heightCm = cm.toDouble(), goal = g, moves = Moves.LITTLE, sex = Sex.FEMALE), kg.toDouble(), 2026, 0)!!.target; assertTrue(t.kcal >= 1200 && t.carbs > 0) }
    }
    @Test fun burn() { assertEquals(92, Targets.burn("walk", 30, 2, 73.5)); assertNull(Targets.burn("walk", 30, 2, null)) }

    @Test fun memoryNeedsMoreThanOnce() {
        fun days(n: Int, amount: Double = 3.0) = (0 until n).map { d -> rec(Meal(100 - d, (100L - d) * 86_400_000, MealType.BREAKFAST, listOf(item("idli", amount)))) }
        assertTrue(Memories.notice(days(1), emptyList(), 100).isEmpty()); assertTrue(Memories.notice(days(3), emptyList(), 100).isEmpty())
        val m = Memories.notice(days(8), emptyList(), 100); assertEquals(setOf(MemoryKind.PORTION, MemoryKind.HABIT), m.map { it.kind }.toSet()); assertTrue(m.all { it.state == MemoryState.SUGGESTED && it.evidence.isNotEmpty() })
        assertTrue("a no is remembered", Memories.notice(days(8), m.map { it.copy(state = MemoryState.DISMISSED) }, 100).isEmpty())
        assertNull("suggestions change nothing", Memories.usual(m)("idli")); assertEquals(3.0, Memories.usual(m.map { it.copy(state = MemoryState.CONFIRMED) })("idli")!!.value, 0.0)
        assertTrue("same day does not count twice", Memories.notice((0 until 8).map { rec(Meal(100, 1L, MealType.BREAKFAST, listOf(item("idli", 3.0)))) }, emptyList(), 100).isEmpty())
        var c: Memory? = null; repeat(3) { i -> if (i > 0) assertFalse(Memories.ripe(c!!)); c = Memories.corrected(c, Memories.Change(i * 86_400_000L, "m$i", item("a", 1.0), item("b", 1.0))) }; assertTrue(Memories.ripe(c!!))
    }
    @Test fun insights() {
        val t = Target(0, 2000, 60, 250, 60, 28, 2500); fun meals(n: Int) = (0 until n).map { Meal(it, 0, MealType.LUNCH, listOf(item("x", 1.0, kcal = 1950.0))) }
        assertTrue("too few days, no statement", Insights.find(Insights.period(meals(3), 0, 6), { t }).isEmpty()); val f = Insights.find(Insights.period(meals(5), 0, 6), { t }); assertEquals(5.0, f.first { it.key == "protein_low" }.a, 0.0); assertTrue(f.any { it.key == "energy_steady" })
        assertEquals("days without entries are unknown, not zero", 1950.0, Insights.period(meals(5), 0, 29).average!![Nutrient.KCAL], 1e-6)
    }
    @Test fun trend() { val w = (0..20).map { Weight(it, 0, 80 - it * 0.1 + if (it % 2 == 0) 0.6 else -0.6) }; assertEquals(-0.7, Insights.trend(w).perWeek!!, 0.1); assertNull(Insights.trend(w.take(3)).perWeek); assertNull(Insights.trend(emptyList()).perWeek) }

    @Test fun gate() {
        val g = Gate(FOODS, Parser(FOODS)); val good = """{"intent":"log_meal","meal_type":"breakfast","items":[{"food_name":"idli","quantity":3,"unit":"piece","estimated_grams":null,"confidence":0.92},{"food_name":"sambar","quantity":1,"unit":"cup","estimated_grams":null,"confidence":0.84}],"needs_confirmation":true,"clarification_question":"Was the sambar approximately one cup?"}"""
        val r = g.check("<think>hm</think>$good")!!; val e = r.acts.single() as Act.Eat; assertEquals(listOf("idli", "sambar"), e.items.map { it.food.id }); assertEquals(MealType.BREAKFAST, e.meal); assertNotNull(r.question)
        for (bad in listOf("", "I cannot", "{", "{}", """{"intent":"drop_table"}""", """{"intent":"log_meal","items":"x"}""", """{"intent":"log_meal","items":[]}""", """{"intent":"log_water","water_ml":-5}""", """{"intent":"log_water","water_ml":1e99}""", """{"intent":"answer"}""", "{".repeat(9000))) assertNull(bad, g.check(bad))
        val odd = g.check("""{"intent":"log_meal","items":[{"food_name":"idli","quantity":9999,"unit":"piece","estimated_grams":-4,"confidence":77},{"food_name":"glorp stew","quantity":1,"unit":"bowl"}]}""")!!; val i = (odd.acts[0] as Act.Eat).items[0]; assertTrue(i.grams < 1000 && i.sure <= 1 && i.guessed); assertEquals("glorp stew", odd.unknown.single().name)
    }

    @Test fun kitchen() {
        val b = FOODS["biryani_chicken"] ?: FOODS.exact("chicken biryani")!!; val it = MealItem(foodId = b.id, name = b.en, amount = 1.0, unit = "plate", grams = 300.0, per100 = b.n, source = b.src, conf = b.conf)
        val s = Kitchen.shopping(listOf(Plan(1, MealType.LUNCH, listOf(it)), Plan(2, MealType.LUNCH, listOf(it))), FOODS, emptyMap()); val one = Kitchen.shopping(listOf(Plan(1, MealType.LUNCH, listOf(it))), FOODS, emptyMap()); assertTrue(s.size >= 3); assertEquals(s.size, s.distinctBy { x -> x.foodId }.size); assertEquals(one.size, s.size); assertTrue(Kitchen.shopping(listOf(Plan(1, MealType.LUNCH, listOf(it), eaten = true)), FOODS, emptyMap()).isEmpty())
        val r = Recipe("Mix", 2.0, listOf(item("a", 1.0), item("b", 1.0)), 400.0); assertEquals(100.0, Kitchen.serving("x", r).total[Nutrient.KCAL], 1e-6)
        val ideas = Kitchen.ideas(listOf("egg", "tomato", "onion", "spinach", "rice").mapNotNull { FOODS.search(it, 1).firstOrNull() }, FOODS, emptyList(), Diet.ANY); println("ideas: " + ideas.joinToString { "${it.name} ${it.have}/${it.need}" }); assertTrue(ideas.isNotEmpty())
    }
    @Test fun csvIsSafe() { val c = Backup.csv(listOf(rec(Meal(1, 0, MealType.LUNCH, listOf(item("=cmd()\"x", 1.0)))))); assertTrue(c.contains("\"'=cmd()\"\"x\"")) }
}
