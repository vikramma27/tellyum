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
) {
    init { require(n.size == 8) { "$id: eight values" } }
    fun name(tamil: Boolean) = if (tamil && ta.isNotEmpty()) ta else en
    fun gramsOf(unit: String) = units.firstOrNull { it.name == unit }?.value ?: if (unit == "g") 1.0 else null
    /** Unknown is not the same as safe: null when the diet of an own food was not given. */
    fun suits(diet: Diet): Boolean? = if (diet == Diet.ANY) true else if (this.diet.isEmpty()) null else when (diet) { Diet.VEGAN -> this.diet == "vegan"; Diet.VEG -> this.diet in setOf("vegan", "veg"); Diet.EGG -> this.diet in setOf("vegan", "veg", "egg"); Diet.FISH -> this.diet != "meat"; Diet.ANY -> true }
}
@Serializable data class FoodFile(val version: Int, val generated: String = "", val foods: List<Food>)

/** The list of foods with everything needed to find one: spellings, Tamil forms, plurals, slips of the finger. */
class Foods(val builtIn: List<Food>, val own: List<Food> = emptyList()) {
    val all = own + builtIn
    private val byId = HashMap<String, Food>().apply { builtIn.forEach { put(it.id, it) }; own.forEach { put(it.id, it) } }
    private class Entry(val key: String, val food: Food)
    private val keys: Map<String, Food>
    private val entries: List<Entry>
    /** The most words any name has. */ val longest: Int
    init {
        val m = LinkedHashMap<String, Food>()
        // Own foods first: a person's own name for something wins.
        for (f in all) for (a in listOf(f.en, f.ta) + f.alias) { val k = norm(a); if (k.isNotEmpty()) m.putIfAbsent(k, f) }
        // "Dosa, plain" is also simply "dosa", unless something else has that name.
        for (f in builtIn) m.putIfAbsent(norm(f.id.replace('_', ' ')), f)
        keys = m; entries = m.map { Entry(it.key, it.value) }; longest = (m.keys.maxOfOrNull { k -> k.count { it == ' ' } + 1 } ?: 1).coerceAtMost(6)
    }
    operator fun get(id: String?) = id?.let { byId[it] }
    fun with(own: List<Food>) = Foods(builtIn, own)

    /** The food with exactly this name, plural and case endings aside. */
    fun exact(text: String): Food? { val k = norm(text); keys[k]?.let { return it }; for (v in Words.stems(k)) keys[v]?.let { return it }; return null }

    /** The food somebody probably meant, with a typing mistake or two. Null when several are equally near. */
    fun near(text: String): Food? {
        val k = norm(text); if (k.length < 4) return null; val most = if (k.length >= 8) 2 else 1
        var best = most + 1; var hit: Food? = null; var tie = false
        for (e in entries) { if (e.key[0] != k[0] || kotlin.math.abs(e.key.length - k.length) > most) continue; val d = distance(k, e.key, most); if (d < best) { best = d; hit = e.food; tie = false } else if (d == best && d <= most && hit !== e.food) tie = true }
        return hit.takeIf { !tie }
    }

    /** For the search page: best first. */
    fun search(text: String, limit: Int = 40, often: Map<String, Int> = emptyMap()): List<Food> {
        val q = norm(text); if (q.isEmpty()) return all.filter { (often[it.id] ?: 0) > 0 }.sortedByDescending { often[it.id] }.take(limit)
        val score = HashMap<Food, Int>(); val words = q.split(' ')
        for (e in entries) {
            val s = when { e.key == q -> 100; e.key.startsWith(q) -> 80; (" " + e.key).contains(" $q") -> 65; words.size > 1 && words.all { w -> (" " + e.key).contains(" $w") } -> 60; q.length >= 3 && e.key.contains(q) -> 40; q.length >= 4 && e.key.length <= q.length + 2 && distance(q, e.key, 2) <= if (q.length >= 7) 2 else 1 -> 30; else -> 0 }
            if (s > 0) score.merge(e.food, s, ::maxOf)
        }
        for (v in Words.stems(q)) keys[v]?.let { score.merge(it, 95, ::maxOf) }
        return score.entries.sortedWith(compareByDescending<Map.Entry<Food, Int>> { it.value + minOf(12, (often[it.key.id] ?: 0) * 3) + if (it.key.conf == "yours") 3 else 0 }.thenBy { it.key.en.length }).take(limit).map { it.key }
    }

    /** Food names worth showing to a small language model for this text, a few only. */
    fun hints(text: String, limit: Int = 12): List<Food> = Words.split(text).filter { it.length > 2 && it !in Words.STOP }.flatMap { search(it, 4) }.distinct().take(limit)

    companion object {
        fun read(text: String) = Foods(json.decodeFromString<FoodFile>(text).foods)
        private val gone = Regex("[^\\p{L}\\p{M}\\p{N}. ]+"); private val gaps = Regex("\\s+")
        fun norm(s: String) = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFC).lowercase().replace(gone, " ").replace(gaps, " ").trim().trim('.')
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
