package tellyum.core

import org.junit.Assert.*
import org.junit.Test

class RecipeTellerTest {
    private val teller = RecipeTeller(FOODS)
    private fun talk(vararg turns: String): Pair<Told, List<Did>> { var t = Told(); val d = ArrayList<Did>(); for (x in turns) { val r = teller.tell(t, x); t = r.told; d += r.did }; return t to d }
    private fun pot(t: Told) = t.pot.joinToString("; ") { "${it.item.foodId} ${it.item.amount} ${it.item.unit}${if (it.how == How.SAID) "" else " " + it.how}" }

    /** What is wrong with the result, or nothing. */
    private fun wrong(want: String, t: Told, did: List<Did>): List<String> {
        val bad = ArrayList<String>(); val left = t.pot.toMutableList(); var odd = 0; var serves = false; var named = false; var steps = false; var cooked = false; var save = false
        for (w in want.split(';').map { it.trim() }.filter { it.isNotEmpty() }) when {
            w.startsWith("name=") -> { named = true; if (!t.name.equals(w.drop(5), true)) bad += "name is '${t.name}'" }
            w.startsWith("serves=") -> { serves = true; if (t.serves != w.drop(7).toDouble()) bad += "serves ${t.serves}" }
            w.startsWith("cooked=") -> { cooked = true; if (t.cooked != w.drop(7).toDouble()) bad += "cooked ${t.cooked}" }
            w == "steps" -> { steps = true; if (t.steps.isEmpty()) bad += "no steps" }
            w == "save" -> { save = true; if (did.none { it == Did.Save }) bad += "not saved" }
            w.startsWith("dish=") -> { odd++; if (t.odd.none { it.word == w.drop(5) }) bad += "does not ask about ${w.drop(5)}" }
            w.startsWith("odd=") -> { odd++; if (t.odd.none { it.word == w.drop(4) }) bad += "odd ${t.odd}" }
            else -> { val p = w.split(' '); val ids = p[0].split('/'); val i = left.indexOfFirst { it.item.foodId in ids }
                if (i < 0) { if ("odd" in ids && t.odd.isNotEmpty()) odd++ else bad += "no ${p[0]}" } else { val x = left.removeAt(i); val u = p.getOrNull(2)
                    if (p[1] == "?") { if (x.how != How.OPEN) bad += "${p[0]} should be asked" } else if (p[1] == "~") { if (!x.how.guessed || x.how == How.OPEN) bad += "${p[0]} ${x.how}" }
                    else if (Math.abs(x.item.amount - p[1].toDouble()) > .01 || (if (u == "#") x.item.unit !in setOf("piece", "medium", "small", "large", "leaf", "clove", "stick", "slice") else x.item.unit != u) || x.how == How.OPEN) bad += "${p[0]} ${x.item.amount} ${x.item.unit} ${x.how}" } } }
        left.forEach { bad += "extra ${it.item.foodId}" }; if (t.odd.size > odd) bad += "asks about ${t.odd.map { it.word }}"; if (!serves && t.serves != null) bad += "serves ${t.serves}"; if (!named && t.name.isNotEmpty()) bad += "name '${t.name}'"; if (!steps && t.steps.isNotEmpty()) bad += "steps ${t.steps}"; if (!cooked && t.cooked != null) bad += "cooked ${t.cooked}"; if (!save && did.any { it == Did.Save }) bad += "saved without a yes"
        return bad
    }
    private fun score(file: String): Pair<Int, Int> { var part = ""; val good = LinkedHashMap<String, IntArray>(); for (l in javaClass.getResourceAsStream("/$file")!!.bufferedReader().readLines()) { if (l.startsWith("# ---")) part = l.drop(6); if (l.isBlank() || l.startsWith("#")) continue
        val (say, want) = l.split(" => "); val (t, d) = talk(*say.split(" >> ").toTypedArray()); val bad = wrong(want, t, d); val g = good.getOrPut(part) { IntArray(2) }; g[1]++; if (bad.isEmpty()) g[0]++ else println("TOLD wrong: $say\n     TOLD $bad  has: ${pot(t)}") }
        good.forEach { (k, v) -> println("TOLD $file $k: ${v[0]} of ${v[1]}") }; return good.values.sumOf { it[0] } to good.values.sumOf { it[1] } }

    @Test fun theSealedRecipes() { val (g, n) = score("told-recipes.txt"); println("TOLD all: $g of $n"); assertTrue("at least 60 told recipes", n >= 60); assertTrue("$g of $n", g >= n * .9) }

    @Test fun theSecondSet() { val (g, n) = score("told-recipes-2.txt"); println("TOLD second: $g of $n"); assertTrue("$g of $n", g >= n * .7) }

    @Test fun theNames() { val (g, n) = score("told-names.txt"); println("TOLD names: $g of $n"); assertTrue("at least 100 names", n >= 100); assertTrue("$g of $n", g >= n * .9) }
    @Test fun theThirdRecipes() { val (g, n) = score("told-recipes-3.txt"); println("TOLD third: $g of $n"); assertTrue("at least 30 recipes", n >= 30); assertTrue("$g of $n", g >= n * .9) }

    /** Its first score, 44 of 50, is the honest one. */
    @Test fun theFreshSet() { val (g, n) = score("told-fresh.txt"); println("TOLD fresh: $g of $n"); assertTrue("$g of $n", g >= 44) }

    @Test fun theOwnersOwnWords() { val (t, _) = talk("2 medium glasses of water, 3 biryani leaves, a pinch of salt, 1 tablespoon of turmeric"); assertEquals(listOf("water", "bay_leaf", "salt", "turmeric"), t.items.map { it.foodId }); assertEquals(500.0, t.items[0].grams, 1.0); assertEquals(9.0, t.items[3].grams, .1); assertTrue("a medium glass is a guess", t.pot[0].how.guessed); assertTrue(t.pot[2].how.guessed); assertEquals(What.MORE, t.want.what) }

    /** One question at a time, and nothing is saved without a clear yes. */
    @Test fun oneQuestionAtATime() { var t = Told(); fun say(s: String): List<Did> { val r = teller.tell(t, s); t = r.told; return r.did }
        say("1 cup rice, onions, 2 spoons of glorpal"); assertEquals(Want(What.ODD, "glorpal"), t.want); t = teller.solve(t, "glorpal", FOODS["ghee"]!!).told; assertEquals("the amount said for the word stays", 2.0, t.items.last().amount, .001)
        assertEquals(What.AMOUNT, t.want.what); say("2"); assertEquals(What.MORE, t.want.what); say("no"); assertEquals(What.SERVES, t.want.what); say("just me"); assertEquals(1.0, t.serves!!, .0); assertEquals(What.NAME, t.want.what); say("call it Sunday rice"); assertEquals("Sunday rice", t.name); assertEquals(What.SAVE, t.want.what)
        assertTrue(say("hmm").none { it == Did.Save }); assertTrue(say("that's all").none { it == Did.Save }); assertTrue(say("no").isEmpty()); assertEquals(What.CHANGE, t.want.what); say("make the ghee half"); assertEquals(1.0, t.items.last().amount, .001); assertEquals(What.SAVE, t.want.what); assertEquals(listOf(Did.Save), say("yes, save it")) }

    @Test fun aStrangeAmountIsAskedOnce() { val (t, _) = talk("1 cup rice, 4 tablespoons of salt. For 2 people. Call it Salt rice"); assertEquals(What.DOUBT, t.want.what); val y = teller.tell(t, "yes"); assertTrue(y.did.isEmpty()); assertEquals(What.SAVE, y.told.want.what); assertEquals(What.AMOUNT, teller.tell(t, "no").told.want.what) }
    @Test fun saltGrowsWithThePot() { val (a, _) = talk("1 cup rice, salt to taste"); val b = teller.tell(a, "2 litres of water").told; assertTrue(b.items[1].grams > a.items[1].grams); val c = teller.touch(b, b.items[1].copy(amount = 1.0, grams = 6.0)); assertEquals(How.SAID, c.pot[1].how); assertEquals(6.0, teller.tell(c, "1 litre milk").told.items[1].grams, .01) }
    @Test fun notKnowingIsAllowed() { val (t, _) = talk("rice", "I don't know"); assertEquals(How.GUESS, t.pot[0].how); val (u, d) = talk("2 cups rice, 1 litre water", "that's all", "no idea"); assertTrue(d.any { it is Did.Serves && it.guessed }); assertNotNull(u.serves) }
    @Test fun stepsStayWordForWord() { val (t, _) = talk("1 cup rice, 2 cups water. Wash the rice, add the water and cook it for 10 minutes on a low flame. Then rest it."); assertEquals(listOf("Wash the rice, add the water and cook it for 10 minutes on a low flame", "Rest it"), t.steps); assertEquals(2, t.pot.size); val r = teller.recipe(t.copy(name = "Rice", serves = 2.0)); assertTrue(r.steps.contains("low flame")) }
    @Test fun nothingOutOfNothing() { for (s in listOf("hello", "how are you", "what can you do", "வணக்கம்", "???", "the weather is nice today", "ok")) { val (t, d) = talk(s); assertTrue("$s: ${pot(t)}", t.pot.isEmpty()); assertTrue(s, d.none { it == Did.Save }) } }
    @Test fun aRecipeThatCounts() { val (t, _) = talk("1 cup rice, 1 onion, 2 bay leaves, 5 curry leaves, 1 tbsp oil, a pinch of asafoetida. For 2 people"); val v = Kitchen.per100(teller.recipe(t)); assertNotNull("a leaf without values must not hide the energy", v[0]); val k = Kitchen.serving("x", teller.recipe(t)).total[Nutrient.KCAL]; assertTrue("$k", k in 380.0..460.0) }

    /** The likelier meaning goes in, the other is one touch away and keeps the amount. */
    @Test fun wordsWithTwoMeanings() {
        for ((say, id, other) in listOf(Triple("a handful of coriander", "coriander_leaves", "coriander_seed"), Triple("1 teaspoon coriander", "coriander_seed", "coriander_leaves"), Triple("2 mangoes", "mango", "raw_mango"), Triple("half teaspoon chilli powder, 1 teaspoon mustard, 2 mangoes", "raw_mango", "mango"), Triple("2 peppers", "capsicum", "pepper"), Triple("1 teaspoon pepper", "pepper", "capsicum"), Triple("4 chillies", "green_chilli", "dry_chilli"), Triple("1 teaspoon chilli", "chilli_powder", "green_chilli"), Triple("1 cup urad", "urad_dal_raw", "black_urad"))) {
            val (t, _) = talk(say); val p = t.pot.last(); assertEquals(say, id, p.item.foodId); assertEquals(say, other, p.other); assertTrue(say, t.odd.isEmpty()) }
        val (t, _) = talk("1 cup urad"); val g = teller.turn(t, t.pot[0].item.id).told; assertEquals("black_urad", g.pot.single().item.foodId); assertEquals(1.0, g.items[0].amount, .001); assertEquals("and back", "urad_dal_raw", teller.turn(g, g.pot[0].item.id).told.items.single().foodId)
        val (u, _) = talk("1 cup coriander", "no, coriander seeds"); assertEquals(listOf("coriander_seed"), u.items.map { it.foodId }); assertNull("a name with one meaning offers nothing", talk("1 teaspoon coriander seeds").first.pot[0].other)
        val (v, _) = talk("4 dry chillies, 1 onion", "remove the chillies"); assertEquals(listOf("onion"), v.items.map { it.foodId }) }
    @Test fun noCanPutRight() { for (s in listOf("no it is moong dal", "no, moong dal", "no, I mean moong dal", "sorry, moong dal")) assertEquals(s, listOf("moong_dal_raw" to 1.0), talk("1 cup dal", s).first.items.map { it.foodId to it.amount }); assertEquals(listOf("onion"), talk("1 onion, 1 spoon ghee", "no ghee").first.items.map { it.foodId }) }
    @Test fun aFinishedDishIsAskedOnce() { val (t, _) = talk("1 cup rice, 1 cup sambar"); assertEquals(Want(What.ODD, "sambar"), t.want); val y = teller.tell(t, "yes, leftover").told; assertEquals(1.0, y.items.last().amount, .001); assertEquals("sambar", y.items.last().foodId); assertEquals(What.MORE, y.want.what)
        val n = teller.tell(t, "no").told; assertEquals(listOf("rice_white_raw"), n.items.map { it.foodId }); assertTrue(n.odd.isEmpty()); val again = teller.tell(n, "2 cups sambar").told; assertTrue("not asked twice", again.odd.isEmpty()); assertEquals("sambar", again.items.last().foodId) }
    @Test fun aQuestionInBetweenChangesNothing() { val (t, _) = talk("1 cup urad dal, 2 onions"); val a = teller.tell(t, "how much protein is in urad dal?"); assertEquals(t.pot, a.told.pot); assertEquals(t.want, a.told.want); assertEquals(listOf(Nutrient.PROTEIN), a.did.filterIsInstance<Did.Fact>().map { it.n }); assertEquals("urad_dal_raw", (a.did[0] as Did.Fact).food?.id)
        val b = teller.tell(t, "how many onions are in it?"); assertEquals(t.pot, b.told.pot); assertEquals("onion", (b.did.single() as Did.Fact).food?.id); assertNull((teller.tell(t, "how many calories so far").did.single() as Did.Fact).food) }
    @Test fun nearThingsNeverJoin() { for ((say, n) in listOf("2 green chillies, 1 cup green peas" to 2, "1 cup coconut, 1 cup coconut milk, 1 spoon coconut oil" to 3, "1 cup rice, 1 cup rice flour" to 2, "1 onion, 1 spoon onion powder" to 2, "1 cup milk, 2 spoons milk powder" to 2, "1 inch ginger, 1 spoon ginger garlic paste" to 2, "1 spoon mustard, 1 spoon mustard oil" to 2, "1 cup corn, 1 spoon corn flour" to 2, "1 egg, 2 egg whites" to 2)) { val (t, _) = talk(say); assertEquals("$say: ${pot(t)}", n, t.pot.size) } }
    /** 200 g of cooked rice are not 200 g of raw rice: that would nearly triple the count. */
    @Test fun cookedWeightIsNotRawWeight() { for ((say, most) in listOf("200 g cooked rice" to 320.0, "1 cup cooked rice" to 320.0, "200 grams boiled potato" to 220.0, "200 g cooked toor dal" to 320.0, "200 g boiled moong dal" to 320.0, "200 g boiled chickpeas" to 380.0)) { val (t, _) = talk(say); println("TOLD $say -> ${pot(t)}"); val k = Nutrition.of(t.items)[Nutrient.KCAL]; assertEquals(say, 1, t.pot.size); assertTrue("$say: $k kcal, ${pot(t)}", k in 100.0..most) }
        assertEquals("raw stays raw", 200.0, talk("200 g rice").first.items[0].grams, .1) }
    @Test fun anEmptyPotIsNeverSaved() { val (t, d) = talk("that's all", "yes", "save it", "1 cup rice"); assertTrue(d.none { it == Did.Save }); assertEquals("an early end does not close the pot", What.MORE, t.want.what); val (u, e) = talk("1 onion. For 2 people. Call it Test", "remove the onion", "yes"); assertTrue(u.pot.isEmpty()); assertTrue(e.none { it == Did.Save }) }

    @Test fun ingredientsAreNoDishes() { for (q in listOf("id", "dos", "sam", "rice", "chi", "on", "ghee", "பரு", "tom", "vad", "leaf")) { val l = FOODS.pantry(q); println("TOLD $q: ${l.take(8).map { it.id }}"); assertTrue(q, l.all { it.isIngredient() }); for (x in listOf("idli", "dosa", "sambar", "medu_vada")) assertTrue(q, l.none { it.id == x }) }
        for ((q, id) in listOf("rice" to "rice_white_raw", "salt" to "salt", "water" to "water", "bay" to "bay_leaf", "curry leaves" to "curry_leaves", "onion" to "onion", "oil" to "sunflower_oil", "வெங்காயம்" to "onion", "perungayam" to "asafoetida")) assertTrue("$q: ${FOODS.pantry(q).map { it.id }.take(6)}", FOODS.pantry(q).take(6).any { it.id == id })
        assertEquals("raw rice before cooked rice", "rice_white_raw", FOODS.pantry("rice")[0].id)
        assertTrue(FOODS.pantry("").size > 15) }
}
