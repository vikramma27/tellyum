package judge

import kotlinx.serialization.json.*
import tellyum.core.*
import tellyum.voice.TamilEars
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.Normalizer
import kotlin.math.abs

/** One sound. [half]: both sounds of a sentence are in the same half. */
class Sound(val o: JsonObject) { val file = s("file"); val l = s("l"); val how = s("how"); val ref = s("ref"); val half = file.takeLast(3).toInt() % 2; private fun s(k: String) = o[k]!!.jsonPrimitive.content }
/** How much food talk counts ([scale]), what a known word is worth ([each]), and how much single food words are pushed. */
data class Way(val scale: Double, val each: Double, val push: Double) { val name get() = "s$scale-e$each-p$push"
    fun line(k: String) = listOf(name, "tables/$k.txt", .5 * scale, each * scale, 3 * scale, .5 * scale, if (push > 0) "words/$k.txt" else "-", push).joinToString("\t") }
class Sum { var n = 0; var wanted = 0; var found = 0; var extra = 0; var right = 0; var wrong = 0; var words = 0 }

/** The food list remembers what it was asked, so every thread has its own. */
private class Mind { val foods = Foods.read(res("/foods.json")); val parser = Parser(foods); val sense = Talk("", foods) }
private val minds = ThreadLocal.withInitial { Mind() }; private val foods get() = minds.get().foods; private val parser get() = minds.get().parser; private val sense get() = minds.get().sense
private fun <A, B> List<A>.each(f: (A) -> B): List<B> = parallelStream().map { java.util.Optional.ofNullable(f(it)) }.toList().map { it.orElseThrow() }
private fun res(n: String) = Sound::class.java.getResource(n)!!.readText()
private fun norm(s: String) = Normalizer.normalize(s, Normalizer.Form.NFC).lowercase().replace(Regex("[^\\p{L}\\p{M}\\p{N}]+"), " ").trim()
private fun items(k: String) = Json.parseToJsonElement(File("items-$k.json").readText()).jsonArray.map { Sound(it.jsonObject) }
private fun sound(n: String): FloatArray { val b = ByteBuffer.wrap(File("wav/$n.wav").readBytes()).order(ByteOrder.LITTLE_ENDIAN); return FloatArray((b.capacity() - 44) / 2) { b.getShort(44 + 2 * it) / 32768f } }
private fun lines(f: File) = f.readLines().filter { it.isNotEmpty() }.map { it.split('\t') }

/** What the app has now comes first: of equals, the first is taken. */
private fun grid(k: String) = (listOf(now(k)) + listOf(1.0, .75, 1.5, .5, 2.0, .25).flatMap { s -> listOf(4.5, 3.0, 6.0).map { s to it } }.plus(0.0 to 0.0).flatMap { (s, e) -> (if (k == "en") listOf(1.0, 0.0) else listOf(0.0)).map { Way(s, e, it) } }).distinct()
private fun now(k: String) = Way(1.0, 4.5, if (k == "en") 1.0 else 0.0)

private fun editions(a: List<String>, b: List<String>): Int { var q = IntArray(b.size + 1) { it }; for ((i, x) in a.withIndex()) { val r = IntArray(b.size + 1); r[0] = i + 1; for ((j, y) in b.withIndex()) r[j + 1] = minOf(q[j + 1] + 1, r[j] + 1, q[j] + if (x == y) 0 else 1); q = r }; return q.last() }
/** Foods wanted, found, too many, meal fully right: as score.py and the first hearing test counted. */
private fun meal(o: JsonObject, s: String): List<Int> {
    fun lists(e: JsonElement) = e.jsonArray.map { it.jsonArray.map { x -> x.jsonPrimitive.content } }
    val f = lists(o["f"]!!); val n = o["n"]!!.jsonObject.mapValues { it.value.jsonPrimitive.double }; val got = parser.read(s).filterIsInstance<Act.Eat>().firstOrNull()?.items.orEmpty().toMutableList(); val ids = got.map { it.food.id }
    fun hits(k: List<List<String>>): Int { val left = ids.toMutableList(); return k.count { w -> left.firstOrNull { it in w }?.let { left.remove(it) } ?: false } - left.size }
    val alt = o["alt"]?.let(::lists); val key = if (alt != null && alt.size == ids.size && hits(alt) == alt.size && hits(f) < f.size) alt else f; var found = 0; var asked = 0; var right = 0
    for (w in key) { val g = got.firstOrNull { it.food.id in w } ?: continue; got -= g; found++; n[w[0]]?.let { q -> asked++; if (abs(g.amount - q) < .01 || g.grams == q) right++ } }
    return listOf(key.size, found, got.size, if (found == key.size && got.isEmpty() && asked == right) 1 else 0) }
private val counted = java.util.concurrent.ConcurrentHashMap<Pair<String, String>, List<Int>>()
private fun count(x: Sound, s: String) = counted.computeIfAbsent(x.file to s) { val r = norm(x.ref).split(' '); meal(x.o, s) + editions(r, norm(s).split(' ').filter { it.isNotEmpty() }) + r.size }
private fun sum(l: List<Sound>, t: Map<String, String>) = Sum().also { z -> for (x in l) { val c = count(x, t.getValue(x.file)); z.n++; z.wanted += c[0]; z.found += c[1]; z.extra += c[2]; z.right += c[3]; z.wrong += c[4]; z.words += c[5] } }
/** What counts is the diary: meals fully right, then foods, then words. Tamil and mixed talk weigh the same, for one model hears both. */
private fun worth(l: List<Sound>, t: Map<String, String>) = l.groupBy { it.l }.values.sumOf { val z = sum(it, t); z.right / z.n.toDouble() + (z.found - .5 * z.extra) / z.wanted - .5 * z.wrong / z.words }

/** prepare <ta|en> <practice|sealed2> [<chosen.json> <alone|second>] | conformer <models> <sentences> <out> | count <ta|en> <practice|sealed2> [<chosen.json> <alone|second>] */
fun main(a: Array<String>) { when (a[0]) { "prepare" -> prepare(a[1], a.getOrNull(3)?.let { chosen(it, a[4]) }); "conformer" -> conformer(a[1], a[2], a[3]); "count" -> if (a.size > 3) decide(a[1], a[2], chosen(a[3], a[4]), a[4]) else compare(a[1]) } }

private fun chosen(f: String, way: String): Way { val o = Json.parseToJsonElement(File(f).readText()).jsonObject[way]!!.jsonObject; fun d(k: String) = o[k]!!.jsonPrimitive.double
    return Way(d("scale"), d("each"), d("push")) }

private fun prepare(k: String, only: Way?) {
    val all = items(k); for (d in listOf("calm", "tables", "words", "texts")) File(d).mkdirs()
    for (x in all) { val c = TamilEars.calm(sound(x.file)); val b = ByteBuffer.allocate(4 * c.size).order(ByteOrder.LITTLE_ENDIAN); c.forEach(b::putFloat); File("calm/${x.file}.f32").writeBytes(b.array()) }
    File("names.txt").writeText(all.joinToString("\n") { it.file })
    File("tables/$k.txt").writeText(Talk(res(if (k == "en") "/talk-en.txt" else "/talk-mixed.txt"), foods, english = k == "en", whole = true).table())
    if (k == "en") File("words/en.txt").writeText(foods.all.flatMap { it.en.lowercase().split(Regex("[^\\p{L}\\p{M}]+")) }.filter { it.length > 2 }.distinct().joinToString("\n"))
    // The app's Tamil talk was written with the practice sentences in it. To compare fairly on them, they are taken out.
    else { val t = res("/talk-ta.txt").lines(); val seen = all.map { norm(it.ref) }.toSet(); val u = t.filter { norm(it) !in seen }; File("texts/full.txt").writeText(t.joinToString("\n")); File("texts/unseen.txt").writeText(u.joinToString("\n")); println("Talk: ${t.size} sentences, ${t.size - u.size} of them are among the test sentences") }
    File("settings.txt").writeText((only?.let(::listOf) ?: grid(k)).joinToString("") { it.line(k) + "\n" }); println("${all.size} sounds, ${File("settings.txt").readLines().size} settings")
}

private fun conformer(models: String, sentences: String, out: String) { val talk = Talk(File(sentences).readText(), foods); val ears = TamilEars(File(models), 4)
    File(out).printWriter().use { w -> for (n in File("names.txt").readLines()) w.println("$n\t" + talk.pick(ears.hear(sound(n), talk::gain, talk::hope)!!.map { it.text to it.score })) } }

private fun plain(f: String) = lines(File(f)).associate { it[0] to it.getOrElse(1) { "" }.trim() }
/** As in TinyEars.kt and Ears.kt: in Tamil the reading that makes most sense, in English the likeliest. */
private fun tiny(k: String, model: String, w: Way) = lines(File("heard/$model/${w.name}.tsv")).associate { r -> val l = r.drop(1).chunked(2).map { (s, t) -> t.trim().trimEnd('"', '\'').trim() to s.toDouble() }.filter { it.first.isNotEmpty() }; r[0] to if (k == "ta") sense.pick(l) else l.firstOrNull()?.first.orEmpty() }
/** As in Ears.kt: the second listener is asked only when the first makes no sense as a meal. */
private fun both(first: Map<String, String>, second: Map<String, String>) = first.mapValues { (x, s) -> if (sense.clear(s)) s else sense.pick(listOf(s to 0.0, second.getValue(x) to 0.0)) }

private fun groups(l: List<Sound>) = l.groupBy { it.l to it.how }.toSortedMap(compareBy({ listOf("ta", "mix", "en").indexOf(it.first) }, { it.second }))
private fun pc(a: Int, b: Int) = "%.1f %%".format(100.0 * a / b)
private val TALK = mapOf("ta" to "Tamil", "mix" to "mixed", "en" to "English"); private val WAY = mapOf("alone" to "alone", "second" to "as the second opinion")
private fun table(l: List<Sound>, rows: List<Pair<String, Map<String, String>>>, today: Map<String, String>) = buildString { for ((g, x) in groups(l)) {
    append("\n**${TALK[g.first]}, ${g.second}: ${x.size} sentences**\n\n| Heard by | Meals fully right | | Against today: won, lost | Foods found | Foods too many | Wrong words |\n|---|---|---|---|---|---|---|\n")
    for ((n, t) in rows) { val z = sum(x, t); fun r(t: Map<String, String>, s: Sound) = count(s, t.getValue(s.file))[3]
        append("| $n | ${z.right} of ${z.n} | ${pc(z.right, z.n)} | ${if (t === today) "" else "${x.count { r(t, it) > r(today, it) }}, ${x.count { r(t, it) < r(today, it) }}"} | ${z.found} of ${z.wanted} | ${z.extra} | ${pc(z.wrong, z.words)} |\n") } } }
/** RULES.md: at least as many meals fully right as today, in every kind of talk, clean and with noise, each by itself. */
private fun passes(l: List<Sound>, t: Map<String, String>, today: Map<String, String>) = groups(l).mapValues { (_, x) -> sum(x, t).right >= sum(x, today).right }
private fun told(p: Map<Pair<String, String>, Boolean>) = p.entries.joinToString(", ") { (g, ok) -> "${TALK[g.first]} ${g.second} ${if (ok) "yes" else "NO"}" }

private fun compare(k: String) {
    val all = items(k); val today = plain(if (k == "en") "heard/whisper.tsv" else "heard/conformer-unseen.tsv"); val grid = grid(k); val name = if (k == "en") "Whisper" else "IndicConformer"
    val rows = mutableListOf("**Today: $name**" to today); val out = LinkedHashMap<String, JsonElement>(); val heard = listOf("shipped", "candidate").flatMap { m -> grid.map { m to it } }.let { l -> l.zip(l.each { (m, w) -> tiny(k, m, w) }).toMap() }; val verdict = StringBuilder(); val weights = StringBuilder()
    if (k == "ta") rows += "the same, as shipped: knows these sentences" to plain("heard/conformer-full.tsv")
    for (way in if (k == "en") listOf("alone") else listOf("alone", "second")) for (m in listOf("shipped", "candidate")) {
        val said = grid.zip(grid.each { w -> heard.getValue(m to w).let { if (way == "second") both(today, it) else it } }).toMap(); grid.each { w -> sum(all, said.getValue(w)) }
        fun best(l: List<Sound>) = grid.maxBy { worth(l, said.getValue(it)) }
        val halves = (0..1).map { h -> best(all.filter { it.half != h }) }; val fair = all.associate { it.file to said.getValue(halves[it.half]).getValue(it.file) }; val b = best(all)
        val n = "${if (m == "shipped") "Shipped TinyASR" else "Candidate"}, ${WAY[way]}"
        rows += "$n, weights of the app now" to said.getValue(now(k)); rows += "**$n, weights from the other half**" to fair; if (m == "candidate") rows += "$n, best weights (flattering: chosen on these)" to said.getValue(b)
        weights.append("- $n: best ${b.name}; from one half ${halves[1].name}, from the other ${halves[0].name}. The five best: ${grid.sortedByDescending { worth(all, said.getValue(it)) }.take(5).joinToString { "${it.name} (${"%.3f".format(worth(all, said.getValue(it)))})" }}\n")
        if (m == "candidate") { val p = passes(all, fair, today); val ok = p.values.all { it }; verdict.append("- Candidate ${WAY[way]}: **${if (ok) "may be a final candidate" else "no final candidate"}** (${told(p)})\n"); out[way] = buildJsonObject { put("scale", b.scale); put("each", b.each); put("push", b.push); put("ready", ok) } } }
    val e = { n: String -> System.getenv(n).orEmpty() }; out["language"] = JsonPrimitive(k); for (n in listOf("TAG", "FILE", "SHA256")) out[n.lowercase()] = JsonPrimitive(e(n)); File("chosen.json").writeText(Json { prettyPrint = true }.encodeToString(JsonObject.serializer(), JsonObject(out)))
    File("report.md").writeText("## ${if (k == "en") "English" else "Tamil and mixed"}, practice: ${e("TAG")} ${e("FILE")}\n\n$verdict\nThe bold rows are the fair ones: every sentence is heard with weights chosen on the other half of the sentences. The voices (Indic Tiny TTS, the app's own) are in no training set, but they are synthetic; no real person says these sentences.\n${table(all, rows, today)}\n### Weights\n$weights\n"); print(File("report.md").readText())
}

private fun decide(k: String, set: String, w: Way, way: String) {
    val all = items(k); val today = plain(if (k == "en") "heard/whisper.tsv" else "heard/conformer-full.tsv"); val said = tiny(k, "candidate", w).let { if (way == "second") both(today, it) else it }; val p = passes(all, said, today)
    File("report.md").writeText("## ${if (k == "en") "English" else "Tamil and mixed"}, ${if (set == "sealed2") "SECOND SEALED SET" else "rehearsal on practice sentences: proves nothing"}\nCandidate ${System.getenv("TAG")} ${System.getenv("FILE")} ${System.getenv("SHA256")}, ${WAY[way]}, weights ${w.name}\n\n**${if (p.values.all { it }) "PASSED" else "NOT PASSED"}** (${told(p)})\n${table(all, listOf("**Today: ${if (k == "en") "Whisper" else "IndicConformer"}**" to today, "**Candidate, ${WAY[way]}**" to said), today)}\n"); print(File("report.md").readText())
}
