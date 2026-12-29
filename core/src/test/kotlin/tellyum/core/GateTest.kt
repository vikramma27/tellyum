package tellyum.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

/** The real answers of two measured models, sent through the checks of the app. */
class GateTest {
    @Serializable class Reply(val model: String, val said: String, val intent: String, val foods: List<String>, val amounts: Map<String, Double>, val raw: String)
    private val foods = Foods.read(javaClass.getResource("/foods.json")!!.readText()); private val gate = Gate(foods, Parser(foods))
    private val all = Json.decodeFromString<List<Reply>>(javaClass.getResource("/replies.json")!!.readText())
    private fun kin(a: String, b: String) = a in b || b in a
    private fun eaten(r: Reply) = gate.check(r.raw, said = r.said, given = "")?.acts.orEmpty().filterIsInstance<Act.Eat>().flatMap { it.items }

    @Test fun talkNeverBecomesAMeal() { for (r in all) assertEquals(r.said, r.intent == "answer", gate.talks(r.said)) }

    @Test fun nothingIsInvented() {
        for (r in all.filter { it.intent == "log_meal" }) { val x = gate.check(r.raw, said = r.said, given = "") ?: continue
            val extra = eaten(r).filter { i -> r.foods.none { kin(it, i.food.id) } }.map { it.food.id }; println("${r.model} | ${r.said} | ${eaten(r).map { "${it.food.id} ${it.amount} ${it.unit}${if (it.guessed) "?" else ""}" }} | unknown ${x.unknown.map { it.name }} | extra $extra")
            for (i in eaten(r)) r.amounts.entries.firstOrNull { kin(it.key, i.food.id) }?.let { (_, n) -> assertTrue("${r.said}: ${i.food.id} ${i.amount}", i.guessed || i.amount == n) }
            assertTrue("${r.said}: $extra", extra.all { it.contains("pickle") || it.startsWith("peanut") || it.contains("rice") || it.contains("paruppu") || it.contains("dal") }) }
    }

    @Test fun onlyWhatWasSaid() {
        fun one(said: String, food: String, q: String = "1", u: String = "piece") = gate.check("""{"intent":"log_meal","items":[{"food_name":"$food","quantity":$q,"unit":"$u","estimated_grams":900,"confidence":0.9}]}""", said = said)?.acts?.filterIsInstance<Act.Eat>()?.flatMap { it.items }.orEmpty()
        assertTrue(one("I did not eat the vada", "vada").isEmpty()); assertEquals(1, one("I did not eat the vada, but had a dosa", "dosa").size); assertTrue(one("had some rice", "chicken biryani").isEmpty())
        assertTrue(one("some idli", "idli", "7").single().guessed); val g = one("3 chapatis", "chapati", "3", "g").single(); assertEquals(3.0, g.amount, 0.0); assertNotEquals("g", g.unit)
        val w = one("150 g curd rice", "curd rice", "150", "g").single(); assertEquals(150.0, w.grams, 0.0)
    }

    @Test fun figuresMustBeKnown() {
        fun say(s: String) = gate.check("""{"intent":"answer","reply":"$s"}""", said = "is ragi good for me?", given = "Today so far: 640 kcal, 18 g protein. Goals: 1900 kcal.")?.reply
        assertEquals("Ragi is a good grain.", say("Ragi is a good grain. It has 344 mg calcium.")); assertEquals("You had 640 kcal so far.", say("You had 640 kcal so far.")); assertNull(say("It has 9000 kcal."))
    }
}
