package together

import kotlinx.serialization.json.*
import tellyum.core.*
import java.io.File
import kotlin.math.abs

/** What the second opinion in the app's Ears.kt is worth: IndicConformer alone, TinyASR alone, and one after the other as in the app. <items.json> <conformer.tsv> <tiny.tsv>... Only counts are printed. */
fun main(a: Array<String>) {
    val foods = Foods.read(Foods::class.java.getResource("/foods.json")!!.readText()); val p = Parser(foods); val talk = Talk(Talk::class.java.getResource("/talk-ta.txt")!!.readText(), foods)
    fun heard(f: String) = File(f).readLines().map { it.split('\t') }.associate { it[0] to it.getOrElse(2) { "" } }
    val first = heard(a[1]); val second = a.drop(2).flatMap { heard(it).entries }.associate { it.key to it.value }
    val items = Json.parseToJsonElement(File(a[0]).readText()).jsonArray.map { it.jsonObject }.filter { "f" in it && it["file"]!!.jsonPrimitive.content in second }.distinctBy { it["file"] }
    fun lists(e: JsonElement) = e.jsonArray.map { it.jsonArray.map { x -> x.jsonPrimitive.content } }
    /** Foods wanted, foods found, foods too many, meal fully right: the count of the first hearing test. */
    fun count(o: JsonObject, s: String): List<Int> { val f = lists(o["f"]!!); val n = o["n"]!!.jsonObject.mapValues { it.value.jsonPrimitive.double }; val got = p.read(s).filterIsInstance<Act.Eat>().firstOrNull()?.items.orEmpty().toMutableList(); val ids = got.map { it.food.id }
        fun hits(k: List<List<String>>): Int { val left = ids.toMutableList(); return k.count { w -> left.firstOrNull { it in w }?.let { left.remove(it) } ?: false } - left.size }
        val alt = o["alt"]?.let(::lists); val key = if (alt != null && alt.size == ids.size && hits(alt) == alt.size && hits(f) < f.size) alt else f; var found = 0; var asked = 0; var right = 0
        for (w in key) { val g = got.firstOrNull { it.food.id in w } ?: continue; got -= g; found++; n[w[0]]?.let { q -> asked++; if (abs(g.amount - q) < .01 || g.grams == q) right++ } }
        return listOf(key.size, found, got.size, if (found == key.size && got.isEmpty() && asked == right) 1 else 0) }
    println("| Language | Sentences | Sound | Listener | foods found | extra foods | meal fully right | asked twice |\n|---|---|---|---|---|---|---|---|")
    for ((k, l) in items.groupBy { o -> listOf("l", "set", "how").map { o[it]!!.jsonPrimitive.content } }.toSortedMap(compareBy { it.joinToString() })) {
        val ways = listOf<Pair<String, (String) -> String>>("IndicConformer" to { first.getValue(it) }, "TinyASR" to { second.getValue(it) }, "both, as in the app" to { x -> val s = first.getValue(x); if (talk.clear(s)) s else talk.pick(listOf(s to 0.0, second.getValue(x) to 0.0)) })
        for ((name, way) in ways) { val c = l.map { count(it, way(it["file"]!!.jsonPrimitive.content)) }; fun sum(i: Int) = c.sumOf { it[i] }
            println("| ${k.joinToString(" | ")} | $name | ${"%.1f".format(100.0 * sum(1) / sum(0))} % | ${sum(2)} | ${"%.1f".format(100.0 * sum(3) / c.size)} % | ${if (name.startsWith("both")) "${l.count { !talk.clear(first.getValue(it["file"]!!.jsonPrimitive.content)) }} of ${l.size}" else ""} |") } }
}
