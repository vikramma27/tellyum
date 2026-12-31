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

    private fun spot(x: Double, y: Double, w: Double, h: Double, vararg d: Pair<String, Double>) = Plate.Spot(x, y, x + w, y + h, .8, d.map { FOODS[it.first]!! to it.second })

    @Test fun eachPlaceOnThePhotoIsOneFood() { val r = Plate.place(listOf(spot(.1, .1, .4, .4, "rice_cooked" to .9), spot(.6, .1, .2, .2, "sambar" to .8, "rasam" to .1), spot(.6, .6, .2, .2, "beans_poriyal" to .7)))!!
        assertEquals(setOf("rice_cooked", "sambar", "beans_poriyal"), r.result.parts.map { it.food.food.id }.toSet()); assertEquals("rasam", r.result.parts.first { it.food.food.id == "sambar" }.others.first().id); assertEquals(3, r.spots.toSet().size) }

    @Test fun piecesAreCountedAndGravyIsNot() { val r = Plate.place(listOf(spot(.0, .0, .2, .2, "idli" to .9), spot(.3, .0, .2, .2, "idli" to .8), spot(.6, .0, .2, .2, "idli" to .9), spot(.0, .5, .2, .2, "sambar" to .9), spot(.5, .5, .2, .2, "sambar" to .7)))!!.result
        assertEquals(3.0, r.parts.first { it.food.food.id == "idli" }.food.amount, .01); assertEquals(1, r.parts.count { it.food.food.id == "sambar" }); assertEquals(2, r.parts.size) }

    @Test fun theSamePieceFramedTwiceCountsOnce() { val r = Plate.place(listOf(spot(.0, .0, .2, .2, "idli" to .9), spot(.01, .01, .19, .19, "idli" to .8), spot(.5, .5, .2, .2, "idli" to .9)))!!.result; assertEquals(2.0, r.parts.single().food.amount, .01) }

    @Test fun aFrameAroundTheWholePlateIsNotOneMoreFood() { val r = Plate.place(listOf(spot(.0, .0, 1.0, 1.0, "veg_meals" to .9), spot(.1, .1, .5, .5, "rice_cooked" to .9), spot(.65, .1, .3, .3, "sambar" to .9), spot(.1, .65, .3, .3, "avial" to .9)))!!.result
        assertEquals(setOf("rice_cooked", "sambar", "avial"), r.parts.map { it.food.food.id }.toSet()) }

    @Test fun aDoubtfulPieceJoinsItsNeighbours() { val r = Plate.place(listOf(spot(.0, .0, .2, .2, "medu_vada" to .9), spot(.3, .0, .2, .2, "doughnut" to .3, "medu_vada" to .25)))!!.result; assertEquals(2.0, r.parts.single().food.amount, .01) }

    @Test fun aDoubtfulFoodSaysSo() { val f = Plate.place(listOf(spot(.0, .0, .5, .5, "chilli_chicken" to .3, "chicken_65" to .28, "pepper_chicken" to .2)))!!.result.parts.single(); assertTrue(f.food.sure < .7); assertEquals("chicken_65", f.others[0].id) }

    @Test fun nothingFoundIsNothing() { assertNull(Plate.place(emptyList())); assertNull(Plate.place(listOf(Plate.Spot(.1, .1, .1, .5, .9, listOf(FOODS["idli"]!! to .9)))))  }
    /** The white bowl beside biryani is raita; alone on the table it may well be what it looks like. */
    @Test fun thePlateHasCompany() {
        val bowl = spot(.7, .1, .2, .2, "clam_chowder" to .5, "raita" to .3, "curd" to .1)
        val biryani = spot(.05, .2, .5, .6, "chicken_biryani" to .8, "mutton_biryani" to .1)
        // With three chances in ten it is offered, and the chowder is not listed. With a little more it is on the list.
        val unsure = Plate.place(listOf(biryani, bowl))!!; assertEquals(listOf("chicken_biryani"), unsure.result.parts.map { it.food.food.id }); assertEquals("raita", unsure.maybe.single().food.food.id)
        val meal = Plate.place(listOf(biryani, spot(.7, .1, .2, .2, "clam_chowder" to .45, "raita" to .4, "curd" to .1)))!!.result.parts
        assertEquals(setOf("chicken_biryani", "raita"), meal.map { it.food.food.id }.toSet()); assertTrue(meal.single { it.food.food.id == "raita" }.others.any { it.id == "clam_chowder" })
        assertEquals("clam_chowder", Plate.place(listOf(bowl))!!.result.parts.single().food.food.id)
        // Fried rice is eaten everywhere, and a doubtful curry decides nothing.
        assertTrue(Plate.place(listOf(spot(.05, .2, .5, .6, "veg_fried_rice" to .9), bowl))!!.result.parts.any { it.food.food.id == "clam_chowder" })
        assertTrue(Plate.place(listOf(spot(.05, .2, .5, .6, "sambar" to .3, "rasam" to .2), bowl))!!.result.parts.any { it.food.food.id == "clam_chowder" })
    }
    /** Names that nobody is sure of are offered, not listed; what finder and recogniser both doubt is not even offered. */
    @Test fun twoDoubtsAreNoFood() {
        fun at(x: Double, sure: Double, vararg d: Pair<String, Double>) = Plate.Spot(x, .1, x + .2, .3, sure, d.map { FOODS[it.first]!! to it.second })
        val got = Plate.place(listOf(at(.0, .9, "idli" to .9), at(.3, .35, "olives" to .1, "tomato" to .08), at(.6, .9, "lemon" to .12, "orange" to .1), at(.8, .35, "medu_vada" to .4)))!!
        assertEquals(setOf("idli", "medu_vada"), got.result.parts.map { it.food.food.id }.toSet()); assertEquals(listOf("lemon"), got.maybe.map { it.food.food.id })
    }
    /** What the recogniser really said about a plate of orange rice, ring fryums and cut eggs, on which 1.2.0 listed paella, jam and sausage. */
    @Test fun aPlateOfOrangeRiceFryumsAndEggs() {
        fun at(x: Double, y: Double, w: Double, h: Double, sure: Double, colour: Double, vararg d: Pair<String, Double>) = Plate.Spot(x, y, x + w, y + h, sure, d.map { FOODS[it.first]!! to it.second }, colour)
        val r = Plate.place(listOf(at(.15, .05, .8, .95, .8, .97, "rice_cooked" to .3, "paella" to .2, "tamarind_rice" to .07, "beef_biryani" to .06, "mutton_biryani" to .05, "egg_biryani" to .05), at(.0, .2, .3, .35, .7, .6, "vadam" to .9, "onion" to .04), at(.0, .55, .25, .35, .7, .6, "vadam" to .8, "jalebi" to .05),
            at(.25, .02, .15, .2, .9, .5, "egg_boiled" to .99), at(.4, .0, .12, .15, .9, .4, "egg_boiled" to .98), at(.82, .8, .17, .2, .5, .5, "mushroom" to .2, "sausage" to .15)), FOODS)!!
        assertEquals(setOf("kuska", "vadam", "egg_boiled"), r.result.parts.map { it.food.food.id }.toSet()); assertEquals(2.0, r.result.parts.single { it.food.food.id == "egg_boiled" }.food.amount, .01); assertTrue(r.maybe.all { it.food.food.id == "mushroom" })
        assertTrue(r.result.parts.single { it.food.food.id == "kuska" }.food.sure < .7) }
    @Test fun whiteRiceStaysRice() { val r = Plate.place(listOf(spot(.1, .1, .5, .5, "rice_cooked" to .3, "curd_rice" to .2, "lemon_rice" to .1)))!!.result; assertEquals("rice_cooked", r.parts.single().food.food.id) }
    @Test fun oneGuessAloneIsAsked() { val r = Plate.place(listOf(spot(.1, .1, .5, .5, "olives" to .2, "tomato" to .1)))!!; assertEquals(1, r.result.parts.size); assertTrue(r.result.parts[0].food.sure < .7) }
}
