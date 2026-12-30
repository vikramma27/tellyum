package tellyum.core

import org.junit.Assert.*
import org.junit.Test

/** What goes into a pot, for writing down a recipe. */
class IngredientTest {
    @Test fun potOrPlate() {
        for (s in "rice_white_raw toor_dal_raw onion tomato gingelly_oil ghee turmeric salt sugar jaggery milk curd paneer chicken_raw mutton_raw egg_raw prawn_raw water bay_leaf curry_leaves cinnamon coconut coconut_milk rava maida cashew raisins bread_white tamarind".split(' ')) assertTrue(s, FOODS[s]!!.isIngredient())
        for (s in "idli sambar dosa rasam chicken_biryani filter_coffee tea coconut_chutney veg_puff laddu murukku curd_rice chicken_curry omelette fish_oil cola".split(' ')) FOODS[s]?.let { assertFalse(s, it.isIngredient()) }
        assertFalse("a food of one's own is not known to be one", Food("x", "Mine", n = List(8) { 0.0 }).isIngredient())
    }
    @Test fun findsThem() {
        for ((a, b) in listOf("bay" to "bay_leaf", "bay leaf" to "bay_leaf", "3 bay leaves" to "bay_leaf", "briyani leaf" to "bay_leaf", "biryani ilai" to "bay_leaf", "பிரியாணி இலை" to "bay_leaf", "pattai" to "cinnamon", "krambu" to "cloves", "elakkai" to "cardamom", "star anise" to "star_anise", "annasi poo" to "star_anise", "kalpasi" to "kalpasi", "jathikai" to "nutmeg", "karuveppilai" to "curry_leaves", "perungayam" to "asafoetida", "omam" to "ajwain", "ginger garlic paste" to "ginger_garlic_paste",
            "salt" to "salt", "oil" to "sunflower_oil", "onion" to "onion", "toor dal" to "toor_dal_raw", "vara milagai" to "dry_chilli", "rice flour" to "rice_flour", "chicken" to "chicken_lean_raw", "egg" to "egg_raw", "water" to "water", "thengai" to "coconut", "pumpkin seeds" to "pumpkin_seed")) assertEquals(a, b, FOODS.ingredients(a, 5).firstOrNull()?.id)
        for (s in listOf("rice", "sambar", "chicken", "a", "idli", "curry", "tomato")) assertTrue(s, FOODS.ingredients(s, 30).all { it.isIngredient() })
        assertTrue(FOODS.ingredients("sambar", 5).any { it.id == "sambar_powder" }); assertTrue(FOODS.ingredients("", 5).isEmpty()); assertEquals(3, FOODS.ingredients("ma", 3).size)
    }
    @Test fun spicesHaveSmallUnits() {
        for (s in "bay_leaf curry_leaves cinnamon cloves cardamom star_anise kalpasi nutmeg mace asafoetida turmeric cumin mustard_seed fennel fenugreek_seed pepper salt dry_chilli saffron ajwain".split(' ')) { val f = FOODS[s]!!; assertTrue(s, f.units.any { it.name in setOf("pinch", "leaf", "piece", "sprig") }); assertNotNull(s, Nutrition.grams(f, 1.0, "tsp") ?: Nutrition.grams(f, 1.0, "leaf")); assertTrue(s, Nutrition.grams(f, f.def.value, f.def.name)!! < 8) }
        assertEquals(15.0, Nutrition.grams(FOODS["ginger_garlic_paste"]!!, 1.0, "tbsp")!!, .01); assertNull("nobody eats a spoon of dosa", Nutrition.grams(FOODS["dosa"]!!, 1.0, "tbsp"))
    }
}
