package tellyum.core

import org.junit.Assert.*
import org.junit.Test

/** Somebody with an allergy must never take silence for "safe". */
class AllergyTest {
    private fun own(id: String, has: List<String> = emptyList(), told: Boolean? = null, traces: List<String> = emptyList()) = Food("own:$id", id, n = List(8) { 1.0 }, allergens = has, told = told, traces = traces)
    private fun item(f: Food) = MealItem(foodId = f.id, name = f.en, amount = 1.0, unit = "g", grams = 50.0, per100 = f.n, source = f.src, conf = f.conf)
    private fun pot(vararg i: MealItem) = Recipe("Pot", 2.0, i.toList())

    @Test fun whatNobodySaidIsNotSafe() { assertTrue(own("a").unsaid); assertFalse("looked, and found nothing", own("a", told = true).unsaid); assertFalse(own("a", listOf("milk")).unsaid); assertFalse("the list of the app names them", FOODS["idli"]!!.unsaid) }
    @Test fun aRecipeCarriesWhatItsIngredientsCarry() { val nut = own("chutney", listOf("peanut")); val crumb = own("crumb", told = true, traces = listOf("sesame", "peanut")); val f = Kitchen.asFood("r", pot(item(nut), item(crumb)), FOODS.with(listOf(nut, crumb)), emptyMap()); assertEquals(listOf("peanut"), f.allergens); assertEquals("contained is not also a trace", listOf("sesame"), f.traces); assertFalse(f.unsaid) }
    @Test fun oneUnknownIngredientMakesThePotUnknown() { val x = own("powder"); val k = FOODS.with(listOf(x)); assertTrue(Kitchen.asFood("r", pot(item(FOODS["idli"]!!), item(x)), k, emptyMap()).unsaid); assertTrue("written in by hand", Kitchen.asFood("r", pot(item(x).copy(foodId = null)), k, emptyMap()).unsaid) }
    @Test fun aRecipeInARecipe() { val nut = own("n", listOf("nuts")); val k = FOODS.with(listOf(nut)); val a = pot(item(nut)); val b = pot(item(nut).copy(foodId = "recipe:a")); assertEquals(listOf("nuts"), Kitchen.asFood("b", b, k, mapOf("a" to a, "b" to b)).allergens); val ring = pot(item(nut).copy(foodId = "recipe:ring")); assertTrue("one that contains itself ends", Kitchen.asFood("ring", ring, k, mapOf("ring" to ring)).unsaid) }
    @Test fun thePacketSaysTraces() { fun read(more: String) = Packets.food("own:p", Packets.read("{\"code\":\"8901719101038\",\"product\":{\"code\":\"8901719101038\",\"product_name\":\"Biscuits\",\"nutriments\":{\"energy-kcal_100g\":460}$more}}", "8901719101038")!!, null)
        read(",\"allergens_tags\":[\"en:milk\"],\"traces_tags\":[\"en:peanuts\",\"en:milk\"]").let { assertEquals(listOf("milk"), it.allergens); assertEquals(listOf("peanut"), it.traces) }; assertTrue("an empty list is no promise", read("").unsaid); assertTrue("traces alone do not tell the contents", read(",\"traces_tags\":[\"en:nuts\"]").unsaid) }
    @Test fun olderRecordsStillOpen() { val f = json.decodeFromString<Food>("{\"id\":\"own:a\",\"en\":\"A\",\"n\":[1,null,null,null,null,null,null,null]}"); assertTrue(f.unsaid); assertEquals(own("a", told = true), json.decodeFromString<Food>(json.encodeToString(Food.serializer(), own("a", told = true)))) }
}
