package tellyum.core

import org.junit.Assert.*
import org.junit.Test

class PlateTest {
    private fun line(vararg l: Triple<String, Double, Int>) = l.joinToString(", ", "{\"foods\": [", "]}") { "{\"name\": \"${it.first}\", \"count\": ${it.second}, \"grams\": ${it.third}}" }
    private fun show(r: Plate.Result?) = r!!.parts.joinToString(", ") { "${it.food.food.id} ${it.food.amount} ${it.food.unit}" }
    private fun seen(vararg id: String) = id.map { FOODS[it]!! }

    /** What the model really wrote about a plate of mint rice with cut eggs, onion and appalam. */
    @Test fun aRealPlateBecomesSeparateFoods() {
        val r = Plate.read(line(Triple("yellow rice", 1.0, 200), Triple("boiled egg (halves)", 3.0, 80), Triple("sliced onion", 1.0, 15), Triple("crispy snack", 2.0, 10)), FOODS, listOfNotNull(FOODS["pudina_rice"], FOODS["lemon_rice"]))
        assertEquals(4, r!!.parts.size); assertTrue(r.unknown.isEmpty()); assertEquals("rice", r.parts[0].food.food.cat); assertTrue(r.parts[0].others.any { it.cat == "rice" })
        val egg = r.parts[1].food; assertEquals("egg_boiled", egg.food.id); assertEquals(1.5, egg.amount, .01); assertEquals(75.0, egg.grams, .01)
        assertEquals("onion", r.parts[2].food.food.id); assertEquals(15.0, r.parts[2].food.grams, .01); assertEquals("appalam", r.parts[3].food.food.id); assertEquals(2.0, r.parts[3].food.amount, .01) }

    @Test fun riceIsNamedByTheRecogniser() { assertEquals("pudina_rice", Plate.read(line(Triple("green rice", 1.0, 200)), FOODS, seen("idli", "pudina_rice"))!!.parts[0].food.food.id); assertEquals("rice_cooked", Plate.read(line(Triple("white rice", 1.0, 200)), FOODS, seen("pudina_rice"))!!.parts[0].food.food.id); assertEquals("rice_cooked", Plate.read(line(Triple("rice", 1.0, 200)), FOODS)!!.parts[0].food.food.id) }

    @Test fun seedsAreWeighedAndNotCounted() { val f = Plate.read(line(Triple("pumpkin seeds", 120.0, 15)), FOODS)!!.parts.single().food; assertEquals("pumpkin_seed", f.food.id); assertTrue("${f.grams}", f.grams <= 30) }

    @Test fun nonsenseWeightsFallBackToAUsualHelping() { val f = Plate.read(line(Triple("sambar", 1.0, 9000)), FOODS)!!.parts.single().food; assertEquals(150.0, f.grams, .01); assertEquals(150.0, Plate.read(line(Triple("sambar", 1.0, 2)), FOODS)!!.parts.single().food.grams, .01) }

    @Test fun theSameFoodTwiceIsOneFood() { assertEquals("egg_boiled 1.5 piece", show(Plate.read(line(Triple("boiled egg", 1.0, 50), Triple("half boiled egg", 1.0, 25)), FOODS))); assertEquals("idli 2.0 piece", show(Plate.read(line(Triple("idli", 2.0, 80), Triple("idli", 2.0, 80)), FOODS))) }

    @Test fun dishwareIsNoFoodAndUnfinishedAnswersCount() { assertNull(Plate.read("{\"foods\": [{\"name\": \"plate\", \"count\": 1, \"grams\": 0}]}", FOODS)); assertEquals("idli 2.0 piece", show(Plate.read("{\"foods\": [{\"name\": \"idli\", \"count\": 2, \"grams\": 80}, {\"name\": \"cocon", FOODS))); assertNull(Plate.read("sorry", FOODS)) }

    /** All of these stood in real answers about real plates. */
    @Test fun wordsOfRealAnswers() { fun one(s: String) = Plate.read(line(Triple(s, 1.0, 80)), FOODS)?.parts?.singleOrNull()?.food?.food?.id
        assertEquals("egg_boiled", one("hard-boiled egg")); assertEquals("egg_boiled", one("hard-boiled eggs")); assertEquals("curd", one("yogurt_dip")); assertEquals("rice_cooked", one("white_rice")); assertNull(one("cilantro")); assertNull(one("mint leaves")); assertNull(one("spices")); assertEquals("onion", one("sliced onions"))
        val r = Plate.read(line(Triple("curry (left)", 1.0, 200), Triple("curry (right)", 1.0, 200)), FOODS, listOfNotNull(FOODS["sambar"], FOODS["chicken_curry"], FOODS["veg_kurma"]))!!; assertEquals("two bowls are two foods", 2, r.parts.size)
        val o = Plate.read(line(Triple("curd or raita", 1.0, 80)), FOODS)!!.parts.single(); assertEquals("curd", o.food.food.id); assertTrue(o.others.any { it.id == "raita" }) }

    @Test fun lookAlikesAreOfferedLikeliestFirst() {
        val p = Plate.read(line(Triple("tandoori chicken", 2.0, 200)), FOODS, listOfNotNull(FOODS["idli"], FOODS["chicken_65"], FOODS["pepper_chicken"]))!!.parts.single(); assertEquals("tandoori_chicken", p.food.food.id)
        assertEquals(listOf("chicken_65", "pepper_chicken"), p.others.take(2).map { it.id }); assertTrue(p.others.any { it.id == "barbecue_chicken" }); assertTrue(p.others.size in 5..7)
        // "Spicy chicken" says too little: then the recogniser decides.
        assertEquals("chilli_chicken", Plate.read(line(Triple("spicy chicken", 1.0, 200)), FOODS, listOfNotNull(FOODS["chilli_chicken"]))!!.parts.single().food.food.id) }

    @Test fun theSecondLookOnlyAddsOtherFoods() { val a = Plate.read(line(Triple("tandoori chicken", 2.0, 200), Triple("rice", 1.0, 200)), FOODS)!!; val b = Plate.read(line(Triple("grilled chicken", 2.0, 200), Triple("white rice", 1.0, 200), Triple("lemon", 1.0, 20)), FOODS)
        assertEquals(listOf("lemon"), Plate.also(a, b).map { it.food.food.id }); assertTrue(Plate.also(a, null).isEmpty()) }

    @Test fun everyLookAlikeExists() { val gone = listOf("tandoori_chicken", "chicken_curry", "mutton_chukka", "fish_fry", "paneer_tikka", "paneer_butter_masala", "gobi_65", "chicken_biryani", "veg_fried_rice").flatMap { Plate.alike(FOODS[it]!!) }.filter { FOODS[it] == null && it != "dragon_chicken" }; assertTrue("$gone", gone.isEmpty()) }

    @Test fun aStrangeWordIsKeptAndNotGuessed() { val r = Plate.read(line(Triple("glorpal", 1.0, 80)), FOODS)!!; assertTrue(r.parts.isEmpty()); assertEquals(listOf("glorpal"), r.unknown) }
}
