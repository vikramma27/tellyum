package hearing

import kotlinx.serialization.json.*
import tellyum.core.*
import tellyum.voice.TamilEars
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

private fun memory(what: String) = File("/proc/self/status").readLines().first { it.startsWith(what) }.split(Regex("\\s+"))[1].toDouble() / 1024
private fun sound(name: String): FloatArray { val b = ByteBuffer.wrap(File("wav/$name.wav").readBytes()).order(ByteOrder.LITTLE_ENDIAN); return FloatArray((b.capacity() - 44) / 2) { b.getShort(44 + 2 * it) / 32768f } }

/** hear <model folder> <threads> <list> <out> <food: 0|1> | meals <items.json> <heard folder> <out> | words <out folder> */
fun main(a: Array<String>) {
    val foods = Foods.read(Foods::class.java.getResource("/foods.json")!!.readText())
    when (a[0]) {
        "hear" -> {
            val talk = Talk(Talk::class.java.getResource("/talk-ta.txt")!!.readText(), foods); System.gc(); val before = memory("VmRSS"); val t0 = System.nanoTime(); val ears = TamilEars(File(a[1]), a[2].toInt()); val load = (System.nanoTime() - t0) / 1e9
            val names = File(a[3]).readLines(); var spent = 0.0; ears.hear(sound(names[0]), talk::gain, talk::hope)
            File(a[4]).printWriter().use { w -> for (n in names) { val x = sound(n); val t = System.nanoTime()
                val s = if (a[5] == "1") talk.pick(ears.hear(x, talk::gain, talk::hope)!!.map { it.text to it.score }) else ears.hear(x, { _, _ -> 0.0 }, { 0.0 })!!.firstOrNull()?.text.orEmpty()
                val ms = (System.nanoTime() - t) / 1e6; spent += ms; w.println("$n\t$ms\t$s") } }
            println("load_s=%.2f memory_mb=%.0f mean_ms=%.0f".format(load, memory("VmHWM") - before, spent / names.size))
        }
        // The same count as for the written sentences: a food is right when it is one of the fair answers, and nothing may be left over.
        "meals" -> { val p = Parser(foods); val items = Json.parseToJsonElement(File(a[1]).readText()).jsonArray.map { it.jsonObject }.filter { "f" in it }.associateBy { it["file"]!!.jsonPrimitive.content }
            fun lists(e: JsonElement) = e.jsonArray.map { it.jsonArray.map { x -> x.jsonPrimitive.content } }
            File(a[3]).printWriter().use { out -> for (h in File(a[2]).listFiles()!!.filter { it.extension == "tsv" }.sorted()) for (l in h.readLines()) { val r = l.split('\t'); val o = items[r[0]] ?: continue; val f = lists(o["f"]!!); val n = o["n"]!!.jsonObject.mapValues { it.value.jsonPrimitive.double }
                val got = p.read(r[2]).filterIsInstance<Act.Eat>().firstOrNull()?.items.orEmpty().toMutableList(); val ids = got.map { it.food.id }
                fun hits(k: List<List<String>>): Int { val left = ids.toMutableList(); return k.count { w -> left.firstOrNull { it in w }?.let { left.remove(it) } ?: false } - left.size }
                val alt = o["alt"]?.let(::lists); val key = if (alt != null && alt.size == ids.size && hits(alt) == alt.size && hits(f) < f.size) alt else f
                var found = 0; var asked = 0; var right = 0
                for (w in key) { val g = got.firstOrNull { it.food.id in w } ?: continue; got -= g; found++; n[w[0]]?.let { q -> asked++; if (abs(g.amount - q) < .01 || g.grams == q) right++ } }
                out.println(listOf(h.nameWithoutExtension, r[0], key.size, found, got.size, asked, right, if (found == key.size && got.isEmpty()) 1 else 0, if (found == key.size && got.isEmpty() && asked == right) 1 else 0).joinToString("\t")) } } }
        // Words for TinyASR to expect: the foods of the practice sentences, most frequent first, then everything in the list.
        "words" -> { val often = Json.parseToJsonElement(File("bench/hearing/practice.json").readText()).jsonArray.flatMap { it.jsonObject["f"]!!.jsonArray.map { x -> x.jsonArray[0].jsonPrimitive.content } }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.mapNotNull { foods[it.key] }
            fun split(l: List<String>) = l.flatMap { it.lowercase().split(Regex("[^\\p{L}\\p{M}]+")) }.filter { it.length > 2 }.distinct()
            for ((k, name) in listOf<Pair<String, (Food) -> String>>("ta" to { it.ta }, "en" to { it.en })) { val few = split(often.map(name)); val all = (few + split(foods.all.map(name))).distinct(); File(a[1], "$k-few.txt").writeText(few.take(64).joinToString("\n")); File(a[1], "$k-all.txt").writeText(all.take(4000).joinToString("\n")); println("$k: ${all.size} words") } }
    }
}
