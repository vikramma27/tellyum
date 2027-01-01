package tellyum.core

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.*

val json = Json { ignoreUnknownKeys = true; encodeDefaults = false; explicitNulls = false; /* No property may ever have this name. */ classDiscriminator = "#" }

/** ["piece", 39]: a name and a number. */
@Serializable(PortionSerializer::class) data class Portion(val name: String, val value: Double)
object PortionSerializer : KSerializer<Portion> {
    private val inner = ListSerializer(JsonPrimitive.serializer())
    override val descriptor: SerialDescriptor = SerialDescriptor("tellyum.Portion", inner.descriptor)
    override fun serialize(encoder: Encoder, value: Portion) = encoder.encodeSerializableValue(inner, listOf(JsonPrimitive(value.name), JsonPrimitive(value.value)))
    override fun deserialize(decoder: Decoder): Portion { val l = decoder.decodeSerializableValue(inner); require(l.size == 2); return Portion(l[0].content, l[1].double) }
}

@Serializable data class Made(val yield: Double, val items: List<Portion>)

/** One food. [n] holds the values per 100 g as eaten. [conf]: measured, calculated, estimated, or yours. */
@Serializable data class Food(
    val id: String, val en: String, val ta: String = "", val alias: List<String> = emptyList(), val cat: String = "own", val state: String = "ready", val prep: String = "",
    val look: String = "plate", val diet: String = "", val allergens: List<String> = emptyList(), val n: List<Double?>, val units: List<Portion> = emptyList(), val def: Portion = Portion("g", 100.0),
    val src: String = "you", val conf: String = "yours", val note: String? = null, val recipe: Made? = null,
    /** An ingredient. */ val cook: Boolean = false, /** Names in other languages. They count only when written exactly so. */ val other: List<String> = emptyList(),
    /** Words that can mean this food in a kitchen, and how likely: 0 before 1. */ val said: Map<String, Int> = emptyMap(),
    /** "May contain traces of", as the packet says. */ val traces: List<String> = emptyList(), /** Whether somebody looked what is in it: true even when nothing was found. Null: never asked. */ val told: Boolean? = null,
) {
    init { require(n.size == 8) { "$id: eight values" } }
    fun name(tamil: Boolean) = if (tamil && ta.isNotEmpty()) ta else en
    /** Silence would read as "safe": nobody has said what is in this food. */
    val unsaid: Boolean get() = told?.not() ?: (id.startsWith("own:") && allergens.isEmpty())
    fun gramsOf(unit: String) = units.firstOrNull { it.name == unit }?.value ?: if (unit == "g") 1.0 else null
    /** Unknown is not the same as safe: null when the diet of an own food was not given. */
    fun suits(diet: Diet): Boolean? = if (diet == Diet.ANY) true else if (this.diet.isEmpty()) null else when (diet) { Diet.VEGAN -> this.diet == "vegan"; Diet.VEG -> this.diet in setOf("vegan", "veg"); Diet.EGG -> this.diet in setOf("vegan", "veg", "egg"); Diet.FISH -> this.diet != "meat"; Diet.ANY -> true }
}

/** Something one cooks with, raw or as it is bought: decided food by food in food/cook.txt. Everything else is a dish, or eaten as it is. */
fun Food.isIngredient(): Boolean = cook
@Serializable data class FoodFile(val version: Int, val generated: String = "", val foods: List<Food>)

/** The list of foods with everything needed to find one: spellings, Tamil forms, plurals, slips of the finger. */
class Foods(val builtIn: List<Food>, val own: List<Food> = emptyList(), /** Words the app did not know, and the food this person said they mean. */ called: Map<String, String> = emptyMap(), /** The big list on the disk, opened when it is first needed. Every food here comes before anything in it. */ private val shelf: Lazy<Catalogue?>? = null) {
    /** Those that mean a dish worked out from another one. */ private val mixed = called.filterValues { it.startsWith("mix:") }.mapKeys { norm(it.key) }
    val all = own + builtIn
    private val byId = HashMap<String, Food>().apply { builtIn.forEach { put(it.id, it) }; own.forEach { put(it.id, it) } }
    private class Entry(val key: String, val food: Food) { /** How it sounds; worked out once for all lists, because every learnt word makes a new list. */ val sound get() = heard.getOrPut(key) { sound(key) } }
    private val keys: Map<String, Food>
    private val entries: List<Entry>
    /** Names in other languages: to be found, never to be guessed from. */ private val foreign: List<Entry>
    private val meant: Map<String, List<Food>> = HashMap<String, MutableList<Pair<Int, Food>>>().apply { for (f in builtIn) for ((w, k) in f.said) getOrPut(w) { ArrayList() } += k to f }.mapValues { (_, l) -> l.sortedBy { it.first }.map { it.second } }
    /** The most words any name has. */ val longest: Int
    init {
        val m = LinkedHashMap<String, Food>()
        // Own foods first: a person's own name for something wins.
        for (f in all) for (a in listOf(f.en, f.ta) + f.alias) { val k = plain(a); if (k.isNotEmpty()) m.putIfAbsent(k, f) }
        // "Dosa, plain" is also simply "dosa", unless something else has that name.
        for (f in builtIn) m.putIfAbsent(plain(f.id.replace('_', ' ')), f)
        for ((name, id) in called) { val f = byId[id]; val k = norm(name); if (f != null && k.isNotEmpty()) m.putIfAbsent(k, f) }
        val own = m.size; for (f in builtIn) for (k in f.other) m.putIfAbsent(k, f)
        keys = m; val l = m.map { Entry(it.key, it.value) }; entries = l.subList(0, own); foreign = l.subList(own, l.size); longest = ((m.keys + mixed.keys).maxOfOrNull { k -> k.count { it == ' ' } + 1 } ?: 1).coerceAtMost(6)
    }
    /** The same name written the way it sounds: "sadham", "satham" and "saadam" are one word. A sound two foods share finds neither. */
    private val sounds: Map<String, Food> by lazy { val m = HashMap<String, Food?>(); for (e in entries) { val s = e.sound; if (s in m && m[s] !== e.food) m[s] = null else m[s] = e.food }; m.filterValues { it != null }.mapValues { it.value!! } }
    /** Tamil writes "வாழைப்பழம்" or "வாழை பழம்": the same without the gaps. */
    private val solid: Map<String, Food> by lazy { val m = HashMap<String, Food?>(); for (e in entries) if (e.key[0] in '஀'..'௿') { val s = sound(e.key.replace(" ", "")); if (s in m && m[s] !== e.food) m[s] = null else m[s] = e.food }; m.filterValues { it != null }.mapValues { it.value!! } }
    private val blend by lazy { Blend(this) }
    operator fun get(id: String?): Food? = id?.let { byId[it] ?: if (it.startsWith("mix:")) blend.of(it.drop(4)) else if (it.startsWith("usda:")) big?.get(it) else null }
    private val big: Catalogue? get() = shelf?.value
    /** How many foods can be found. */ val count: Int get() = builtIn.size + (big?.size ?: 0)
    private val asked = object : LinkedHashMap<String, Food?>(64, .75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Food?>) = size > 200 }
    /** A name nobody here knows, looked up in the big list. It has to be the whole name, and one word alone finds only a plain food, never a packet. */
    fun wide(text: String): Food? { val b = big ?: return null; val k = norm(text); if (k.length < 3 || k in Common.WORDS || k in Words.STOP || k in TALK) return null; synchronized(asked) { if (k in asked) return asked[k] }; return b.exact(k).also { synchronized(asked) { asked[k] = it } } }
    /** A dish that is not in the list, worked out from one that is. */
    fun made(text: String): Food? = if (exact(text) != null) null else blend.of(text)
    fun with(own: List<Food>, called: Map<String, String> = emptyMap()) = Foods(builtIn, own, called, shelf)
    fun with(shelf: Lazy<Catalogue?>) = Foods(builtIn, own, shelf = shelf)

    /** The food with exactly this name, plural and case endings aside. */
    fun exact(text: String): Food? { val k = norm(text); keys[k]?.let { return it }; mixed[k]?.let { x -> this[x]?.let { return it } }; if (k in Common.WORDS) return null; for (v in Words.stems(k)) keys[v]?.let { return it }
        if (k.length < 5 || k in Common.WORDS || k in Words.STOP) return null; val s = sound(k); if (s.length < 4) return null; sounds[s]?.let { return it }
        if (k[0] !in '஀'..'௿' || k.length < 7) return null; for (v in listOf(k) + Words.stems(k)) solid[sound(v.replace(" ", ""))]?.let { return it }; return null }

    /** Only a name exactly as it stands in the list. */
    internal fun named(text: String): Food? = keys[norm(text)]
    /** The food somebody probably meant, with a typing mistake or two. Null when several are equally near. */
    fun near(text: String, atMost: Int = 2): Food? {
        val k = norm(text); if (k.length < 4) return null; val most = minOf(atMost, if (k.length >= if (k[0] in '஀'..'௿') 11 else 8) 2 else 1)
        var best = most + 1; var hit: Food? = null; var tie = false
        for (e in entries) { if (e.key[0] != k[0] || kotlin.math.abs(e.key.length - k.length) > most) continue; val d = distance(k, e.key, most); if (d < best) { best = d; hit = e.food; tie = false } else if (d == best && d <= most && hit !== e.food) tie = true }
        return hit.takeIf { !tie }
    }

    /** For the search page: best first. */
    fun search(text: String, limit: Int = 40, often: Map<String, Int> = emptyMap()): List<Food> {
        val q = norm(text); if (q.isEmpty()) return all.filter { (often[it.id] ?: 0) > 0 }.sortedByDescending { often[it.id] }.take(limit)
        val score = HashMap<Food, Int>(); val words = q.split(' ')
        for (e in entries.asSequence() + foreign) {
            val s = when { e.key == q -> 100; e.key.startsWith(q) -> 80; (" " + e.key).contains(" $q") -> 65; words.size > 1 && words.all { w -> (" " + e.key).contains(" $w") } -> 60; q.length >= 3 && e.key.contains(q) -> 40; q.length >= 4 && e.key.length <= q.length + 2 && distance(q, e.key, 2) <= if (q.length >= 7) 2 else 1 -> 30; else -> 0 }
            if (s > 0) score.merge(e.food, s, ::maxOf)
        }
        for (v in Words.stems(q)) keys[v]?.let { score.merge(it, 95, ::maxOf) }
        val near = score.entries.sortedWith(compareByDescending<Map.Entry<Food, Int>> { it.value + minOf(12, (often[it.key.id] ?: 0) * 3) + if (it.key.conf == "yours") 3 else 0 }.thenBy { it.key.en.length })
        // Names that hold the words, then the big list, then what only looks alike.
        val good = near.filter { it.value >= 60 }.map { it.key }; if (good.size >= limit) return good.take(limit)
        return (good + (if (limit > 1000) emptyList() else big?.search(q, limit - good.size).orEmpty()) + near.filter { it.value < 60 }.map { it.key }).take(limit)
    }

    /** What a word can mean in a kitchen when it means more than one thing, or something else than at the table: likeliest first. "corn flour" is the starch or ground maize. */
    fun choices(text: String): List<Food> = norm(text).let { q -> meant[q] ?: (if (q in keys) null else Words.stems(q).firstNotNullOfOrNull { meant[it] }) ?: emptyList() }

    /** For a recipe: only things one cooks with, best first. "bay" finds the bay leaf, "sambar" finds the powder and never the dish. A person's own foods come last. */
    fun ingredients(text: String, limit: Int = 20): List<Food> {
        val q = norm(text); if (q.isEmpty()) return emptyList(); val l = search(text, Int.MAX_VALUE)
        // "3 bay leaves" and "rice, washed" name the thing among other words.
        val named = choices(q) + listOfNotNull(exact(q)) + if (l.any { it.isIngredient() }) emptyList() else q.split(' ').filter { it.length > 2 && it !in Words.STOP && it !in Common.WORDS && it !in Words.UNITS }.let { w -> (listOfNotNull(near(q)) + w.mapNotNull { exact(it) }) }
        return ((named + l).filter { it.isIngredient() } + l.filter { it.conf == "yours" }).distinctBy { it.id }.take(limit)
    }

    /** For a name nobody knows: foods that sound like it or share a word with it, to choose from. Never taken without asking. */
    fun maybe(text: String, limit: Int = 4): List<Food> {
        val q = sound(norm(text)); if (q.length < 3) return emptyList()
        val words = q.split(' ').filter { it.length > 2 && it !in Words.STOP }; val letters = q.count { it != ' ' }.toDouble()
        val score = HashMap<Food, Double>()
        for (e in entries) {
            val k = e.sound; val long = maxOf(k.length, q.length); val most = long * 2 / 5
            val whole = distance(q, k, most).let { if (it > most) 0.0 else 1.0 - it.toDouble() / long }
            val own = k.split(' '); val shared = words.filter { w -> own.any { it == w || w.length > 4 && distance(w, it, 1) <= 1 } }.sumOf { it.length } / letters
            val s = maxOf(whole, if (shared == 0.0) 0.0 else .45 + .45 * shared - .03 * own.size)
            if (s >= .58) score.merge(e.food, s, ::maxOf)
        }
        return score.entries.sortedWith(compareByDescending<Map.Entry<Food, Double>> { it.value }.thenBy { it.key.en.length }).take(limit).map { it.key }.let { l -> if (l.size >= limit) l else l + big?.search(text, limit - l.size).orEmpty() }
    }

    /** Food names worth showing to a small language model for this text, a few only. */
    fun hints(text: String, limit: Int = 12): List<Food> = Words.split(text).filter { it.length > 2 && it !in Words.STOP }.flatMap { x -> search(x, 4).filter { !it.id.startsWith("usda:") } }.distinct().take(limit)

    companion object {
        /** Foods to somebody, but in most sentences something else. */ private val TALK = "hard heart hearts brain brains kidney kidneys tongue bear bears beaver seven green greens greyhound screwdriver seabreeze dock docks dip dips roll rolls familia manhattan arrowhead kamikaze lau hash dove doves moose squirrel turtle raccoon armadillo groundhog glug alpen stew cocktail mimosa cactus octopus quince scotch".split(' ').toSet()
        fun read(text: String) = Foods(json.decodeFromString<FoodFile>(text).foods)
        private val gone = Regex("[^\\p{L}\\p{M}\\p{N}. ]+"); private val gaps = Regex("\\s+"); /** "தேங்காய்ச் சட்னி" and "தேங்காய் சட்னி" are the same name. */ private val joint = Regex("([கசதப])் \\1")
        fun norm(s: String) = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFC).lowercase().replace(gone, " ").replace(gaps, " ").replace(joint, " $1").trim().trim('.')
        private val LATIN = listOf("zh" to "l", "sh" to "s", "th" to "t", "dh" to "d", "bh" to "b", "gh" to "g", "kh" to "k", "ph" to "f", "ck" to "k", "ee" to "i", "oo" to "u", "ou" to "u", "ae" to "e", "w" to "v")
        // The first message sounds out every name there is, so these two do without patterns.
        /** "ll" is "l". */ private fun single(s: String): String { if ((1 until s.length).none { s[it] == s[it - 1] && s[it] in 'a'..'z' }) return s; val b = StringBuilder(s.length); for (c in s) if (c !in 'a'..'z' || b.isEmpty() || b[b.length - 1] != c) b.append(c); return b.toString() }
        /** "ai", "ay", "ei" and "y" at the end of a word of some length are "a". */
        private fun ending(s: String): String = s.split(' ').joinToString(" ") { w -> val n = if (w.endsWith("ai") || w.endsWith("ay") || w.endsWith("ei")) 2 else 1
            fun long(k: Int) = w.length >= k + 3 && (w.length - k - 3 until w.length - k).all { w[it] in 'a'..'z' }
            if (n == 2 && long(2)) w.dropLast(2) + "a" else if (w.endsWith("y") && long(1)) w.dropLast(1) + "a" else w }
        private val SAME = mapOf("biriyani" to "biryani", "briyani" to "biryani", "biriani" to "biryani", "beriyani" to "biryani", "barotta" to "parotta", "porotta" to "parotta", "kolambu" to "kulambu", "omelet" to "omelette", "omlet" to "omelette", "omlette" to "omelette", "idly" to "idli")
        private val TAMIL = mapOf('ழ' to 'ல', 'ள' to 'ல', 'ண' to 'ன', 'ந' to 'ன', 'ற' to 'ர', 'ே' to 'ெ', 'ோ' to 'ொ', 'ீ' to 'ி', 'ூ' to 'ு', 'ஷ' to 'ச', 'ஸ' to 'ச'); private val PAIR = Regex("([க-ஹ])்\\1")
        fun sound(k: String): String { var s = k.split(' ').joinToString(" ") { SAME[it] ?: it }; for ((a, b) in LATIN) s = s.replace(a, b); s = ending(single(s)); return if (s.none { it in '஀'..'௿' }) s else PAIR.replace(s.map { TAMIL[it] ?: it }.joinToString(""), "$1") }
        private val heard = java.util.concurrent.ConcurrentHashMap<String, String>(); private val cleaned = java.util.concurrent.ConcurrentHashMap<String, String>()
        /** [norm] for the names of the list, worked out once: every learnt word and every own food makes a new list of the same names. */ private fun plain(s: String) = cleaned.getOrPut(s) { norm(s) }
        fun distance(a: String, b: String, most: Int): Int {
            if (kotlin.math.abs(a.length - b.length) > most) return most + 1
            var p = IntArray(b.length + 1) { it }; var c = IntArray(b.length + 1); var pp = IntArray(b.length + 1)
            for (i in 1..a.length) {
                c[0] = i; var low = i
                for (j in 1..b.length) {
                    c[j] = minOf(p[j] + 1, c[j - 1] + 1, p[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
                    if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) c[j] = minOf(c[j], pp[j - 2] + 1)
                    low = minOf(low, c[j])
                }
                if (low > most) return most + 1
                val t = pp; pp = p; p = c; c = t
            }
            return p[b.length]
        }
    }
}
