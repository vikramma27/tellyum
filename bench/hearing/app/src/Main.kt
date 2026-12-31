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

/** What core/Talk.kt knows, counted in the same way, but for English too and as a table for the search inside TinyASR. */
class Known(sentences: String, foods: Foods, private val english: Boolean) {
    val words = HashMap<String, Double>(); val pairs = HashMap<String, HashMap<String, Double>>(); val follows = HashMap<String, Double>()
    private val fits: (String) -> Boolean = { s -> s.isNotEmpty() && s.all { it == ' ' || if (english) it in 'a'..'z' else it in '\u0b80'..'\u0bff' } }
    private fun learn(s: String, n: Double) { var last = "\u0002"; for (w in s.split(' ')) { if (w.isEmpty()) continue; words.merge(w, n, Double::plus); pairs.getOrPut(last) { HashMap() }.merge(w, n, Double::plus); follows.merge(last, n, Double::plus); last = w } }
    private fun endings(a: String): List<String> = if (english) listOf(a + "s") else when (a.last()) {
        '\u0bcd' -> listOf(a.dropLast(1) + "ும்", a.dropLast(1) + "ோட", a.dropLast(1) + "ை") + if (a.endsWith("ம்")) listOf(a.dropLast(2) + "த்தோட") else emptyList()
        '\u0bc1' -> listOf(a + "ம்", a + "வோட"); in "\u0bbf\u0bc0\u0bc8\u0bc6\u0bc7" -> listOf(a + "யும்", a + "யோட"); else -> listOf(a + "வும்", a + "வோட") }
    init {
        for (l in sentences.lineSequence()) learn(Foods.norm(l).replace(".", ""), 1.0)
        for (f in foods.all) for (a in ((if (english) listOf(f.en) else listOf(f.ta)) + f.alias).map(Foods::norm).distinct()) if (fits(a)) { learn(a, .3); for (e in endings(a)) learn(e, .1) }
        for (m in listOf(Words.NUMBERS.keys, Words.UNITS.keys, Words.MEALS.keys, Words.WATER, Words.STOP, Words.TODAY, Words.YESTERDAY)) for (w in m) if (fits(w)) learn(w, .3)
    }
    private val total = words.values.sum()
    fun table(): String = buildString {
        for ((w, n) in words) append("w\t$w\t${n / total}\n"); for ((w, n) in follows) append("f\t$w\t$n\t${pairs[w]!!.size}\n"); for ((l, m) in pairs) for ((w, n) in m) append("p\t$l\t$w\t$n\n") }
    fun gain(last: String, word: String, w: List<Double>): Double { val u = (words[word] ?: return -w[2] - w[3] * word.length) / total; val l = last.ifEmpty { "\u0002" }; val after = pairs[l]
        return w[0] * kotlin.math.ln(maxOf(if (after == null) u else ((after[word] ?: 0.0) + after.size * u) / (follows[l]!! + after.size), 1e-12)) + w[1] }
    fun all(s: String, w: List<Double>): Double { var last = ""; var sum = 0.0; for (x in Foods.norm(s).replace(".", "").split(' ')) if (x.isNotEmpty()) { sum += gain(last, x, w); last = x }; return sum }
}

/** hear <model folder> <threads> <list> <out> <food: 0|1> [<sentences>] | table <ta|en> <sentences> <out> | choose <ta|en> <sentences> <readings folder> <out folder> | meals <items.json> <heard folder> <out> | words <out folder> */
fun main(a: Array<String>) {
    val foods = Foods.read(Foods::class.java.getResource("/foods.json")!!.readText())
    when (a[0]) {
        "hear" -> {
            val talk = Talk(if (a.size > 6) File(a[6]).readText() else Talk::class.java.getResource("/talk-ta.txt")!!.readText(), foods); System.gc(); val before = memory("VmRSS"); val t0 = System.nanoTime(); val ears = TamilEars(File(a[1]), a[2].toInt()); val load = (System.nanoTime() - t0) / 1e9
            val names = File(a[3]).readLines(); var spent = 0.0; ears.hear(sound(names[0]), talk::gain, talk::hope)
            File(a[4]).printWriter().use { w -> for (n in names) { val x = sound(n); val t = System.nanoTime()
                val s = if (a[5] == "1") talk.pick(ears.hear(x, talk::gain, talk::hope)!!.map { it.text to it.score }) else ears.hear(x, { _, _ -> 0.0 }, { 0.0 })!!.firstOrNull()?.text.orEmpty()
                val ms = (System.nanoTime() - t) / 1e6; spent += ms; w.println("$n\t$ms\t$s") } }
            println("load_s=%.2f memory_mb=%.0f mean_ms=%.0f".format(load, memory("VmHWM") - before, spent / names.size))
        }
        "table" -> { val text = File(a[2]).readText(); val k = Known(text, foods, a[1] == "en"); File(a[3]).writeText(k.table())
            // The table must say what the app says.
            if (a[1] == "ta") { val talk = Talk(text, foods); val w = listOf(.5, 3.0, 3.0, .5); for ((l, w1, w2) in text.lines().take(300).map { Foods.norm(it).split(' ') }.filter { it.size > 2 }.map { Triple(it[0], it[1], it[2]) }) for ((x, y) in listOf(l to w1, w1 to w2, "" to l, l to "ழழழ")) check(abs(talk.gain(x, y) - k.gain(x, y, w)) < 1e-6) { "$x $y" } }
            println("${a[1]}: ${k.words.size} words, ${k.pairs.values.sumOf { it.size }} pairs") }
        // From several readings to one: the first; the one that makes most sense as food; and for searches without food words, weighed only now.
        "choose" -> { val k = Known(File(a[2]).readText(), foods, a[1] == "en"); val talk = Talk("", foods); val late = listOf(.25, .5, 1.0).flatMap { s -> listOf(3.0, 4.5).map { e -> listOf(.5 * s, e * s, 3 * s, .5 * s) to "late$s-$e" } }
            for (h in File(a[3]).listFiles()!!.filter { it.extension == "tsv" }.sorted()) { val rows = h.readLines().map { it.split('\t') }.map { r -> Triple(r[0], r[1], r.drop(2).chunked(3).filter { it.size == 3 }.map { Triple(it[0], it[1].toDouble(), it[2].toDouble()) }) }
                fun put(n: String, f: (List<Triple<String, Double, Double>>) -> String) = File(a[4], "${h.nameWithoutExtension}+$n.tsv").writeText(rows.joinToString("") { (name, ms, l) -> "$name\t$ms\t${if (l.isEmpty()) "" else f(l)}\n" })
                put("first") { l -> l.maxBy { it.second + it.third }.first }
                for (z in listOf(.5, 1.0, 2.0)) put("pick$z") { l -> talk.pick(l.map { it.first to z * (it.second + it.third) }) }
                if (rows.all { r -> r.third.all { it.third == 0.0 } }) for ((w, n) in late) { put(n) { l -> l.maxBy { it.second + k.all(it.first, w) }.first }; put("$n-pick") { l -> talk.pick(l.map { it.first to it.second + k.all(it.first, w) }) } } } }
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
