package tellyum.core

import org.junit.Assert.*
import org.junit.Test

/** Dishes that are in no list: an ingredient and a way of cooking. */
class BlendTest {
    private fun of(s: String) = FOODS.exact(s) ?: FOODS.made(s) ?: throw AssertionError("not known: $s")
    @Test fun ingredientAndMethod() {
        for (s in listOf("beetroot sambar", "kambu dosa", "mushroom biryani", "ridge gourd chutney", "prawn biryani", "radish poriyal", "carrot juice", "chettinad mutton curry", "sapota milkshake", "பீட்ரூட் சாம்பார்", "cabbage kootu", "grilled fish", "cheese omelette")) { val f = of(s); println("$s -> ${f.id} ${f.n.take(4)} ${f.diet} ${f.src}"); assertTrue(s, Nutrition.plausible(f.n)); assertNotNull(s, Nutrition.grams(f, f.def.value, f.def.name)) }
        assertEquals("meat", of("chettinad mutton curry").diet); assertTrue("shellfish stays a warning", FOODS["prawn_raw"]!!.allergens.all { it in of("prawn biryani").allergens }); assertEquals("estimated", of("beetroot sambar").conf)
    }
    @Test fun sameAgainFromItsId() { val f = of("beetroot sambar"); assertEquals(f, FOODS[f.id]) }
    @Test fun theDishItself() { assertEquals("upma", of("rava upma").id); for ((a, b) in listOf("puli sadham" to "tamarind_rice", "burger" to "veg_burger", "chiken briyani" to "chicken_biryani", "godhumai dosay" to of("godhumai dosai").id)) assertEquals(a, b, of(a).id) }
    @Test fun nothingOutOfNothing() { for (s in listOf("idli sambar", "sambar", "car fry", "office biryani", "rice water", "good curry", "my sambar", "dosa chutney", "monday rice")) assertNull(s, FOODS.made(s)) }
    @Test fun inASentence() { val e = Parser(FOODS).read("rice with beetroot sambar and 2 idli sambar").filterIsInstance<Act.Eat>().single(); println(e.items.map { it.food.id }); assertTrue(e.items.any { it.food.id == "mix:beetroot sambar" }); assertTrue(e.items.any { it.food.id == "idli" }) }
}
