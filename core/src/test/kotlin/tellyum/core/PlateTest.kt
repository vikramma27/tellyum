package tellyum.core

import kotlin.test.*

class PlateTest {
    private fun line(vararg l: Triple<String, Double, Int>) = l.joinToString(", ", "{\"foods\": [", "]}") { "{\"name\": \"${it.first}\", \"count\": ${it.second}, \"grams\": ${it.third}}" }
    private fun show(r: Plate.Result?) = r!!.parts.joinToString(", ") { "${it.food.food.id} ${it.food.amount} ${it.food.unit}" }
    private fun seen(vararg id: String) = id.map { FOODS[it]!! }

    /** What the model really wrote about a plate of mint rice with cut eggs, onion and appalam. */
    @Test fun aRealPlateBecomesSeparateFoods() {
        val r = Plate.read(line(Triple("yellow rice", 1.0, 200), Triple("boiled egg (halves)", 3.0, 80), Triple("sliced onion", 1.0, 15), Triple("crispy snack", 2.0, 10)), FOODS, listOfNotNull(FOODS["pudina_rice"], FOODS["lemon_rice"]))
        assertEquals(4, r!!.parts.size); assertTrue(r.unknown.isEmpty()); assertEquals("rice", r.parts[0].food.food.cat); assertTrue(r.parts[0].others.any { it.cat == "rice" })
        val egg = r.parts[1].food; assertEquals("egg_boiled", egg.food.id); assertEquals(1.5, egg.amount); assertEquals(75.0, egg.grams)
        assertEquals("onion", r.parts[2].food.food.id); assertEquals(15.0, r.parts[2].food.grams); assertEquals("appalam", r.parts[3].food.food.id); assertEquals(2.0, r.parts[3].food.amount) }

    @Test fun riceIsNamedByTheRecogniser() { assertEquals("pudina_rice", Plate.read(line(Triple("green rice", 1.0, 200)), FOODS, seen("idli", "pudina_rice"))!!.parts[0].food.food.id); assertEquals("rice_cooked", Plate.read(line(Triple("white rice", 1.0, 200)), FOODS, seen("pudina_rice"))!!.parts[0].food.food.id); assertEquals("rice_cooked", Plate.read(line(Triple("rice", 1.0, 200)), FOODS)!!.parts[0].food.food.id) }

    @Test fun seedsAreWeighedAndNotCounted() { val f = Plate.read(line(Triple("pumpkin seeds", 120.0, 15)), FOODS)!!.parts.single().food; assertEquals("pumpkin_seed", f.food.id); assertTrue(f.grams <= 30, "${f.grams}") }

    @Test fun nonsenseWeightsFallBackToAUsualHelping() { val f = Plate.read(line(Triple("sambar", 1.0, 9000)), FOODS)!!.parts.single().food; assertEquals(150.0, f.grams); assertEquals(150.0, Plate.read(line(Triple("sambar", 1.0, 2)), FOODS)!!.parts.single().food.grams) }

    @Test fun theSameFoodTwiceIsOneFood() { assertEquals("egg_boiled 1.5 piece", show(Plate.read(line(Triple("boiled egg", 1.0, 50), Triple("half boiled egg", 1.0, 25)), FOODS))); assertEquals("idli 2.0 piece", show(Plate.read(line(Triple("idli", 2.0, 80), Triple("idli", 2.0, 80)), FOODS))) }

    @Test fun dishwareIsNoFoodAndUnfinishedAnswersCount() { assertNull(Plate.read("{\"foods\": [{\"name\": \"plate\", \"count\": 1, \"grams\": 0}]}", FOODS)); assertEquals("idli 2.0 piece", show(Plate.read("{\"foods\": [{\"name\": \"idli\", \"count\": 2, \"grams\": 80}, {\"name\": \"cocon", FOODS))); assertNull(Plate.read("sorry", FOODS)) }

    @Test fun aStrangeWordIsKeptAndNotGuessed() { val r = Plate.read(line(Triple("glorpal", 1.0, 80)), FOODS)!!; assertTrue(r.parts.isEmpty()); assertEquals(listOf("glorpal"), r.unknown) }
}
