package tellyum.core

import java.io.Closeable
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.util.BitSet
import java.util.zip.Inflater

/**
 * The big list: well over a hundred thousand foods and packets, made by food/catalogue.py from USDA FoodData Central.
 * It stays on the disk. Only a few small tables are in memory, and a search reads the few blocks it needs, so an old phone does not notice it.
 * A lower row number is a better answer: plain foods first, then packets of Indian brands, then the rest.
 */
class Catalogue(private val file: FileChannel, private val start: Long = 0, private val owner: Closeable? = null) : Closeable {
    val size: Int; private val plain: Int; private val indian: Int; private val rowAt: IntArray; private val wordAt: IntArray; private val listAt: IntArray; private val idAt: IntArray; private val first: List<String>
    private val rows: Long; private val words: Long; private val lists: Long; private val ids: Long; private val idBytes: Int; private val wordCount: Int
    init {
        val h = bytes(start, 60); require(h[0] == 'T'.code.toByte() && h[1] == 'F'.code.toByte() && h[2] == 'C'.code.toByte() && h[3] == '1'.code.toByte()) { "not a catalogue" }
        val n = ints(h, 4, 14); size = n[0]; plain = n[1]; indian = n[2]; wordCount = n[4]
        val tables = bytes(start + 60, (n[5] + n[6] + n[7] + n[8]) * 4 + n[9]); rowAt = ints(tables, 0, n[5]); wordAt = ints(tables, n[5] * 4, n[6]); listAt = ints(tables, (n[5] + n[6]) * 4, n[7]); idAt = ints(tables, (n[5] + n[6] + n[7]) * 4, n[8])
        first = String(tables, tables.size - n[9], n[9]).split('\n'); rows = start + 60 + tables.size; words = rows + n[10]; lists = words + n[11]; ids = lists + n[12]; idBytes = n[13]
    }
    private fun bytes(at: Long, n: Int): ByteArray { val b = ByteBuffer.allocate(n); while (b.hasRemaining()) if (file.read(b, at + b.position()) < 0) break; return b.array() }
    private fun ints(b: ByteArray, at: Int, n: Int): IntArray { val x = ByteBuffer.wrap(b, at, n * 4); return IntArray(n) { x.getInt() } }
    private fun open(b: ByteArray): List<String> { val i = Inflater(true); try { i.setInput(b.copyOf(b.size + 1)); val out = java.io.ByteArrayOutputStream(b.size * 4); val part = ByteArray(8192); while (!i.finished()) { val n = i.inflate(part); if (n == 0 && (i.needsInput() || i.needsDictionary())) break; out.write(part, 0, n) }; return out.toString("UTF-8").split('\n') } finally { i.end() } }

    /** The blocks read last: a search and the page it opens want the same ones. */
    private val seen = object : LinkedHashMap<Int, List<String>>(32, .75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<Int, List<String>>) = size > 24 }
    private fun line(row: Int): String { val k = row / EACH; return synchronized(seen) { seen.getOrPut(k) { open(bytes(rows + rowAt[k], rowAt[k + 1] - rowAt[k])) } }[row % EACH] }
    private class Word(val text: String, val count: Int, val at: Long, val length: Int)
    /** The words from [from] on, in the order of the alphabet. */
    private fun wordsFrom(from: String): Sequence<Word> = sequence {
        var k = first.binarySearch(from).let { if (it >= 0) it else -it - 2 }.coerceAtLeast(0)
        while (k < first.size) { var at = lists + listAt[k]; for (l in open(bytes(words + wordAt[k], wordAt[k + 1] - wordAt[k]))) { val p = l.split('\t'); val n = p[2].toInt(); if (p[0] >= from) yield(Word(p[0], p[1].toInt(), at, n)); at += n }; k++ }
    }
    private fun mark(w: Word, into: BitSet) { val b = bytes(w.at, w.length); var i = 0; var row = 0; repeat(w.count) { var x = 0; var s = 0; while (true) { val c = b[i++].toInt(); x = x or (c and 127 shl s); if (c >= 0) break; s += 7 }; row += x; into.set(row) } }
    private fun having(w: String, begins: Boolean): BitSet { val out = BitSet(size); val r = root(w)
        // Someone still typing "choco" means every word that begins so.
        if (begins) { val from = if (r.length < w.length) r else w; for (x in wordsFrom(from).takeWhile { it.text.startsWith(from) }.take(400)) if (x.text.startsWith(w) || x.text == r) mark(x, out) } else wordsFrom(r).firstOrNull()?.takeIf { it.text == r }?.let { mark(it, out) }
        return out }

    /** For the search page, best first. All words have to be there; the last one may be half typed. */
    fun search(text: String, limit: Int = 40): List<Food> {
        val w = split(text); if (w.isEmpty() || w.last().length < 2 && w.size == 1) return emptyList(); var hit: BitSet? = null
        for ((i, x) in w.withIndex()) { val b = having(x, i == w.lastIndex); hit?.let { b.and(it) }; hit = b; if (b.isEmpty) return emptyList() }
        val out = ArrayList<Int>(); val q = w.map { root(it) }.toSet(); var i = hit!!.nextSetBit(0)
        while (i >= 0 && out.size < maxOf(limit * 3, 60)) { out += i; i = hit.nextSetBit(i + 1) }
        // Among the best rows, a name that is nothing but these words stands first.
        return out.map { it to food(it) }.sortedWith(compareBy<Pair<Int, Food>>({ (n, f) -> if (key(f.en) == q) 0 else if (n < plain && root(split(f.en).first()) in q) 1 else if (n < indian) 2 else 3 }, { it.first })).take(limit).map { it.second }
    }

    /** The food that has exactly this name, in whatever order its words stand. One word alone never finds a packet: "rice" is rice, not a brand. */
    fun exact(text: String): Food? {
        val w = split(text); val q = w.map { root(it) }.toSet(); if (q.isEmpty() || w.all { it.length < 3 || it[0].isDigit() }) return null; var hit: BitSet? = null
        for (x in q) { val b = having(x, false); hit?.let { b.and(it) }; hit = b; if (b.isEmpty) return null }
        val end = if (q.size == 1) plain else size; var i = hit!!.nextSetBit(0); var tries = 0
        while (i in 0 until end && tries++ < 60) { val p = line(i).split('\t'); val name = key(p[0]); if (name == q || p[1].isNotEmpty() && name + key(p[1]) == q && name.size < q.size || i < plain && name - PLAIN == q) return food(i); i = hit.nextSetBit(i + 1) }
        return null
    }

    operator fun get(id: String): Food? { val f = id.removePrefix("usda:").takeIf { it.length < id.length }?.toIntOrNull() ?: return null
        var lo = 0; var hi = idAt.size / 2 - 1; while (lo < hi) { val m = (lo + hi + 1) / 2; if (idAt[m * 2] <= f) lo = m else hi = m - 1 }
        val at = idAt[lo * 2 + 1]; val b = bytes(ids + at, (if (lo * 2 + 3 < idAt.size) idAt[lo * 2 + 3] else idBytes) - at); var i = 0; var x = idAt[lo * 2]
        repeat(minOf(EACH, size - lo * EACH)) { var d = 0; var s = 0; while (true) { val c = b[i++].toInt(); d = d or (c and 127 shl s); if (c >= 0) break; s += 7 }; x += d; if (x == f) return food((b[i].toInt() and 255 shl 16) or (b[i + 1].toInt() and 255 shl 8) or (b[i + 2].toInt() and 255), f); if (x > f) return null; i += 3 }
        return null }

    private fun food(row: Int, id: Int = 0): Food {
        val p = line(row).split('\t'); val (cat, look) = KIND[p[2]] ?: KIND.getValue("a"); val serve = p[3].toDoubleOrNull() ?: 100.0; val packet = row >= plain; val g = p[5].toDoubleOrNull()
        val n = p[6].split(',').map { it.toDoubleOrNull() }; val fdc = p.getOrNull(8)?.toIntOrNull() ?: id
        return Food("usda:$fdc", if (p[1].isEmpty()) p[0] else "${p[0]} (${p[1]})", cat = cat, look = look, allergens = p[7].map { ALLERGENS[it.digitToInt(16)] }, n = n.take(8) + List((8 - n.size).coerceAtLeast(0)) { null },
            units = listOfNotNull(if (p[4].isNotEmpty() && g != null) Portion(p[4], g) else null, Portion("serving", serve)), def = Portion("serving", 1.0), src = if (packet) "usda-label" else "usda", conf = "measured",
            note = if (packet) "Values as printed on the packet, from the USDA list of packets sold in America. The same name may differ in your country. With an allergy, read the label." else "With an allergy, ask what is in it: this list knows only the name.")
    }
    override fun close() { file.close(); owner?.close() }

    companion object {
        private const val EACH = 128
        /** Words that say nothing about which food it is. */ private val PLAIN = setOf("plain", "regular", "fresh", "raw", "cooked", "all", "type", "any", "and", "or", "with", "from", "restaurant", "homemade", "ready", "eat", "to")
        private val ALLERGENS = "gluten milk egg peanut nuts soy fish shellfish sesame mustard".split(' ')
        /** The letters of food/catalogue.py: what kind of thing it is, and its picture. */
        private val KIND = mapOf("a" to ("western" to "plate"), "d" to ("drink" to "juice"), "t" to ("drink" to "tea"), "k" to ("drink" to "coffee"), "s" to ("sweet" to "sweet_square"), "b" to ("snack" to "biscuit"), "z" to ("western" to "pizza"), "y" to ("dairy" to "curd"), "c" to ("dairy" to "cheese"), "m" to ("dairy" to "milk"), "e" to ("egg" to "egg_boiled"), "f" to ("fish" to "fish_fry"), "h" to ("meat" to "meat_piece"), "o" to ("western" to "rasam"), "n" to ("western" to "noodles"), "w" to ("western" to "sandwich"), "r" to ("bread" to "bread"), "g" to ("grain" to "rice"), "u" to ("nut" to "nuts"), "p" to ("snack" to "snack_fried"), "l" to ("oil" to "oil"), "j" to ("legume" to "dal"), "q" to ("fruit" to "fruit_round"), "v" to ("vegetable" to "vegetable"), "x" to ("condiment" to "powder"))
        private val WORD = Regex("[a-z0-9%]+"); private val MARKS = Regex("\\p{M}+")
        fun split(s: String): List<String> = WORD.findAll(MARKS.replace(java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFKD), "").lowercase().replace("’", "").replace("'", "")).map { it.value }.toList()
        /** Keep in step with root() in food/catalogue.py. */
        fun root(w: String): String = when { w.length > 4 && w.endsWith("ies") -> w.dropLast(3) + "y"; w.length > 4 && (w.endsWith("ches") || w.endsWith("shes") || w.endsWith("sses") || w.endsWith("xes") || w.endsWith("oes")) -> w.dropLast(2); w.length > 3 && w.endsWith("s") && !w.endsWith("ss") && !w.endsWith("us") && !w.endsWith("is") -> w.dropLast(1); else -> w }
        private fun key(s: String) = split(s).map { root(it) }.toSet()
        fun open(f: java.io.File) = java.io.FileInputStream(f).let { Catalogue(it.channel, 0, it) }
    }
}
