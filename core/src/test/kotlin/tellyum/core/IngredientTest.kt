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
    /** kitchen.txt: 610 things that Indian kitchens cook with, and some of their names in other languages. Nothing in it may drop out, and each name has to bring its own food first. */
    @Test fun theWholeKitchen() {
        val wrong = ArrayList<String>(); var names = 0; val lines = javaClass.getResource("/kitchen.txt")!!.readText().lines().filter { it.isNotBlank() && it[0] != '#' }
        for (l in lines) {
            val w = l.split('|'); val may = w[3].split(' ')
            for (id in may) if (FOODS[id]?.isIngredient() != true) wrong += "$id: not there, or nothing to cook with"
            for (n in w.take(3).distinct()) { names++; val got = FOODS.pantry(n, 5).firstOrNull()?.id; if (got !in may) wrong += "$n: $got, not ${w[3]}" }
        }
        println("KITCHEN ${lines.size} things, $names names, ${wrong.size} wrong"); assertTrue("${lines.size}", lines.size >= 610); assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }
    /** Cooked rice, a poriyal or a fried fish is nothing to cook with, whatever is typed. */
    @Test fun noDishAmongThem() {
        val pot = FOODS.builtIn.filter { it.isIngredient() }; val dishes = FOODS.builtIn.filter { !it.isIngredient() }; println("KITCHEN ${pot.size} ingredients, ${dishes.size} dishes")
        for (f in pot) assertTrue("${f.id} is cooked", f.state != "cooked" || f.id == "egg_boiled")
        for (s in "rice_cooked rice_brown_cooked millet_cooked pasta_cooked potato_boiled chickpeas_boiled soya_chunks vadam appalam chicken_curry fish_fry beans_poriyal chana_sundal dosa".split(' ')) FOODS[s]?.let { assertFalse(s, it.isIngredient()) }
        for (f in dishes.filterIndexed { i, _ -> i % 4 == 0 }) for (n in setOf(f.en, f.ta)) for (g in FOODS.pantry(n) + FOODS.ingredients(n)) assertTrue("$n: ${g.id}", g.isIngredient())
        assertEquals("a raw egg before a boiled one", "egg_raw", FOODS.pantry("egg")[0].id)
    }
    /** Every name of an ingredient leads to it in the kitchen, or to the foods the word can mean. */
    @Test fun everyNameFindsItsOwn() {
        val raw = FOODS.forCooking(); val wrong = ArrayList<String>(); var n = 0
        for (f in FOODS.builtIn) if (f.isIngredient()) for (a in listOf(f.en, f.ta) + f.alias + f.other + f.said.keys) { n++; val may = FOODS.choices(a); val got = raw.exact(a); if (if (may.isEmpty()) got?.id != f.id else got?.id != may[0].id) wrong += "$a of ${f.id}: ${got?.id}, ${may.map { it.id }}" }
        println("KITCHEN $n names, ${wrong.size} wrong"); assertTrue(wrong.take(60).joinToString("\n"), wrong.isEmpty())
    }
    /** A word with two meanings shows both, the likelier one first. */
    @Test fun wordsWithTwoMeanings() {
        for ((w, ids) in listOf("corn flour" to "corn_flour corn_flour_whole", "chola maavu" to "cholam_flour corn_flour", "சோள மாவு" to "cholam_flour corn_flour", "karamani" to "karamani_raw long_beans", "saunf" to "fennel anise_seed", "cheese curd" to "chenna paneer", "kaalan" to "mushroom oyster_mushroom", "avarakkai" to "avarakkai mochai_fresh", "tuna" to "tuna_raw skipjack_raw"))
            assertEquals(w, ids.split(' '), FOODS.pantry(w).take(2).map { it.id })
        assertTrue(FOODS.choices("basmati").first().id == "rice_white_raw"); assertTrue(FOODS.choices("turmeric").isEmpty())
    }
    /** A name in another language counts only as written, and never where it is an everyday word. */
    @Test fun foreignNamesDoNotGuess() {
        assertEquals("brinjal", FOODS.exact("vankaya")?.id); assertNull(FOODS.near("vankiya"))
        for (f in FOODS.builtIn) for (o in f.other) if (' ' !in o) assertFalse("$o for ${f.id}", o in Common.WORDS || o in Words.STOP || o in Words.UNITS)
    }
    /** The same names in the diary still mean what lies on the plate. */
    @Test fun atTheTableTheyAreDishes() {
        for (s in listOf("mackerel", "hilsa", "thinai", "kabuli chana", "goat trotters", "pirandai", "mudakathan keerai", "murrel")) { val f = Parser(FOODS).read("I had $s for lunch").filterIsInstance<Act.Eat>().firstOrNull()?.items?.firstOrNull()?.food; assertNotNull(s, f); assertNotEquals("$s: ${f!!.id}", "raw", f.state) }
    }
    @Test fun spicesHaveSmallUnits() {
        for (s in "bay_leaf curry_leaves cinnamon cloves cardamom star_anise kalpasi nutmeg mace asafoetida turmeric cumin mustard_seed fennel fenugreek_seed pepper salt dry_chilli saffron ajwain".split(' ')) { val f = FOODS[s]!!; assertTrue(s, f.units.any { it.name in setOf("pinch", "leaf", "piece", "sprig") }); assertNotNull(s, Nutrition.grams(f, 1.0, "tsp") ?: Nutrition.grams(f, 1.0, "leaf")); assertTrue(s, Nutrition.grams(f, f.def.value, f.def.name)!! < 8) }
        assertEquals(15.0, Nutrition.grams(FOODS["ginger_garlic_paste"]!!, 1.0, "tbsp")!!, .01); assertNull("nobody eats a spoon of dosa", Nutrition.grams(FOODS["dosa"]!!, 1.0, "tbsp"))
    }
}
